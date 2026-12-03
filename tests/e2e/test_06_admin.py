"""
Demo section 6: the admin area.
  - managing users: paging through the list, and changing a user's role (and back)
  - adding a computer to the catalogue: save a draft, approve it for the next export
  - every admin action shows in the audit log
  - unexpected use: an ordinary user opening the admin pages
"""
from e2e import DEMO_ADMIN, DEMO_USER, TEST_PASSWORD, BrowserTest, expect, unique

ADMIN_PAGES = ["admin-index.html", "admin-users.html", "admin-feedback.html", "admin-audit.html",
               "admin-hard-software.html", "hardware-submissions.html", "add-hardware-form.html",
               "software-submissions.html", "add-software-form.html"]

# A complete laptop entry, as the admin would type it into add-hardware-form.html (field name -> value)
LAPTOP = {
    "brand": "Dell", "year": "2018", "formFactor": "laptop", "os": "Windows", "windowsEdition": "Pro",
    "osVersionMax": "11", "cpuComponentId": "cpu-i5-8350u", "boostGhz": "3.6", "ramGb": "16", "storageGb": "256",
    "storageType": "NVMe SSD", "source": "https://www.dell.com/support/manuals/latitude-7490",
    "upgrades.ram": "2", "upgrades.ramMaxGb": "32", "upgrades.storage": "M2", "upgrades.gpu": "N", "upgrades.cpu": "N",
    "features.displayIn": "14", "features.batteryWh": "60", "features.batteryClaimedHours": "12",
    "features.wifi": "Wi-Fi 5", "features.bluetooth": "4.2", "features.confidence": "high",
    "features.ports.usbC": "1", "features.ports.thunderbolt": "1", "features.ports.usbA": "3",
    "features.ports.hdmi": "1", "features.ports.displayPort": "0", "features.ports.ethernet": "1",
    "features.ports.sdCard": "1", "features.ports.headphone": "1",
    "features.sources": "https://www.notebookcheck.net/latitude-7490-review",
}


class AccessControl(BrowserTest):

    def test_an_ordinary_user_is_kept_out_of_the_admin_pages(self):
        page = self.log_in(DEMO_USER)
        for name in ADMIN_PAGES:
            with self.subTest(page=name):
                page.goto("/" + name)
                expect(page.get_by_text("An administrator account is required.")).to_be_visible()
                expect(page.locator("#admin-panel")).to_be_hidden()

    def test_a_visitor_is_sent_to_the_login_page(self):
        self.page.goto("/admin-users.html")
        self.page.wait_for_url("**/login.html")


class ManageUsers(BrowserTest):

    def new_user(self):
        """Register a throwaway account in its own browser profile; returns (email, user id)."""
        other = self.new_page()
        email = unique("member").replace(" ", ".") + "@example.com"
        self.register(email, "Member", page=other)
        return email, self.api(other, "GET", "/api/me")["userId"]

    def test_page_through_the_users(self):
        for _ in range(2):                                      # make sure there's more than one page of 4
            self.new_user()
        page = self.log_in(DEMO_ADMIN)
        page.goto("/admin-users.html")
        expect(page.locator("#users-page")).to_contain_text("Showing 1–4 of")
        expect(page.locator("#UsersTable tr")).to_have_count(4)
        page.click("#users-next")
        expect(page.locator("#users-page")).to_contain_text("Showing 5–")
        expect(page.locator("#users-prev")).to_be_enabled()
        page.click("#users-prev")
        expect(page.locator("#users-page")).to_contain_text("Showing 1–4 of")

    def test_change_a_users_role_and_see_it_in_the_audit_log(self):
        email, user_id = self.new_user()
        page = self.log_in(DEMO_ADMIN)
        page.goto("/admin-users.html")
        page.fill("#user-query", email)
        page.locator("#user-search button[type=submit]").click()
        for role, shown in [("admin", "admin"), ("user", "user")]:
            page.get_by_role("button", name="View user: " + email).click()     # saving closes the details
            page.select_option("#account-role", role)
            page.locator("#account-role-form button[type=submit]").click()
            expect(page.locator("#user-status")).to_contain_text("Role saved.")
            expect(page.locator("#UsersTable tr", has_text=email)).to_contain_text(shown)

        page.goto("/admin-audit.html")
        page.fill("#audit-user", str(user_id))
        page.locator("#audit-filters button[type=submit]").click()
        expect(page.locator("#audit-rows tr", has_text="role")).to_have_count(2)


