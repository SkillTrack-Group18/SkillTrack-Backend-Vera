package SkillTrack.course;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Database access for courses. Spring Data JPA writes the implementation
 * (and the SQL) from the method names at startup.
 *
 * Security rule: every lookup includes userId, so one user can never load
 * another user's course.
 */
@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    // SELECT * FROM courses WHERE user_id = ? ORDER BY created_at DESC
    List<Course> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    // SELECT * FROM courses WHERE id = ? AND user_id = ?
    // Empty result when the course does not exist OR belongs to someone else.
    Optional<Course> findByIdAndUserId(Long id, Long userId);

    // Does this goal exist AND belong to this user?
    // Plain SQL (nativeQuery) because the Goal entity belongs to the goals developer.
    // The database would also reject a wrong goal (composite foreign key), but checking
    // first lets us return a clear 400 message instead of a database error.
    @Query(value = "SELECT EXISTS (SELECT 1 FROM goals WHERE id = :goalId AND user_id = :userId)",
            nativeQuery = true)
    boolean goalBelongsToUser(@Param("goalId") Long goalId, @Param("userId") Long userId);

    // ---- Progress from the v_course_progress view (always filtered by user_id) ----

    // The quoted aliases must match the getter names in CourseProgress (getCourseId -> "courseId").
    String PROGRESS_COLUMNS = "course_id AS \"courseId\", total_lessons AS \"totalLessons\", "
            + "completed_lessons AS \"completedLessons\", completion_percent AS \"completionPercent\", "
            + "is_completed AS \"completed\", study_seconds AS \"studySeconds\"";

    @Query(value = "SELECT " + PROGRESS_COLUMNS + " FROM v_course_progress WHERE user_id = :userId",
            nativeQuery = true)
    List<CourseProgress> findProgressByUserId(@Param("userId") Long userId);

    @Query(value = "SELECT " + PROGRESS_COLUMNS
            + " FROM v_course_progress WHERE course_id = :courseId AND user_id = :userId",
            nativeQuery = true)
    Optional<CourseProgress> findProgressByCourseIdAndUserId(@Param("courseId") Long courseId,
                                                             @Param("userId") Long userId);
}
