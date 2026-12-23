package SkillTrack.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigTest {

    @Test
    void theAppRefusesToStartWithAMissingOrShortSecret() {
        for (String secret : new String[]{"", "too-short"}) {
            assertThatThrownBy(() -> new JwtConfig().jwtSigningKey(secret))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("SKILLTRACK_JWT_SECRET");
        }
    }
}
