package edu.course.cms.store;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;

@Mapper
public interface EditorialMapper extends BaseMapper<Article> {
    @Select("SELECT * FROM article WHERE id=#{id} AND deleted=0 FOR UPDATE")
    Article lockArticle(long id);

    @Select("""
        <script>
        SELECT a.id,a.title,a.body,a.category_id,c.name AS category_name,a.status,a.updated_at
        FROM article a JOIN category c ON c.id=a.category_id
        WHERE a.deleted=0
        <if test="word != ''">AND LOWER(a.title) LIKE CONCAT('%',LOWER(#{word}),'%')</if>
        <if test="status != ''">AND a.status=#{status}</if>
        <if test="category != null">AND a.category_id=#{category}</if>
        <choose>
         <when test="sort == 'title'">ORDER BY a.title,a.id</when>
         <otherwise>ORDER BY a.updated_at DESC,a.id DESC</otherwise>
        </choose>
        </script>
        """)
    IPage<Map<String,Object>> articles(IPage<Map<String,Object>> page, String word, String status, Long category, String sort);

    @Select("SELECT id,name,parent_id,sort_order,enabled FROM category ORDER BY sort_order,id")
    List<Map<String,Object>> categories();

    @Select("SELECT id,category_id,alias_name FROM category_alias ORDER BY id")
    List<Map<String,Object>> aliases();

    @Select("SELECT id FROM category WHERE id=#{id} AND enabled=TRUE FOR UPDATE")
    Long enabledCategory(long id);

    @Select("SELECT id FROM category WHERE id=#{id} FOR UPDATE")
    Long lockCategory(long id);

    @Select("SELECT COUNT(*) FROM category WHERE parent_id=#{id} AND enabled=TRUE")
    int enabledChildren(long id);

    @Select("SELECT COUNT(*) FROM article WHERE category_id=#{id} AND deleted=0 AND status IN ('PUBLISHED','SCHEDULED')")
    int onlineContent(long id);

    @Select("SELECT parent_id FROM category WHERE id=#{id}")
    Long parent(long id);

