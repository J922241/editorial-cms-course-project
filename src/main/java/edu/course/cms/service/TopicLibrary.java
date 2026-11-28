package edu.course.cms.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.CategoryInsights.number;
import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.*;

@Service
public class TopicLibrary {
    private final WorkflowMapper workflow;
    private final EditorialMapper editorial;

    public TopicLibrary(WorkflowMapper workflow,EditorialMapper editorial) {
        this.workflow = workflow;
        this.editorial = editorial;
    }

    public Map<String,Object> preview(long id) {
        var topic = workflow.topicDetails(id);
        require(topic != null,NOT_FOUND,"专题不存在");
        var visible = workflow.publicTopic(id);
        var held = new HashSet<>(visible.stream().map(item -> number(item.get("id"))).toList());
        List<Map<String,Object>> draftOrder = editorial.topicArticles(id).stream().map(row -> {
            Map<String,Object> expanded = new LinkedHashMap<>(row);
            expanded.put("visible", held.contains(number(row.get("id"))));
            return expanded;
        }).toList();
        return Map.of("topic",topic,"all",draftOrder,"publicItems",visible);
    }

    @Transactional
    public int reorder(long id,List<Long> order,long actor) {
        require(order != null && !order.isEmpty() && order.size() <= 300 && order.stream().noneMatch(Objects::isNull),
                BAD_REQUEST,"请提供 1 至 300 个专题条目");
        Set<Long> submitted = new HashSet<>(order);
        require(submitted.size() == order.size(),BAD_REQUEST,"排序中出现重复稿件");
        require(editorial.lockTopic(id) != null,NOT_FOUND,"专题不存在");
        Set<Long> existing = new HashSet<>(editorial.topicArticles(id).stream().map(a -> number(a.get("id"))).toList());
        require(existing.equals(submitted),CONFLICT,"专题条目已变化，请刷新后重新排序");
        for (int step = 0; step < order.size(); step++) editorial.reorder(id,order.get(step),(step+1)*10);
        editorial.audit(actor,"topic","REORDER_TOPIC",id);
        return order.size();
    }

    public Map<String,Object> portal(int page,int size,String word,Long category) {
        PageResult.validate(page,size);
        return Map.of("articles",PageResult.of(workflow.publicArticles(new Page<>(page,size),PageResult.filter(word,100),category)),
                "categories",workflow.publicCategories(),"topics",workflow.publicTopics());
    }

    public Map<String,Object> publicTopic(long id) {
        var topic = workflow.topicDetails(id);
        require(topic != null && Boolean.TRUE.equals(topic.get("enabled")),NOT_FOUND,"专题不可见");
        return Map.of("topic",topic,"items",workflow.publicTopic(id));
    }

    public Map<String,Object> publicArticle(long id) {
        var article = workflow.publicArticle(id);
        require(article != null,NOT_FOUND,"稿件尚未发布或已下架");
        return article;
    }
}
