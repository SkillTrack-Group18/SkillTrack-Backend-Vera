package SkillTrack.auth;

import SkillTrack.user.User;
import SkillTrack.user.UserRepository;
import SkillTrack.user.UserResponse;
import SkillTrack.user.UserService;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Checks email + password and hands out a signed token. */
@Service
@Profile("!dev")
public class AuthService {

    static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String hashForUnknownEmails;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.hashForUnknownEmails = passwordEncoder.encode("no account has this password");
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(UserService.normalizeEmail(request.email())).orElse(null);

        // Always check a hash, even for an unknown email: otherwise the faster answer
        // would reveal that the account does not exist.
        String hash = user == null ? hashForUnknownEmails : user.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !passwordMatches || !user.isEnabled()) {
            throw new InvalidLoginException();
        }

        user.setLastLoginAt(Instant.now());
        User saved = userRepository.saveAndFlush(user);
        return new LoginResponse(createToken(saved), "Bearer", TOKEN_LIFETIME.toSeconds(), UserResponse.from(saved));
    }

    /** The token only holds the user's id. Role and enabled are read from the database on each request. */
    private String createToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(JwtConfig.ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(TOKEN_LIFETIME))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
