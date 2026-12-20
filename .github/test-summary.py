"""Write a GitHub Actions summary from Gradle's JUnit XML and JaCoCo reports."""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

labels = {"test": "Unit", "functionalTest": "Functional", "consumerTest": "Consumer"}

print("| Suite | Total | Passed | Failed | Skipped |")
print("| --- | ---: | ---: | ---: | ---: |")
for suite in sys.argv[1:]:
    reports = (Path("build/test-results") / suite).glob("TEST-*.xml")
    results = [ET.parse(report).getroot() for report in reports]
    if not results:
        print(f"| {labels[suite]} | No report | — | — | — |")
        continue
    total = sum(int(r.get("tests")) for r in results)
    failed = sum(int(r.get("failures")) + int(r.get("errors")) for r in results)
    skipped = sum(int(r.get("skipped")) for r in results)
    print(f"| {labels[suite]} | {total} | {total - failed - skipped} | {failed} | {skipped} |")

coverage = Path("build/reports/jacoco/test/jacocoTestReport.xml")
if coverage.is_file():
    lines = ET.parse(coverage).find("counter[@type='LINE']")
    covered = int(lines.get("covered"))
    total = covered + int(lines.get("missed"))
    if total:
        print(f"\n**Unit and functional line coverage** {covered / total:.1%} ({covered}/{total} lines)")
