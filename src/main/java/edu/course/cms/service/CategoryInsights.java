package edu.course.cms.service;

import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.*;

@Service
public class CategoryInsights {
    private final EditorialMapper editorial;
    private final WorkflowMapper workflow;

    public CategoryInsights(EditorialMapper editorial, WorkflowMapper workflow) {
        this.editorial = editorial;
        this.workflow = workflow;
    }

    public List<Map<String,Object>> outline() {
        List<Map<String,Object>> rows = workflow.categoryCounts();
        Map<Long,List<Map<String,Object>>> children = new HashMap<>();
        for (Map<String,Object> category : rows) {
            children.computeIfAbsent(number(category.get("parent_id")), ignored -> new ArrayList<>()).add(category);
        }
        List<Map<String,Object>> result = new ArrayList<>(rows.size());
        ArrayDeque<Node> pending = new ArrayDeque<>();
        appendChildren(pending, children.getOrDefault(null, List.of()), 0, "");
        while (!pending.isEmpty()) {
            Node node = pending.pop();
            var enriched = new HashMap<>(node.data());
            var id = number(enriched.get("id"));
            String path = node.ancestor().isEmpty() ? String.valueOf(enriched.get("name"))
                    : node.ancestor() + " / " + enriched.get("name");
            enriched.put("path", path);
            enriched.put("depth", node.depth());
            result.add(enriched);
            appendChildren(pending, children.getOrDefault(id, List.of()), node.depth()+1, path);
        }
        return result;
    }

    public Map<String,Object> impact(long id) {
        List<Map<String,Object>> rows = outline();
        Map<String,Object> current = rows.stream().filter(row -> Objects.equals(number(row.get("id")), id))
                .findFirst().orElse(null);
        require(current != null, NOT_FOUND, "栏目不存在");
        long children = rows.stream().filter(row -> Objects.equals(number(row.get("parent_id")), id)).count();
        List<Map<String,Object>> articles = workflow.categoryRecent(id);
        var relatedAliases = editorial.aliases().stream()
                .filter(alias -> Objects.equals(number(alias.get("category_id")), id)).toList();
        return Map.of("category", current, "directChildren", children, "recentArticles", articles, "aliases", relatedAliases);
    }

    @Transactional
    public void move(long id, Long parent, long actor) {
        workflow.lockCategoryTree();
        Map<String,Object> current = workflow.category(id);
        require(current != null, NOT_FOUND, "栏目不存在");
        if (Objects.equals(number(current.get("parent_id")), parent)) return;
        if (parent != null) {
            Map<String,Object> destination = workflow.category(parent);
            require(destination != null, NOT_FOUND, "目标父栏目不存在");
            require(!Boolean.TRUE.equals(current.get("enabled")) || Boolean.TRUE.equals(destination.get("enabled")),
                    CONFLICT, "启用栏目不能移动到已停用的栏目下");
            require(!ancestorIds(parent).contains(id), CONFLICT, "不能移动到自身或其后代栏目下");
        }
        workflow.moveCategory(id, parent);
        editorial.audit(actor, "taxonomy", "MOVE_CATEGORY", id);
    }

    private Set<Long> ancestorIds(Long start) {
        var categories = workflow.categoryCounts().stream().collect(Collectors.toMap(
                row -> number(row.get("id")), row -> row));
        Set<Long> covered = new HashSet<>();
        Long next = start;
        while (next != null && covered.add(next)) {
            Map<String,Object> current = categories.get(next);
            next = current == null ? null : number(current.get("parent_id"));
        }
        return covered;
    }

    private static void appendChildren(ArrayDeque<Node> stack, List<Map<String,Object>> children, int depth, String parent) {
        for (int i = children.size()-1; i >= 0; i--) stack.push(new Node(children.get(i), depth, parent));
    }

    static Long number(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private record Node(Map<String,Object> data,int depth,String ancestor) {}
}
