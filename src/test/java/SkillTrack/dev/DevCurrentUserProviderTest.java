package SkillTrack.dev;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Checks the temporary dev user lookup against the real local database.
 * @JdbcTest starts only the database part of Spring and rolls back every test.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
class DevCurrentUserProviderTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void returnsTheIdOfTheConfiguredUser_ignoringUpperAndLowerCase() {
        Long expectedId = jdbcTemplate.queryForObject(
                "INSERT INTO users (full_name, email, password_hash) "
                        + "VALUES ('Provider Test', 'provider-test@test.local', 'test-hash') RETURNING id",
                Long.class);

        var provider = new DevCurrentUserProvider(jdbcTemplate, "Provider-Test@TEST.local");

        assertThat(provider.getCurrentUserId()).isEqualTo(expectedId);
    }

    @Test
    void explainsWhatToDoWhenTheUserDoesNotExist() {
        var provider = new DevCurrentUserProvider(jdbcTemplate, "nobody@test.local");

        assertThatThrownBy(provider::getCurrentUserId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("seed data");
    }
}
