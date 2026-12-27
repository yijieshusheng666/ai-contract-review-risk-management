"""使用本地隔离测试服务。需先运行 acceptance.py。"""
import os
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

base = "http://127.0.0.1:15173"
out = Path(".screenshots/acceptance")
out.mkdir(parents=True, exist_ok=True)


def check(browser, width, username, routes):
    page = browser.new_page(viewport={"width": width, "height": 768})
    page.set_default_timeout(8000)
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.on("response", lambda r: errors.append((r.status, r.url)) if r.status >= 400 else None)
    page.goto(base + "/login")
    page.fill("#username", username)
    page.fill("#password", "123456")
    page.get_by_role("button", name="登录系统", exact=True).click()
    page.wait_for_selector(".app-shell")
    for route in routes:
        page.goto(base + route)
        page.wait_for_load_state("networkidle")
        assert page.url == base + route, page.url
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), (route, width)
        assert not page.locator(".error-box:visible").count(), (route, page.locator(".error-box").all_text_contents())
        name = (route.strip("/").replace("/", "-") or "home")
        page.screenshot(path=out / f"{username}-{width}-{name}.png")
        if route == "/contracts" and username == "operator1":
            export = page.get_by_role("button", name="导出 CSV")
            export.click()
            password = page.get_by_label("操作密码")
            expect(password).to_be_focused()
            page.keyboard.press("Escape")
            expect(export).to_be_focused()
            page.fill("#filter-contractNo", "NO_SUCH_CONTRACT")
            page.press("#filter-contractNo", "Enter")
            expect(page.get_by_text("未查询到符合条件的合同")).to_be_visible()
            expect(export).to_be_disabled()
            page.get_by_role("button", name="重置").click()
            expect(export).to_be_enabled()
        if route == "/contracts/new":
            expect(page.get_by_label("相对方").locator("option")).to_have_count(5)
            page.locator(".draft-layout select").first.select_option("1")
            expect(page.locator(".draft-layout select").nth(1)).to_have_value("PURCHASE")
            page.get_by_label("相对方").select_option("1")
            expect(page.locator(".doc-view")).to_contain_text("上海云帆")
    if username == "depthead_sales" and os.getenv("APPROVAL_SAMPLE"):
        page.goto(base + "/contracts/" + os.environ["APPROVAL_SAMPLE"] + "?tab=approval")
        page.get_by_role("button", name="审批通过", exact=True).click()
        note = page.get_by_role("dialog").locator("textarea")
        expect(note).to_be_focused()
        note.fill("核对条款和金额")
        page.screenshot(path=out / "mobile-approval.png")
        page.keyboard.press("Escape")
        expect(page.get_by_role("dialog")).to_have_count(0)
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    if username == "operator1" and width == 1366:
        page.goto(base + "/contracts?status=ARCHIVED")
        page.locator(".contract-table tbody a").first.click()
        page.get_by_role("button", name="合同详情", exact=True).click()
        page.wait_for_selector(".tabs")
        expect(page.get_by_role("button", name="编辑草稿")).to_have_count(0)
        page.get_by_role("button", name="审批流转").click()
        page.get_by_label("审批轮次").select_option("1")
        expect(page.get_by_text("需补充交付条款", exact=True)).to_be_visible()
        page.get_by_role("button", name="用印签署").click()
        expect(page.get_by_role("button", name="上传附件")).to_have_count(0)
        page.get_by_role("button", name="AI 审查与风险项复核").click()
        expect(page.get_by_text("下载审查报告")).to_be_visible()
    print(username, width, len(routes), errors)
    page.close()
    assert not errors, errors


if __name__ == "__main__":
    with sync_playwright() as pw:
        b = pw.chromium.launch(channel=os.getenv("BROWSER_CHANNEL", "chrome"))
        check(b, 1366, "operator1", ["/", "/contracts", "/contracts/new", "/templates", "/chat", "/performance", "/reports", "/messages", "/model-settings"])
        check(b, 390, "operator1", ["/", "/contracts", "/contracts/new"])
        check(b, 390, "depthead_sales", ["/", "/contracts"])
        check(b, 1366, "legal1", ["/", "/legal", "/admin"])
        check(b, 1366, "admin", ["/", "/admin", "/performance"])
        b.close()
