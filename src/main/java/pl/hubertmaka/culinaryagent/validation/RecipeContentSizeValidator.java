package pl.hubertmaka.culinaryagent.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import pl.hubertmaka.culinaryagent.domain.dtos.RecipeDataRequestDto;

import java.util.Locale;

/**
 * Compares the content length with the limit of the requested content type and reports a violation on the
 * {@code content} field.
 */
public class RecipeContentSizeValidator implements ConstraintValidator<RecipeContentSize, RecipeDataRequestDto> {

    @Override
    public boolean isValid(RecipeDataRequestDto request, ConstraintValidatorContext context) {
        // Missing values are reported by @NotBlank and @NotNull on the fields themselves.
        if (request == null || request.content() == null || request.contentType() == null) {
            return true;
        }
        int maxLength = request.contentType().getMaxContentLength();
        if (request.content().length() <= maxLength) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(
                        String.format(Locale.US, "Content must not exceed %,d characters", maxLength))
                .addPropertyNode("content")
                .addConstraintViolation();
        return false;
    }
}
