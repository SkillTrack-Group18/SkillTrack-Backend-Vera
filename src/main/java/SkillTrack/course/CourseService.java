package SkillTrack.course;

import SkillTrack.common.BadRequestException;
import SkillTrack.common.CurrentUserProvider;
import SkillTrack.common.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Business rules for courses. Every method works ONLY on the current user's courses:
 * another user's course is reported as "not found" (404), never shown or changed.
 *
 * @Transactional(readOnly = true) on the class: every method runs in a read-only
 * database transaction by default. Methods that change data override it with @Transactional.
 */
@Service
@Transactional(readOnly = true)
public class CourseService {

    private final CourseRepository courseRepository;
    private final CurrentUserProvider currentUserProvider;

    public CourseService(CourseRepository courseRepository, CurrentUserProvider currentUserProvider) {
        this.courseRepository = courseRepository;
        this.currentUserProvider = currentUserProvider;
    }

    /** All courses of the current user, newest first, each with its progress. */
    public List<CourseResponse> getMyCourses() {
        Long userId = currentUserProvider.getCurrentUserId();

        // One query for all progress rows, then match them to courses by id (avoids one query per course).
        Map<Long, CourseProgress> progressByCourseId = courseRepository.findProgressByUserId(userId).stream()
                .collect(Collectors.toMap(CourseProgress::getCourseId, Function.identity()));

        return courseRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(course -> CourseResponse.from(course, progressByCourseId.get(course.getId())))
                .toList();
    }

    /** One course of the current user. 404 if it does not exist or is not theirs. */
    public CourseResponse getMyCourse(Long courseId) {
        Long userId = currentUserProvider.getCurrentUserId();
        Course course = findOwnedCourse(courseId, userId);
        return toResponse(course, userId);
    }

    @Transactional
    public CourseResponse createCourse(CourseRequest request) {
        Long userId = currentUserProvider.getCurrentUserId();
        checkGoalBelongsToUser(request.goalId(), userId);

        Course course = new Course();
        course.setUserId(userId);                 // the owner always comes from the server, never the client
        copyRequestToCourse(request, course);
        if (request.status() != null) {
            course.setStatus(request.status());   // otherwise the entity default ACTIVE stays
        }

        Course saved = courseRepository.save(course);
        return toResponse(saved, userId);
    }

    @Transactional
    public CourseResponse updateCourse(Long courseId, CourseRequest request) {
        Long userId = currentUserProvider.getCurrentUserId();
        Course course = findOwnedCourse(courseId, userId);
        checkGoalBelongsToUser(request.goalId(), userId);

        copyRequestToCourse(request, course);
        if (request.status() != null) {
            course.setStatus(request.status());   // null = keep the current status
        }

        // saveAndFlush sends the UPDATE now, so the trigger-updated updatedAt is read back for the response.
        Course saved = courseRepository.saveAndFlush(course);
        return toResponse(saved, userId);
    }

    @Transactional
    public void deleteCourse(Long courseId) {
        Long userId = currentUserProvider.getCurrentUserId();
        Course course = findOwnedCourse(courseId, userId);
        // The database deletes the course's lessons automatically (ON DELETE CASCADE).
        courseRepository.delete(course);
    }

    /**
     * Loads a course only if it belongs to the user. Package-private so the
     * lesson service (same package) can reuse this ownership check.
     */
    Course findOwnedCourse(Long courseId, Long userId) {
        return courseRepository.findByIdAndUserId(courseId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Course " + courseId + " not found"));
    }

    // ---- private helpers ----

    private void checkGoalBelongsToUser(Long goalId, Long userId) {
        if (goalId != null && !courseRepository.goalBelongsToUser(goalId, userId)) {
            throw new BadRequestException("Goal " + goalId + " not found");
        }
    }

    private void copyRequestToCourse(CourseRequest request, Course course) {
        course.setTitle(request.title().trim());
        course.setDescription(request.description());
        course.setProvider(request.provider());
        course.setCourseUrl(request.courseUrl());
        course.setGoalId(request.goalId());
        course.setStartDate(request.startDate());
        course.setTargetEndDate(request.targetEndDate());
    }

    private CourseResponse toResponse(Course course, Long userId) {
        CourseProgress progress = courseRepository.findProgressByCourseIdAndUserId(course.getId(), userId).orElse(null);
        return CourseResponse.from(course, progress);
    }
}
