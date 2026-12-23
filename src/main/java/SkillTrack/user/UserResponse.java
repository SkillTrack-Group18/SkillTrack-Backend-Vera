package SkillTrack.user;

import java.time.Instant;

/** What the API sends back for the logged-in user. The password hash is never included. */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        String bio,
        String avatarUrl,
        String timezone,
        int dailyStudyGoalMinutes,
        UserRole role,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getBio(),
                user.getAvatarUrl(),
                user.getTimezone(),
                user.getDailyStudyGoalMinutes(),
                user.getRole(),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
