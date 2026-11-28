"""Run the end-to-end regression suite against a fresh demo database."""
import json
import sys
import time
from datetime import datetime, timedelta
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:18082"
records = []


def check(label, path, method="GET", data=None, status=200, operator=1, verify=lambda x: True):
    headers = {"Content-Type": "application/json"}
    if operator is not None:
        headers["X-Demo-Operator"] = str(operator)
    request = Request(BASE + "/api/" + path, method=method, headers=headers,
                      data=None if data is None else json.dumps(data, ensure_ascii=False).encode("utf-8"))
    try:
        response = urlopen(request, timeout=15)
    except HTTPError as error:
        response = error
    reply = json.loads(response.read())
    result = {"name": label, "method": method, "path": "/api/" + path,
              "status": response.code, "response": reply}
    records.append(result)
    print(f"{len(records):02}  {response.code}  {label}", flush=True)
    assert response.code == status, result
    assert reply["code"] == (0 if status == 200 else status), result
    assert verify(reply.get("data")), result
    return reply.get("data")


check("种子列表与分页条数", "articles?size=2", verify=lambda d: d["total"] == 4 and len(d["records"]) == 2)
check("标题、栏目和状态联合筛选", "articles?word=%E6%9C%8D%E5%8A%A1&status=PUBLISHED&category=101&sort=title",
      verify=lambda d: d["total"] == 1 and d["records"][0]["category_name"] == "企业动态")
category = check("创建子栏目", "categories", "POST", {"name": "API验收栏目", "parentId": 101, "sortOrder": 12})
check("修改栏目排序", f"categories/{category}", "PUT", {"name": "API验收栏目", "sortOrder": 15})
check("增加栏目别名", f"categories/{category}/aliases", "POST", {"name": "验收别名"})
aliases = check("回读栏目别名", "categories", verify=lambda d: any(a["alias_name"] == "验收别名" for a in d["aliases"]))["aliases"]
alias = next(a["id"] for a in aliases if a["alias_name"] == "验收别名")
check("移除栏目别名", f"category-aliases/{alias}", "DELETE")
check("停用子栏目", f"categories/{category}", "PATCH", {"enabled": False})
article_form = {"categoryId": category, "title": "联调稿件", "body": "首版正文"}
check("停用栏目禁止新增稿件", "articles", "POST", article_form, status=409, operator=2)
check("重新启用栏目", f"categories/{category}", "PATCH", {"enabled": True})
check("无身份的写操作拦截", "articles", "POST", article_form, status=403, operator=None)
check("审核角色缺少稿件创建权限", "articles", "POST", article_form, status=403, operator=3)
check("空白标题校验", "articles", "POST", {**article_form, "title": " "}, status=400, operator=2)
article = check("编辑创建稿件", "articles", "POST", article_form, operator=2)
check("保存第二版稿件", f"articles/{article}", "PUT", {**article_form, "body": "第二版正文"}, operator=2)
check("回读历史版本", f"articles/{article}/revisions", verify=lambda d: [a["revision_no"] for a in d] == [2, 1])
check("草稿送审", f"articles/{article}/review", "POST", operator=2)
reviews = check("送审绑定最新版本", "reviews", verify=lambda d: d[0]["article_id"] == article and d[0]["revision_no"] == 2)
task = reviews[0]["id"]
check("送审后冻结稿件", f"articles/{article}", "PUT", article_form, status=409, operator=2)
check("编辑角色不能审批", f"reviews/{task}", "PUT", {"decision": "APPROVED"}, status=403, operator=2)
check("退回原因必填", f"reviews/{task}", "PUT", {"decision": "RETURNED"}, status=400, operator=3)
check("审核退回", f"reviews/{task}", "PUT", {"decision": "RETURNED", "note": "补充联系人"}, operator=3)
check("回读审核意见", f"reviews/{task}/events", verify=lambda d: d[0]["note"] == "补充联系人")
check("修改退回稿件", f"articles/{article}", "PUT", {**article_form, "body": "第三版正文，已补充联系人"}, operator=2)
check("重新送审", f"articles/{article}/review", "POST", operator=2)
task2 = check("再次送审是独立任务", "reviews", verify=lambda d: d[0]["id"] != task and d[0]["revision_no"] == 3)[0]["id"]
check("审核通过", f"reviews/{task2}", "PUT", {"decision": "APPROVED"}, operator=3)
check("阻止重复审核", f"reviews/{task2}", "PUT", {"decision": "APPROVED"}, status=409, operator=3)
check("越权批量发布", "publications/batch", "POST", {"ids": [article], "action": "PUBLISH"}, status=403, operator=2)
check("含无效稿件的批次整体失败", "publications/batch", "POST", {"ids": [article, 999999], "action": "PUBLISH"}, status=404)
check("回读确认批量事务回滚", "publications", verify=lambda d: all(p["article_id"] != article for p in d))
check("拒绝过去的排期", f"publications/{article}/schedule", "PUT", {"scheduledAt": "2000-01-01T00:00:00"}, status=400)
at = datetime.now() + timedelta(seconds=5)
check("保存未来排期", f"publications/{article}/schedule", "PUT", {"scheduledAt": at.isoformat()})
check("未到期排期不提前上线", "publications/run-due", "POST", verify=lambda d: d == 0)
time.sleep(max(0, (at-datetime.now()).total_seconds()) + 0.2)
check("到期后发布", "publications/run-due", "POST", verify=lambda d: d == 1)
check("重复处理排期不重复发布", "publications/run-due", "POST", verify=lambda d: d == 0)
pub = next(p["id"] for p in check("发布台账回读", "publications") if p["article_id"] == article)
check("排期及到期动作保留", f"publications/{pub}/events", verify=lambda d: [e["action"] for e in d] == ["SCHEDULE", "RUN_DUE"])
topic = check("建立专题", "topics", "POST", {"name": "联调专题", "intro": "验收用专题", "enabled": True}, operator=2)
check("拒绝未发布稿件加入专题", f"topics/{topic}/articles/103", "PUT", {"sortOrder": 10}, status=409, operator=2)
check("已发布稿件加入专题", f"topics/{topic}/articles/{article}", "PUT", {"sortOrder": 20}, operator=2)
check("调整专题稿件顺序", f"topics/{topic}/articles/{article}", "PUT", {"sortOrder": 5}, operator=2)
check("回读专题稿件", f"topics/{topic}/articles", verify=lambda d: len(d) == 1 and d[0]["sort_order"] == 5)
check("批量下架", "publications/batch", "POST", {"ids": [article, article], "action": "OFFLINE"}, verify=lambda d: d == 1)
check("下架状态同步到专题", f"topics/{topic}/articles", verify=lambda d: d[0]["status"] == "OFFLINE")
check("移除专题条目", f"topics/{topic}/articles/{article}", "DELETE", operator=2)
check("草稿逻辑删除", "articles/103", "DELETE", operator=2)
check("逻辑删除后版本接口不可访问", "articles/103/revisions", status=404)
check("已被引用的栏目删除受保护", f"categories/{category}", "DELETE", status=409)
check("给演示编辑分配审核角色", "operators/2/role", "PUT", {"roleId": 3})
check("角色修改立即生效", "operator-permissions", operator=2, verify=lambda d: d == ["review"])
check("业务操作日志可筛选", "audit?module=release",
      verify=lambda d: all(a["module"] == "release" for a in d) and any(a["action"] == "RUN_DUE" for a in d))
