package edu.course.cms.store;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;

@Mapper
public interface WorkflowMapper {
    @Select("""
        SELECT c.id,c.parent_id,c.name,c.enabled,c.sort_order,
        COALESCE(children.child_count,0) child_count,
        COALESCE(totals.article_count,0) article_count,
        COALESCE(totals.online_count,0) online_count,
        COALESCE(aliases.alias_count,0) alias_count
        FROM category c
        LEFT JOIN (SELECT parent_id,COUNT(*) child_count FROM category GROUP BY parent_id) children ON children.parent_id=c.id
        LEFT JOIN (SELECT category_id,COUNT(*) article_count,
                   SUM(CASE WHEN status IN ('PUBLISHED','SCHEDULED') THEN 1 ELSE 0 END) online_count
                   FROM article WHERE deleted=0 GROUP BY category_id) totals ON totals.category_id=c.id
        LEFT JOIN (SELECT category_id,COUNT(*) alias_count FROM category_alias GROUP BY category_id) aliases ON aliases.category_id=c.id
        ORDER BY c.sort_order,c.id
        """)
    List<Map<String,Object>> categoryCounts();

    @Select("SELECT id,parent_id,name,enabled FROM category WHERE id=#{id}")
    Map<String,Object> category(long id);

    @Select("""
        SELECT a.id,a.title,a.status,a.updated_at FROM article a
        WHERE a.category_id=#{id} AND a.deleted=0 ORDER BY a.updated_at DESC,a.id DESC LIMIT 15
        """)
    List<Map<String,Object>> categoryRecent(long id);

    @Select("SELECT id FROM category ORDER BY id FOR UPDATE")
    List<Long> lockCategoryTree();

    @Update("UPDATE category SET parent_id=#{parent} WHERE id=#{id}")
    int moveCategory(long id, Long parent);

    @Select("""
        <script>
        SELECT t.id,t.name,t.description,t.suggested_title,t.body,t.category_id,c.name category_name,t.enabled,t.updated_at
        FROM draft_template t LEFT JOIN category c ON c.id=t.category_id
        <where>
          <if test="available"> t.enabled=TRUE AND (c.id IS NULL OR c.enabled=TRUE) </if>
        </where>
        ORDER BY t.enabled DESC,t.name,t.id
        </script>
        """)
    List<Map<String,Object>> templates(boolean available);

    @Select("""
        SELECT t.id,t.name,t.description,t.suggested_title,t.body,t.category_id,c.name category_name,t.enabled,t.updated_at
        FROM draft_template t LEFT JOIN category c ON c.id=t.category_id WHERE t.id=#{id}
        """)
    Map<String,Object> template(long id);

    @Insert("""
        INSERT INTO draft_template(name,description,suggested_title,body,category_id,enabled)
        VALUES(#{name},#{description},#{suggestedTitle},#{body},#{categoryId},#{enabled})
        """)
    @Options(useGeneratedKeys=true,keyProperty="id")
    int addTemplate(Map<String,Object> model);

    @Update("""
        UPDATE draft_template SET name=#{name},description=#{description},suggested_title=#{suggestedTitle},
        body=#{body},category_id=#{categoryId},enabled=#{enabled},updated_at=CURRENT_TIMESTAMP WHERE id=#{id}
        """)
    int updateTemplate(Map<String,Object> model);

    @Select("SELECT id,article_id,revision_no,category_id,title,body,changed_at FROM article_revision WHERE article_id=#{article} AND id=#{revision}")
    Map<String,Object> revision(long article, long revision);

    @Select("""
        <script>
        SELECT t.id,t.article_id,t.revision_id,t.status,t.created_at,r.revision_no,r.title,
        c.name category_name, q.staff_id assignee_id,s.name assignee_name,q.due_at,q.reassigned_at
        FROM review_task t JOIN article_revision r ON r.id=t.revision_id
        JOIN category c ON c.id=r.category_id
        LEFT JOIN review_assignment q ON q.task_id=t.id
        LEFT JOIN staff s ON s.id=q.staff_id
        <where>
            <if test="status != ''">t.status = #{status}</if>
            <if test="staff != null">AND q.staff_id = #{staff}</if>
            <if test="mode == 'unassigned'">AND t.status='PENDING' AND q.staff_id IS NULL</if>
            <if test="mode == 'overdue'">AND t.status='PENDING' AND q.due_at &lt; #{now}</if>
            <if test="word != ''">AND LOWER(r.title) LIKE CONCAT('%',LOWER(#{word}),'%')</if>
        </where>
        ORDER BY CASE WHEN t.status='PENDING' THEN 0 ELSE 1 END,
                 CASE WHEN q.due_at IS NULL THEN 1 ELSE 0 END,q.due_at,t.id DESC
        </script>
        """)
    IPage<Map<String,Object>> reviewQueue(IPage<Map<String,Object>> page, String status, Long staff, String mode, String word, LocalDateTime now);

