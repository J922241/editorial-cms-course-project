package edu.course.cms.service;

import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.CategoryInsights.number;
import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.*;

@Service
public class ReleaseDesk {
    private final WorkflowMapper workflow;
    private final EditorialMapper editorial;

    public ReleaseDesk(WorkflowMapper workflow,EditorialMapper editorial) {
        this.workflow = workflow;
        this.editorial = editorial;
    }

    public Map<String,Object> calendar(String month) {
        YearMonth window;
        try {
            window = month.isBlank() ? YearMonth.now() : YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new org.springframework.web.server.ResponseStatusException(BAD_REQUEST,"月份格式为 YYYY-MM");
        }
        require(window.getYear() >= 2000 && window.getYear() <= 2100,BAD_REQUEST,"月份超出可查询范围");
        LocalDate from = window.atDay(1);
        LocalDate until = window.plusMonths(1).atDay(1);
        return Map.of("month",window.toString(),"events",workflow.calendar(from.atStartOfDay(),until.atStartOfDay()),
                "elapsed",workflow.duePreview(LocalDateTime.now()));
    }

    public Map<String,Object> inspect(List<Long> ids,String action) {
        require(ids != null && !ids.isEmpty() && ids.size() <= 50 && ids.stream().noneMatch(java.util.Objects::isNull),
                BAD_REQUEST,"请选择 1 至 50 篇稿件");
        require("PUBLISH".equals(action) || "OFFLINE".equals(action),BAD_REQUEST,"发布操作无效");
        List<Long> distinct = new ArrayList<>(new LinkedHashSet<>(ids));
        Map<Long,Map<String,Object>> indexed = new HashMap<>();
        for (var article : workflow.batchArticles(distinct)) indexed.put(number(article.get("id")),article);
        List<BatchRow> rows = new ArrayList<>(distinct.size());
        for (long id : distinct) {
            Map<String,Object> source = indexed.get(id);
            if (source == null) {
                rows.add(new BatchRow(id,"未找到稿件",null,null,false,"稿件不存在或已删除"));
                continue;
            }
            String state = (String)source.get("status");
            String reason = eligibility(state,Boolean.TRUE.equals(source.get("enabled")),action);
            rows.add(new BatchRow(id,(String)source.get("title"),(String)source.get("category_name"),state,reason.isEmpty(),reason));
        }
        long eligible = rows.stream().filter(BatchRow::eligible).count();
        return Map.of("items",rows,"eligible",eligible,"total",rows.size(),"canRun",eligible == rows.size());
    }

    @Transactional
    public void cancel(long articleId,long actor) {
        var article = editorial.lockArticle(articleId);
        require(article != null,NOT_FOUND,"稿件不存在");
        require("SCHEDULED".equals(article.status),CONFLICT,"稿件当前没有可取消的排期");
        require(workflow.cancelSchedule(article.id) == 1,CONFLICT,"排期状态已变化");
        article.status = "APPROVED";
        editorial.updateById(article);
        editorial.addPublicationEvent(editorial.publicationId(articleId),"CANCEL_SCHEDULE",actor);
        editorial.audit(actor,"release","CANCEL_SCHEDULE",articleId);
    }

    private static String eligibility(String state,boolean enabled,String action) {
        if ("OFFLINE".equals(action)) return "PUBLISHED".equals(state) ? "" : "只有已发布稿件可以下架";
        if (!enabled) return "栏目已停用";
        return List.of("APPROVED","SCHEDULED","OFFLINE").contains(state) ? "" : "稿件还没审核通过";
    }

    public record BatchRow(long id,String title,String category,String status,boolean eligible,String issue) {}
}
