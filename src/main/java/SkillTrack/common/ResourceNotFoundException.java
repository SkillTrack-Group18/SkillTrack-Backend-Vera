package SkillTrack.common;

/**
 * Thrown when something does not exist OR belongs to another user.
 * Both cases look the same to the caller on purpose, so nobody can discover
 * which ids exist in other users' data. Becomes HTTP 404 Not Found.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
