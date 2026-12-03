"""
Demo section 2: a visitor checks hardware they already own.
  - the PC builder: pick each part, pick an app, check the build, see whether it fits and what it can run
  - a pre-built computer: find your model, open it and see how it does with your apps
  - unexpected use: submitting the form empty
"""
import re

from e2e import BrowserTest, expect

# Lewis's demo build, plus a case so nothing is missing. The parts fit, with one note: an H310 board made before the
# i5-9400F came out needs a BIOS update first, so the verdict is "check the notes".
BUILD = [
    ("cpu", "9400F", "Intel Core i5 9400F"),
    ("motherboard", "H310M PRO-VDH", "MSI H310M PRO-VDH PLUS DDR4 Micro ATX"),
    ("ram", "GAMMIX D10 32GB", "ADATA XPG GAMMIX D10 Black / Silver DDR4-3200 CL16 32GB (2x16GB)"),
    ("gpu", "4060 EVO", "ASUS Dual GeForce RTX 4060 EVO OC Edition 8GB GDDR6"),
    ("psu", "CSK 550W", "Antec CSK Black / Yellow 550W Non-Modular 80+ Bronze Certified ATX"),
    ("case", "Meshify 2 Compact", "Fractal Design Meshify 2 Compact ATX Mid Tower Black"),
    ("cooler", "AP1-V", "APNX AP1-V 76.3 CFM Air 165mm Black"),
    ("storage", "990 Pro 1TB", "Samsung 990 Pro 1TB SSD M.2 PCIe 4.0 NVMe"),
]


class PcBuilder(BrowserTest):

    def check_build(self, apps):
        page = self.open_form("check", "builder")
        for slot, search, name in BUILD:
            self.pick_part(slot, search, name)
        self.pick_apps("#nw-apps", *apps)
        page.click("#builder-form button[type=submit]")
        page.wait_for_url("**/response.html")
        expect(page.get_by_text("Here's what we found for your build:")).to_be_visible()
        return page

    def test_a_complete_build_is_checked_and_shows_what_it_can_run(self):
        page = self.check_build(["Overwatch 2"])
        expect(page.locator("#summary")).to_contain_text("Parts fit together: check the notes")
        expect(page.locator("#summary")).not_to_contain_text("Still needed")
        page.get_by_text("Build checks (").click()
        expect(page.get_by_text("needs a BIOS update first")).to_be_visible()
        for _, _, name in BUILD:
            expect(page.get_by_text(name).first).to_be_visible()
        # The software table, filtered to the app the user picked, with a verdict and an upgrade link
        expect(page.locator("#nw-mine")).to_be_checked()
        row = page.locator("tr", has_text="Overwatch 2")
        expect(row).to_have_count(1)
        expect(row).to_contain_text("Meets")
        expect(row.get_by_role("button", name="How to upgrade")).to_be_visible()
        # One app: no "installed together" storage total
        expect(page.get_by_text("Installed together")).to_have_count(0)

    def test_the_storage_total_counts_only_the_picked_apps(self):
        page = self.check_build(["Overwatch 2", "Baldur's Gate 3"])
        # 50 GB + 150 GB from the catalogue, against the build's 1 TB drive
        expect(page.get_by_text("these apps need at least 200 GB, plus room for the operating system; "
                                "the build has 1000 GB.")).to_be_visible()
        page.locator("#nw-mine").uncheck()                     # showing every app: no total
        expect(page.get_by_text("Installed together")).to_have_count(0)

    def test_the_results_show_no_stray_text(self):
        page = self.check_build(["Overwatch 2"])
        expect(page.locator("tr", has_text="Overwatch 2")).to_be_visible()
        self.assertNotIn("null", page.locator("main, body").first.inner_text().split())

    def test_how_to_upgrade_opens_the_upgrades_for_an_app(self):
        page = self.check_build(["Overwatch 2"])
        page.locator("tr", has_text="Overwatch 2").get_by_role("button", name="How to upgrade").click()
        expect(page.get_by_role("heading", name="Upgrades for Overwatch 2")).to_be_visible()
        expect(page.get_by_text("This build already meets Overwatch 2's minimum spec: no upgrade needed.")).to_be_visible()
        page.get_by_label("Aim for").select_option(label="to run it well (recommended)")
        # Overwatch 2 lists no recommended CPU, so the panel says so rather than claiming the recommended spec is
        # met, which would contradict the "Meets minimum" beside it
        expect(page.get_by_text("This build meets everything Overwatch 2 recommends. It doesn't list a recommended "
                                "CPU, so that is checked against the minimum")).to_be_visible()
        expect(page.get_by_text("already meets Overwatch 2's recommended spec")).to_have_count(0)

    def test_switching_to_linux_rechecks_the_apps(self):
        page = self.check_build(["Overwatch 2"])
        expect(page.locator("tr", has_text="Overwatch 2")).to_contain_text("Meets")
        page.get_by_label("Operating system").select_option("Linux")
        expect(page.locator("tr", has_text="Overwatch 2")).to_contain_text("Not available on this OS")

    def test_saving_without_logging_in_asks_the_visitor_to_log_in(self):
        page = self.open_form("check", "builder")
        self.pick_part("cpu", "9400F", "Intel Core i5 9400F")
        page.click("#builder-form button[type=submit]")
        page.wait_for_url("**/response.html")
        page.locator("div.border.bg-white", has_text="CPU: Intel Core i5 9400F") \
            .get_by_role("button", name="Add to wishlist").click()
        expect(page.get_by_text("Log in to save things to your account.")).to_be_visible()
        page.get_by_role("button", name="Save this build to my account").click()
        expect(page.get_by_text("Log in to save things to your account.").first).to_be_visible()
        expect(page.get_by_role("link", name="Go to login").first).to_have_attribute("href", re.compile("login"))

    def test_a_part_that_does_not_fit_is_not_offered(self):
        page = self.open_form("check", "builder")
        self.pick_part("cpu", "9400F", "Intel Core i5 9400F")
        page.fill("#nw-motherboard input", "B650")              # AM5 boards don't take an Intel CPU
        expect(page.locator("#nw-motherboard .form-text")).to_have_text("No matches.")

    def test_checking_with_no_parts_asks_for_one(self):
        page = self.open_form("check", "builder")
        page.click("#builder-form button[type=submit]")
        expect(page.locator("#nw-msg")).to_have_text("Choose at least one part for your build.")
        self.assertTrue(page.url.endswith("/hardware-form.html"))


class PreBuiltComputer(BrowserTest):

    def test_find_my_computer_and_see_how_it_does_with_my_apps(self):
        page = self.open_form("check", "own-prebuilt")
        page.locator("input[name=obrand][value=HP]").check()
        self.pick_apps("#own-apps", "Microsoft Word")
        page.click("#own-form button[type=submit]")
        page.wait_for_url("**/response.html")
        first = page.locator("table tbody tr:visible").first
        expect(first).to_contain_text("HP")
        first.click()
        expect(page.get_by_text("Your apps")).to_be_visible()
        expect(page.get_by_text("Microsoft Word:")).to_be_visible()
