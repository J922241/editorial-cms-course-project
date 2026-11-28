package edu.course.cms.web;

import edu.course.cms.service.AuditDesk;
import edu.course.cms.service.CategoryInsights;
import edu.course.cms.service.ManuscriptTools;
import edu.course.cms.service.ReleaseDesk;
import edu.course.cms.service.ReviewQueue;
import edu.course.cms.service.TopicLibrary;
import edu.course.cms.store.WorkflowMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class WorkflowController {
    private final CategoryInsights categories;
    private final ManuscriptTools manuscripts;
    private final ReviewQueue reviews;
    private final ReleaseDesk releases;
    private final TopicLibrary topics;
    private final AuditDesk audit;
    private final WorkflowMapper store;
    private final OperatorPermission access;

    public WorkflowController(CategoryInsights categories, ManuscriptTools manuscripts, ReviewQueue reviews,
                              ReleaseDesk releases, TopicLibrary topics, AuditDesk audit, WorkflowMapper store,
                              OperatorPermission access) {
        this.categories = categories;
        this.manuscripts = manuscripts;
        this.reviews = reviews;
        this.releases = releases;
        this.topics = topics;
        this.audit = audit;
        this.store = store;
        this.access = access;
    }

    record Move(Long parentId) {}
    record FromTemplate(Long categoryId,String title) {}
    record Duplicate(String title) {}
    record Assignment(Long staffId,LocalDateTime dueAt) {}
    record ReleaseBatch(List<Long> ids,String action) {}
    record TopicOrder(List<Long> articleIds) {}

    @GetMapping("/category-outline")
    public ApiResponse<?> outline() { return ApiResponse.ok(categories.outline()); }

    @GetMapping("/categories/{id}/impact")
    public ApiResponse<?> impact(@PathVariable long id) { return ApiResponse.ok(categories.impact(id)); }

    @PutMapping("/categories/{id}/parent") @NeedsPermission("taxonomy")
    public ApiResponse<?> move(@PathVariable long id,@RequestBody Move input) {
        categories.move(id,input.parentId(),access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/templates") @NeedsPermission("article")
    public ApiResponse<?> templates(@RequestParam(defaultValue="false") boolean available) {
        return ApiResponse.ok(store.templates(available));
    }

    @PostMapping("/templates") @NeedsPermission("article")
    public ApiResponse<?> createTemplate(@RequestBody ManuscriptTools.TemplateFields input) {
        return ApiResponse.ok(manuscripts.saveTemplate(null,input,access.operator()));
    }

    @PutMapping("/templates/{id}") @NeedsPermission("article")
    public ApiResponse<?> changeTemplate(@PathVariable long id,@RequestBody ManuscriptTools.TemplateFields input) {
        return ApiResponse.ok(manuscripts.saveTemplate(id,input,access.operator()));
    }

    @PostMapping("/templates/{id}/draft") @NeedsPermission("article")
    public ApiResponse<?> templateDraft(@PathVariable long id,@RequestBody FromTemplate input) {
        return ApiResponse.ok(manuscripts.fromTemplate(id,input.categoryId(),input.title(),access.operator()));
    }

    @PostMapping("/articles/{id}/duplicate") @NeedsPermission("article")
    public ApiResponse<?> duplicate(@PathVariable long id,@RequestBody Duplicate input) {
        return ApiResponse.ok(manuscripts.duplicate(id,input.title(),access.operator()));
    }

    @GetMapping("/articles/{id}/revision-diff")
    public ApiResponse<?> revisionDiff(@PathVariable long id,@RequestParam("from") long from,@RequestParam("to") long to) {
        return ApiResponse.ok(manuscripts.compare(id,from,to));
    }

    @PostMapping("/articles/{id}/revisions/{revision}/restore") @NeedsPermission("article")
    public ApiResponse<?> restore(@PathVariable long id,@PathVariable long revision) {
        return ApiResponse.ok(manuscripts.restore(id,revision,access.operator()));
    }

    @GetMapping("/review-queue")
    public ApiResponse<?> queue(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="12") int size,
                                @RequestParam(defaultValue="") String status,@RequestParam(required=false) Long staff,
                                @RequestParam(defaultValue="") String mode,@RequestParam(defaultValue="") String word) {
        long actor = "mine".equals(mode) ? access.operator() : 0;
        return ApiResponse.ok(reviews.read(page,size,status,staff,mode,word,actor));
    }

    @GetMapping("/reviewers")
    public ApiResponse<?> reviewers() { return ApiResponse.ok(store.reviewers()); }

    @GetMapping("/reviews/{id}/history")
    public ApiResponse<?> reviewHistory(@PathVariable long id) { return ApiResponse.ok(reviews.details(id)); }

    @PutMapping("/reviews/{id}/assignment") @NeedsPermission("review")
    public ApiResponse<?> assign(@PathVariable long id,@RequestBody Assignment input) {
        reviews.assign(id,input.staffId(),input.dueAt(),access.operator());
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/reviews/{id}/assignment") @NeedsPermission("review")
    public ApiResponse<?> releaseReview(@PathVariable long id) {
        reviews.release(id,access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/release-calendar")
    public ApiResponse<?> calendar(@RequestParam(defaultValue="") String month) {
        return ApiResponse.ok(releases.calendar(month));
    }

    @PostMapping("/publications/preview-batch") @NeedsPermission("release")
    public ApiResponse<?> previewBatch(@RequestBody ReleaseBatch input) {
        return ApiResponse.ok(releases.inspect(input.ids(),input.action()));
    }

    @DeleteMapping("/publications/{id}/schedule") @NeedsPermission("release")
    public ApiResponse<?> cancelSchedule(@PathVariable long id) {
        releases.cancel(id,access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/topics/{id}/preview")
    public ApiResponse<?> topicPreview(@PathVariable long id) { return ApiResponse.ok(topics.preview(id)); }

    @PutMapping("/topics/{id}/order") @NeedsPermission("topic")
    public ApiResponse<?> order(@PathVariable long id,@RequestBody TopicOrder input) {
        return ApiResponse.ok(topics.reorder(id,input.articleIds(),access.operator()));
    }

    @GetMapping("/library")
    public ApiResponse<?> library(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="12") int size,
                                  @RequestParam(defaultValue="") String word,@RequestParam(required=false) Long category) {
        return ApiResponse.ok(topics.portal(page,size,word,category));
    }

    @GetMapping("/library/articles/{id}")
    public ApiResponse<?> publicArticle(@PathVariable long id) { return ApiResponse.ok(topics.publicArticle(id)); }

    @GetMapping("/library/topics/{id}")
    public ApiResponse<?> publicTopic(@PathVariable long id) { return ApiResponse.ok(topics.publicTopic(id)); }

    @GetMapping("/audit-search")
    public ApiResponse<?> searchAudit(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size,
                                     @RequestParam(defaultValue="") String module,@RequestParam(required=false) Long actor,
                                     @RequestParam(required=false) Long target,@RequestParam(defaultValue="") String action,
                                     @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(audit.query(page,size,new AuditDesk.Filters(module,actor,target,from,to,action)));
    }

    @GetMapping("/audit-export") @NeedsPermission("admin")
    public ResponseEntity<byte[]> exportAudit(@RequestParam(defaultValue="") String module,@RequestParam(required=false) Long actor,
                                              @RequestParam(required=false) Long target,@RequestParam(defaultValue="") String action,
                                              @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] csv = audit.export(new AuditDesk.Filters(module,actor,target,from,to,action)).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().contentType(new MediaType("text","csv",StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=cms-audit.csv").body(csv);
    }

    @GetMapping("/role-permission-matrix")
    public ApiResponse<?> matrix() { return ApiResponse.ok(audit.matrix()); }
}