    @Insert("INSERT INTO category(name,parent_id,sort_order) VALUES(#{name},#{parentId},#{sortOrder})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int addCategory(Map<String,Object> row);

    @Update("UPDATE category SET name=#{name},sort_order=#{order} WHERE id=#{id}")
    int updateCategory(long id, String name, int order);

    @Update("UPDATE category SET enabled=#{enabled} WHERE id=#{id}")
    int setCategory(long id, boolean enabled);

    @Delete("DELETE FROM category WHERE id=#{id}")
    int removeCategory(long id);

    @Insert("INSERT INTO category_alias(category_id,alias_name) VALUES(#{id},#{name})")
    int addAlias(long id, String name);

    @Delete("DELETE FROM category_alias WHERE id=#{id}")
    int removeAlias(long id);

    @Delete("DELETE FROM category_alias WHERE category_id=#{id}")
    int removeAliases(long id);

    @Insert("""
        INSERT INTO article_revision(article_id,revision_no,category_id,title,body)
        SELECT #{id}, COALESCE(MAX(revision_no),0)+1, #{categoryId}, #{title}, #{body}
        FROM article_revision WHERE article_id=#{id}
        """)
    int snapshot(Article article);

    @Select("SELECT id,revision_no,category_id,title,body,changed_at FROM article_revision WHERE article_id=#{id} ORDER BY revision_no DESC")
    List<Map<String,Object>> revisions(long id);

    @Select("SELECT id FROM article_revision WHERE article_id=#{id} ORDER BY revision_no DESC LIMIT 1")
    long latestRevision(long id);

    @Insert("INSERT INTO review_task(article_id,revision_id,status) VALUES(#{articleId},#{revision},'PENDING')")
    int submit(long articleId, long revision);

    @Select("""
        SELECT q.id,q.article_id,q.revision_id,r.title,r.revision_no,q.status,q.created_at
        FROM review_task q JOIN article_revision r ON r.id=q.revision_id ORDER BY q.id DESC
        """)
    List<Map<String,Object>> reviews();

    @Select("SELECT article_id FROM review_task WHERE id=#{id}")
    Long reviewArticle(long id);

    @Update("UPDATE review_task SET status=#{decision} WHERE id=#{id} AND status='PENDING'")
    int decide(long id, String decision);

    @Insert("INSERT INTO review_event(task_id,staff_id,decision,note) VALUES(#{id},#{staff},#{decision},#{note})")
    int addReviewEvent(long id, long staff, String decision, String note);

    @Select("""
        SELECT e.decision,e.note,e.created_at,s.name AS staff_name
        FROM review_event e JOIN staff s ON s.id=e.staff_id WHERE e.task_id=#{id} ORDER BY e.id
        """)
    List<Map<String,Object>> reviewEvents(long id);

    @Select("""
        SELECT p.id,p.article_id,a.title,p.status,p.scheduled_at,p.changed_at
        FROM publication p JOIN article a ON a.id=p.article_id ORDER BY p.changed_at DESC,p.id DESC
        """)
    List<Map<String,Object>> publications();

    @Select("SELECT id FROM publication WHERE article_id=#{articleId}")
    Long publicationId(long articleId);

    @Insert("INSERT INTO publication(article_id,scheduled_at,status) VALUES(#{articleId},#{at},#{status})")
    int addPublication(long articleId, LocalDateTime at, String status);

    @Update("UPDATE publication SET status=#{status},scheduled_at=#{at},changed_at=CURRENT_TIMESTAMP WHERE id=#{id}")
    int updatePublication(long id, LocalDateTime at, String status);

    @Select("SELECT article_id FROM publication WHERE status='SCHEDULED' AND scheduled_at<=#{now} ORDER BY article_id LIMIT 100")
    List<Long> due(LocalDateTime now);

    @Select("SELECT COUNT(*) FROM publication WHERE article_id=#{id} AND status='SCHEDULED' AND scheduled_at<=#{now}")
    int stillDue(long id, LocalDateTime now);

    @Insert("INSERT INTO publication_event(publication_id,action,staff_id) VALUES(#{id},#{action},#{staff})")
    int addPublicationEvent(long id, String action, long staff);

    @Select("""
        SELECT e.action,e.created_at,s.name AS staff_name FROM publication_event e
        JOIN staff s ON s.id=e.staff_id WHERE e.publication_id=#{id} ORDER BY e.id
        """)
    List<Map<String,Object>> publicationEvents(long id);

    @Select("""
        SELECT t.id,t.name,t.intro,t.enabled,COUNT(ta.article_id) AS item_count
        FROM topic t LEFT JOIN topic_article ta ON ta.topic_id=t.id
        GROUP BY t.id,t.name,t.intro,t.enabled ORDER BY t.id DESC
        """)
    List<Map<String,Object>> topics();

    @Insert("INSERT INTO topic(name,intro) VALUES(#{name},#{intro})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int addTopic(Map<String,Object> row);

    @Update("UPDATE topic SET name=#{name},intro=#{intro},enabled=#{enabled} WHERE id=#{id}")
    int updateTopic(long id, String name, String intro, boolean enabled);

    @Select("SELECT id FROM topic WHERE id=#{id} FOR UPDATE")
    Long lockTopic(long id);

    @Select("""
        SELECT a.id,a.title,a.status,ta.sort_order FROM topic_article ta
        JOIN article a ON a.id=ta.article_id WHERE ta.topic_id=#{id}
        ORDER BY ta.sort_order, a.id
        """)
    List<Map<String,Object>> topicArticles(long id);

    @Update("UPDATE topic_article SET sort_order=#{sort} WHERE topic_id=#{id} AND article_id=#{article}")
    int reorder(long id, long article, int sort);

    @Insert("INSERT INTO topic_article(topic_id,article_id,sort_order) VALUES(#{id},#{article},#{sort})")
    int addTopicArticle(long id, long article, int sort);

    @Delete("DELETE FROM topic_article WHERE topic_id=#{id} AND article_id=#{article}")
    int removeTopicArticle(long id, long article);

    @Select("""
        SELECT s.id,s.name,s.enabled,r.id AS role_id,r.title AS role_title
        FROM staff s JOIN staff_role sr ON sr.staff_id=s.id JOIN cms_role r ON r.id=sr.role_id
        ORDER BY s.id
        """)
    List<Map<String,Object>> staff();

    @Select("SELECT id,title FROM cms_role ORDER BY id")
    List<Map<String,Object>> roles();

    @Select("""
        SELECT rp.permission_code FROM staff s JOIN staff_role sr ON sr.staff_id=s.id
        JOIN role_permission rp ON rp.role_id=sr.role_id WHERE s.id=#{staff} AND s.enabled=TRUE
        """)
    List<String> permissions(long staff);

    @Select("SELECT id FROM cms_role WHERE id=#{id}")
    Long role(long id);

    @Update("UPDATE staff_role SET role_id=#{role} WHERE staff_id=#{id}")
    int assignRole(long id, long role);

    @Insert("INSERT INTO audit_log(staff_id,module,action,target_id) VALUES(#{staff},#{module},#{action},#{target})")
    int audit(long staff, String module, String action, long target);

    @Select("""
        SELECT l.id,l.module,l.action,l.target_id,l.created_at,s.name AS staff_name
        FROM audit_log l JOIN staff s ON s.id=l.staff_id
        WHERE (#{module}='' OR l.module=#{module}) ORDER BY l.id DESC LIMIT 80
        """)
    List<Map<String,Object>> logs(String module);
}