    @Select("""
        SELECT COUNT(*) total,
        COALESCE(SUM(CASE WHEN t.status='PENDING' THEN 1 ELSE 0 END),0) pending,
        COALESCE(SUM(CASE WHEN t.status='PENDING' AND q.staff_id IS NULL THEN 1 ELSE 0 END),0) unassigned,
        COALESCE(SUM(CASE WHEN t.status='PENDING' AND q.due_at < #{now} THEN 1 ELSE 0 END),0) overdue
        FROM review_task t LEFT JOIN review_assignment q ON q.task_id=t.id
        """)
    Map<String,Object> queueCounts(LocalDateTime now);

    @Select("""
        SELECT s.id,s.name,r.title role_title FROM staff s JOIN staff_role sr ON sr.staff_id=s.id
        JOIN cms_role r ON r.id=sr.role_id JOIN role_permission rp ON rp.role_id=r.id
        WHERE rp.permission_code='review' AND s.enabled=TRUE ORDER BY s.id
        """)
    List<Map<String,Object>> reviewers();

    @Select("SELECT status FROM review_task WHERE id=#{id} FOR UPDATE")
    String lockTask(long id);

    @Select("SELECT staff_id FROM review_assignment WHERE task_id=#{task}")
    Long assignee(long task);

    @Select("SELECT due_at FROM review_assignment WHERE task_id=#{task}")
    LocalDateTime deadline(long task);

    @Insert("""
        MERGE INTO review_assignment(task_id,staff_id,due_at,reassigned_at)
        KEY(task_id) VALUES(#{task},#{staff},#{due},CURRENT_TIMESTAMP)
        """)
    int assignTask(long task, long staff, LocalDateTime due);

    @Delete("DELETE FROM review_assignment WHERE task_id=#{task}")
    int releaseTask(long task);

    @Insert("""
        INSERT INTO review_assignment_event(task_id,actor_id,staff_id,action,due_at)
        VALUES(#{task},#{actor},#{staff},#{action},#{due})
        """)
    int assignmentEvent(long task, long actor, Long staff, String action, LocalDateTime due);

    @Select("""
        SELECT e.action,e.due_at,e.created_at,a.name actor_name,s.name assignee_name
        FROM review_assignment_event e JOIN staff a ON a.id=e.actor_id LEFT JOIN staff s ON s.id=e.staff_id
        WHERE e.task_id=#{id} ORDER BY e.id DESC LIMIT 40
        """)
    List<Map<String,Object>> assignmentEvents(long id);

    @Select("""
        SELECT p.id,p.article_id,p.scheduled_at,p.status,a.title,c.name category_name
        FROM publication p JOIN article a ON a.id=p.article_id JOIN category c ON c.id=a.category_id
        WHERE p.status='SCHEDULED' AND p.scheduled_at>=#{start} AND p.scheduled_at<#{end}
        ORDER BY p.scheduled_at,p.id
        """)
    List<Map<String,Object>> calendar(LocalDateTime start, LocalDateTime end);

    @Select("""
        SELECT p.id,p.article_id,p.scheduled_at,p.status,a.title,c.name category_name
        FROM publication p JOIN article a ON a.id=p.article_id JOIN category c ON c.id=a.category_id
        WHERE p.status='SCHEDULED' AND p.scheduled_at < #{now} ORDER BY p.scheduled_at,p.id LIMIT 100
        """)
    List<Map<String,Object>> duePreview(LocalDateTime now);

    @Select("""
        <script>
        SELECT a.id,a.title,a.status,c.name category_name,c.enabled
        FROM article a JOIN category c ON c.id=a.category_id WHERE a.deleted=0 AND a.id IN
        <foreach item="id" collection="items" open="(" separator="," close=")">#{id}</foreach>
        </script>
        """)
    List<Map<String,Object>> batchArticles(List<Long> items);

    @Update("""
        UPDATE publication SET scheduled_at=NULL,status='CANCELLED',changed_at=CURRENT_TIMESTAMP
        WHERE article_id=#{article} AND status='SCHEDULED'
        """)
    int cancelSchedule(long article);

