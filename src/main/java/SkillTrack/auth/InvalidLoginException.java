package SkillTrack.auth;

/**
 * Wrong email, wrong password or disabled account. The message is the same for all three,
 * so nobody can use the login page to find out who has an account. Becomes HTTP 401.
 */
public class InvalidLoginException extends RuntimeException {

    public InvalidLoginException() {
        super("Email or password is not correct");
    }
}
