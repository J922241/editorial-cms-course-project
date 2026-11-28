RUNSCRIPT FROM 'src/main/resources/schema.sql' CHARSET 'UTF-8';
RUNSCRIPT FROM 'src/main/resources/data.sql' CHARSET 'UTF-8';
INSERT INTO article(id,category_id,title,body,status,created_at,updated_at)
 SELECT 1000+n,101,'Generated workload ' || n,'Example',
 CASE WHEN MOD(n,100)=0 THEN 'PUBLISHED' ELSE 'DRAFT' END,
 CURRENT_TIMESTAMP,CURRENT_TIMESTAMP FROM SYSTEM_RANGE(1,30000) AS digits(n);
ANALYZE;
SELECT 'before indexed status query';
DROP INDEX idx_article_status;
EXPLAIN ANALYZE SELECT id,title FROM article WHERE deleted=0 AND status='PUBLISHED' ORDER BY id DESC LIMIT 10;
CREATE INDEX idx_article_status ON article(deleted,status,id);
ANALYZE;
SELECT 'after indexed status query';
EXPLAIN ANALYZE SELECT id,title FROM article WHERE deleted=0 AND status='PUBLISHED' ORDER BY id DESC LIMIT 10;


