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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack HTTP tests for /api/courses/{courseId}/lessons (rolled back after each test).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
@TestPropertySource(properties = "skilltrack.dev.current-user-email=lesson-controller-test@test.local")
class LessonControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long courseId;
    private Long otherUsersCourseId;

    @BeforeEach
    void setUp() {
        Long me = jdbcTemplate.queryForObject("INSERT INTO users (full_name, email, password_hash) "
                + "VALUES ('Lesson Test', 'lesson-controller-test@test.local', 'test-hash') RETURNING id", Long.class);
        courseId = jdbcTemplate.queryForObject(
                "INSERT INTO courses (user_id, title) VALUES (?, 'My course') RETURNING id", Long.class, me);

        Long other = jdbcTemplate.queryForObject("INSERT INTO users (full_name, email, password_hash) "
                + "VALUES ('Other', 'lesson-other@test.local', 'test-hash') RETURNING id", Long.class);
        otherUsersCourseId = jdbcTemplate.queryForObject(
                "INSERT INTO courses (user_id, title) VALUES (?, 'Not yours') RETURNING id", Long.class, other);
    }

    @Test
    void createLesson_returns201AndIsPutLast() throws Exception {
        createLesson("First");

        mockMvc.perform(post(lessonsUrl())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Second\", \"estimatedMinutes\": 30 }"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString(lessonsUrl() + "/")))
                .andExpect(jsonPath("$.sortOrder").value(2))
                .andExpect(jsonPath("$.courseId").value(courseId))
                .andExpect(jsonPath("$.completed").value(false));
    }

    @Test
    void createLesson_withInvalidData_returns400() throws Exception {
        mockMvc.perform(post(lessonsUrl())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"\", \"estimatedMinutes\": 0 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").value("title is required"))
                .andExpect(jsonPath("$.errors.estimatedMinutes").value("estimatedMinutes must be greater than 0"));
    }

    @Test
    void patchCompletion_marksAndUnmarksTheLesson() throws Exception {
        long id = createLesson("Lesson");

        mockMvc.perform(patch(lessonsUrl() + "/" + id + "/completion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"completed\": true }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        mockMvc.perform(get("/api/courses/" + courseId))
                .andExpect(jsonPath("$.completedLessons").value(1))
                .andExpect(jsonPath("$.completed").value(true));

        mockMvc.perform(patch(lessonsUrl() + "/" + id + "/completion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"completed\": false }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").doesNotExist());
    }

    @Test
    void patchCompletion_withoutValue_returns400() throws Exception {
        long id = createLesson("Lesson");

        mockMvc.perform(patch(lessonsUrl() + "/" + id + "/completion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ }"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reorder_thenList_showsTheNewOrder() throws Exception {
        long a = createLesson("A");
        long b = createLesson("B");

        mockMvc.perform(put(lessonsUrl() + "/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"lessonIds\": [" + b + ", " + a + "] }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("B"))
                .andExpect(jsonPath("$[0].sortOrder").value(1));

        mockMvc.perform(get(lessonsUrl()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("B"))
                .andExpect(jsonPath("$[1].title").value("A"));
    }

    @Test
    void reorder_withWrongIds_returns400() throws Exception {
        long a = createLesson("A");
        createLesson("B");

        mockMvc.perform(put(lessonsUrl() + "/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"lessonIds\": [" + a + "] }"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateAndDelete_myLesson() throws Exception {
        long id = createLesson("Old");

        mockMvc.perform(put(lessonsUrl() + "/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"New\", \"notes\": \"Read chapter 2\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New"))
                .andExpect(jsonPath("$.notes").value("Read chapter 2"));

        mockMvc.perform(delete(lessonsUrl() + "/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(lessonsUrl()))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void anotherUsersCourseLessons_are404() throws Exception {
        mockMvc.perform(get("/api/courses/" + otherUsersCourseId + "/lessons"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/courses/" + otherUsersCourseId + "/lessons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"Sneaky\" }"))
                .andExpect(status().isNotFound());
    }

    // ---- helpers ----

    private String lessonsUrl() {
        return "/api/courses/" + courseId + "/lessons";
    }

    private long createLesson(String title) throws Exception {
        String json = mockMvc.perform(post(lessonsUrl())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"" + title + "\" }"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(json, "$.id");
        return id.longValue();
    }
}
