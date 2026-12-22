package SkillTrack.dev;

import SkillTrack.common.CurrentUserProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * TEMPORARY stand-in until the auth module is merged. DELETE IT THEN.
 *
 * Only active with the "dev" profile. Pretends every request comes from the
 * user whose email is in skilltrack.dev.current-user-email
 * (default: demo@skilltrack.dev from the database team's seed data).
 */
@Component
@Profile("dev")
public class DevCurrentUserProvider implements CurrentUserProvider {

    private final JdbcTemplate jdbcTemplate;
    private final String devUserEmail;

    // Constructor injection: Spring calls this constructor and passes in the JdbcTemplate
    // bean and the configured email (or the default after the colon).
    public DevCurrentUserProvider(JdbcTemplate jdbcTemplate,
                                  @Value("${skilltrack.dev.current-user-email:demo@skilltrack.dev}") String devUserEmail) {
        this.jdbcTemplate = jdbcTemplate;
        this.devUserEmail = devUserEmail;
    }

    @Override
    public Long getCurrentUserId() {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM users WHERE lower(email) = lower(?)", Long.class, devUserEmail);

        if (ids.isEmpty()) {
            throw new IllegalStateException("Dev user '" + devUserEmail + "' not found in the database. "
                    + "Load the database team's seed data (seed_dev_data.sql) first.");
        }
        return ids.getFirst();
    }
}