check("恢复演示编辑角色", "operators/2/role", "PUT", {"roleId": 2})
outline = check("栏目树包含完整层级路径", "category-outline",
                verify=lambda d: any(c["id"] == 103 and c["path"] == "客户服务 / 使用指南" for c in d))
check("拒绝把栏目移入自身后代", "categories/102/parent", "PUT", {"parentId": 103}, status=409)
check("迁移栏目不改变业务编号", "categories/103/parent", "PUT", {"parentId": 101})
check("回读迁移后的路径与稿件", "categories/103/impact",
      verify=lambda d: d["category"]["path"] == "企业动态 / 使用指南" and len(d["recentArticles"]) == 1)
check("审核员不能创建稿件模板", "templates", status=403, operator=3)
check("模板库返回可用模板", "templates?available=true", operator=2, verify=lambda d: len(d) >= 2)
template = check("创建独立稿件模板", "templates", "POST", {
    "name": "验收公告", "description": "版本对比测试模板", "suggestedTitle": "验收公告首版",
    "body": "第一段\n原有段落\n末段", "categoryId": 101, "enabled": True}, operator=2)
draft = check("模板生成稿件与首版", f"templates/{template}/draft", "POST", {"title": "模板验收稿件"}, operator=2)
draft_input = {"categoryId": 101, "title": "模板验收稿件二版", "body": "第一段\n新增段落\n末段"}
check("修改模板草稿以供版本对比", f"articles/{draft}", "PUT", draft_input, operator=2)
versions = check("模板稿件有两版", f"articles/{draft}/revisions", verify=lambda d: len(d) == 2)
older, newer = versions[1]["id"], versions[0]["id"]
check("行级版本差异能辨认新增和删除", f"articles/{draft}/revision-diff?from={older}&to={newer}",
      verify=lambda d: d["titleChanged"] and d["diff"]["additions"] == 1 and d["diff"]["removals"] == 1)
check("恢复旧内容为新的版本", f"articles/{draft}/revisions/{older}/restore", "POST", operator=2)
check("恢复后保留三版历史", f"articles/{draft}/revisions",
      verify=lambda d: len(d) == 3 and "原有段落" in d[0]["body"])
copied = check("复制稿件生成独立草稿", f"articles/{draft}/duplicate", "POST", {"title": "新稿件副本"}, operator=2,
               verify=lambda d: d != draft)
check("公开内容只接受已发布状态", f"library/articles/{copied}", status=404)
check("读者可以按栏目别名找到稿件",
      "library?word=%E5%85%AC%E5%8F%B8%E6%96%B0%E9%97%BB",
      verify=lambda d: any(a["id"] == 101 for a in d["articles"]["records"]))
