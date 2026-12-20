package pl.hubertmaka.culinaryagent.controllers;

import com.fasterxml.jackson.core.StreamReadConstraints;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import pl.hubertmaka.culinaryagent.domain.dtos.ErrorResponseDto;
import pl.hubertmaka.culinaryagent.domain.dtos.MetadataDto;
import pl.hubertmaka.culinaryagent.domain.dtos.RecipeChatRequestDto;
import pl.hubertmaka.culinaryagent.domain.dtos.RecipeDataRequestDto;
import pl.hubertmaka.culinaryagent.domain.dtos.RecipeSchemaDto;
import pl.hubertmaka.culinaryagent.domain.dtos.RecipeSchemaResponseDto;
import pl.hubertmaka.culinaryagent.domain.enums.FileExtension;
import pl.hubertmaka.culinaryagent.domain.enums.Language;
import pl.hubertmaka.culinaryagent.domain.enums.RecipeSource;
import pl.hubertmaka.culinaryagent.exceptions.RecipeExtractionException;
import pl.hubertmaka.culinaryagent.services.RecipeExtractorService;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Sends real HTTP requests to the embedded server, so the request body limit, JSON parsing, validation and
 * error handling are all exercised. Only the call to the AI model is replaced.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.ai.google.genai.api-key=test",
                "spring.ai.elevenlabs.api-key=test",
                // The default Reactor Netty client can block its own event loop while sending a body of this size.
                "spring.http.client.factory=jdk"
        }
)
class RecipeExtractValidationTest {
    private static final String EXTRACT_PATH = "/api/v1/recipes/extract";
    private static final int MEGABYTE = 1024 * 1024;
    private static final int MAX_TEXT_LENGTH = 10_000;
    private static final int MAX_JSON_STRING_LENGTH = StreamReadConstraints.DEFAULT_MAX_STRING_LEN;

    @Autowired
    private TestRestTemplate restTemplate;
    @MockitoBean
    private RecipeExtractorService recipeExtractorService;

