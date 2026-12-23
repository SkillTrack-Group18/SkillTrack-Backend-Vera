package SkillTrack.user;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/users/me. Leaving out bio or avatarUrl clears it;
 * leaving out timezone or dailyStudyGoalMinutes keeps the current value.
 * Email, role and enabled are deliberately missing: users cannot change them here.
 */
public record UpdateProfileRequest(

        @NotBlank(message = "fullName is required")
        @Size(max = 100, message = "fullName must be at most 100 characters")
        String fullName,

        @Size(max = 500, message = "bio must be at most 500 characters")
        String bio,

        // Only web links: a "javascript:" link would be dangerous when shown in a page.
        @Size(max = 500, message = "avatarUrl must be at most 500 characters")
        @Pattern(regexp = "(?i)https?://\\S+", message = "avatarUrl must start with http:// or https://")
        String avatarUrl,

        String timezone,

        @Min(value = 5, message = "dailyStudyGoalMinutes must be at least 5")
        @Max(value = 1440, message = "dailyStudyGoalMinutes must be at most 1440")
        Integer dailyStudyGoalMinutes
) {
}
