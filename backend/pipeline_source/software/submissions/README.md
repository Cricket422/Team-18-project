# Software approved by admins

Each `.json` file here is an export from the website's admin area (`GET /api/admin/software/export`, or **Export approved** in the Software section of the test page's Admin tab). Save new exports here with the name the browser suggests (`software-YYYY-MM-DD.json`) and run `python run_all.py`.

`software/import_software.py` checks every entry again before anything goes into the catalogue, with the same rules as the website. An entry that fails is left out and listed in the output with the reasons, and the rest of the build carries on. Fix it on the website, approve it again and export a new file.

- A **new** app is added to `applications.csv` and `requirements_by_os.csv`; `add_benchmarks.py` then gives it the next app ID, as for any new app.
- An **edit** replaces the app's requirements. It can't rename the app (the app ID belongs to the name). Fields the website can't see (the OS version number, SSD, app type and the app's notes) are kept when the entry leaves them out.

Keep these files in git: every rebuild reads all of them, so the changes stay in the catalogue. If the same entry is in more than one file (it was exported twice), the copy in the last file by name is used, and entries are applied in the order they were approved, so a later edit of the same app wins.

After the rebuild, reload the database (see the backend README). The website then shows each entry as **imported**.
