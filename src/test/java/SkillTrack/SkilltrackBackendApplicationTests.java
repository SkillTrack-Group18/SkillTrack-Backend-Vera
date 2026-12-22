package SkillTrack;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Checks that the whole application starts: database connection, Flyway,
 * Hibernate schema validation of every entity, and all beans.
 * Uses the dev profile (application-dev.yml) like the other database tests.
 */
@SpringBootTest
@ActiveProfiles("dev")
class SkilltrackBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
