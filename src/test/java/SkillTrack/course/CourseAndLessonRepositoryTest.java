package SkillTrack.course;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against the real local PostgreSQL (Docker, skilltrack_dev) so the
 * team's triggers and constraints are really exercised.
 * Needs: docker start skilltrack-db
 *
 * @DataJpaTest wraps every test in a transaction that is ROLLED BACK at the end,
 * so no test data is left behind.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use our PostgreSQL, not an in-memory DB
@ActiveProfiles("dev")                                                     // read application-dev.yml
class CourseAndLessonRepositoryTest {

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private EntityManager entityManager;

    private Long aliceId;
    private Long bobId;

    @BeforeEach
    void createUsers() {
        // There is no User entity in this repo (it belongs to the auth developer),
        // so test users are inserted with plain SQL.
        aliceId = insertUser("Alice Test");
        bobId = insertUser("Bob Test");
    }

    @Test
    void savingACourseGetsIdDefaultStatusAndDatabaseTimestamps() {
        Course course = courseRepository.save(newCourse(aliceId, "Spring Boot Basics"));

        assertThat(course.getId()).isNotNull();
        assertThat(course.getStatus()).isEqualTo(CourseStatus.ACTIVE);
        assertThat(course.getCreatedAt()).isNotNull();   // read back from the database
        assertThat(course.getUpdatedAt()).isNotNull();
    }

    @Test
    void aUserCannotLoadAnotherUsersCourse() {
        Course alicesCourse = courseRepository.save(newCourse(aliceId, "Alice's course"));

        assertThat(courseRepository.findByIdAndUserId(alicesCourse.getId(), aliceId)).isPresent();
        assertThat(courseRepository.findByIdAndUserId(alicesCourse.getId(), bobId)).isEmpty();
        assertThat(courseRepository.findAllByUserIdOrderByCreatedAtDesc(bobId)).isEmpty();
    }

    @Test
    void databaseAssignsSortOrderAndLessonsComeBackInOrder() {
        Course course = courseRepository.save(newCourse(aliceId, "Java"));

        Lesson first = lessonRepository.save(newLesson(course, "Variables"));   // sortOrder left null
        Lesson second = lessonRepository.save(newLesson(course, "Loops"));

        assertThat(first.getSortOrder()).isEqualTo(1);   // filled by trg_lessons_assign_sort_order
        assertThat(second.getSortOrder()).isEqualTo(2);

        List<Lesson> lessons = lessonRepository.findAllByCourse_IdOrderBySortOrderAsc(course.getId());
        assertThat(lessons).extracting(Lesson::getTitle).containsExactly("Variables", "Loops");
    }

    @Test
    void completingALessonFillsCompletedAtAndUndoingClearsIt() {
        Course course = courseRepository.save(newCourse(aliceId, "SQL"));
        Lesson lesson = lessonRepository.save(newLesson(course, "SELECT"));
        assertThat(lesson.getCompletedAt()).isNull();

        lesson.setCompleted(true);
        lesson = lessonRepository.saveAndFlush(lesson);  // flush = send the UPDATE now
        assertThat(lesson.getCompletedAt()).isNotNull(); // filled by trg_lessons_sync_completion

        lesson.setCompleted(false);
        lesson = lessonRepository.saveAndFlush(lesson);
        assertThat(lesson.getCompletedAt()).isNull();    // cleared by the same trigger
    }

    @Test
    void lessonOwnershipIsCheckedThroughTheParentCourse() {
        Course alicesCourse = courseRepository.save(newCourse(aliceId, "Docker"));
        Lesson lesson = lessonRepository.save(newLesson(alicesCourse, "Containers"));

        assertThat(lessonRepository.findByIdAndCourse_IdAndCourse_UserId(
                lesson.getId(), alicesCourse.getId(), aliceId)).isPresent();
        assertThat(lessonRepository.findByIdAndCourse_IdAndCourse_UserId(
                lesson.getId(), alicesCourse.getId(), bobId)).isEmpty();
    }

    // ---- helpers ----

    private Long insertUser(String fullName) {
        Number id = (Number) entityManager.createNativeQuery(
                        "INSERT INTO users (full_name, email, password_hash) "
                                + "VALUES (:name, :email, 'test-hash') RETURNING id")
                .setParameter("name", fullName)
                .setParameter("email", UUID.randomUUID() + "@test.local")
                .getSingleResult();
        return id.longValue();
    }

    private Course newCourse(Long userId, String title) {
        Course course = new Course();
        course.setUserId(userId);
        course.setTitle(title);
        return course;
    }

    private Lesson newLesson(Course course, String title) {
        Lesson lesson = new Lesson();
        lesson.setCourse(course);
        lesson.setTitle(title);
        return lesson;
    }
}
