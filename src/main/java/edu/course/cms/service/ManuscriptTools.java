package edu.course.cms.service;

import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.CategoryInsights.number;
import static edu.course.cms.service.Rules.*;
import static org.springframework.http.HttpStatus.*;

@Service
public class ManuscriptTools {
    public record TemplateFields(String name,String description,String suggestedTitle,String body,Long categoryId,boolean enabled) {}
    private final EditorialMapper editorial;
    private final WorkflowMapper workflow;
    private final ContentService content;

    public ManuscriptTools(EditorialMapper editorial, WorkflowMapper workflow, ContentService content) {
        this.editorial = editorial;
        this.workflow = workflow;
        this.content = content;
    }

    @Transactional
    public long saveTemplate(Long id, TemplateFields input, long actor) {
        HashMap<String,Object> model = new HashMap<>();
        model.put("id", id);
        model.put("name", text(input.name(), 75, "模板名称"));
        model.put("description", text(input.description(), 200, "使用说明"));
        model.put("suggestedTitle", text(input.suggestedTitle(), 100, "建议标题"));
        model.put("body", text(input.body(), 4000, "模板正文"));
        model.put("categoryId", input.categoryId());
        model.put("enabled", input.enabled());
        if (input.categoryId() != null) {
            require(editorial.lockCategory(input.categoryId()) != null, NOT_FOUND, "模板关联的栏目不存在");
        }
        if (id == null) {
            workflow.addTemplate(model);
            id = number(model.get("id"));
        } else {
            require(workflow.updateTemplate(model) == 1, NOT_FOUND, "模板不存在");
        }
        editorial.audit(actor,"article","SAVE_TEMPLATE",id);
        return id;
    }

    @Transactional
    public long fromTemplate(long id, Long category, String preferredTitle, long actor) {
        Map<String,Object> template = workflow.template(id);
        require(template != null, NOT_FOUND, "模板不存在");
        require(Boolean.TRUE.equals(template.get("enabled")), CONFLICT, "模板已停用");
        Long destination = category == null ? number(template.get("category_id")) : category;
        require(destination != null, BAD_REQUEST, "请选择稿件所属栏目");
        String title = preferredTitle == null || preferredTitle.isBlank() ? (String)template.get("suggested_title") : preferredTitle;
        long draft = content.saveArticle(null,destination,title,(String)template.get("body"),actor);
        editorial.audit(actor,"article","USE_TEMPLATE",draft);
        return draft;
    }

    @Transactional
    public long duplicate(long id, String preferredTitle, long actor) {
        var source = editorial.selectById(id);
        require(source != null, NOT_FOUND, "原稿件不存在");
        String title = preferredTitle == null || preferredTitle.isBlank()
                ? "副本 " + source.title.substring(0, Math.min(96,source.title.length())) : preferredTitle;
        long draft = content.saveArticle(null,source.categoryId,title,source.body,actor);
        editorial.audit(actor,"article","DUPLICATE_DRAFT",draft);
        return draft;
    }

    @Transactional
    public long restore(long article, long revision, long actor) {
        Map<String,Object> item = lookup(article, revision);
        long saved = content.saveArticle(article,number(item.get("category_id")),(String)item.get("title"),(String)item.get("body"),actor);
        editorial.audit(actor,"article","RESTORE_REVISION",article);
        return saved;
    }

    public Map<String,Object> compare(long article, long from, long to) {
        require(editorial.selectById(article) != null, NOT_FOUND, "稿件不存在");
        Map<String,Object> before = lookup(article, from);
        Map<String,Object> after = lookup(article, to);
        var result = RevisionDiff.compare((String)before.get("body"), (String)after.get("body"));
        return Map.of("before", before, "after", after, "diff", result,
                "titleChanged", !Objects.equals(before.get("title"),after.get("title")),
                "categoryChanged", !Objects.equals(before.get("category_id"),after.get("category_id")));
    }

    private Map<String,Object> lookup(long article,long revision) {
        Map<String,Object> item = workflow.revision(article,revision);
        require(item != null, NOT_FOUND, "该稿件没有指定版本");
        return item;
    }
}
