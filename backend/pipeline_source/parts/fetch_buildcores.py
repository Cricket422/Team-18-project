"""Download the pinned version of BuildCores OpenDB (the PC parts data) into parts/buildcores/.

    python3 parts/fetch_buildcores.py        (python on Windows)

Downloads about 30 MB, and unpacks only the folders the PC builder uses (about 150 MB). The folder is git-ignored:
the data is downloaded, never committed. Running it again does nothing if the pinned version is already there;
any other copy in the folder (an older version, or a download that failed part-way) is deleted and replaced.

To move to a newer release: change PINNED_COMMIT below, run this again, then import_parts.py, and read the
changes in quality_report.md before committing.
"""
import os
import shutil
import stat
import subprocess
import sys

REPO_URL = "https://github.com/buildcores/buildcores-open-db.git"
PINNED_COMMIT = "86ca0333de4a0a93a248687494496499879ec52a"   # 3 Nov 2026
CATEGORIES = ["CPU", "Motherboard", "RAM", "GPU", "PSU", "PCCase", "CPUCooler", "Storage"]

HERE = os.path.dirname(os.path.abspath(__file__))
DEST = os.path.join(HERE, "buildcores")


def git(*args):
    subprocess.run(["git", *args], cwd=DEST, check=True)


def current_commit():
    if not os.path.isdir(os.path.join(DEST, ".git")):
        return None
    out = subprocess.run(["git", "rev-parse", "HEAD"], cwd=DEST, capture_output=True, text=True)
    return out.stdout.strip() if out.returncode == 0 else None


def main():
    if current_commit() == PINNED_COMMIT:
        print(f"BuildCores OpenDB {PINNED_COMMIT[:10]} is already in parts/buildcores/")
        return
    if os.path.exists(DEST):   # an older version or a failed download: start again from nothing
        shutil.rmtree(DEST, onerror=lambda f, path, _: (os.chmod(path, stat.S_IWRITE), f(path)))
    os.makedirs(DEST)
    git("init", "-q")
    git("remote", "add", "origin", REPO_URL)
    git("sparse-checkout", "set", "--no-cone", "/schemas/", "/LICENSE.txt", "/NOTICE.md",
        *[f"/open-db/{c}/" for c in CATEGORIES])
    print(f"Downloading BuildCores OpenDB {PINNED_COMMIT[:10]} (first time: a few minutes)...", flush=True)
    # One full download of that commit (about 30 MB): no "--filter", because fetching files on demand during the
    # checkout fails on some computers with "RPC failed; HTTP 400".
    git("fetch", "-q", "--depth", "1", "origin", PINNED_COMMIT)
    git("checkout", "-q", "--force", PINNED_COMMIT)
    print("Done.")


if __name__ == "__main__":
    try:
        main()
    except FileNotFoundError:
        sys.exit("git isn't installed or isn't on the PATH.")
    except subprocess.CalledProcessError as e:
        sys.exit(f"git failed ({e}). Check your internet connection and try again.")
