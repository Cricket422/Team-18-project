"""
Every page of the website opens without script errors or server errors, for a visitor, a user and an admin.
(Demo: every screen shown in the video.)
"""
from pathlib import Path

from e2e import BASE, BROWSER, DEMO_ADMIN, DEMO_USER, BrowserTest, expect, navigation_abort

PAGES = sorted(p.name for p in (Path(__file__).resolve().parents[2] / "website").glob("*.html"))


class EveryPage(BrowserTest):

    def open_every_page(self):
        for name in PAGES:
            with self.subTest(page=name):
                self.page.goto("/" + name)
                expect(self.page.locator("footer")).to_contain_text("Group 18")   # drawn by the shared script
                self.page.wait_for_timeout(700)    # let the page's own requests finish (and any errors show)

    def test_as_a_visitor(self):
        self.open_every_page()

    def test_as_a_user(self):
        self.log_in(DEMO_USER)
        self.open_every_page()

    def test_as_an_admin(self):
        self.log_in(DEMO_ADMIN)
        self.open_every_page()

    def test_the_header_links_lead_to_the_main_pages(self):
        self.page.goto("/index.html")
        for link, address in [("Hardware Form", "hardware-form.html"), ("Feedback", "feedback.html"),
                              ("Register", "registration.html"), ("Login", "login.html")]:
            with self.subTest(link=link):
                self.page.locator("#nav").get_by_role("link", name=link, exact=True).click()
                self.page.wait_for_url("**/" + address)
                self.page.go_back()

    def test_the_footer_links_to_the_privacy_policy(self):
        self.page.goto("/index.html")
        self.page.locator("footer").get_by_role("link", name="Privacy Policy").click()
        self.page.wait_for_url("**/information.html")
        expect(self.page.get_by_role("heading", name="Privacy Policy")).to_be_visible()
        expect(self.page.get_by_role("heading", name="Terms of Service")).to_be_visible()


class OnAPhone(BrowserTest):
    """The same pages on a phone-sized screen (an iPhone 13's size; touch and the phone's browser name too, except
    in Firefox, which can't pretend to be a phone)."""

    def new_page(self):
        device = dict(self.playwright.devices["iPhone 13"])
        device.pop("default_browser_type", None)
        if BROWSER == "firefox":
            device = {"viewport": device["viewport"]}
        context = self.browser.new_context(**device, base_url=BASE)
        page = context.new_page()
        page.problems = []
        page.on("pageerror", lambda e: None if navigation_abort(e) else
                page.problems.append(f"script error on {page.url}: {e}"))
        self.addCleanup(context.close)
        self.addCleanup(self.check_no_problems, page)
        return page

    def test_every_page_opens_on_a_phone_without_scrolling_sideways(self):
        for name in PAGES:
            with self.subTest(page=name):
                self.page.goto("/" + name)
                expect(self.page.locator("footer")).to_contain_text("Group 18")
                self.page.wait_for_timeout(500)
                wider = self.page.evaluate("document.documentElement.scrollWidth - document.documentElement.clientWidth")
                self.assertLessEqual(wider, 0, f"{name} is {wider}px wider than the screen")

    def test_the_menu_button_opens_the_header_links(self):
        self.page.goto("/index.html")
        feedback = self.page.locator("#nav").get_by_role("link", name="Feedback", exact=True)
        expect(feedback).to_be_hidden()                          # folded away on a small screen
        self.page.get_by_role("button", name="Toggle navigation").click()
        expect(feedback).to_be_visible()
        feedback.click()
        self.page.wait_for_url("**/feedback.html")
