package SkillTrack.common;

/**
 * Answers one question: "which user is making this request?"
 *
 * Course, lesson and notification code depends ONLY on this interface.
 * - Today: DevCurrentUserProvider (dev profile) answers with a demo user.
 * - After the auth module is merged: the auth developer provides the real
 *   implementation (reading the logged-in user from Spring Security), and
 *   DevCurrentUserProvider is deleted. No course code has to change.
 */
public interface CurrentUserProvider {

    /** The id (users.id) of the user making the current request. */
    Long getCurrentUserId();
}
