package SkillTrack.auth;

import SkillTrack.user.UserResponse;

/**
 * Result of a successful login. The client sends the token with every request:
 *   Authorization: Bearer <accessToken>
 */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {
}
