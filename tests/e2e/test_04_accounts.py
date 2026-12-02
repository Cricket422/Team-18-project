"""
Demo section 4: accounts.
  - register, log out and log back in
  - the account page: saved computers, software, wishlist and builds
  - saving a computer from the results to the account, and removing it
  - adding and removing an app
  - deactivating an account, and logging in again to reactivate it
  - unexpected use: a wrong password, and passwords that don't match
"""
import re

from e2e import DEMO_USER, TEST_PASSWORD, BrowserTest, expect, unique


class RegisterAndLogIn(BrowserTest):

    def test_register_log_out_and_log_back_in(self):
        name = unique("E2E user")
        email = name.replace(" ", ".").lower() + "@example.com"
        page = self.register(email, name)
        expect(page.locator("#nav").get_by_role("link", name="Account")).to_be_visible()

        page.goto("/account.html")
        expect(page.locator("#acctName")).to_have_text(name)
        expect(page.locator("#acctEmail")).to_have_text(email)
        expect(page.locator("#ComputersTable")).to_contain_text("No saved computers yet.")

        page.click("#logout-button")
        page.wait_for_url("**/login.html")
        page.goto("/account.html")                              # logged out: sent back to the login page
        page.wait_for_url("**/login.html")

        self.log_in((email, TEST_PASSWORD))
        expect(page.locator("#acctName")).to_have_text(name)

    def test_a_wrong_password_is_refused(self):
        page = self.page
        page.goto("/login.html")
        page.fill("#user-email", DEMO_USER[0])
        page.fill("#PasswordLogin", "not-the-password")
        page.click("#user-login-form button[type=submit]")
        expect(page.locator("#user-login-form [role=status]")).to_have_text("Email or password is incorrect")
        self.assertTrue(page.url.endswith("/login.html"))

    def test_an_unknown_email_gets_the_same_message(self):
        page = self.page
        page.goto("/login.html")
        page.fill("#user-email", "nobody-" + unique("x").replace(" ", "") + "@example.com")
        page.fill("#PasswordLogin", "not-the-password")
        page.click("#user-login-form button[type=submit]")
        expect(page.locator("#user-login-form [role=status]")).to_have_text("Email or password is incorrect")

    def test_registering_with_passwords_that_do_not_match(self):
        page = self.page
        page.goto("/registration.html")
        page.fill("#InputEmail", "mismatch@example.com")
        page.fill("#InputDisplayName", "Mismatch")
        page.fill("#InputPassword", TEST_PASSWORD)
        page.fill("#InputConfirmPassword", TEST_PASSWORD + "x")
        page.click("#register-button")
        expect(page.locator("#registration-message")).to_have_text("Passwords do not match.")


class AccountPage(BrowserTest):

    def test_sams_account_shows_everything_he_has_saved(self):
        page = self.log_in(DEMO_USER)
        expect(page.locator("#acctName")).to_have_text("Sam")
        expect(page.locator("#acctEmail")).to_have_text("sam@example.com")
        expect(page.locator("#ComputersTable")).to_contain_text("Study PC")
        expect(page.locator("#ComputersTable")).to_contain_text("Old work laptop")
        expect(page.locator("#SoftwareTable")).to_contain_text("Microsoft Word")
        expect(page.locator("#WishlistTable")).to_contain_text("Fractal Design Meshify C")
        build = page.locator("#BuildsTable tr", has_text="Gaming PC idea")
        expect(build.locator(".badge").first).to_have_text("works")          # its parts are checked again
        expect(build).to_contain_text("AMD Ryzen 7 7800X3D")

    def test_add_and_remove_an_app(self):
        page = self.log_in(DEMO_USER)
        software = page.locator("#SoftwareTable")
        expect(software).to_contain_text("Microsoft Word")
        expect(software.locator("tr", has_text="Mozilla Firefox")).to_have_count(0)

        page.get_by_role("button", name="+ Add software").click()
        page.fill("#SoftwareName", "Mozilla Firefox")
        page.locator("#addSoftwareModal button[type=submit]").click()
        expect(software.locator("tr", has_text="Mozilla Firefox")).to_have_count(1)

        software.get_by_role("button", name="Remove Mozilla Firefox").click()
        expect(software.locator("tr", has_text="Mozilla Firefox")).to_have_count(0)
        expect(page.locator("#software-list-message")).to_have_text("")

    def test_save_a_computer_from_the_results_then_remove_it(self):
        page = self.register(unique("saver").replace(" ", ".") + "@example.com", "Saver")
        self.open_form("recommend", "by-software")
        self.pick_apps("#sw-apps", "Microsoft Word")
        page.click("#software-form button[value=prebuilt]")
        page.wait_for_url("**/response.html")
        save = page.get_by_role("button", name="Save to My computers").first
        save.click()
        expect(page.get_by_role("button", name="✓ Saved").first).to_be_visible()

        page.goto("/account.html")
        computers = page.locator("#ComputersTable tr")
        expect(computers).to_have_count(1)
        computers.get_by_role("button", name=re.compile("^Remove ")).click()
        expect(page.locator("#ComputersTable")).to_contain_text("No saved computers yet.")


