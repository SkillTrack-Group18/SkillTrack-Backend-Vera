package SkillTrack.course;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plain unit test (no Spring, no database): checks the validation rules on CourseRequest.
 * In Stage 7 the controller's @Valid runs exactly these rules on incoming JSON.
 */
class CourseRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void aCompleteRequestIsValid() {
        assertThat(validator.validate(request("Java", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1)))).isEmpty();
    }

    @Test
    void titleIsRequired() {
        assertThat(messages(request("   ", null, null))).contains("title is required");
    }

    @Test
    void titleCannotBeLongerThan150Characters() {
        assertThat(messages(request("x".repeat(151), null, null)))
                .contains("title must be at most 150 characters");
    }

    @Test
    void endDateCannotBeBeforeStartDate() {
        assertThat(messages(request("Java", LocalDate.of(2027, 2, 1), LocalDate.of(2027, 1, 1))))
                .contains("targetEndDate must not be before startDate");
    }

    private CourseRequest request(String title, LocalDate start, LocalDate end) {
        return new CourseRequest(title, null, null, null, null, null, start, end);
    }

    private Set<String> messages(CourseRequest request) {
        Set<ConstraintViolation<CourseRequest>> violations = validator.validate(request);
        return violations.stream().map(ConstraintViolation::getMessage).collect(java.util.stream.Collectors.toSet());
    }
}
