package edu.course.cms.web;

import edu.course.cms.service.ContentService;
import edu.course.cms.service.OperationsService;
import edu.course.cms.store.EditorialMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class EditorialController {
    private final EditorialMapper db;
    private final ContentService content;
    private final OperationsService operations;
    private final OperatorPermission access;

    public EditorialController(EditorialMapper db, ContentService content, OperationsService operations, OperatorPermission access) {
        this.db = db;
        this.content = content;
        this.operations = operations;
        this.access = access;
    }

    record CategoryInput(String name, Long parentId, int sortOrder) {}
    record Enabled(boolean enabled) {}
    record AliasInput(String name) {}
    record ArticleInput(long categoryId, String title, String body) {}
    record ReviewInput(String decision, String note) {}
    record ScheduleInput(LocalDateTime scheduledAt) {}
    record BatchInput(List<Long> ids, String action) {}
    record TopicInput(String name, String intro, boolean enabled) {}
    record PositionInput(int sortOrder) {}
    record RoleInput(long roleId) {}

    @GetMapping("/categories")
    public ApiResponse<?> categories() { return ApiResponse.ok(Map.of("categories", db.categories(), "aliases", db.aliases())); }

    @PostMapping("/categories") @NeedsPermission("taxonomy")
    public ApiResponse<?> addCategory(@RequestBody CategoryInput input) {
        return ApiResponse.ok(operations.saveCategory(null, input.name(), input.parentId(), input.sortOrder(), access.operator()));
    }

    @PutMapping("/categories/{id}") @NeedsPermission("taxonomy")
    public ApiResponse<?> editCategory(@PathVariable long id, @RequestBody CategoryInput input) {
        return ApiResponse.ok(operations.saveCategory(id, input.name(), input.parentId(), input.sortOrder(), access.operator()));
    }

    @PatchMapping("/categories/{id}") @NeedsPermission("taxonomy")
    public ApiResponse<?> enableCategory(@PathVariable long id, @RequestBody Enabled input) {
        operations.enableCategory(id, input.enabled(), access.operator());
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/categories/{id}") @NeedsPermission("taxonomy")
    public ApiResponse<?> deleteCategory(@PathVariable long id) {
        operations.deleteCategory(id, access.operator());
        return ApiResponse.ok(null);
    }

    @PostMapping("/categories/{id}/aliases") @NeedsPermission("taxonomy")
    public ApiResponse<?> addAlias(@PathVariable long id, @RequestBody AliasInput input) {
        operations.addAlias(id, input.name(), access.operator());
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/category-aliases/{id}") @NeedsPermission("taxonomy")
    public ApiResponse<?> deleteAlias(@PathVariable long id) {
        operations.deleteAlias(id, access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/articles")
    public ApiResponse<?> articles(@RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="10") int size,
            @RequestParam(defaultValue="") String word, @RequestParam(defaultValue="") String status,
            @RequestParam(required=false) Long category, @RequestParam(defaultValue="updated") String sort) {
        return ApiResponse.ok(content.list(page, size, word, status, category, sort));
    }

    @PostMapping("/articles") @NeedsPermission("article")
    public ApiResponse<?> createArticle(@RequestBody ArticleInput input) {
        return ApiResponse.ok(content.saveArticle(null, input.categoryId(), input.title(), input.body(), access.operator()));
    }

    @PutMapping("/articles/{id}") @NeedsPermission("article")
    public ApiResponse<?> editArticle(@PathVariable long id, @RequestBody ArticleInput input) {
        return ApiResponse.ok(content.saveArticle(id, input.categoryId(), input.title(), input.body(), access.operator()));
    }

    @DeleteMapping("/articles/{id}") @NeedsPermission("article")
    public ApiResponse<?> deleteArticle(@PathVariable long id) {
        content.deleteArticle(id, access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/articles/{id}/revisions")
    public ApiResponse<?> revisions(@PathVariable long id) { return ApiResponse.ok(content.versions(id)); }

    @PostMapping("/articles/{id}/review") @NeedsPermission("submit")
    public ApiResponse<?> submit(@PathVariable long id) {
        content.submit(id, access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/reviews")
    public ApiResponse<?> reviews() { return ApiResponse.ok(db.reviews()); }

    @PutMapping("/reviews/{id}") @NeedsPermission("review")
    public ApiResponse<?> decide(@PathVariable long id, @RequestBody ReviewInput input) {
        content.review(id, input.decision(), input.note(), access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/reviews/{id}/events")
    public ApiResponse<?> reviewEvents(@PathVariable long id) { return ApiResponse.ok(db.reviewEvents(id)); }

    @GetMapping("/publications")
    public ApiResponse<?> publications() { return ApiResponse.ok(db.publications()); }

    @GetMapping("/publications/{id}/events")
    public ApiResponse<?> publicationEvents(@PathVariable long id) { return ApiResponse.ok(db.publicationEvents(id)); }

    @PutMapping("/publications/{id}/schedule") @NeedsPermission("release")
    public ApiResponse<?> schedule(@PathVariable long id, @RequestBody ScheduleInput input) {
        content.schedule(id, input.scheduledAt(), access.operator());
        return ApiResponse.ok(null);
    }

    @PostMapping("/publications/batch") @NeedsPermission("release")
    public ApiResponse<?> publish(@RequestBody BatchInput input) {
        return ApiResponse.ok(content.batchRelease(input.ids(), input.action(), access.operator()));
    }

    @PostMapping("/publications/run-due") @NeedsPermission("release")
    public ApiResponse<?> runDue() { return ApiResponse.ok(content.runDue(access.operator())); }

    @GetMapping("/topics")
    public ApiResponse<?> topics() { return ApiResponse.ok(db.topics()); }

    @PostMapping("/topics") @NeedsPermission("topic")
    public ApiResponse<?> addTopic(@RequestBody TopicInput input) {
        return ApiResponse.ok(operations.saveTopic(null, input.name(), input.intro(), input.enabled(), access.operator()));
    }

    @PutMapping("/topics/{id}") @NeedsPermission("topic")
    public ApiResponse<?> editTopic(@PathVariable long id, @RequestBody TopicInput input) {
        return ApiResponse.ok(operations.saveTopic(id, input.name(), input.intro(), input.enabled(), access.operator()));
    }

    @GetMapping("/topics/{id}/articles")
    public ApiResponse<?> topicArticles(@PathVariable long id) { return ApiResponse.ok(db.topicArticles(id)); }

    @PutMapping("/topics/{id}/articles/{article}") @NeedsPermission("topic")
    public ApiResponse<?> place(@PathVariable long id, @PathVariable long article, @RequestBody PositionInput input) {
        operations.place(id, article, input.sortOrder(), access.operator());
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/topics/{id}/articles/{article}") @NeedsPermission("topic")
    public ApiResponse<?> unplace(@PathVariable long id, @PathVariable long article) {
        operations.unplace(id, article, access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/operators")
    public ApiResponse<?> operators() { return ApiResponse.ok(Map.of("staff", db.staff(), "roles", db.roles())); }

    @GetMapping("/operator-permissions")
    public ApiResponse<?> operatorPermissions() { return ApiResponse.ok(db.permissions(access.operator())); }

    @PutMapping("/operators/{id}/role") @NeedsPermission("admin")
    public ApiResponse<?> role(@PathVariable long id, @RequestBody RoleInput input) {
        operations.assign(id, input.roleId(), access.operator());
        return ApiResponse.ok(null);
    }

    @GetMapping("/audit")
    public ApiResponse<?> audit(@RequestParam(defaultValue="") String module) { return ApiResponse.ok(db.logs(module)); }
}
