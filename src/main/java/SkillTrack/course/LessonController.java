package SkillTrack.course;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * REST endpoints for the lessons inside one of the current user's courses.
 *
 *   GET    /api/courses/{courseId}/lessons                         list (in order)
 *   POST   /api/courses/{courseId}/lessons                         add at the end  -> 201
 *   PUT    /api/courses/{courseId}/lessons/order                   reorder all lessons
 *   PUT    /api/courses/{courseId}/lessons/{lessonId}              update title / notes / minutes
 *   PATCH  /api/courses/{courseId}/lessons/{lessonId}/completion   mark completed / not completed
 *   DELETE /api/courses/{courseId}/lessons/{lessonId}              delete          -> 204
 */
@RestController
@RequestMapping("/api/courses/{courseId}/lessons")
public class LessonController {

    private final LessonService lessonService;

    public LessonController(LessonService lessonService) {
        this.lessonService = lessonService;
    }

    @GetMapping
    public List<LessonResponse> getLessons(@PathVariable Long courseId) {
        return lessonService.getLessons(courseId);
    }

    @PostMapping
    public ResponseEntity<LessonResponse> createLesson(@PathVariable Long courseId,
                                                       @Valid @RequestBody LessonRequest request) {
        LessonResponse created = lessonService.createLesson(courseId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{lessonId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // The literal path "/order" wins over the pattern "/{lessonId}", so they do not clash.
    @PutMapping("/order")
    public List<LessonResponse> reorderLessons(@PathVariable Long courseId,
                                               @Valid @RequestBody LessonOrderRequest request) {
        return lessonService.reorderLessons(courseId, request);
    }

    @PutMapping("/{lessonId}")
    public LessonResponse updateLesson(@PathVariable Long courseId,
                                       @PathVariable Long lessonId,
                                       @Valid @RequestBody LessonRequest request) {
        return lessonService.updateLesson(courseId, lessonId, request);
    }

    // PATCH = change one part of the lesson (only its completion), not replace the whole thing.
    @PatchMapping("/{lessonId}/completion")
    public LessonResponse setCompletion(@PathVariable Long courseId,
                                        @PathVariable Long lessonId,
                                        @Valid @RequestBody LessonCompletionRequest request) {
        return lessonService.setCompleted(courseId, lessonId, request.completed());
    }

    @DeleteMapping("/{lessonId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLesson(@PathVariable Long courseId, @PathVariable Long lessonId) {
        lessonService.deleteLesson(courseId, lessonId);
    }
}