check("新稿件发起审核分配", f"articles/{draft}/review", "POST", operator=2)
pending = check("筛选尚未分配的审核工单", "review-queue?mode=unassigned",
                verify=lambda d: any(r["article_id"] == draft for r in d["queue"]["records"]))["queue"]["records"]
assigned_task = next(r["id"] for r in pending if r["article_id"] == draft)
check("无审核权限人员不能领取", f"reviews/{assigned_task}/assignment", "PUT", {}, status=403, operator=2)
check("3号审核员领取审核任务", f"reviews/{assigned_task}/assignment", "PUT", {}, operator=3)
check("我的任务只返回当前经办人", "review-queue?mode=mine", operator=3,
      verify=lambda d: d["queue"]["total"] == 1 and d["queue"]["records"][0]["assignee_id"] == 3)
check("审核员释放任务", f"reviews/{assigned_task}/assignment", "DELETE", operator=3)
check("主管重新分配审核任务", f"reviews/{assigned_task}/assignment", "PUT", {"staffId": 3})
check("审核任务保留领取、释放、分配历史", f"reviews/{assigned_task}/history",
      verify=lambda d: [r["action"] for r in d["assignments"]] == ["ASSIGN", "RELEASE", "CLAIM"])
check("经办人完成审核", f"reviews/{assigned_task}", "PUT", {"decision": "APPROVED"}, operator=3)
check("发布预检指出未通过稿件", "publications/preview-batch", "POST",
      {"ids": [draft, copied], "action": "PUBLISH"},
      verify=lambda d: not d["canRun"] and d["eligible"] == 1 and not d["items"][1]["eligible"])
at2 = datetime.now() + timedelta(days=2)
check("给已通过稿件安排排期", f"publications/{draft}/schedule", "PUT", {"scheduledAt": at2.isoformat()})
check("在月份日历定位计划稿件", "release-calendar?month="+at2.strftime("%Y-%m"),
      verify=lambda d: any(r["article_id"] == draft for r in d["events"]))
check("撤销排期返回已通过状态", f"publications/{draft}/schedule", "DELETE")
check("日历移除已撤销排期", "release-calendar?month="+at2.strftime("%Y-%m"),
      verify=lambda d: all(r["article_id"] != draft for r in d["events"]))
check("撤销排期后可立即发布", "publications/batch", "POST", {"ids": [draft], "action": "PUBLISH"})
check("读者可打开已发布稿件", f"library/articles/{draft}", verify=lambda d: d["id"] == draft)
check("给原专题添加一篇已发布稿件", f"topics/101/articles/{draft}", "PUT", {"sortOrder": 20}, operator=2)
check("拒绝过期的专题排序条目表", "topics/101/order", "PUT", {"articleIds": [draft]}, status=409, operator=2)
check("专题条目批量排序", "topics/101/order", "PUT", {"articleIds": [draft, 101]}, operator=2)
check("读者专题按保存后的顺序显示", "library/topics/101", verify=lambda d: [a["id"] for a in d["items"]] == [draft, 101])
check("下架新增稿件", "publications/batch", "POST", {"ids": [draft], "action": "OFFLINE"})
check("已下架稿件读者详情不可见", f"library/articles/{draft}", status=404)
check("专题预览保留原关系并标示隐藏", "topics/101/preview",
      verify=lambda d: d["all"][0]["id"] == draft and not d["all"][0]["visible"] and len(d["publicItems"]) == 1)
check("审计支持组合条件检索", f"audit-search?module=release&actor=1&target={draft}&action=CANCEL_SCHEDULE",
      verify=lambda d: d["logs"]["total"] == 1 and d["logs"]["records"][0]["action"] == "CANCEL_SCHEDULE")
check("审计日期倒序返回 400", "audit-search?from=2026-12-01&to=2026-11-01", status=400)
check("权限矩阵能核对各角色授权", "role-permission-matrix",
      verify=lambda d: any(r["role_id"] == 3 and r["code"] == "review" and r["granted"] for r in d["entries"]))
check("普通编辑无权导出审计记录", "audit-export", status=403, operator=2)
with urlopen(Request(BASE + f"/api/audit-export?target={draft}&action=CANCEL_SCHEDULE",
                     headers={"X-Demo-Operator":"1"}), timeout=15) as export:
    csv = export.read().decode("utf-8-sig")
    assert export.status == 200 and export.headers.get_content_type() == "text/csv"
    assert len(csv.splitlines()) == 2 and "CANCEL_SCHEDULE" in csv
    records.append({"name":"管理员导出符合条件的 CSV","status":200,"method":"GET","path":"/api/audit-export","response":csv})
    print(f"{len(records):02}  200  管理员导出符合条件的 CSV")


print(f"PASS {len(records)}/{len(records)}")
if len(sys.argv) > 2:
    Path(sys.argv[2]).write_text(json.dumps(records, ensure_ascii=False, indent=2), encoding="utf-8")


