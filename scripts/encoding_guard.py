#!/usr/bin/env python3
"""UTF-8 hygiene checker for repository sources and staged edits.

Checks:
1) Invalid UTF-8
2) UTF-8 BOM
3) Unicode replacement character U+FFFD
4) Common mojibake marker sequences
5) Suspicious question-mark placeholder runs
"""

from __future__ import annotations

import argparse
import fnmatch
import re
import subprocess
from pathlib import Path
from typing import Iterable

REPO_ROOT = Path(__file__).resolve().parents[1]

TEXT_EXTENSIONS = {
    '.bat',
    '.cmd',
    '.java',
    '.json',
    '.md',
    '.properties',
    '.proto',
    '.py',
    '.sh',
    '.sql',
    '.toml',
    '.txt',
    '.xml',
    '.yaml',
    '.yml',
}

TEXT_FILENAMES = {
    '.editorconfig',
    '.gitattributes',
    '.gitignore',
    'mvnw',
    'mvnw.cmd',
    'pom.xml',
    'README.md',
}

DEFAULT_EXCLUDE_PATTERNS = [
    '**/.git/**',
    '**/.idea/**',
    '**/.vscode/**',
    '**/__pycache__/**',
    '**/build/**',
    '**/dist/**',
    '**/node_modules/**',
    '**/target/**',
    '**/*.bak',
    '**/*.bak_*',
]

MOJIBAKE_MARKERS = [
    '\u00c2',
    '\u00c3',
    '\u2030',
    '\u9225',
    '\u935f',
    '\u95c2',
    '\u951f',
    '\ufffd',
]

# 用于捕获“连续英文问号占位符”一类常见的乱码痕迹。
# 由于仓库内正常内容几乎不应出现连续两个以上英文问号，这里按 >=2 做更严格的门禁。
QUESTION_RUN_RE = re.compile(r'\?{2,}')



def normalize_path(value: str | Path) -> str:
    return str(value).replace('\\', '/')


def display_path(path: str | Path) -> str:
    candidate = Path(path)
    if not candidate.is_absolute():
        return normalize_path(candidate)
    try:
        return normalize_path(candidate.relative_to(REPO_ROOT))
    except ValueError:
        return normalize_path(candidate)


def resolve_input_path(value: str | Path) -> Path:
    path = Path(value)
    if path.is_absolute():
        return path
    return REPO_ROOT / path


def should_skip(path: Path, exclude_patterns: list[str]) -> bool:
    normalized = display_path(path)
    return any(fnmatch.fnmatch(normalized, pattern) for pattern in exclude_patterns)


def is_text_candidate(path: Path) -> bool:
    return path.suffix.lower() in TEXT_EXTENSIONS or path.name in TEXT_FILENAMES


def discover_active_source_paths() -> list[str]:
    paths = ['scripts', 'pom.xml']
    for child in sorted(REPO_ROOT.iterdir(), key=lambda item: item.name):
        if child.name in {'.git', '.idea', '.vscode', 'target', 'build'}:
            continue
        if child.is_dir() and child.name.startswith('quick-start-boot'):
            paths.append(child.name)
            continue
        if child.is_file() and child.suffix.lower() == '.md':
            paths.append(child.name)
    return paths


ACTIVE_SOURCE_PATHS = discover_active_source_paths()


def iter_target_files(raw_paths: list[str], recursive: bool, exclude_patterns: list[str]) -> Iterable[Path]:
    seen: set[str] = set()
    for raw_path in raw_paths:
        path = resolve_input_path(raw_path)
        if not path.exists():
            yield path
            continue
        if path.is_file():
            if should_skip(path, exclude_patterns):
                continue
            normalized = normalize_path(path)
            if normalized not in seen:
                seen.add(normalized)
                yield path
            continue
        walker = path.rglob('*') if recursive else path.glob('*')
        for candidate in walker:
            if candidate.is_dir():
                continue
            if should_skip(candidate, exclude_patterns):
                continue
            if not is_text_candidate(candidate):
                continue
            normalized = normalize_path(candidate)
            if normalized in seen:
                continue
            seen.add(normalized)
            yield candidate