    @Select("SELECT id,name,intro,enabled FROM topic WHERE id=#{topic}")
    Map<String,Object> topicDetails(long topic);

    @Select("""
        SELECT t.id,t.name,t.intro,COUNT(ta.article_id) item_count
        FROM topic t JOIN topic_article ta ON ta.topic_id=t.id
        JOIN article a ON a.id=ta.article_id AND a.status='PUBLISHED' AND a.deleted=0
        JOIN category c ON c.id=a.category_id AND c.enabled=TRUE
        WHERE t.enabled=TRUE GROUP BY t.id,t.name,t.intro ORDER BY t.id DESC LIMIT 50
        """)
    List<Map<String,Object>> publicTopics();

    @Select("""
        SELECT a.id,a.title,a.body,c.name category_name,a.updated_at,ta.sort_order
        FROM topic_article ta JOIN topic t ON t.id=ta.topic_id
        JOIN article a ON a.id=ta.article_id JOIN category c ON c.id=a.category_id
        WHERE ta.topic_id=#{id} AND t.enabled=TRUE AND c.enabled=TRUE AND a.deleted=0 AND a.status='PUBLISHED'
        ORDER BY ta.sort_order,a.id
        """)
    List<Map<String,Object>> publicTopic(long id);

    @Select("""
        SELECT a.id,a.title,a.body,c.name category_name,a.updated_at FROM article a JOIN category c ON c.id=a.category_id
        WHERE a.id=#{id} AND a.status='PUBLISHED' AND a.deleted=0 AND c.enabled=TRUE
        """)
    Map<String,Object> publicArticle(long id);

    @Select("""
        <script>
        SELECT a.id,a.title,SUBSTRING(a.body,1,115) excerpt,c.name category_name,a.updated_at
        FROM article a JOIN category c ON c.id=a.category_id
        WHERE a.status='PUBLISHED' AND a.deleted=0 AND c.enabled=TRUE
        <if test="word != ''">
          AND (LOWER(a.title) LIKE CONCAT('%',LOWER(#{word}),'%')
            OR LOWER(c.name) LIKE CONCAT('%',LOWER(#{word}),'%')
            OR EXISTS (SELECT 1 FROM category_alias ca WHERE ca.category_id=c.id AND LOWER(ca.alias_name) LIKE CONCAT('%',LOWER(#{word}),'%')))
        </if>
        <if test="category != null">AND c.id=#{category}</if>
        ORDER BY a.updated_at DESC,a.id DESC
        </script>
        """)
    IPage<Map<String,Object>> publicArticles(IPage<Map<String,Object>> page, String word, Long category);

    @Select("""
        SELECT c.id,c.name,COUNT(a.id) article_count FROM category c JOIN article a ON a.category_id=c.id
        WHERE c.enabled=TRUE AND a.deleted=0 AND a.status='PUBLISHED'
        GROUP BY c.id,c.name,c.sort_order ORDER BY c.sort_order,c.id
        """)
    List<Map<String,Object>> publicCategories();

    @Select("""
        <script>
        SELECT l.id,l.module,l.action,l.target_id,l.created_at,s.name staff_name,s.id staff_id
        FROM audit_log l JOIN staff s ON s.id=l.staff_id
        <where>
          <if test="module != ''">l.module=#{module}</if>
          <if test="actor != null">AND l.staff_id=#{actor}</if>
          <if test="target != null">AND l.target_id=#{target}</if>
          <if test="from != null">AND l.created_at&gt;=#{from}</if>
          <if test="until != null">AND l.created_at&lt;#{until}</if>
          <if test="action != ''">AND l.action=#{action}</if>
        </where>
        ORDER BY l.id DESC
        </script>
        """)
    IPage<Map<String,Object>> auditPage(IPage<Map<String,Object>> page, String module, Long actor, Long target,
                                        LocalDateTime from, LocalDateTime until, String action);

    @Select("SELECT DISTINCT action FROM audit_log ORDER BY action")
    List<String> auditActions();

    @Select("""
        SELECT r.id role_id,r.title role_title,p.code,p.title permission_title,
        CASE WHEN rp.role_id IS NOT NULL THEN TRUE ELSE FALSE END granted
        FROM cms_role r CROSS JOIN permission p LEFT JOIN role_permission rp
        ON rp.role_id=r.id AND rp.permission_code=p.code ORDER BY r.id,p.code
        """)
    List<Map<String,Object>> matrix();
}
