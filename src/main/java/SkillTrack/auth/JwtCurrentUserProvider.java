package SkillTrack.auth;

import SkillTrack.common.CurrentUserProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** The real "who is making this request?": the user whose token was sent. */
@Component
@Profile("!dev")
public class JwtCurrentUserProvider implements CurrentUserProvider {

    @Override
    public Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            throw new IllegalStateException("No logged-in user for this request");
        }
        return Long.valueOf(token.getName());
    }
}
