package SkillTrack.course;

import SkillTrack.common.CurrentUserProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Test-only "logged in user": a test sets userId to act as Alice, Bob, ...
 * Use with @Import(SwitchableCurrentUser.Config.class).
 */
public class SwitchableCurrentUser implements CurrentUserProvider {

    Long userId;

    @Override
    public Long getCurrentUserId() {
        return userId;
    }

    @TestConfiguration
    public static class Config {
        @Bean
        SwitchableCurrentUser switchableCurrentUser() {
            return new SwitchableCurrentUser();
        }
    }
}
