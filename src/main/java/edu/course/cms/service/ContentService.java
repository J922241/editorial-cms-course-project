package edu.course.cms.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.course.cms.store.Article;
import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.Rules.*;
import static org.springframework.http.HttpStatus.*;

@Service
public class ContentService {
    private static final Set<String> STATES = Set.of(
            "DRAFT", "RETURNED", "IN_REVIEW", "APPROVED", "SCHEDULED", "PUBLISHED", "OFFLINE");
    private final EditorialMapper db;

    private final WorkflowMapper workflow;

    public ContentService(EditorialMapper db, WorkflowMapper workflow) {
        this.db = db;
        this.workflow = workflow;
    }

    public Object list(int page, int size, String word, String status, Long category, String sort) {
        require(page >= 1 && size >= 1 && size <= 100, BAD_REQUEST, "分页参数越界");
        require(word.length() <= 100 && (status.isEmpty() || STATES.contains(status)), BAD_REQUEST, "筛选参数无效");
        var result = db.articles(new Page<>(page, size), word.strip(), status, category, sort);
        return Map.of("records", result.getRecords(), "total", result.getTotal(), "page", page, "size", size);
    }

    public List<Map<String,Object>> versions(long id) {
        require(db.selectById(id) != null, NOT_FOUND, "稿件不存在");
        return db.revisions(id);
    }

    @Transactional
    public long saveArticle(Long id, long category, String title, String body, long staff) {
        Article article = id == null ? new Article() : lock(id);
        if (id != null) state(article, "DRAFT", "RETURNED");
        activeCategory(category);
        article.categoryId = category;
        article.title = text(title, 100, "标题");
        article.body = text(body, 4000, "正文");
        article.status = "DRAFT";
        if (id == null) db.insert(article);
        else db.updateById(article);
        db.snapshot(article);
        db.audit(staff, "article", id == null ? "CREATE" : "EDIT", article.id);
        return article.id;
    }

    @Transactional
    public void deleteArticle(long id, long staff) {
        Article article = lock(id);
        state(article, "DRAFT", "RETURNED");
        db.deleteById(id);
        db.audit(staff, "article", "DELETE", id);
    }

    @Transactional
    public void submit(long id, long staff) {
        Article a = lock(id);
        state(a, "DRAFT", "RETURNED");
        activeCategory(a.categoryId);
        db.submit(id, db.latestRevision(id));
        change(a, "IN_REVIEW");
        db.audit(staff, "review", "SUBMIT", id);
    }

    @Transactional
    public void review(long task, String decision, String note, long staff) {
        require(Set.of("APPROVED","RETURNED").contains(decision == null ? "" : decision), BAD_REQUEST, "审核结论无效");
        Long id = db.reviewArticle(task);
        require(id != null, NOT_FOUND, "审核任务不存在");
        Article a = lock(id);
        state(a, "IN_REVIEW");
        String comment = decision.equals("RETURNED") ? text(note, 500, "退回原因") : (note == null ? "" : note.strip());
        require(comment.length() <= 500, BAD_REQUEST, "审核意见最多 500 字");
        require("PENDING".equals(workflow.lockTask(task)), CONFLICT, "审核任务已处理");
        Long assigned = workflow.assignee(task);
        require(assigned == null || assigned.equals(staff) || db.permissions(staff).contains("admin"),
                FORBIDDEN, "只有任务经办人或运营主管可以提交结论");
        require(db.decide(task, decision) == 1, CONFLICT, "审核任务已处理");
        db.addReviewEvent(task, staff, decision, comment);
        change(a, decision);
        db.audit(staff, "review", decision, task);
    }

    @Transactional
    public void schedule(long id, LocalDateTime at, long staff) {
        require(at != null && at.isAfter(LocalDateTime.now()), BAD_REQUEST, "排期必须晚于当前时间");
        Article a = lock(id);
        state(a, "APPROVED", "SCHEDULED");
        activeCategory(a.categoryId);
        release(a, at, "SCHEDULED", "SCHEDULE", staff);
    }

    @Transactional
    public int batchRelease(List<Long> ids, String action, long staff) {
        require(ids != null && !ids.isEmpty() && ids.size() <= 50 && ids.stream().noneMatch(Objects::isNull),
                BAD_REQUEST, "请选择 1 至 50 篇稿件");
        require("PUBLISH".equals(action) || "OFFLINE".equals(action), BAD_REQUEST, "发布操作无效");
        Set<Long> ordered = new TreeSet<>(ids);
        for (long id : ordered) {
            Article a = lock(id);
            if ("PUBLISH".equals(action)) {
                state(a, "APPROVED", "SCHEDULED", "OFFLINE");
                activeCategory(a.categoryId);
                release(a, null, "PUBLISHED", action, staff);
            } else {
                state(a, "PUBLISHED");
                release(a, null, "OFFLINE", action, staff);
            }
        }
        return ordered.size();
    }

    @Transactional
    public int runDue(long staff) {
        int processed = 0;
        LocalDateTime now = LocalDateTime.now();
        for (long id : db.due(now)) {
            Article a = lock(id);
            if ("SCHEDULED".equals(a.status) && db.stillDue(id, now) == 1) {
                activeCategory(a.categoryId);
                release(a, null, "PUBLISHED", "RUN_DUE", staff);
                processed++;
            }
        }
        return processed;
    }

    private void release(Article a, LocalDateTime at, String state, String action, long staff) {
        Long id = db.publicationId(a.id);
        if (id == null) {
            db.addPublication(a.id, at, state);
            id = db.publicationId(a.id);
        } else db.updatePublication(id, at, state);
        change(a, state);
        db.addPublicationEvent(id, action, staff);
        db.audit(staff, "release", action, a.id);
    }

    private void change(Article article, String status) {
        article.status = status;
        db.updateById(article);
    }

    private Article lock(long id) {
        Article article = db.lockArticle(id);
        require(article != null, NOT_FOUND, "稿件不存在");
        return article;
    }

    private void activeCategory(long id) {
        require(db.enabledCategory(id) != null, CONFLICT, "栏目不存在或已停用");
    }

    private static void state(Article article, String... allowed) {
        require(Arrays.asList(allowed).contains(article.status), CONFLICT, "稿件当前状态无法执行该操作");
    }
}


