package SkillTrack.course;

import org.springframework.data.jpa.repository.JpaRepository;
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
}
