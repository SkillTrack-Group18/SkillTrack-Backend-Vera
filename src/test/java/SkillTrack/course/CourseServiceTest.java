package SkillTrack.course;

import SkillTrack.common.BadRequestException;
import SkillTrack.common.CurrentUserProvider;
import SkillTrack.common.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests CourseService against the real local PostgreSQL (rolled back after each test).
 * A switchable CurrentUserProvider lets each test act as Alice or Bob.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import({CourseService.class, CourseServiceTest.TestConfig.class})
class CourseServiceTest {

    /** Test-only "logged in user" that a test can switch. */
    static class SwitchableCurrentUser implements CurrentUserProvider {
        Long userId;

        @Override
        public Long getCurrentUserId() {
            return userId;
        }
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        SwitchableCurrentUser switchableCurrentUser() {
            return new SwitchableCurrentUser();
        }
    }

    @Autowired private CourseService courseService;
    @Autowired private LessonRepository lessonRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private SwitchableCurrentUser currentUser;
    @Autowired private EntityManager entityManager;

    private Long aliceId;
    private Long bobId;

    @BeforeEach
    void setUp() {
        aliceId = insertUser("Alice Test");
        bobId = insertUser("Bob Test");
        currentUser.userId = aliceId;     // act as Alice unless a test switches
    }

    @Test
    void createCourse_setsOwnerDefaultStatusAndZeroProgress() {
        CourseResponse created = courseService.createCourse(request("Spring Boot", null, null));

        assertThat(created.id()).isNotNull();
        assertThat(created.status()).isEqualTo(CourseStatus.ACTIVE);
        assertThat(created.totalLessons()).isZero();
        assertThat(created.completionPercent()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(created.completed()).isFalse();
        assertThat(created.createdAt()).isNotNull();
        assertThat(courseRepository.findById(created.id())).get()
                .extracting(Course::getUserId).isEqualTo(aliceId);
    }

    @Test
    void createCourse_acceptsOwnGoal_rejectsAnotherUsersGoal() {
        Long alicesGoal = insertGoal(aliceId);
        Long bobsGoal = insertGoal(bobId);

        assertThat(courseService.createCourse(request("With my goal", alicesGoal, null)).goalId())
                .isEqualTo(alicesGoal);

        assertThatThrownBy(() -> courseService.createCourse(request("With Bob's goal", bobsGoal, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Goal " + bobsGoal);
    }

    @Test
    void getMyCourses_returnsOnlyTheCurrentUsersCourses() {
        courseService.createCourse(request("Alice 1", null, null));
        courseService.createCourse(request("Alice 2", null, null));

        currentUser.userId = bobId;
        courseService.createCourse(request("Bob 1", null, null));

        assertThat(courseService.getMyCourses()).extracting(CourseResponse::title).containsExactly("Bob 1");

        currentUser.userId = aliceId;
        assertThat(courseService.getMyCourses()).extracting(CourseResponse::title)
                .containsExactlyInAnyOrder("Alice 1", "Alice 2");
    }

    @Test
    void anotherUsersCourse_cannotBeReadUpdatedOrDeleted() {
        Long alicesCourseId = courseService.createCourse(request("Private", null, null)).id();

        currentUser.userId = bobId;
        assertThatThrownBy(() -> courseService.getMyCourse(alicesCourseId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> courseService.updateCourse(alicesCourseId, request("Hacked", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> courseService.deleteCourse(alicesCourseId))
                .isInstanceOf(ResourceNotFoundException.class);

        currentUser.userId = aliceId;
        assertThat(courseService.getMyCourse(alicesCourseId).title()).isEqualTo("Private");
    }

    @Test
    void updateCourse_changesFields_andNullStatusKeepsTheCurrentStatus() {
        Long id = courseService.createCourse(request("Old title", null, CourseStatus.PAUSED)).id();

        CourseResponse updated = courseService.updateCourse(id, request("New title", null, null));

        assertThat(updated.title()).isEqualTo("New title");
        assertThat(updated.status()).isEqualTo(CourseStatus.PAUSED);

        assertThat(courseService.updateCourse(id, request("New title", null, CourseStatus.ARCHIVED)).status())
                .isEqualTo(CourseStatus.ARCHIVED);
    }

    @Test
    void deleteCourse_removesItForTheOwner() {
        Long id = courseService.createCourse(request("To delete", null, null)).id();

        courseService.deleteCourse(id);

        assertThatThrownBy(() -> courseService.getMyCourse(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void progressIsCalculatedFromLessonsByTheDatabaseView() {
        Long courseId = courseService.createCourse(request("Java", null, null)).id();
        Course course = courseRepository.findById(courseId).orElseThrow();
        Lesson l1 = lessonRepository.save(lesson(course, "One"));
        lessonRepository.save(lesson(course, "Two"));
        lessonRepository.save(lesson(course, "Three"));

        l1.setCompleted(true);
        lessonRepository.saveAndFlush(l1);

        CourseResponse oneOfThree = courseService.getMyCourse(courseId);
        assertThat(oneOfThree.totalLessons()).isEqualTo(3);
        assertThat(oneOfThree.completedLessons()).isEqualTo(1);
        assertThat(oneOfThree.completionPercent()).isEqualByComparingTo("33.33");
        assertThat(oneOfThree.completed()).isFalse();

        lessonRepository.findAllByCourse_IdOrderBySortOrderAsc(courseId).forEach(l -> l.setCompleted(true));
        lessonRepository.flush();

        CourseResponse allDone = courseService.getMyCourse(courseId);
        assertThat(allDone.completionPercent()).isEqualByComparingTo("100");
        assertThat(allDone.completed()).isTrue();
    }

    // ---- helpers ----

    private CourseRequest request(String title, Long goalId, CourseStatus status) {
        return new CourseRequest(title, "desc", "Udemy", "https://example.com", goalId, status,
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 1));
    }

    private Lesson lesson(Course course, String title) {
        Lesson lesson = new Lesson();
        lesson.setCourse(course);
        lesson.setTitle(title);
        return lesson;
    }

    private Long insertUser(String fullName) {
        Number id = (Number) entityManager.createNativeQuery(
                        "INSERT INTO users (full_name, email, password_hash) "
                                + "VALUES (:name, :email, 'test-hash') RETURNING id")
                .setParameter("name", fullName)
                .setParameter("email", UUID.randomUUID() + "@test.local")
                .getSingleResult();
        return id.longValue();
    }

    private Long insertGoal(Long userId) {
        Number id = (Number) entityManager.createNativeQuery(
                        "INSERT INTO goals (user_id, title) VALUES (:userId, 'Test goal') RETURNING id")
                .setParameter("userId", userId)
                .getSingleResult();
        return id.longValue();
    }
}
