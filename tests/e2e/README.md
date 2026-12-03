# End-to-end tests

Browser tests of the main user workflows, from start to finish, through a real browser (Chromium, Firefox or WebKit,
Safari's engine, driven by [Playwright](https://playwright.dev/python/)). They follow the workflows shown in the demo video, so a green run
means every workflow in the demo works on that version of the site.

| File | Demo section | What it covers |
|---|---|---|
| `test_01_pages.py` | All | Every page opens without errors for a visitor, a user and an admin, and on a phone-sized screen; the header links, the phone menu and the privacy policy link work |
| `test_02_check_hardware.py` | 2. Check my hardware | The PC builder (parts, build checks, what it can run, the storage note, how to upgrade, switching to Linux), finding a pre-built computer; checking with no parts, parts that don't fit, saving without logging in |
| `test_03_recommendations.py` | 3. Recommendations | Pre-built computers and a PC to build for chosen apps, search by attributes; no apps picked, apps no computer can run |
| `test_04_accounts.py` | 4. Accounts | Register, log out and in, Sam's account page, adding and removing an app, saving a computer, a build and a wishlist part from the results and removing them, saved builds' verdicts, deactivating and reactivating, deleting an account; wrong passwords |
| `test_05_feedback.py` | 5. Feedback | A user sends feedback, the admin replies and changes its status, the user sees both; internal notes never reach the user; assigning; the GDPR privacy review of feedback from a deleted account; a visitor's feedback; an empty subject |
| `test_06_admin.py` | 6. Admin | Paging through users, changing a role, editing a profile, suspending and reactivating, resetting a password, deleting a user, adding and approving a computer, editing software and adding a complete new app, finding computers for software, the audit log; ordinary users and visitors kept out |

Besides what each test checks on screen, **every test fails if a page throws a script error or the API answers
with a server error (5xx)**.

## Running them

1. Start the app with the sample data (in `backend`: `docker compose up -d --build`; see the main README).
2. Install the test tools once (Python 3.9 or later):

   ```sh
   cd tests/e2e
   pip install -r requirements.txt
   python -m playwright install chromium firefox webkit
   ```

   On macOS and Linux, use `pip3` and `python3`. Install only `chromium` if you don't need the other browsers. On Linux, if Chromium won't start, run
   `python3 -m playwright install --with-deps chromium` to add the system libraries it needs.
3. Run them, from `tests/e2e`:

   ```sh
   python -m unittest -v                       # all of them, in Chromium (about 2 minutes)
   python -m unittest -v test_04_accounts      # one file
   ```

| Setting | What it does |
|---|---|
| `E2E_BROWSER=firefox` | Run in Firefox, or `webkit` for Safari's engine (default `chromium`, which stands in for Chrome and Edge) |
| `E2E_BASE=http://localhost:8081` | Test a copy of the app at another address (default `http://localhost:8080`) |
| `HEADED=1` | Show the browser window, to watch the tests |
| `SLOWMO=300` | Pause this many milliseconds between actions (use with `HEADED=1`) |

Every test saves a screenshot of each page as it left it to `tests/e2e/results/` (ignored by Git). When a test
fails, its screenshot shows what the page looked like.

Sending feedback is limited to 10 an hour per account and per network address (see `FEEDBACK_MAX_PER_HOUR` in the
main README). The tests send feedback from new accounts, so they don't run into this, apart from the one visitor
test: if you run the whole suite many times within an hour, restart the app (or start it with
`FEEDBACK_MAX_PER_HOUR=100`) first.

The tests log in as the demo accounts and add test data (new accounts, feedback, saved items), so run them against
the sample database only, never real data. Every name they create is unique, so they can be run again and again on
the same database; `docker compose down -v` and `up -d` resets it.