class SuspendUser(BrowserTest):

    new_user = ManageUsers.new_user

    def test_a_suspended_user_cannot_log_in_until_reactivated(self):
        email, _ = self.new_user()
        page = self.log_in(DEMO_ADMIN)
        page.goto("/admin-users.html")
        page.fill("#user-query", email)
        page.locator("#user-search button[type=submit]").click()

        page.get_by_role("button", name="View user: " + email).click()
        page.fill("#suspend-reason", "End-to-end test")
        page.click("#account-status-button")
        expect(page.locator("#user-status")).to_contain_text("Account suspended.")

        other = self.new_page()
        other.goto("/login.html")
        other.fill("#user-email", email)
        other.fill("#PasswordLogin", TEST_PASSWORD)
        other.click("#user-login-form button[type=submit]")
        # The same message as a wrong password, so the login form doesn't reveal which accounts exist
        expect(other.locator("#user-login-form [role=status]")).to_have_text("Email or password is incorrect")
        self.assertTrue(other.url.endswith("/login.html"))

        page.get_by_role("button", name="View user: " + email).click()
        page.click("#account-status-button")
        expect(page.locator("#user-status")).to_contain_text("Account reactivated.")
        self.log_in((email, TEST_PASSWORD), page=other)


class EditAndDeleteUser(BrowserTest):

    new_user = ManageUsers.new_user

    def open_user(self, page, email):
        page.goto("/admin-users.html")
        page.fill("#user-query", email)
        page.locator("#user-search button[type=submit]").click()
        page.get_by_role("button", name="View user: " + email).click()

    def test_edit_a_users_name_and_email(self):
        email, _ = self.new_user()
        new_name = "Renamed Member"
        new_email = "renamed." + email
        page = self.log_in(DEMO_ADMIN)
        self.open_user(page, email)
        expect(page.locator("#edit-user-name")).to_have_value("Member")
        page.fill("#edit-user-name", new_name)
        page.fill("#edit-user-email", new_email)
        page.get_by_role("button", name="Save name and email").click()
        expect(page.locator("#user-status")).to_contain_text("Profile saved.")

        self.log_in((new_email, TEST_PASSWORD), page=self.new_page())   # the user now logs in with the new email
        self.open_user(page, new_email)
        expect(page.locator("#edit-user-name")).to_have_value(new_name)

    def test_delete_a_user_permanently(self):
        email, user_id = self.new_user()
        page = self.log_in(DEMO_ADMIN)
        self.open_user(page, email)
        page.once("dialog", lambda dialog: dialog.accept())     # "This action CANNOT be undone."
        page.click("#delete-user-btn")
        expect(page.locator("#user-status")).to_contain_text(f"Account #{user_id} has been permanently deleted.")

        other = self.new_page()
        other.goto("/login.html")
        other.fill("#user-email", email)
        other.fill("#PasswordLogin", TEST_PASSWORD)
        other.click("#user-login-form button[type=submit]")
        expect(other.locator("#user-login-form [role=status]")).to_have_text("Email or password is incorrect")

    def test_cancelling_the_delete_keeps_the_user(self):
        email, _ = self.new_user()
        page = self.log_in(DEMO_ADMIN)
        self.open_user(page, email)
        page.once("dialog", lambda dialog: dialog.dismiss())    # the admin changes their mind
        page.click("#delete-user-btn")
        page.goto("/admin-users.html")
        page.fill("#user-query", email)
        page.locator("#user-search button[type=submit]").click()
        expect(page.locator("#UsersTable tr", has_text=email)).to_have_count(1)