class DeactivateAccount(BrowserTest):

    def test_deactivate_then_log_in_again_to_reactivate(self):
        email = unique("leaver").replace(" ", ".") + "@example.com"
        page = self.register(email, "Leaver")
        page.goto("/account.html")
        page.click("#deactivate-account-btn")
        page.fill("#accountActionPassword", TEST_PASSWORD)
        page.click("#confirmAccountAction")
        page.wait_for_url("**/login.html")

        self.log_in((email, TEST_PASSWORD))
        expect(page.get_by_text("Your account has been successfully reactivated.")).to_be_visible()


class DeleteAccount(BrowserTest):

    def test_delete_an_account_permanently(self):
        email = unique("deleter").replace(" ", ".") + "@example.com"
        page = self.register(email, "Deleter")
        page.goto("/account.html")
        page.click("#delete-account-btn")
        page.fill("#accountActionPassword", TEST_PASSWORD)
        page.click("#confirmAccountAction")
        page.wait_for_url("**/login.html")

        page.fill("#user-email", email)                         # the account is gone for good
        page.fill("#PasswordLogin", TEST_PASSWORD)
        page.click("#user-login-form button[type=submit]")
        expect(page.locator("#user-login-form [role=status]")).to_have_text("Email or password is incorrect")

    def test_a_wrong_password_does_not_delete_the_account(self):
        email = unique("keeper").replace(" ", ".") + "@example.com"
        page = self.register(email, "Keeper")
        page.goto("/account.html")
        page.click("#delete-account-btn")
        page.fill("#accountActionPassword", "not-my-password")
        page.click("#confirmAccountAction")
        expect(page.locator("#accountModalStatus")).not_to_have_text("Processing request...")
        expect(page.locator("#accountModalStatus")).not_to_be_empty()
        self.assertTrue(page.url.endswith("/account.html"))


class SavedBuildsAndWishlist(BrowserTest):
    """Things saved from the PC builder's results show on the account page, and can be removed there."""

    def check_a_build_logged_in(self):
        page = self.register(unique("builder").replace(" ", ".") + "@example.com", "Builder")
        self.open_form("check", "builder")
        self.pick_part("cpu", "9400F", "Intel Core i5 9400F")
        self.pick_part("motherboard", "H310M PRO-VDH", "MSI H310M PRO-VDH PLUS DDR4 Micro ATX")
        page.click("#builder-form button[type=submit]")
        page.wait_for_url("**/response.html")
        expect(page.get_by_text("Here's what we found for your build:")).to_be_visible()
        return page

    def test_save_a_build_then_delete_it_from_the_account_page(self):
        page = self.check_a_build_logged_in()
        name = unique("Office PC")
        page.get_by_label("Build name").fill(name)
        page.get_by_role("button", name="Save this build to my account").click()
        expect(page.get_by_text(f"Saved “{name}”.")).to_be_visible()

        page.goto("/account.html")
        builds = page.locator("#BuildsTable")
        expect(builds).to_contain_text(name)
        expect(builds).to_contain_text("Intel Core i5 9400F")
        builds.get_by_role("button", name="Delete build " + name).click()
        expect(builds).not_to_contain_text(name)

    def test_add_a_part_to_the_wishlist_then_remove_it(self):
        page = self.check_a_build_logged_in()
        cpu_row = page.locator("div.border.bg-white", has_text="CPU: Intel Core i5 9400F")
        cpu_row.get_by_role("button", name="Add to wishlist").click()
        expect(cpu_row.get_by_role("button", name="✓ On wishlist")).to_be_visible()

        page.goto("/account.html")
        wishlist = page.locator("#WishlistTable")
        expect(wishlist).to_contain_text("Intel Core i5 9400F")
        wishlist.get_by_role("button", name="Remove Intel Core i5 9400F from wishlist").click()
        expect(wishlist).not_to_contain_text("Intel Core i5 9400F")
