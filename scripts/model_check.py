"""使用本机模拟服务验证模型协议、脱敏与降级。只在隔离测试库运行。"""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from threading import Thread
import uuid

from acceptance import Client, day


class Provider(BaseHTTPRequestHandler):
    requests = []
    valid = True

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        self.requests.append(body)
        content = {"elements": [], "matchedRuleIds": [15, 15] if self.valid else [999999]}
        result = {"choices": [{"message": {"content": json.dumps(content)}}]}
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(json.dumps(result).encode())


def check():
    scheme = "https" if os.getenv("ACCEPTANCE_TLS") == "1" else "http"
    base = f"{scheme}://127.0.0.1:{os.getenv('TEST_PORT', '18082')}/api"
    owner = Client(base, "operator2")
    other = Client(base, "operator1")
    assert not owner.get("/llm-configs"), "请使用没有已有个人模型配置的隔离测试账号"
    with ThreadingHTTPServer(("127.0.0.1", 0), Provider) as server:
        Thread(target=server.serve_forever, daemon=True).start()
        params = dict(name="本机协议测试", model="fixture", baseUrl=f"http://127.0.0.1:{server.server_port}/v1",
                      apiKey=str(uuid.uuid4()), maxTokens=512, temperature=0.15)
        config = owner.post("/llm-configs", params)
        assert params["apiKey"] not in str(config)
        path = "/llm-configs/" + str(config["id"])
        try:
            other.post(path + "/enable", expected=404)
            owner.post(path + "/enable")
            assert owner.get("/llm-configs/status")["available"]
            draft = owner.post("/contracts", dict(title="模型接口验证", type="PURCHASE", partyId=1, amount=100,
                                                  startDate=day(0), expireDate=day(60),
                                                  elements={"paymentPlan": [{"ratio": 100, "dueDate": day(7)}]},
                                                  content="第一条 上海云帆信息技术有限公司违约金为35％。"))
            cid = draft["contract"]["id"]
            review = owner.review(cid)[0]
            assert review["semanticAvailable"]
            assert [i["ruleId"] for i in review["riskItems"]].count(15) == 1
            assert Provider.requests[0]["max_tokens"] == 512 and Provider.requests[0]["temperature"] == .15
            assert "上海云帆" not in str(Provider.requests)
            Provider.valid = False
            degraded = owner.review(cid, retry=True)[0]
            ids = [i["ruleId"] for i in degraded["riskItems"]]
            assert not degraded["semanticAvailable"] and 1 in ids and 999999 not in ids
            server.shutdown()
            server.server_close()
            offline = owner.review(cid, retry=True)[0]
            assert not offline["semanticAvailable"] and offline["semanticNotice"]
            assert any(i["ruleId"] == 1 for i in offline["riskItems"])
            print("Local model protocol, masking, isolation, validation and offline fallback OK")
        finally:
            owner.post(path + "/disable")
            owner.call("DELETE", path)


if __name__ == "__main__":
    check()
