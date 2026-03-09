#!/usr/bin/env python3
"""Install repository git hooks for encoding checks."""

from __future__ import annotations

import subprocess
import sys
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[1]
PRE_COMMIT_HOOK = REPO_ROOT / '.githooks' / 'pre-commit'


def main() -> int:
    result = subprocess.run(
        ['git', '-C', str(REPO_ROOT), 'config', 'core.hooksPath', '.githooks'],
        check=False,
        capture_output=True,
        text=True,
        encoding='utf-8',
        errors='replace',
    )
    if result.returncode != 0:
        message = result.stderr.strip() or 'failed to configure git hooks path'
        print(f'[encoding_guard][error] {message}', file=sys.stderr)
        return result.returncode

    if PRE_COMMIT_HOOK.exists():
        current_mode = PRE_COMMIT_HOOK.stat().st_mode
        PRE_COMMIT_HOOK.chmod(current_mode | 0o111)

    print('[encoding_guard] Installed git hooks path: .githooks')
    print('[encoding_guard] Verify with: git config --get core.hooksPath')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
