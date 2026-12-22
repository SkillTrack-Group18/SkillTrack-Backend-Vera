package SkillTrack.course;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Database access for lessons.
 *
 * Lessons have no user_id. Ownership is checked through the parent course:
 * "Course_UserId" means lesson.course.userId (the underscore walks into the course).
 */
@Repository
public interface LessonRepository extends JpaRepository<Lesson, Long> {

    // SELECT * FROM lessons WHERE course_id = ? ORDER BY sort_order ASC
    List<Lesson> findAllByCourse_IdOrderBySortOrderAsc(Long courseId);

    // SELECT l.* FROM lessons l JOIN courses c ON c.id = l.course_id
    //  WHERE l.id = ? AND c.id = ? AND c.user_id = ?
    // Empty result when the lesson is not in that course, or the course is not the user's.
    Optional<Lesson> findByIdAndCourse_IdAndCourse_UserId(Long id, Long courseId, Long userId);
}
