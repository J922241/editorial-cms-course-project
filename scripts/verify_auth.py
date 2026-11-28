"""Verify account registration, session authorization, and public access on a clean instance."""
from http.cookiejar import CookieJar
from json import dumps, loads
from pathlib import Path
from sys import argv
from urllib.error import HTTPError
from urllib.request import HTTPCookieProcessor, Request, build_opener
from uuid import uuid4

base = argv[1] if len(argv) > 1 else "http://127.0.0.1:18082"
opener = build_opener(HTTPCookieProcessor(CookieJar()))
other = build_opener(HTTPCookieProcessor(CookieJar()))
password = "Audit-test-2026"
username = "verify-" + uuid4().hex[:12]
registration = {"username": username, "displayName": "验收编辑", "password":password, "roleId":1}
records = []

def run(label, route, status=200, body=None, headers=None, test=lambda _:True, client=opener):
    parameters = dict(headers or {})
    if body is not None:
        parameters["Content-Type"] = "application/json"
    request = Request(base+"/api/"+route,headers=parameters,
                      data=dumps(body).encode() if body is not None else None)
    try:
        response = client.open(request,timeout=15)
    except HTTPError as error:
        response = error
    data = loads(response.read())
    assert response.status == status and test(data.get("data")), (label,status,response.status,data)
    records.append({"case":label,"path":route,"http":response.status,"response":data})
    print(f"PASS {response.status} {label}")

run("匿名会话","auth/session",test=lambda x:not x["demo"] and not x["authenticated"])
run("匿名访问运营接口","articles",401)
run("默认模式拒绝演示身份请求头","articles",401,headers={"X-Demo-Operator":"1"})
run("匿名读者可访问公开内容","library",test=lambda x:x["articles"]["total"]>=1)
run("拒绝短密码","auth/register",400,{**registration,"password":"short"})
run("自助注册编辑账号","auth/register",body=registration,test=lambda x:x>=1000)
run("同名账号返回冲突","auth/register",409,{**registration,"username":username.upper()})
run("拒绝错误密码","auth/login",401,{"username":username,"password":"Wrong-test-2026"})
run("正确密码建立会话","auth/login",body={"username":username,"password":password},
    test=lambda x:x["authenticated"] and x["permissions"] and "admin" not in x["permissions"])
run("会话能访问稿件列表","articles",test=lambda x:x["total"]>=4)
run("尝试以主管请求头调用栏目写接口","categories",403,{"name":"不允许","sortOrder":10},headers={"X-Demo-Operator":"1"})
run("会话能写入本人权限内的稿件","articles",body={"categoryId":101,"title":username,"body":"验证真实会话写入"},test=lambda x:x>0)
run("其他浏览器会话仍未登录","auth/session",test=lambda x:not x["authenticated"],client=other)
run("退出清除会话","auth/logout",body={})
run("退出后禁止访问运营接口","articles",401)
if len(argv)>2:
    Path(argv[2]).write_text(dumps(records,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
print(f"PASS {len(records)}/{len(records)}")

