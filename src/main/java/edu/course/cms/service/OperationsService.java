package edu.course.cms.service;

import edu.course.cms.store.EditorialMapper;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.Rules.*;
import static org.springframework.http.HttpStatus.*;

@Service
public class OperationsService {
    private final EditorialMapper db;

    public OperationsService(EditorialMapper db) { this.db = db; }

    @Transactional
    public long saveCategory(Long id, String name, Long parentId, int sort, long staff) {
        String title = text(name, 60, "栏目名称");
        order(sort);
        if (id != null) {
            require(db.updateCategory(id, title, sort) == 1, NOT_FOUND, "栏目不存在");
        } else {
            if (parentId != null)
                require(db.enabledCategory(parentId) != null, CONFLICT, "父栏目不存在或已停用");
            Map<String,Object> values = new HashMap<>();
            values.put("name", title);
            values.put("parentId", parentId);
            values.put("sortOrder", sort);
            db.addCategory(values);
            id = ((Number) values.get("id")).longValue();
        }
        db.audit(staff, "taxonomy", "SAVE_CATEGORY", id);
        return id;
    }

    @Transactional
    public void enableCategory(long id, boolean enabled, long staff) {
        require(db.lockCategory(id) != null, NOT_FOUND, "栏目不存在");
        Long parent = db.parent(id);
        if (enabled && parent != null)
            require(db.enabledCategory(parent) != null, CONFLICT, "父栏目尚未启用");
        if (!enabled)
            require(db.enabledChildren(id) == 0 && db.onlineContent(id) == 0, CONFLICT, "请先停用子栏目并处理上线或排期稿件");
        db.setCategory(id, enabled);
        db.audit(staff, "taxonomy", enabled ? "ENABLE_CATEGORY" : "DISABLE_CATEGORY", id);
    }

    @Transactional
    public void deleteCategory(long id, long staff) {
        require(db.lockCategory(id) != null, NOT_FOUND, "栏目不存在");
        db.removeAliases(id);
        db.removeCategory(id);
        db.audit(staff, "taxonomy", "DELETE_CATEGORY", id);
    }

    @Transactional
    public void addAlias(long category, String name, long staff) {
        require(db.lockCategory(category) != null, NOT_FOUND, "栏目不存在");
        db.addAlias(category, text(name, 60, "别名"));
        db.audit(staff, "taxonomy", "ADD_ALIAS", category);
    }

    @Transactional
    public void deleteAlias(long id, long staff) {
        require(db.removeAlias(id) == 1, NOT_FOUND, "别名不存在");
        db.audit(staff, "taxonomy", "DELETE_ALIAS", id);
    }

    @Transactional
    public long saveTopic(Long id, String name, String intro, boolean enabled, long staff) {
        String title = text(name, 70, "专题名称");
        String description = text(intro, 500, "专题简介");
        if (id != null) {
            require(db.updateTopic(id, title, description, enabled) == 1, NOT_FOUND, "专题不存在");
        } else {
            Map<String,Object> row = new HashMap<>(Map.of("name", title, "intro", description));
            db.addTopic(row);
            id = ((Number) row.get("id")).longValue();
            if (!enabled) db.updateTopic(id, title, description, false);
        }
        db.audit(staff, "topic", "SAVE_TOPIC", id);
        return id;
    }

    @Transactional
    public void place(long id, long article, int sort, long staff) {
        order(sort);
        require(db.lockTopic(id) != null, NOT_FOUND, "专题不存在");
        var item = db.lockArticle(article);
        require(item != null, NOT_FOUND, "稿件不存在");
        require("PUBLISHED".equals(item.status), CONFLICT, "专题只能添加处于发布状态的稿件");
        if (db.reorder(id, article, sort) == 0) db.addTopicArticle(id, article, sort);
        db.audit(staff, "topic", "PLACE_ARTICLE", id);
    }

    @Transactional
    public void unplace(long id, long article, long staff) {
        require(db.lockTopic(id) != null, NOT_FOUND, "专题不存在");
        require(db.removeTopicArticle(id, article) == 1, NOT_FOUND, "专题中没有该稿件");
        db.audit(staff, "topic", "REMOVE_ARTICLE", id);
    }

    @Transactional
    public void assign(long staffId, long role, long actor) {
        require(staffId != 1, CONFLICT, "演示运营主管保留管理权限");
        require(db.role(role) != null, NOT_FOUND, "角色不存在");
        require(db.assignRole(staffId, role) == 1, NOT_FOUND, "组员不存在");
        db.audit(actor, "admin", "ASSIGN_ROLE", staffId);
    }
}
