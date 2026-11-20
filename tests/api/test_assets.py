"""Every file the website's pages load is served (test plan T8-03).

Reads each page in website/ and asks the running server for every local file it refers to: images, scripts, style
sheets, fonts and the files those style sheets use. The server runs on Linux (in CI and in Docker), where file names
are case sensitive, so this catches names that only work on a Mac or Windows, like images/User.png for user.png.
Links to other pages (.html) aren't checked here.
"""
import pathlib
import re
import unittest
import urllib.parse

from client import Client

WEBSITE = pathlib.Path(__file__).resolve().parents[2] / "website"
ATTRIBUTE = re.compile(r"""\b(?:src|href)\s*=\s*["']([^"']+)["']""", re.I)
CSS_URL = re.compile(r"""url\(\s*["']?([^"')]+)["']?\s*\)""", re.I)
STYLES = re.compile(r"""<style[^>]*>(.*?)</style>|\bstyle\s*=\s*"([^"]*)"|\bstyle\s*=\s*'([^']*)'""", re.I | re.S)
# file names in page scripts (e.g. the logo the shared navigation bar adds), always from the website's root
SCRIPT_FILE = re.compile(r"""["'](images/[^"'\s]+\.(?:png|jpe?g|gif|svg|webp|ico))["']""", re.I)


def references(path):
    """The file references in a page, style sheet or script: attributes, CSS url()s and image names in scripts."""
    text = path.read_text(encoding="utf-8", errors="replace")
    if path.suffix == ".css":
        return [m.group(1) for m in CSS_URL.finditer(text)]
    if path.suffix == ".js":
        return ["/" + m.group(1) for m in SCRIPT_FILE.finditer(text)]
    refs = [m.group(1) for m in ATTRIBUTE.finditer(text)]
    for block in STYLES.finditer(text):
        refs += [m.group(1) for m in CSS_URL.finditer(next(g for g in block.groups() if g is not None))]
    refs += ["/" + m.group(1) for m in SCRIPT_FILE.finditer(text)]
    return refs


def local_files(page):
    """The local files a page, style sheet or script refers to, as paths from the website's root."""
    found = set()
    for ref in references(page):
        ref = ref.strip()
        if (not ref or ref.startswith(("http:", "https:", "//", "#", "data:", "mailto:", "tel:", "javascript:"))
                or "${" in ref or "{{" in ref or "+" in ref):
            continue
        path = urllib.parse.urlsplit(ref).path
        if not path or path.endswith((".html", "/")):
            continue
        full = (page.parent / path).resolve() if not path.startswith("/") else (WEBSITE / path.lstrip("/")).resolve()
        found.add(full.relative_to(WEBSITE).as_posix())
    return found


class WebsiteFiles(unittest.TestCase):

    def test_t8_03_every_file_the_pages_load_is_served(self):
        pages = sorted(WEBSITE.glob("*.html"))
        self.assertTrue(pages, f"no pages found in {WEBSITE}")
        wanted = {}
        for page in pages:
            for path in local_files(page):
                wanted.setdefault(path, set()).add(page.name)
        for used in [p for p in list(wanted) if p.endswith((".css", ".js")) and (WEBSITE / p).is_file()
                     and "bootstrap" not in p.lower() and "jquery" not in p.lower()]:
            for path in local_files(WEBSITE / used):
                wanted.setdefault(path, set()).add(used)
        c = Client()
        for page in pages:
            with self.subTest(page=page.name):
                self.assertEqual(c.get("/" + page.name).status, 200)
        for path, used_by in sorted(wanted.items()):
            with self.subTest(file=path, used_by=", ".join(sorted(used_by))):
                self.assertEqual(c.get("/" + urllib.parse.quote(path)).status, 200,
                                 f"{path} (used by {', '.join(sorted(used_by))}) isn't served; check the name's capitals")


if __name__ == "__main__":
    unittest.main()
