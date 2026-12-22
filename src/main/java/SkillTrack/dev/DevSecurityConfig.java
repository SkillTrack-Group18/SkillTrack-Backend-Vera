package SkillTrack.dev;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

/**
 * TEMPORARY, dev profile only. DELETE IT when the auth module is merged.
 *
 * Without login, Spring Security answers every request with 401 Unauthorized.
 * This lets /api/** requests through so the endpoints can be tested locally.
 * The "current user" is then decided by DevCurrentUserProvider (the demo user).
 */
@Configuration
@Profile("dev")
public class DevSecurityConfig {

    @Bean
    public SecurityFilterChain devApiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/api/**")                       // this rule set applies to /api/** only
                .csrf(AbstractHttpConfigurer::disable)            // CSRF protects browser forms; not needed for local API testing
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
