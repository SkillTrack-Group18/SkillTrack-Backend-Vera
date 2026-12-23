package SkillTrack.user;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/users/me/password. */
public record ChangePasswordRequest(

        @NotBlank(message = "currentPassword is required")
        String currentPassword,

        @NotNull(message = "newPassword is required")
        String newPassword
) {

    @AssertTrue(message = PasswordRules.MESSAGE)
    public boolean isNewPasswordAllowed() {
        return newPassword == null || PasswordRules.isAllowed(newPassword);
    }

    /** Keeps passwords out of logs. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[hidden]";
    }
}
