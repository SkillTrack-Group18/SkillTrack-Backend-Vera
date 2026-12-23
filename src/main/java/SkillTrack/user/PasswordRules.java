package SkillTrack.user;

import java.nio.charset.StandardCharsets;

/** The one place that says which new passwords are allowed. */
public final class PasswordRules {

    public static final String MESSAGE = "password must be 8 or more characters and at most 72 bytes";

    private PasswordRules() {
    }

    /** BCrypt cannot use more than 72 bytes (an accented letter or emoji takes several bytes). */
    public static boolean isAllowed(String password) {
        return !password.isBlank()
                && password.length() >= 8
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
