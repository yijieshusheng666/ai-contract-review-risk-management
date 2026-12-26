"""隔离库专用。使用初始化演示角色，新增测试合同和附件，触发一次全库预警扫描。"""
from datetime import date, timedelta
import argparse
import os
import time
import uuid

import requests


def day(offset):
    return (date.today() + timedelta(days=offset)).isoformat()


class Client:
    def __init__(self, url, username):
        self.url = url
        self.session = requests.Session()
        data = self.call("POST", "/auth/login", {"username": username, "password": "123456"})
        self.session.headers["Authorization"] = "Bearer " + data["accessToken"]
        self.uid = data["user"]["id"] if "id" in data["user"] else data["user"]["userId"]

    def call(self, method, path, body=None, expected=200, key=None, **kwargs):
        resp = self.session.request(method, self.url + path, json=body, timeout=25,
                                    headers={"Idempotency-Key": key or str(uuid.uuid4())}, **kwargs)
        assert resp.status_code == expected, (method, path, resp.status_code, resp.text[:300])
        result = resp.json()
        if expected == 200:
            assert result["code"] == 0, result["message"]
        return result["data"]

    def get(self, path, **kwargs):
        return self.call("GET", path, **kwargs)

    def post(self, path, body=None, **kwargs):
        return self.call("POST", path, body, **kwargs)

    def put(self, path, body, **kwargs):
        return self.call("PUT", path, body, **kwargs)

    def review(self, cid, retry=False):
        t0 = time.monotonic()
        self.post(f"/reviews/{cid}/start" if retry else f"/contracts/{cid}/submit")
        while time.monotonic() - t0 < 90:
            data = self.get(f"/reviews/{cid}")
            if data["status"] == "SUCCESS":
                return data, time.monotonic() - t0
            assert data["status"] in ("PENDING", "RUNNING"), data.get("errorMsg")
            time.sleep(.15)
        raise AssertionError("预审超时")


