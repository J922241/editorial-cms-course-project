INSERT INTO cms_role(id,title) SELECT 1,'运营主管' WHERE NOT EXISTS (SELECT 1 FROM cms_role WHERE id=1);
INSERT INTO cms_role(id,title) SELECT 2,'内容编辑' WHERE NOT EXISTS (SELECT 1 FROM cms_role WHERE id=2);
INSERT INTO cms_role(id,title) SELECT 3,'内容审核员' WHERE NOT EXISTS (SELECT 1 FROM cms_role WHERE id=3);
INSERT INTO staff(id,name) SELECT 1,'运营主管' WHERE NOT EXISTS (SELECT 1 FROM staff WHERE id=1);
INSERT INTO staff(id,name) SELECT 2,'内容编辑' WHERE NOT EXISTS (SELECT 1 FROM staff WHERE id=2);
INSERT INTO staff(id,name) SELECT 3,'内容审核员' WHERE NOT EXISTS (SELECT 1 FROM staff WHERE id=3);
MERGE INTO permission KEY(code) VALUES ('taxonomy','维护栏目'),('article','维护稿件'),('submit','提交审稿'),('review','审核稿件'),('release','控制发布'),('topic','设置专题'),('admin','分配角色');
INSERT INTO staff_role
 SELECT s.id,s.id FROM staff s WHERE NOT EXISTS (SELECT 1 FROM staff_role sr WHERE sr.staff_id=s.id);
INSERT INTO role_permission
 SELECT 1,p.code FROM permission p WHERE NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id=1 AND rp.permission_code=p.code);
INSERT INTO role_permission
 SELECT 2,p.code FROM permission p WHERE p.code IN ('article','submit','topic') AND NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id=2 AND rp.permission_code=p.code);
INSERT INTO role_permission
 SELECT 3,p.code FROM permission p WHERE p.code='review' AND NOT EXISTS (SELECT 1 FROM role_permission rp WHERE rp.role_id=3 AND rp.permission_code=p.code);
CREATE TABLE IF NOT EXISTS demo_seed (id INT PRIMARY KEY);
INSERT INTO category(id,parent_id,name,sort_order,enabled)
 SELECT 101,NULL,'企业动态',10,TRUE WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO category(id,parent_id,name,sort_order,enabled)
 SELECT 102,NULL,'客户服务',20,TRUE WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO category(id,parent_id,name,sort_order,enabled)
 SELECT 103,102,'使用指南',10,TRUE WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO category_alias(id,category_id,alias_name)
 SELECT 101,101,'公司新闻' WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO article(id,category_id,title,body,status,created_at,updated_at)
 SELECT 101,101,'冬季服务保障计划','公布冬季值班安排、应急响应渠道与服务时间。','PUBLISHED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO article(id,category_id,title,body,status,created_at,updated_at)
 SELECT 102,103,'新客户上手指南','梳理客户资料准备、服务开通和常见问题。','IN_REVIEW',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO article(id,category_id,title,body,status,created_at,updated_at)
 SELECT 103,101,'十二月客户开放日','记录活动日程、场地容量与预约说明。','DRAFT',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO article(id,category_id,title,body,status,created_at,updated_at)
 SELECT 104,102,'客户支持工作时间调整','发布支持团队的新工作时间及节假日安排。','APPROVED',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO article_revision(id,article_id,revision_no,category_id,title,body)
 SELECT id,id,1,category_id,title,body FROM article WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO review_task(id,article_id,revision_id,status)
 SELECT 101,102,102,'PENDING' WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO publication(id,article_id,status)
 SELECT 101,101,'PUBLISHED' WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO publication_event(id,publication_id,action,staff_id)
 SELECT 101,101,'PUBLISH',1 WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO topic(id,name,intro)
 SELECT 101,'冬季服务专题','集中呈现服务保障、客户指引与运营通知。' WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO topic_article(topic_id,article_id,sort_order)
 SELECT 101,101,10 WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO audit_log(id,staff_id,module,action,target_id)
 SELECT 101,1,'release','PUBLISH',101 WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO demo_seed(id) SELECT 1 WHERE NOT EXISTS (SELECT 1 FROM demo_seed WHERE id=1);
INSERT INTO draft_template(id,name,description,suggested_title,body,category_id)
 SELECT 101,'企业活动公告','筹办活动、发布日程与对外报名通知','关于开展客户开放日活动的通知',
 '活动时间：

活动地点：

参加对象：

报名方式：

咨询渠道：',101 WHERE NOT EXISTS (SELECT 1 FROM draft_template WHERE id=101);
INSERT INTO draft_template(id,name,description,suggested_title,body,category_id)
 SELECT 102,'服务调整通知','公布时间调整、影响范围和替代服务','关于服务工作时间调整的公告',
 '调整时间：

影响范围：

替代渠道：

咨询与反馈：',102 WHERE NOT EXISTS (SELECT 1 FROM draft_template WHERE id=102);
