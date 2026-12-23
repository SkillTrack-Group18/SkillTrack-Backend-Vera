package SkillTrack.auth;

import SkillTrack.user.PasswordRules;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /api/auth/register. The limits mirror the users table. */
public record RegisterRequest(

        @NotBlank(message = "fullName is required")
        @Size(max = 100, message = "fullName must be at most 100 characters")
        String fullName,

        // Same rule as the database CHECK chk_users_email_format.
        @NotBlank(message = "email is required")
        @Size(max = 255, message = "email must be at most 255 characters")
        @Pattern(regexp = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+", message = "email is not valid")
        String email,

        @NotNull(message = "password is required")
        String password,

        // Optional, e.g. Africa/Accra. Defaults to UTC.
        String timezone
) {

    @AssertTrue(message = PasswordRules.MESSAGE)
    public boolean isPasswordAllowed() {
        return password == null || PasswordRules.isAllowed(password);
    }

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "RegisterRequest[hidden]";
    }
}
