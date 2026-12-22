package SkillTrack.course;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack test: HTTP request -> security -> controller -> service -> real PostgreSQL.
 *
 * @SpringBootTest starts the whole application; @AutoConfigureMockMvc gives a MockMvc
 * that sends requests to it without a real network. @Transactional rolls back each test.
 * The dev "current user" is switched to a user created by this test, so the test does
 * not depend on the seed data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@TestPropertySource(properties = "skilltrack.dev.current-user-email=controller-test@test.local")
class CourseControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long otherUsersCourseId;

    @BeforeEach
    void setUp() {
        // The user the dev CurrentUserProvider will act as (see @TestPropertySource).
        jdbcTemplate.update("INSERT INTO users (full_name, email, password_hash) "
                + "VALUES ('Controller Test', 'controller-test@test.local', 'test-hash')");

        // Someone else, with a course the current user must never reach.
        Long otherUserId = jdbcTemplate.queryForObject("INSERT INTO users (full_name, email, password_hash) "
                + "VALUES ('Other User', 'other-user@test.local', 'test-hash') RETURNING id", Long.class);
        otherUsersCourseId = jdbcTemplate.queryForObject(
                "INSERT INTO courses (user_id, title) VALUES (?, 'Not yours') RETURNING id", Long.class, otherUserId);
    }

    @Test
    void createCourse_returns201WithLocationAndBody() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Spring Boot", "provider": "Udemy",
                                  "startDate": "2027-01-01", "targetEndDate": "2027-03-01" }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/courses/")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("Spring Boot"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.totalLessons").value(0))
                .andExpect(jsonPath("$.startDate").value("2027-01-01"));
    }

    @Test
    void createCourse_withBlankTitle_returns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"  \" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").value("title is required"));
    }

    @Test
    void createCourse_withEndBeforeStart_returns400() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Java\", \"startDate\": \"2027-03-01\", \"targetEndDate\": \"2027-01-01\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.dateRangeValid").value("targetEndDate must not be before startDate"));
    }

    @Test
    void createCourse_withUnknownStatus_returns400() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Java\", \"status\": \"DONE\" }"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listCourses_showsOnlyMyCourses() throws Exception {
        createCourse("Mine");

        mockMvc.perform(get("/api/courses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Mine"));
    }

    @Test
    void anotherUsersCourse_isAlways404() throws Exception {
        mockMvc.perform(get("/api/courses/" + otherUsersCourseId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Course " + otherUsersCourseId + " not found"));

        mockMvc.perform(put("/api/courses/" + otherUsersCourseId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Hacked\" }"))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/courses/" + otherUsersCourseId))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateThenDelete_myCourse() throws Exception {
        long id = createCourse("Old title");

        mockMvc.perform(put("/api/courses/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"New title\", \"status\": \"PAUSED\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.status").value("PAUSED"));

        mockMvc.perform(delete("/api/courses/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/courses/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void nonNumericId_returns400() throws Exception {
        mockMvc.perform(get("/api/courses/abc"))
                .andExpect(status().isBadRequest());
    }

    // ---- helper ----

    private long createCourse(String title) throws Exception {
        String json = mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"" + title + "\" }"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(json, "$.id");
        return id.longValue();
    }
}
