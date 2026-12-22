package SkillTrack.course;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * What the client sends to create or update a course (JSON body).
 *
 * There is deliberately no id, userId, createdAt or progress here:
 * the server decides those, the client cannot set them.
 *
 * The limits mirror the courses table (VARCHAR lengths, CHECK constraints),
 * so mistakes are reported as a clear 400 instead of a database error.
 */
public record CourseRequest(

        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must be at most 150 characters")
        String title,

        String description,

        @Size(max = 100, message = "provider must be at most 100 characters")
        String provider,

        @Size(max = 500, message = "courseUrl must be at most 500 characters")
        String courseUrl,

        // Optional. Must be one of the current user's goals (checked in CourseService).
        Long goalId,

        // Optional. Create: defaults to ACTIVE. Update: null keeps the current status.
        CourseStatus status,

        LocalDate startDate,

        LocalDate targetEndDate
) {

    /** Same rule as the database CHECK chk_courses_dates. */
    @AssertTrue(message = "targetEndDate must not be before startDate")
    public boolean isDateRangeValid() {
        return startDate == null || targetEndDate == null || !targetEndDate.isBefore(startDate);
    }
}
