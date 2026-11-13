"""Turns JaCoCo's CSV report into a Markdown table for the CI run's summary page.

    python3 backend/tools/coverage_summary.py backend/target/site/jacoco-all/jacoco.csv >> "$GITHUB_STEP_SUMMARY"
"""
import csv
import sys
from collections import defaultdict


def percent(covered, missed):
    total = covered + missed
    return "–" if total == 0 else f"{100 * covered / total:.0f}%"


def main(path):
    totals = defaultdict(lambda: [0, 0, 0, 0])   # package -> line covered, line missed, branch covered, branch missed
    with open(path, newline="") as f:
        for row in csv.DictReader(f):
            t = totals[row["PACKAGE"].replace("com.groupproject.hardwareapi", "").lstrip(".") or "(main)"]
            t[0] += int(row["LINE_COVERED"])
            t[1] += int(row["LINE_MISSED"])
            t[2] += int(row["BRANCH_COVERED"])
            t[3] += int(row["BRANCH_MISSED"])
    overall = [sum(t[i] for t in totals.values()) for i in range(4)]
    print("## Test coverage (unit + integration tests)\n")
    print(f"**Lines: {percent(overall[0], overall[1])}** · **Branches: {percent(overall[2], overall[3])}**\n")
    print("| Package | Lines | Branches |")
    print("|---|---|---|")
    for package in sorted(totals):
        t = totals[package]
        print(f"| {package} | {percent(t[0], t[1])} | {percent(t[2], t[3])} |")
    print("\nThe full report (every class and line) is in this run's **coverage-report** artifact: open index.html.")


if __name__ == "__main__":
    main(sys.argv[1])
