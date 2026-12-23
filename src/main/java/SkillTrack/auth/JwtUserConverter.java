package SkillTrack.auth;

import SkillTrack.user.User;
import SkillTrack.user.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Turns a valid token into the logged-in user. The account is looked up on every request,
 * so a deleted or disabled user is locked out at once instead of when the token expires.
 */
@Component
@Profile("!dev")
public class JwtUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;

    public JwtUserConverter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        User user = userRepository.findById(Long.valueOf(jwt.getSubject()))
                .filter(User::isEnabled)
                .orElseThrow(() -> new InvalidBearerTokenException("Account is not available"));
        return new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())), user.getId().toString());
    }
}
