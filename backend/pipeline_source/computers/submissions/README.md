# Hardware approved by admins

Each `.json` file here is an export from the website's admin area (`GET /api/admin/hardware/export`, or **Export approved** on the test page's Admin tab). Save new exports here with the name the browser suggests (`approved-YYYY-MM-DD.json`) and run `python run_all.py`.

`import_submissions.py` checks every entry again before anything goes into the catalogue, with the same rules as the website. An entry that fails is left out and listed in the output with the reasons, and the rest of the build carries on. Fix it on the website, approve it again and export a new file.

Keep these files in git: every rebuild reads all of them, so the computers stay in the catalogue. If a model appears in more than one file, the first file (by name) wins.
