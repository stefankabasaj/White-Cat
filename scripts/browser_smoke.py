"""Real browser smoke test against a disposable local Compose stack."""
import re
from pathlib import Path
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright

BASE = "http://localhost:3000"


def main():
    suffix = uuid4().hex[:10]
    email = f"browser-{suffix}@example.test"
    password = "browser-smoke-password-2026"
    company = f"Browser client {suffix}"

    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        context = browser.new_context(viewport={"width": 1280, "height": 900})
        page = context.new_page()
        try:
            page.goto(f"{BASE}/register")
            page.get_by_label("Your name").fill("Browser Tester")
            page.get_by_label("Work email").fill(email)
            page.get_by_label("Password").fill(password)
            page.get_by_label("Organization name").fill(f"Browser Workspace {suffix}")
            page.get_by_role("button", name="Create organization").click()
            page.wait_for_url(re.compile(r"/dashboard$"))
            expect(page.get_by_role("heading", name="Overview")).to_be_visible()
            expect(page.get_by_text("No records yet")).to_be_visible()

            page.get_by_role("link", name="Companies", exact=True).click()
            page.get_by_role("button", name="New company").first.click()
            sheet = page.get_by_role("dialog", name="New company")
            sheet.get_by_label("Name", exact=False).fill(company)
            sheet.get_by_role("button", name="Create company").click()
            expect(page.get_by_role("row").filter(has_text=company)).to_be_visible()

            page.reload()
            expect(page.get_by_role("row").filter(has_text=company)).to_be_visible(timeout=15000)
            page.get_by_role("row").filter(has_text=company).click()
            page.get_by_role("dialog", name="Edit company").get_by_role("button", name="Delete").click()
            confirmation = page.get_by_role("dialog", name="Delete company?")
            confirmation.get_by_role("button", name="Delete").click()
            expect(page.get_by_role("row").filter(has_text=company)).to_have_count(0)

            page.set_viewport_size({"width": 390, "height": 844})
            page.get_by_role("button", name="Open navigation").click()
            drawer = page.get_by_role("dialog", name="Navigation")
            expect(drawer).to_be_visible()
            page.keyboard.press("Escape")
            expect(drawer).not_to_be_visible()
            page.get_by_role("button", name="Open navigation").click()
            drawer.get_by_role("link", name="Overview").click()
            expect(page.get_by_role("heading", name="Overview")).to_be_visible()
            expect(drawer).not_to_be_visible()

            page.get_by_role("button", name="Account menu").click()
            page.get_by_role("menuitem", name="Sign out").click()
            page.wait_for_url(re.compile(r"/login$"))
            page.get_by_label("Email").fill(email)
            page.get_by_label("Password").fill(password)
            page.get_by_role("button", name="Sign in").click()
            page.wait_for_url(re.compile(r"/dashboard$"))
            expect(page.get_by_role("heading", name="Overview")).to_be_visible()
        except Exception:
            Path("test-results").mkdir(exist_ok=True)
            page.screenshot(path="test-results/browser-failure.png", full_page=True)
            raise
        finally:
            context.close()
            browser.close()


if __name__ == "__main__":
    main()
