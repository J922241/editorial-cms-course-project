# 编辑台 企业内容运营 CMS

课程实验二的员工台账提供了 Spring、Spring MVC、MyBatis-Plus 与事务的实验基线。本工程沿用分层和事务思想，把业务换成企业内容运营，使用 Spring Boot 装配同一技术链路。

Java 17，Maven 3.9。运行 `mvn clean package`，再运行 `java -jar target/editorial-cms-1.0.0.jar`。访问 http://127.0.0.1:18082。默认 H2 文件库位于当前目录的 data，首次启动自动创建表和演示样例。课设演示限定本机。运营工作台默认要求登录，注册固定分配内容编辑角色。HTTP 测试使用隔离内存数据库。

本工程是 AI 参与实现的课程设计参考。个人贡献以组员实际代码、复核及提交为准。课程材料、Git 证据与源码一同交付。

运营工作台可进行栏目影响分析和迁移、稿件模板与版本对比、审核工单分配、排期和批量预检、专题读者预览及日志导出。阅览室地址为 http://127.0.0.1:18082/library.html。

双击“启动演示.cmd”也可启动。端口被占用时可在 Java 命令末尾追加 `--server.port=18085`。本机内置 supervisor、editor、reviewer 三个演示账号，首次初始化口令为 EditorDesk-2026，可在首次启动前通过环境变量 CMS_INITIAL_PASSWORD 覆盖。分配角色后后续请求即使用新的权限。

可用 Python 3 运行 `python scripts/count_source.py` 获取生产代码文件数、字符数及物理行数。

`docs/openapi.json` 为接口导入文件，`scripts/verify_api.py` 为业务 HTTP 用例，`scripts/verify_auth.py` 为公共账号验收脚本，`scripts/sql-plan.sql` 为 H2 联合索引对照脚本。详见 docs/接口与复现.md。