class ResetPassword(BrowserTest):

    new_user = ManageUsers.new_user

    def test_a_reset_gives_a_temporary_password_that_must_be_changed(self):
        email, _ = self.new_user()
        page = self.log_in(DEMO_ADMIN)
        page.goto("/admin-users.html")
        page.fill("#user-query", email)
        page.locator("#user-search button[type=submit]").click()
        page.get_by_role("button", name="View user: " + email).click()
        page.once("dialog", lambda dialog: dialog.accept())     # "Are you sure?"
        page.click("#reset-password")
        temporary = page.locator("#temporary-password")
        expect(temporary).to_be_visible()
        password = temporary.input_value()
        self.assertGreaterEqual(len(password), 8)

        other = self.new_page()
        other.goto("/login.html")
        other.fill("#user-email", email)
        other.fill("#PasswordLogin", TEST_PASSWORD)              # the old password no longer works
        other.click("#user-login-form button[type=submit]")
        expect(other.locator("#user-login-form [role=status]")).to_have_text("Email or password is incorrect")
        other.fill("#PasswordLogin", password)
        other.click("#user-login-form button[type=submit]")
        expect(other.locator("#user-login-form [role=status]")).to_have_text("Change your password before continuing.")


class FindComputersForSoftware(BrowserTest):

    def test_the_admin_search_lists_computers_without_broken_links(self):
        page = self.log_in(DEMO_ADMIN)
        page.goto("/admin-hard-software.html")
        page.get_by_role("button", name="Office").click()           # open the Office category
        expect(page.get_by_label("Microsoft Word")).to_be_visible()
        expect(page.locator(".collapsing")).to_have_count(0)        # let it finish opening, or the tick can be lost
        page.get_by_label("Microsoft Word").check()
        page.get_by_role("button", name="Find computers").click()
        rows = page.locator("#appForm ~ * table tbody tr, table tbody tr")
        expect(rows.first).to_be_visible()
        expect(page.locator("a[href*='computer.html']")).to_have_count(0)


class EditSoftware(BrowserTest):

    def test_editing_an_app_starts_from_the_catalogue_and_saves_a_draft(self):
        page = self.log_in(DEMO_ADMIN)
        page.goto("/software-submissions.html")
        blender = page.locator("#appPicker option", has_text="Blender").first
        expect(blender).to_be_attached()
        page.select_option("#appPicker", blender.get_attribute("value"))     # options are "Blender (category)"
        page.click("#editAppButton")
        page.wait_for_url("**/add-software-form.html?app=*")
        name = page.locator("[data-field='appName']")
        expect(name).to_have_value("Blender")                    # filled in from the catalogue, and locked
        expect(name).to_have_attribute("readonly", "")
        expect(page.locator("[data-field='category']")).not_to_have_value("")

        page.get_by_role("button", name="Save draft").click()
        page.wait_for_url("**/add-software-form.html?id=*")
        expect(page.locator("#formTitle")).to_contain_text("Blender")
        expect(page.locator("#issues")).not_to_be_empty()

        page.once("dialog", lambda dialog: dialog.accept())     # tidy up: one open edit per app is allowed
        page.click("#deleteButton")
        page.wait_for_url("**/software-submissions.html")

    def test_a_new_app_with_only_a_name_lists_what_to_fix(self):
        page = self.log_in(DEMO_ADMIN)
        page.goto("/add-software-form.html")
        expect(page.locator("[data-field='category'] option").nth(1)).to_be_attached()
        page.locator("[data-field='appName']").fill(unique("E2E App"))
        page.get_by_role("button", name="Save draft").click()
        page.wait_for_url("**/add-software-form.html?id=*")
        expect(page.locator("#issues")).to_contain_text("Still to fix")
        page.once("dialog", lambda dialog: dialog.accept())
        page.click("#deleteButton")
        page.wait_for_url("**/software-submissions.html")


# A complete new app, as the admin would type it into add-software-form.html: runs on Windows only
NEW_APP = {
    "category": "Creative", "appType": "Desktop app", "sourceUrl": "https://example.com/paint-studio/requirements",
    "platforms.0.availability": "Native", "platforms.0.osVersions": "Windows 10 or later (64-bit)",
    "platforms.0.minOsVersion": "10", "platforms.0.minimum.cpuComponentIds.0": "cpu-i5-8350u",
    "platforms.0.minimum.cpuCores": "4", "platforms.0.minimum.ramGb": "8", "platforms.0.minimum.storageGb": "4",
    "platforms.0.recommended.ramGb": "16", "platforms.0.recommended.storageGb": "10",
    "platforms.1.availability": "Not available", "platforms.2.availability": "Not available",
}