def inspect_file(path: Path, rewrite_utf8: bool, check_question_runs: bool) -> list[str]:
    issues: list[str] = []
    raw = path.read_bytes()
    has_bom = raw.startswith(b'\xef\xbb\xbf')
    text = raw.decode('utf-8-sig')

    if has_bom:
        issues.append('has UTF-8 BOM')
        if rewrite_utf8:
            path.write_text(text, encoding='utf-8', newline='\n')

    if '\ufffd' in text:
        issues.append('contains replacement character U+FFFD')

    for marker in MOJIBAKE_MARKERS:
        if marker == '\ufffd':
            continue
        if marker in text:
            issues.append(f'contains mojibake marker: {marker}')
            break

    if check_question_runs and QUESTION_RUN_RE.search(text):
        issues.append('contains suspicious question-mark placeholder run')

    return issues


def staged_paths() -> list[str]:
    result = subprocess.run(
        ['git', '-C', str(REPO_ROOT), 'diff', '--cached', '--name-only', '--diff-filter=ACMR'],
        check=False,
        capture_output=True,
        text=True,
        encoding='utf-8',
        errors='replace',
    )
    if result.returncode != 0:
        stderr = result.stderr.strip() or 'failed to enumerate staged files'
        raise RuntimeError(stderr)
    return [line.strip() for line in result.stdout.splitlines() if line.strip()]


def build_arg_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description='Check UTF-8/BOM/mojibake risks')
    parser.set_defaults(check_question_runs=True)
    parser.add_argument('paths', nargs='*', help='files or directories to inspect')
    parser.add_argument(
        '--preset',
        choices=['active-source'],
        help='scan the repository source set used by this project',
    )
    parser.add_argument('--recursive', action='store_true', help='recursively inspect directory inputs')
    parser.add_argument('--rewrite-utf8', action='store_true', help='rewrite BOM files as UTF-8 without BOM')
    parser.add_argument(
        '--check-question-runs',
        dest='check_question_runs',
        action='store_true',
        help='fail on suspicious repeated question-mark placeholders (enabled by default)',
    )
    parser.add_argument(
        '--skip-question-runs',
        dest='check_question_runs',
        action='store_false',
        help='skip suspicious repeated question-mark placeholder checks',
    )
    parser.add_argument(
        '--exclude',
        action='append',
        default=[],
        help='glob pattern to exclude from scanning; can be passed multiple times',
    )
    parser.add_argument(
        '--staged',
        action='store_true',
        help='inspect staged files from the current git index',
    )
    return parser


def main() -> int:
    parser = build_arg_parser()
    args = parser.parse_args()

    if args.staged and (args.preset or args.paths):
        parser.error('--staged cannot be combined with explicit paths or --preset')

    raw_paths = list(args.paths)
    recursive = args.recursive
    check_question_runs = args.check_question_runs
    exclude_patterns = [*DEFAULT_EXCLUDE_PATTERNS, *args.exclude]
    preset_name = 'custom'

    if args.staged:
        try:
            raw_paths = staged_paths()
        except RuntimeError as exc:
            print(f'[encoding_guard][error] {exc}')
            return 1
        preset_name = 'staged'
        recursive = False
    elif args.preset == 'active-source':
        raw_paths = ACTIVE_SOURCE_PATHS if not raw_paths else raw_paths
        preset_name = args.preset
        recursive = True

    if not raw_paths:
        if args.staged:
            print('[encoding_guard][summary] inspected=0 missing=0 recursive=False preset=staged')
            return 0
        parser.error('provide at least one path, use --preset active-source, or use --staged')

    exit_code = 0
    inspected = 0
    skipped = 0
    missing = 0
    for path in iter_target_files(raw_paths, recursive=recursive, exclude_patterns=exclude_patterns):
        if not path.exists():
            print(f'[encoding_guard][missing] {display_path(path)}')
            exit_code = 1
            missing += 1
            continue
        if path.is_file() and not is_text_candidate(path):
            print(f'[encoding_guard][skip] {display_path(path)}: non-text file')
            skipped += 1
            continue
        try:
            issues = inspect_file(path, args.rewrite_utf8, check_question_runs)
        except UnicodeDecodeError as exc:
            print(f'[encoding_guard][invalid] {display_path(path)}: not valid UTF-8 ({exc})')
            exit_code = 1
            inspected += 1
            continue
        inspected += 1
        if issues:
            print(f'[encoding_guard][warn] {display_path(path)}: ' + '; '.join(issues))
            exit_code = 1
        else:
            print(f'[encoding_guard][ok] {display_path(path)}')

    print(
        f'[encoding_guard][summary] inspected={inspected} skipped={skipped} '
        f'missing={missing} recursive={recursive} preset={preset_name}'
    )
    return exit_code


if __name__ == '__main__':
    raise SystemExit(main())
