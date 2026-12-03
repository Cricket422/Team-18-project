"""
Demo section 5: the feedback loop between a user and the admin.
  - Sam sends feedback and sees it listed as waiting
  - the admin finds it, replies to Sam and marks it as being looked at
  - Sam sees the reply and the new status
  - a visitor can send feedback too, leaving an email for a reply
  - unexpected use: sending with the subject left empty
"""
import random
import re
import string

from e2e import DEMO_ADMIN, TEST_PASSWORD, BrowserTest, expect, unique


class FeedbackLoop(BrowserTest):
    """Each test sends feedback from a new account: feedback is limited to 10 an hour per account (and per network
    address for visitors), so running the tests again soon after, as the demo user, would hit the limit."""

    def new_user(self, name="Feedback tester"):
        email = unique(name).replace(" ", ".").lower() + "@example.com"
        return self.register(email, name)

    def send_feedback(self, page, subject, message):
        page.goto("/feedback.html")
        page.select_option("#feedback-category", "website_bug")
        page.fill("#Subject", subject)
        page.fill("#body", message)
        page.click("button[form=feedback-form]")
        expect(page.locator("#feedback-result")).to_contain_text("Feedback sent. Reference #")

    def open_in_admin_queue(self, page, subject, reload=True):
        """The admin queue lists the oldest first, 25 at a time, so keep loading until the report shows."""
        if reload:
            page.goto("/admin-feedback.html")
        page.select_option("#queue-status", "all")
        page.fill("#feedback-search", subject)
        row = page.locator("#feedback-rows tr", has_text=subject)
        more = page.locator("#feedback-more")
        for _ in range(40):
            if row.count():
                break
            if more.is_visible() and more.is_enabled():
                more.click()
            page.wait_for_timeout(300)
        row.get_by_role("button", name="View feedback").click()
        expect(page.locator("#feedback-subject")).to_have_text(subject)

    def test_user_sends_feedback_admin_replies_user_sees_the_reply(self):
        subject = unique("E2E report")
        reply = "Thanks, we're looking into it. (" + subject + ")"

        sam = self.new_user("Sam Tester")
        sam.goto("/feedback.html")
        expect(sam.locator("#feedback-sender")).to_have_text("Sending as Sam Tester.")
        self.send_feedback(sam, subject, "The results page shows the wrong verdict for my laptop.")
        mine = sam.locator("#my-feedback")
        expect(mine).to_contain_text(subject)
        card = mine.locator(".card", has_text=subject)
        expect(card).to_have_count(1)
        expect(card.locator(".badge")).to_have_text("Waiting")

        admin = self.log_in(DEMO_ADMIN, page=self.new_page())
        self.open_in_admin_queue(admin, subject)
        detail = admin.locator("#feedback-detail")
        detail.get_by_label("Who can see this comment?").select_option("reply")
        detail.locator("textarea").first.fill(reply)
        detail.get_by_role("button", name="Add comment").click()
        expect(detail).to_contain_text(reply)
        detail.get_by_label("Status").select_option("in_review")
        detail.get_by_role("button", name="Save changes").click()
        expect(detail.get_by_text("Feedback updated.")).to_be_visible()

        sam.goto("/feedback.html")
        entry = sam.locator("#my-feedback .card", has_text=subject)
        expect(entry.locator(".badge")).to_have_text("Being looked at")
        expect(entry).to_contain_text("Site admin replied:")
        expect(entry).to_contain_text(reply)

    def test_an_internal_note_is_never_shown_to_the_user(self):
        subject = unique("E2E private")
        note = "Internal only: probably a data error in the catalogue. (" + subject + ")"
        sam = self.new_user()
        self.send_feedback(sam, subject, "Something looks wrong.")

        admin = self.log_in(DEMO_ADMIN, page=self.new_page())
        self.open_in_admin_queue(admin, subject)
        detail = admin.locator("#feedback-detail")
        detail.get_by_label("Who can see this comment?").select_option("internal")
        detail.locator("textarea").first.fill(note)
        detail.get_by_role("button", name="Add comment").click()
        expect(detail).to_contain_text(note)                    # the admin sees it

        sam.goto("/feedback.html")
        card = sam.locator("#my-feedback .card", has_text=subject)
        expect(card).to_be_visible()
        expect(card).not_to_contain_text(note)                  # the user never does
        expect(card).not_to_contain_text("replied:")

    def test_the_admin_can_assign_feedback_to_themselves(self):
        subject = unique("E2E assign")
        self.send_feedback(self.new_user(), subject, "Please take a look.")
        admin = self.log_in(DEMO_ADMIN, page=self.new_page())
        self.open_in_admin_queue(admin, subject)
        detail = admin.locator("#feedback-detail")
        detail.get_by_role("button", name="Assign to me").click()
        expect(detail.get_by_role("button", name="Unassign")).to_be_visible()
        detail.get_by_role("button", name="Unassign").click()
        expect(detail.get_by_role("button", name="Assign to me")).to_be_visible()

    def test_feedback_from_a_deleted_account_is_flagged_for_a_privacy_review(self):
        # Letters only: deleting the account blanks anything that looks like a phone number, which unique()'s
        # digits do
        subject = "E2E GDPR " + "".join(random.choice(string.ascii_lowercase) for _ in range(12))
        page = self.register(unique("gdpr").replace(" ", ".") + "@example.com", "Alex Example")
        self.send_feedback(page, subject, "My laptop is wrong. Call me on 07700 900123 or email alex.example@example.com.")
        page.goto("/account.html")
        page.click("#delete-account-btn")
        page.fill("#accountActionPassword", TEST_PASSWORD)
        page.click("#confirmAccountAction")
        page.wait_for_url("**/login.html")

        admin = self.log_in(DEMO_ADMIN, page=self.new_page())
        admin.goto("/admin-feedback.html")
        admin.locator("#privacy-review-filter").check()
        self.open_in_admin_queue(admin, subject, reload=False)
        review = admin.locator("#feedback-detail .privacy-editor")
        expect(review.get_by_role("heading", name="GDPR Privacy Review")).to_be_visible()
        message = review.locator("textarea")
        expect(message).not_to_have_value(re.compile("07700 900123|alex.example@example.com"))   # blanked already
        message.fill("My laptop's result looks wrong.")
        admin.once("dialog", lambda dialog: dialog.accept())     # "Have you removed any personal information?"
        review.get_by_role("button", name="Save and Mark as Privacy Reviewed").click()
        expect(admin.locator("#feedback-status")).to_contain_text("Privacy review completed successfully.")
        expect(admin.locator("#feedback-rows tr", has_text=subject)).to_have_count(0)   # off the review list

        admin.locator("#privacy-review-filter").uncheck()        # still in the queue, now reviewed and edited
        self.open_in_admin_queue(admin, subject, reload=False)
        expect(admin.locator("#feedback-message")).to_have_text("My laptop's result looks wrong.")
        expect(admin.locator("#feedback-detail .privacy-editor")).to_have_count(0)

    def test_a_visitor_can_send_feedback_with_an_email_for_a_reply(self):
        page = self.page
        page.goto("/feedback.html")
        expect(page.locator("#contact-email")).to_be_visible()
        page.fill("#contact-email", "visitor@example.org")
        self.send_feedback(page, unique("Visitor report"), "Please add the Dell Latitude 5490.")

    def test_sending_with_an_empty_subject_is_stopped(self):
        page = self.new_user()
        page.goto("/feedback.html")
        page.select_option("#feedback-category", "suggestion")
        page.fill("#body", "A message with no subject.")
        page.click("button[form=feedback-form]")
        expect(page.locator("#feedback-result")).not_to_contain_text("Feedback sent")
        self.assertFalse(page.locator("#Subject").evaluate("e => e.checkValidity()"))
