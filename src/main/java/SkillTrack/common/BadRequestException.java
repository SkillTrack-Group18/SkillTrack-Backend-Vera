package SkillTrack.common;

/**
 * Thrown when the request itself is invalid in a way simple field validation
 * cannot check (for example: the goalId does not belong to the user).
 * Becomes HTTP 400 Bad Request.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
