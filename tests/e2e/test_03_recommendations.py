"""
Demo section 3: a visitor asks what to buy.
  - by software: pre-built computers that run the apps, with shop links
  - by software: a PC to build, part by part
  - by attributes: pre-built computers matching a description
  - unexpected use: no apps picked, and apps no single computer can run
"""
from e2e import BrowserTest, expect


class BySoftware(BrowserTest):

    def ask(self, button, *apps):
        page = self.open_form("recommend", "by-software")
        self.pick_apps("#sw-apps", *apps)
        page.click(f"#software-form button[value={button}]")
        page.wait_for_url("**/response.html")
        return page

    def test_pre_built_computers_that_run_my_apps(self):
        page = self.ask("prebuilt", "Microsoft Word", "Blender")
        expect(page.get_by_text("Pre-built computers that can run: Microsoft Word, Blender")).to_be_visible()
        expect(page.get_by_text("10 computers found")).to_be_visible()
        expect(page.get_by_text("Recommended system", exact=False).first).to_be_visible()
        expect(page.get_by_text("Microsoft Word:").first).to_be_visible()
        expect(page.get_by_text("Blender:").first).to_be_visible()
        for shop in ["Currys", "Amazon UK", "eBay UK"]:
            expect(page.get_by_role("link", name=shop).first).to_be_visible()

    def test_a_pc_to_build_for_my_apps(self):
        page = self.ask("build", "Blender")
        expect(page.get_by_text("A PC to build for: Blender")).to_be_visible()
        expect(page.get_by_text("builds suggested")).to_be_visible()
        first = page.locator("table").first
        for part in ["CPU", "GPU", "Motherboard", "RAM", "Storage", "Power supply"]:
            expect(first.locator("td", has_text=part).first).to_be_visible()

    def test_apps_no_computer_can_run_together(self):
        page = self.ask("prebuilt", "Final Cut Pro", "Overwatch 2")     # macOS only + Windows only
        expect(page.get_by_text("0 computers found")).to_be_visible()
        expect(page.get_by_text("No pre-built computer runs all of those apps.")).to_be_visible()

    def test_asking_without_picking_an_app(self):
        page = self.open_form("recommend", "by-software")
        page.click("#software-form button[value=prebuilt]")
        expect(page.locator("#sw-msg")).to_have_text("Pick at least one app first.")
        self.assertTrue(page.url.endswith("/hardware-form.html"))


class ByAttributes(BrowserTest):

    def test_laptops_with_at_least_16_gb(self):
        page = self.open_form("recommend", "by-attributes")
        page.locator("input[name=ff][value=laptop]").check()
        page.select_option("#pb-ram", "16")
        page.click("#prebuilt-form button[type=submit]")
        page.wait_for_url("**/response.html")
        rows = page.locator("table tbody tr:visible")
        expect(rows.first).to_be_visible()
        self.assertGreater(rows.count(), 0)