    @ParameterizedTest(name = "{0} MB photo")
    @ValueSource(ints = {2, 10})
    @DisplayName("Test if a photo of realistic size reaches the extractor service unchanged")
    void whenPhotoOfRealisticSize_thenAccepted(int megabytes) {
        // Given
        when(recipeExtractorService.extract(any())).thenReturn(extractedRecipe());
        var request = imageRequest("data:image/jpeg;base64," + photo(megabytes * MEGABYTE));

        // When
        var response = post(request);

        // Then
        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(recipeExtractorService).extract(request);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("Test if the photo itself is not written to the log")
    void whenPhotoAccepted_thenContentNotLogged(CapturedOutput output) {
        // Given
        when(recipeExtractorService.extract(any())).thenReturn(extractedRecipe());
        String photo = photo(1024);

        // When
        post(imageRequest(photo));

        // Then
        assertTrue(output.getAll().contains("Received recipe data for extraction"));
        assertFalse(output.getAll().contains(photo));
    }

    @Test
    @DisplayName("Test if a photo over the image limit is rejected with a validation error")
    void whenPhotoOverImageLimit_thenRejected() {
        // When
        var response = postInvalid(imageRequest(photo(11 * MEGABYTE)));

        // Then
        assertRejected(response, "content: Content must not exceed 14,000,000 characters");
    }

    @ParameterizedTest
    @EnumSource(value = RecipeSource.class, names = {"TEXT", "URL"})
    @DisplayName("Test if text and URL content of exactly 10,000 characters is accepted")
    void whenTextOrUrlAtLimit_thenAccepted(RecipeSource source) {
        // Given
        when(recipeExtractorService.extract(any())).thenReturn(extractedRecipe());

        // When
        var response = post(new RecipeDataRequestDto("a".repeat(MAX_TEXT_LENGTH), source, null, Language.EN_US));

        // Then
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @ParameterizedTest
    @EnumSource(value = RecipeSource.class, names = {"TEXT", "URL"})
    @DisplayName("Test if text and URL content over 10,000 characters is rejected with a validation error")
    void whenTextOrUrlOverLimit_thenRejected(RecipeSource source) {
        // When
        var response = postInvalid(new RecipeDataRequestDto("a".repeat(MAX_TEXT_LENGTH + 1), source, null, Language.EN_US));

        // Then
        assertRejected(response, "content: Content must not exceed 10,000 characters");
    }

    @Test
    @DisplayName("Test if a request without a content type is rejected with a validation error")
    void whenContentTypeMissing_thenRejected() {
        // When
        var response = postInvalid(new RecipeDataRequestDto("Boil pasta for 10 minutes.", null, null, Language.EN_US));

        // Then
        assertRejected(response, "contentType: must not be null");
    }

    @Test
    @DisplayName("Test if an invalid chat request gets a JSON error even when the client only accepts an event stream")
    void whenChatRequestInvalid_thenJsonErrorForEventStreamClient() {
        // Given
        var schema = new RecipeSchemaDto("# Pasta", List.of(), 10, List.of());
        var request = RequestEntity.post("/api/v1/recipes/stream")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                .body(new RecipeChatRequestDto(schema, List.of(), null, Language.EN_US));

        // When
        var response = restTemplate.exchange(request, ErrorResponseDto.class);

        // Then
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("voice: must not be null", response.getBody().message());
    }

    @Test
    @DisplayName("Test if a failed extraction is returned as a JSON error")
    void whenExtractionFails_thenUnprocessableEntity() {
        // Given
        when(recipeExtractorService.extract(any())).thenThrow(new RecipeExtractionException("No recipe found"));

        // When
        var response = postInvalid(new RecipeDataRequestDto("Hello", RecipeSource.TEXT, null, Language.EN_US));

        // Then
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
        assertEquals("No recipe found", response.getBody().message());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{ not json", "{\"content\": \"a\", \"contentType\": \"PDF\", \"language\": \"PL\"}"})
    @DisplayName("Test if a body that cannot be read is a client error")
    void whenBodyUnreadable_thenBadRequest(String body) {
        assertStatus(HttpStatus.BAD_REQUEST, jsonRequest(HttpMethod.POST, EXTRACT_PATH).body(body));
    }

    @Test
    @DisplayName("Test if content longer than the JSON parser accepts is a client error")
    void whenContentOverJsonParserLimit_thenBadRequest() {
        assertStatus(HttpStatus.BAD_REQUEST,
                jsonRequest(HttpMethod.POST, EXTRACT_PATH).body(imageRequest("A".repeat(MAX_JSON_STRING_LENGTH + 1))));
    }

    @Test
    @DisplayName("Test if an unknown path is reported as not found")
    void whenPathUnknown_thenNotFound() {
        assertStatus(HttpStatus.NOT_FOUND, jsonRequest(HttpMethod.GET, "/api/v1/unknown").build());
    }

    @Test
    @DisplayName("Test if an unsupported method is reported as not allowed")
    void whenMethodUnsupported_thenMethodNotAllowed() {
        assertStatus(HttpStatus.METHOD_NOT_ALLOWED, jsonRequest(HttpMethod.GET, EXTRACT_PATH).build());
    }

    @Test
    @DisplayName("Test if an unsupported request format is reported as such")
    void whenMediaTypeUnsupported_thenUnsupportedMediaType() {
        assertStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                RequestEntity.post(EXTRACT_PATH).contentType(MediaType.TEXT_PLAIN).body("Boil pasta."));
    }

    private static RequestEntity.BodyBuilder jsonRequest(HttpMethod method, String path) {
        return RequestEntity.method(method, path).contentType(MediaType.APPLICATION_JSON);
    }

    private void assertStatus(HttpStatus expected, RequestEntity<?> request) {
        assertEquals(expected, restTemplate.exchange(request, String.class).getStatusCode());
    }

    private ResponseEntity<String> post(RecipeDataRequestDto request) {
        return restTemplate.postForEntity(EXTRACT_PATH, request, String.class);
    }

    private ResponseEntity<ErrorResponseDto> postInvalid(RecipeDataRequestDto request) {
        var entity = RequestEntity.post(EXTRACT_PATH).header(HttpHeaders.ACCEPT_LANGUAGE, "en").body(request);
        return restTemplate.exchange(entity, ErrorResponseDto.class);
    }

    private void assertRejected(ResponseEntity<ErrorResponseDto> response, String expectedMessage) {
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        var error = response.getBody();
        assertNotNull(error.timestamp());
        assertEquals(400, error.status());
        assertEquals("Bad Request", error.error());
        assertEquals(expectedMessage, error.message());
        assertEquals(EXTRACT_PATH, error.path());
        verify(recipeExtractorService, never()).extract(any());
    }

    private static RecipeDataRequestDto imageRequest(String content) {
        return new RecipeDataRequestDto(content, RecipeSource.IMAGE, FileExtension.JPEG, Language.EN_US);
    }

    private static String photo(int sizeInBytes) {
        return Base64.getEncoder().encodeToString(new byte[sizeInBytes]);
    }

    private static RecipeSchemaResponseDto extractedRecipe() {
        return new RecipeSchemaResponseDto(
                new RecipeSchemaDto("# Pasta", List.of(), 10, List.of()),
                new MetadataDto(1, 1, 2, "test-model")
        );
    }
}
