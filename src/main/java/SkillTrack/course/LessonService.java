package SkillTrack.course;

import SkillTrack.common.BadRequestException;
import SkillTrack.common.CurrentUserProvider;
import SkillTrack.common.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Business rules for lessons.
 *
 * Ownership: lessons have no user_id, so every operation first checks that the
 * PARENT COURSE belongs to the current user. Otherwise: 404.
 *
 * Ordering: a course's lessons are always numbered 1, 2, 3 ... without gaps.
 * New lessons go to the end; positions change only through reorderLessons();
 * after a delete the remaining lessons are renumbered.
 */
@Service
@Transactional(readOnly = true)
public class LessonService {

    private final LessonRepository lessonRepository;
    private final CourseService courseService;
    private final CurrentUserProvider currentUserProvider;

    public LessonService(LessonRepository lessonRepository,
                         CourseService courseService,
                         CurrentUserProvider currentUserProvider) {
        this.lessonRepository = lessonRepository;
        this.courseService = courseService;
        this.currentUserProvider = currentUserProvider;
    }

    /** All lessons of one of my courses, in order. */
    public List<LessonResponse> getLessons(Long courseId) {
        Long userId = currentUserProvider.getCurrentUserId();
        courseService.findOwnedCourse(courseId, userId);          // 404 if the course is not mine
        return lessonRepository.findAllByCourse_IdOrderBySortOrderAsc(courseId).stream()
                .map(LessonResponse::from)
                .toList();
    }

    @Transactional
    public LessonResponse createLesson(Long courseId, LessonRequest request) {
        Long userId = currentUserProvider.getCurrentUserId();
        Course course = courseService.findOwnedCourse(courseId, userId);

        Lesson lesson = new Lesson();
        lesson.setCourse(course);
        copyRequestToLesson(request, lesson);
        lesson.setSortOrder(null);   // database trigger puts it last (max + 1) and we read the number back

        return LessonResponse.from(lessonRepository.save(lesson));
    }

    @Transactional
    public LessonResponse updateLesson(Long courseId, Long lessonId, LessonRequest request) {
        Lesson lesson = findOwnedLesson(courseId, lessonId);
        copyRequestToLesson(request, lesson);
        return LessonResponse.from(lessonRepository.saveAndFlush(lesson));   // flush: read back updatedAt
    }

    /** Marks a lesson completed or not. The database trigger fills or clears completed_at. */
    @Transactional
    public LessonResponse setCompleted(Long courseId, Long lessonId, boolean completed) {
        Lesson lesson = findOwnedLesson(courseId, lessonId);
        lesson.setCompleted(completed);
        return LessonResponse.from(lessonRepository.saveAndFlush(lesson));   // flush: read back completedAt
    }

    /** Deletes a lesson, then renumbers the remaining lessons 1, 2, 3 ... */
    @Transactional
    public void deleteLesson(Long courseId, Long lessonId) {
        Lesson lesson = findOwnedLesson(courseId, lessonId);
        lessonRepository.delete(lesson);
        lessonRepository.flush();   // send the DELETE before reading the remaining lessons

        renumber(lessonRepository.findAllByCourse_IdOrderBySortOrderAsc(courseId));
    }

    /**
     * Puts the course's lessons in the given order. The list must contain every lesson
     * of the course exactly once. All numbers change in ONE transaction: the database's
     * unique (course_id, sort_order) rule is checked only at commit (DEFERRABLE), so
     * temporary duplicates while swapping are fine.
     */
    @Transactional
    public List<LessonResponse> reorderLessons(Long courseId, LessonOrderRequest request) {
        Long userId = currentUserProvider.getCurrentUserId();
        courseService.findOwnedCourse(courseId, userId);

        List<Lesson> lessons = lessonRepository.findAllByCourse_IdOrderBySortOrderAsc(courseId);
        List<Long> newOrder = request.lessonIds();

        Set<Long> requestedIds = new HashSet<>(newOrder);
        Set<Long> actualIds = lessons.stream().map(Lesson::getId).collect(Collectors.toSet());
        if (requestedIds.size() != newOrder.size() || !requestedIds.equals(actualIds)) {
            throw new BadRequestException("lessonIds must contain each lesson of course " + courseId
                    + " exactly once (expected " + actualIds.size() + " ids)");
        }

        Map<Long, Lesson> lessonsById = lessons.stream()
                .collect(Collectors.toMap(Lesson::getId, Function.identity()));
        List<Lesson> reordered = newOrder.stream().map(lessonsById::get).toList();

        renumber(reordered);
        return reordered.stream().map(LessonResponse::from).toList();
    }

    // ---- private helpers ----

    /** Loads a lesson only if it is in this course AND the course belongs to the current user. */
    private Lesson findOwnedLesson(Long courseId, Long lessonId) {
        Long userId = currentUserProvider.getCurrentUserId();
        return lessonRepository.findByIdAndCourse_IdAndCourse_UserId(lessonId, courseId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson " + lessonId + " not found"));
    }

    /** Gives the lessons sort_order 1, 2, 3 ... in list order (only changing those that differ). */
    private void renumber(List<Lesson> lessonsInOrder) {
        for (int i = 0; i < lessonsInOrder.size(); i++) {
            Lesson lesson = lessonsInOrder.get(i);
            int position = i + 1;
            if (lesson.getSortOrder() == null || lesson.getSortOrder() != position) {
                lesson.setSortOrder(position);
            }
        }
        lessonRepository.flush();   // send the UPDATEs now (Hibernate notices changed entities by itself)
    }

    private void copyRequestToLesson(LessonRequest request, Lesson lesson) {
        lesson.setTitle(request.title().trim());
        lesson.setNotes(request.notes());
        lesson.setEstimatedMinutes(request.estimatedMinutes());
    }
}
