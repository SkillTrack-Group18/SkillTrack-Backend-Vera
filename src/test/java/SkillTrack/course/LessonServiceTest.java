package SkillTrack.course;

import SkillTrack.common.BadRequestException;
import SkillTrack.common.ResourceNotFoundException;
import SkillTrack.common.SwitchableCurrentUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests LessonService against the real local PostgreSQL (rolled back after each test).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("dev")
@Import({LessonService.class, CourseService.class, SwitchableCurrentUser.Config.class})
class LessonServiceTest {

    @Autowired private LessonService lessonService;
    @Autowired private CourseService courseService;
    @Autowired private SwitchableCurrentUser currentUser;
    @Autowired private EntityManager entityManager;

    private Long aliceId;
    private Long bobId;
    private Long alicesCourseId;

    @BeforeEach
    void setUp() {
        aliceId = insertUser("Alice Test");
        bobId = insertUser("Bob Test");
        currentUser.userId = aliceId;
        alicesCourseId = courseService.createCourse(
                new CourseRequest("Java", null, null, null, null, null, null, null)).id();
    }

    @Test
    void newLessonsAreAddedAtTheEndInOrder() {
        LessonResponse a = lessonService.createLesson(alicesCourseId, lesson("A"));
        LessonResponse b = lessonService.createLesson(alicesCourseId, lesson("B"));
        LessonResponse c = lessonService.createLesson(alicesCourseId, lesson("C"));

        assertThat(List.of(a.sortOrder(), b.sortOrder(), c.sortOrder())).containsExactly(1, 2, 3);
        assertThat(lessonService.getLessons(alicesCourseId)).extracting(LessonResponse::title)
                .containsExactly("A", "B", "C");
    }

    @Test
    void updateChangesTitleNotesAndMinutes() {
        Long id = lessonService.createLesson(alicesCourseId, lesson("Old")).id();

        LessonResponse updated = lessonService.updateLesson(alicesCourseId, id,
                new LessonRequest("New", "Some notes", 45));

        assertThat(updated.title()).isEqualTo("New");
        assertThat(updated.notes()).isEqualTo("Some notes");
        assertThat(updated.estimatedMinutes()).isEqualTo(45);
        assertThat(updated.sortOrder()).isEqualTo(1);   // position unchanged
    }

    @Test
    void completingFillsCompletedAt_undoingClearsIt_andCourseProgressFollows() {
        Long id = lessonService.createLesson(alicesCourseId, lesson("A")).id();
        lessonService.createLesson(alicesCourseId, lesson("B"));

        LessonResponse done = lessonService.setCompleted(alicesCourseId, id, true);
        assertThat(done.completed()).isTrue();
        assertThat(done.completedAt()).isNotNull();
        assertThat(courseService.getMyCourse(alicesCourseId).completionPercent()).isEqualByComparingTo("50");

        LessonResponse undone = lessonService.setCompleted(alicesCourseId, id, false);
        assertThat(undone.completed()).isFalse();
        assertThat(undone.completedAt()).isNull();
        assertThat(courseService.getMyCourse(alicesCourseId).completionPercent()).isEqualByComparingTo("0");
    }

    @Test
    void reorderPutsLessonsInTheGivenOrder() {
        Long a = lessonService.createLesson(alicesCourseId, lesson("A")).id();
        Long b = lessonService.createLesson(alicesCourseId, lesson("B")).id();
        Long c = lessonService.createLesson(alicesCourseId, lesson("C")).id();

        List<LessonResponse> result = lessonService.reorderLessons(alicesCourseId,
                new LessonOrderRequest(List.of(c, a, b)));

        assertThat(result).extracting(LessonResponse::title).containsExactly("C", "A", "B");
        assertThat(result).extracting(LessonResponse::sortOrder).containsExactly(1, 2, 3);

        entityManager.clear();   // forget cached objects: prove the new order is really in the database
        assertThat(lessonService.getLessons(alicesCourseId)).extracting(LessonResponse::title)
                .containsExactly("C", "A", "B");
    }

    @Test
    void reorderRejectsMissingExtraOrDuplicateIds() {
        Long a = lessonService.createLesson(alicesCourseId, lesson("A")).id();
        Long b = lessonService.createLesson(alicesCourseId, lesson("B")).id();

        assertThatThrownBy(() -> lessonService.reorderLessons(alicesCourseId, new LessonOrderRequest(List.of(a))))
                .isInstanceOf(BadRequestException.class);                          // missing b
        assertThatThrownBy(() -> lessonService.reorderLessons(alicesCourseId, new LessonOrderRequest(List.of(a, b, 999_999L))))
                .isInstanceOf(BadRequestException.class);                          // extra id
        assertThatThrownBy(() -> lessonService.reorderLessons(alicesCourseId, new LessonOrderRequest(List.of(a, a))))
                .isInstanceOf(BadRequestException.class);                          // duplicate
    }

    @Test
    void deleteRenumbersTheRemainingLessonsWithoutGaps() {
        lessonService.createLesson(alicesCourseId, lesson("A"));
        Long b = lessonService.createLesson(alicesCourseId, lesson("B")).id();
        lessonService.createLesson(alicesCourseId, lesson("C"));

        lessonService.deleteLesson(alicesCourseId, b);

        entityManager.clear();
        List<LessonResponse> remaining = lessonService.getLessons(alicesCourseId);
        assertThat(remaining).extracting(LessonResponse::title).containsExactly("A", "C");
        assertThat(remaining).extracting(LessonResponse::sortOrder).containsExactly(1, 2);

        // and a new lesson still goes to the end
        assertThat(lessonService.createLesson(alicesCourseId, lesson("D")).sortOrder()).isEqualTo(3);
    }

    @Test
    void anotherUserCannotTouchMyLessons() {
        Long lessonId = lessonService.createLesson(alicesCourseId, lesson("Private")).id();

        currentUser.userId = bobId;
        assertThatThrownBy(() -> lessonService.getLessons(alicesCourseId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> lessonService.createLesson(alicesCourseId, lesson("Bob's")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> lessonService.updateLesson(alicesCourseId, lessonId, lesson("Hacked")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> lessonService.setCompleted(alicesCourseId, lessonId, true))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> lessonService.deleteLesson(alicesCourseId, lessonId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> lessonService.reorderLessons(alicesCourseId, new LessonOrderRequest(List.of(lessonId))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aLessonCannotBeReachedThroughADifferentCourse() {
        Long lessonId = lessonService.createLesson(alicesCourseId, lesson("In Java course")).id();
        Long otherCourseId = courseService.createCourse(
                new CourseRequest("SQL", null, null, null, null, null, null, null)).id();

        assertThatThrownBy(() -> lessonService.setCompleted(otherCourseId, lessonId, true))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---- helpers ----

    private LessonRequest lesson(String title) {
        return new LessonRequest(title, null, 30);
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
}
