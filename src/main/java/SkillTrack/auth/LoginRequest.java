package SkillTrack.auth;

import jakarta.validation.constraints.NotBlank;

/** Body of POST /api/auth/login. */
public record LoginRequest(

        @NotBlank(message = "email is required")
        String email,

        @NotBlank(message = "password is required")
        String password
) {

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "LoginRequest[hidden]";
    }
}