def check(port):
    scheme = "https" if os.getenv("ACCEPTANCE_TLS") == "1" else "http"
    url = f"{scheme}://127.0.0.1:{port}/api"
    op, other, head, legal, director, admin, finance = [
        Client(url, name) for name in ("operator1", "operator2", "depthead_sales", "legal1",
                                       "legal_head", "admin", "finance")]
    parties = op.get("/contracts/parties")
    assert any(p["blacklisted"] for p in parties)
    plan = {"paymentPlan": [{"ratio": 100, "dueDate": day(30)}],
            "deliveryPlan": [{"batch": "首批", "dueDate": day(7)}],
            "acceptancePlan": [{"standard": "验收单", "dueDate": day(1)}],
            "extra": {"标的": "服务器", "付款方式": "转账", "保密期限": "两年", "逾期违约金比例": "1",
                      "违约金上限比例": "10", "争议解决方式": "诉讼"}}
    draft = dict(title="验收采购合同", type="PURCHASE", templateId=1, partyId=1, amount=800000,
                 startDate=day(0), expireDate=day(60), elements=plan)
    key = str(uuid.uuid4())
    template = op.post("/contracts", draft, key=key)
    assert "{{" not in template["content"] and "800000" in template["content"]
    assert template["partyName"] in template["content"] and "服务器" in template["content"]
    assert op.post("/contracts", draft, key=key)["contract"]["id"] == template["contract"]["id"]
    assert other.post("/contracts", draft, key=key)["contract"]["ownerId"] == other.uid
    print("AC-01 OK, idempotency OK")
    provisions = legal.get("/legal/provisions?keyword=违约")
    assert provisions
    cited = legal.get(f"/legal/provisions/{provisions[0]['id']}/citation")
    assert cited["articleNo"] == provisions[0]["articleNo"] and cited["notices"]
    sources = legal.get("/legal/sources?onlyValid=true")
    assert sources and legal.get("/legal/sources/" + str(sources[0]["id"]))["name"] == sources[0]["name"]
    official = director.get("/legal/official-templates?category=SALES")[0]
    assert director.get(f"/legal/official-templates/{official['id']}")["name"] == official["name"]
    new_template = {"name": "版本验收" + uuid.uuid4().hex, "category": "SALES",
                    "content": "第一条 标的 {{标的}}", "officialTemplateId": official["id"]}
    op.post("/templates", new_template, expected=403)
    first = director.post("/templates", new_template)
    tpath = f"/templates/{first['id']}"
    second = director.post(tpath + "/versions", {"content": "第二版 {{标的}}"})
    assert second["version"] == 2 and second["officialTemplateId"] == official["id"]
    assert op.get(tpath)["status"] == "DISABLED" and op.get(tpath)["content"] == first["content"]
    tpath = f"/templates/{second['id']}"
    director.put(tpath, {"officialTemplateId": 0, "status": "DISABLED"})
    cleared = op.get(tpath)
    assert cleared["officialTemplateId"] is None and cleared["officialName"] is None and cleared["baselineFlag"] == 0
    print("Legal search, citation, template history and unlinking OK")
    invalid = op.post("/contracts", dict(draft, amount=None))["contract"]["id"]
    issues = op.post(f"/contracts/{invalid}/submit", expected=400)
    assert any(i["field"] == "amount" for i in issues)
    assert op.get(f"/contracts/{invalid}")["contract"]["status"] == "DRAFT"
    print("AC-02 OK")
    text = "\n".join(f"第{i}条 " + ("违约责任：违约金为合同总额的35%。" if i == 4 else "约定交付材料。")
                     for i in range(1, 21))
    draft = dict(draft, templateId=None, content=text)
    cid = op.post("/contracts", draft)["contract"]["id"]
    path = f"/contracts/{cid}"
    compare = "/legal" + path + "/baseline-compare"
    other.post(compare, expected=403)
    first_diff = op.post(compare)
    repeated = op.post(compare)
    stored = op.get(compare)
    assert first_diff["total"] == repeated["total"] == len(stored["items"]) > 0
    assert sum(stored[k] for k in ("lowCount", "mediumCount", "highCount")) == stored["total"]
    assert {i["id"] for i in repeated["items"]} == {i["id"] for i in stored["items"]}
    print("Versioned baseline comparison OK")
    runs = [op.review(cid, retry=i > 0)[0] for i in range(3)]
    for review in runs:
        assert review["clauseCount"] == 20
        assert [c["clauseNo"] for c in review["clauses"]] == [f"第{i}条" for i in range(1, 21)]
        assert any(i["ruleId"] == 1 and i["riskLevel"] == "HIGH" and i["clauseNo"] == "第4条"
                   for i in review["riskItems"])
        assert not review["semanticAvailable"] and "规则" in review["semanticNotice"]
    def levels(r):
        return [(i["ruleId"], i["riskLevel"], i["clauseNo"]) for i in r["riskItems"]]
    assert levels(runs[0]) == levels(runs[1]) == levels(runs[2])
    print("AC-03/04/05/15 OK")

    def submit_review(review):
        for item in review["riskItems"]:
            risk_path = "/risk-items/" + str(item["id"])
            if item["riskLevel"] == "HIGH":
                legal.put(risk_path, {"reviewResult": "REJECTED"}, expected=400)
                legal.put(risk_path, {"reviewResult": "REJECTED", "rejectReason": "复核留痕"})
            else:
                legal.put(risk_path, {"reviewResult": "ACCEPTED"})
        reviewed = legal.get(f"/reviews/{cid}")
        stats = reviewed["stats"]
        assert stats["reviewed"] == stats["total"] and stats["rejected"] > 0
        assert abs(stats["adoptionRate"] - stats["accepted"] / stats["reviewed"]) < 1e-6
        assert any(r["rejectReason"] == "复核留痕" for r in reviewed["riskItems"])
        legal.post(path + "/review-pass", {}, expected=403)
        director.post(path + "/review-pass", {"riskAcceptNote": "主管确认，供流程验收"})
        nodes = op.get(path + "/approval")["nodes"]
        assert [n["approverRole"] for n in nodes] == ["DEPT_HEAD", "LEGAL_REVIEWER", "LEGAL_DIRECTOR"]
        head.post(path + "/approve", {"comment": "部门通过"})

    submit_review(runs[2])
    print("AC-06/07 OK")
    other.get(path, expected=403)
    other.get(path + "/approval", expected=403)
    logs = admin.get(f"/audit-logs?action=ACCESS_DENIED&userId={other.uid}")
    assert any(row["targetId"] == cid for row in logs["list"])
    print("AC-11 OK")
    legal.post(path + "/reject", {"comment": "需补充交付条款"})
    assert op.get(path)["contract"]["status"] == "DRAFT"
    assert op.get(path + "/approval")["nodes"][1]["comment"] == "需补充交付条款"
    assert "SUBMIT" not in op.get(path)["allowedActions"]
    op.post(path + "/submit", expected=409)
    edited = op.put(path, dict(draft, content=text + "\n交付明细另附。"))
    assert edited["contract"]["currentVersion"] == 2 and edited["versions"][0]["frozen"] == 1
    print("AC-08 OK")
    submit_review(op.review(cid)[0])
    legal.post(path + "/approve", {"comment": "已核实"})
    director.post(path + "/approve", {"comment": "通过"})
    assert op.get(path)["contract"]["status"] == "SIGNING"
    assert len(op.get(f"/reviews/{cid}?versionNo=1")["clauses"]) == 20
    op.post(path + "/seal", {"sealType": "公章", "sealCount": 2, "operationPassword": "123456"})
    files = {"file": ("signed.txt", b"acceptance signed copy", "text/plain")}
    att = op.post(path + "/attachments", files=files)
    op.post(path + "/sign", {"signDate": day(0)}, expected=400)
    op.post(path + "/sign", {"signDate": day(0), "attachmentId": att["id"]})
    nodes = finance.get(path + "/performance")
    assert {n["nodeType"]: n["dueDate"] for n in nodes} == {
        "PAYMENT": day(30), "DELIVERY": day(7), "ACCEPTANCE": day(1), "EXPIRY": day(60)}
    print("AC-09 OK")
    admin.post("/alerts/scan")
    admin.post("/alerts/scan")
    alerts = admin.get(f"/alerts?contractId={cid}&size=200")["list"]
    delivered = [(a["level"], a["receiverId"]) for a in alerts if a["channel"] == "INNER" and a["status"] == "SENT"]
    assert sorted(level for level, uid in delivered if uid == op.uid) == [1, 2, 3], delivered
    assert (2, head.uid) in delivered and (3, legal.uid) in delivered
    assert len(delivered) == len(set(delivered))
    print("AC-10 OK, inner deliveries", len(delivered))
    op.post(path + "/archive", expected=409)
    for node in nodes:
        finance.put("/performance/" + str(node["id"]), {"status": "FINISHED", "finishNote": "验收通过"})
    assert op.post(path + "/archive")["contract"]["status"] == "ARCHIVED"
    op.put(path, draft, expected=409)
    op.post(path + "/attachments", files=files, expected=409)
    finance.put("/performance/" + str(nodes[0]["id"]), {"status": "FINISHED"}, expected=409)
    assert op.session.get(url + "/attachments/" + str(att["id"]), timeout=10).content == b"acceptance signed copy"
    assert op.session.get(url + f"/reviews/{cid}/report", timeout=10).ok
    history = op.get(path + "/approval/history")
    assert len(history) == 2 and history[1]["nodes"][1]["comment"] == "需补充交付条款"
    supplement = {"changeType": "SUPPLEMENT", "title": "归档补录", "content": "追加说明"}
    op.post(path + "/changes", dict(supplement, amount=500), expected=409)
    after = op.post(path + "/changes", supplement)
    assert after["contract"]["status"] == "ARCHIVED" and after["contract"]["amount"] == 800000
    assert op.get(path + "/changes")[0]["content"] == supplement["content"]
    print("AC-12 OK, contract", cid, "attachment", att["id"])
    chat = op.post("/chat/analyze", files={"file": ("review.txt", text.encode("utf8"), "text/plain")})
    assert any(m["msgType"] == "ANALYSIS" for m in chat["messages"])
    assert op.get("/chat/sessions/" + str(chat["session"]["id"]))["messages"] == chat["messages"]
    summary = op.get("/reports/summary?year=" + str(date.today().year))
    assert summary["totalContracts"] == sum(row["count"] for row in summary["monthlySignAmount"])
    assert op.get("/reports/summary?year=1990")["totalContracts"] == 0
    print("Report, attachment download and chat analysis OK")
    times = []
    for i in range(10):
        sample = op.post("/contracts", dict(draft, title=f"连续预审样本 {i+1}"))
        times.append(op.review(sample["contract"]["id"])[1])
    assert max(times) <= 90
    print("AC-14 OK, seconds", [round(t, 3) for t in times])


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=18082)
    check(parser.parse_args().port)
