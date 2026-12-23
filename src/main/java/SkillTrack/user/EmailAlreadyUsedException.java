package SkillTrack.user;

/** Someone already registered with this email. Becomes HTTP 409 Conflict. */
public class EmailAlreadyUsedException extends RuntimeException {

    public EmailAlreadyUsedException() {
        super("An account with this email already exists");
    }
}
