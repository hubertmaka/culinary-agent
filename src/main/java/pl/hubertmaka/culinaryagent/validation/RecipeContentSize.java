package pl.hubertmaka.culinaryagent.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Checks that the recipe content is not longer than its content type allows.
 * A Base64 encoded photo is far longer than any URL or recipe text, so one limit cannot fit all sources.
 */
@Documented
@Constraint(validatedBy = RecipeContentSizeValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface RecipeContentSize {
    String message() default "Content is too long";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
