#!/usr/bin/env python3
"""A failed Gradle run's reasons as GitHub annotations: every failed test of the JUnit reports under <dir> (a
Paparazzi picture that no longer matches is one), then what Gradle says went wrong in <log> (coverage, the API, the
AAR's size). The run's page and the check-runs API then say what failed without anyone opening the log.
    python3 scripts/ci-annotate-gradle.py "$RUNNER_TEMP/gradle.log" android
GitHub shows at most 10 errors a step; the reports and the log keep them all."""
import glob
import os
import sys
import xml.etree.ElementTree as ET


def escape(text, limit=1500):
    return text[:limit].replace('%', '%25').replace('\r', '%0D').replace('\n', '%0A')


def main(log, root):
    shown = 0
    for path in sorted(glob.glob(os.path.join(root, '**/build/test-results/**/*.xml'), recursive=True)):
        for case in ET.parse(path).getroot().iter('testcase'):
            for failure in case.findall('failure') + case.findall('error'):
                text = (failure.get('message') or '') + '\n' + (failure.text or '')
                title = escape(f"{case.get('classname')}.{case.get('name')}", 200).replace(',', '%2C').replace(':', '%3A')
                print(f'::error title={title}::{escape(text.strip())}')
                shown += 1
    if os.path.exists(log):
        lines = open(log, errors='replace').read().splitlines()
        for index, line in enumerate(lines):
            if line.startswith('* What went wrong:'):
                reason = []
                for following in lines[index + 1:index + 12]:
                    if following.startswith('* '):
                        break
                    reason.append(following)
                print(f"::error title=Gradle::{escape(chr(10).join(reason).strip())}")
                shown += 1
    print(f'{shown} failures annotated')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
