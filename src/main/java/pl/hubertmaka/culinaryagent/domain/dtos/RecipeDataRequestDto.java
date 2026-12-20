package pl.hubertmaka.culinaryagent.domain.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pl.hubertmaka.culinaryagent.domain.enums.FileExtension;
import pl.hubertmaka.culinaryagent.domain.enums.Language;
import pl.hubertmaka.culinaryagent.domain.enums.RecipeSource;
import pl.hubertmaka.culinaryagent.validation.RecipeContentSize;

/**
 * DTO representing the raw data of a recipe, including its content, source type, file extension, and language.
 *
 * @param content The raw content of the recipe, which can be a URL, image data, or text. Its maximum length depends on the content type.
 * @param contentType The type of the content source (e.g., URL, IMAGE, TEXT).
 * @param fileExtension The file extension associated with the content (e.g., .jpg for images or null for other).
 * @param language The language of the recipe content.
 */
@RecipeContentSize
public record RecipeDataRequestDto(
    @NotBlank
    @Schema(description = "URL, Base64 image or plain text. Max 10,000 characters for URL and TEXT, 14,000,000 for IMAGE.")
    String content,
    @NotNull
    RecipeSource contentType,
    FileExtension fileExtension,
    @NotNull
    Language language
) { }