class AddSoftware(BrowserTest):

    def test_a_complete_new_app_is_approved_for_the_next_export(self):
        name = unique("E2E Paint Studio")
        page = self.log_in(DEMO_ADMIN)
        page.goto("/add-software-form.html")
        expect(page.locator("[data-field='category'] option[value=Creative]")).to_be_attached()
        page.locator("[data-field='appName']").fill(name)
        for field, value in NEW_APP.items():
            box = page.locator(f"[data-field='{field}']")
            if box.evaluate("e => e.tagName") == "SELECT":
                box.select_option(value)
            else:
                box.fill(value)
        page.get_by_role("button", name="Save draft").click()
        page.wait_for_url("**/add-software-form.html?id=*")
        expect(page.locator("#issues")).to_contain_text("Ready to approve.")
        entry_id = page.url.split("id=")[1]

        page.click("#approveButton")
        expect(page.locator("#issues")).to_contain_text("Approved: it will be in the next export.")
        page.goto("/software-submissions.html")
        expect(page.locator("#submissions")).to_contain_text(name)

        # Tidy up: delete the entry so it isn't exported
        page.goto(f"/add-software-form.html?id={entry_id}")
        page.once("dialog", lambda dialog: dialog.accept())
        page.click("#deleteButton")
        page.wait_for_url("**/software-submissions.html")
        expect(page.locator("#submissions")).not_to_contain_text(name)


class AddHardware(BrowserTest):

    def test_save_a_draft_approve_it_and_see_it_in_the_audit_log(self):
        model = unique("Latitude 7490 E2E")
        page = self.log_in(DEMO_ADMIN)
        page.goto("/add-hardware-form.html")
        expect(page.locator("[data-field='formFactor'] option[value=laptop]")).to_be_attached()
        page.locator("[data-field='model']").fill(model)
        for field, value in LAPTOP.items():
            box = page.locator(f"[data-field='{field}']")
            if box.evaluate("e => e.tagName") == "SELECT":
                box.select_option(value)
            else:
                box.fill(value)
        page.get_by_role("button", name="Save draft").click()
        page.wait_for_url("**/add-hardware-form.html?id=*")
        expect(page.locator("#issues")).to_contain_text("Ready to approve.")
        entry_id = page.url.split("id=")[1]

        page.click("#approveButton")
        expect(page.locator("#issues")).to_contain_text("Approved: it will be in the next export.")

        page.goto("/hardware-submissions.html")
        expect(page.locator("#submissions")).to_contain_text(model)

        page.goto("/admin-audit.html")
        page.fill("#audit-entry", entry_id)
        page.locator("#audit-filters button[type=submit]").click()
        expect(page.locator("#audit-rows tr").first).to_be_visible()
        self.assertGreaterEqual(page.locator("#audit-rows tr").count(), 2)    # created, then approved

        # Tidy up: delete the entry so it isn't exported
        page.goto(f"/add-hardware-form.html?id={entry_id}")
        page.once("dialog", lambda dialog: dialog.accept())
        page.click("#deleteButton")
        page.wait_for_url("**/hardware-submissions.html")
        expect(page.locator("#submissions")).not_to_contain_text(model)

    def test_an_incomplete_entry_lists_what_to_fix(self):
        page = self.log_in(DEMO_ADMIN)
        page.goto("/add-hardware-form.html")
        expect(page.locator("[data-field='formFactor'] option[value=laptop]")).to_be_attached()
        page.locator("[data-field='model']").fill(unique("Half-finished laptop"))
        page.get_by_role("button", name="Save draft").click()
        page.wait_for_url("**/add-hardware-form.html?id=*")
        expect(page.locator("#issues")).to_contain_text("Still to fix before it can be approved")
        expect(page.locator("#issues")).to_contain_text("year")
        page.once("dialog", lambda dialog: dialog.accept())
        page.click("#deleteButton")
        page.wait_for_url("**/hardware-submissions.html")
