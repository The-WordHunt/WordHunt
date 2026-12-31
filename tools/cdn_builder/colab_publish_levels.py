#!/usr/bin/env python3
"""
WordHunt Zero-Indentation Colab 10,000-Level Corpus Publisher
============================================================

Designed for mobile/Android Google Colab execution with two flat lines:

  !git clone --depth 1 https://github.com/The-WordHunt/WordHunt.git /content/WordHunt
  !python3 /content/WordHunt/tools/cdn_builder/colab_publish_levels.py --github-user <YOUR_GITHUB_USER>

Supports chunked runs (e.g., --batch-start 1 --batch-end 25, then 26..50, etc.)
with resumable checkpoints and `--preserve-manifest` so existing `dict/`,
`news/`, `topics/`, and previously pushed `levels/` batches stay intact!
"""

from __future__ import annotations

import argparse
import getpass
import json
import os
import subprocess
import sys
from pathlib import Path
from typing import List, Optional

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

import fetch_levels_corpus as levels_fetcher


def _resolve_github_token(cli_token: Optional[str]) -> Optional[str]:
    if cli_token and cli_token.strip():
        return cli_token.strip()
    env_tok = os.environ.get("GITHUB_TOKEN", "").strip() or os.environ.get("GH_TOKEN", "").strip()
    if env_tok:
        return env_tok
    try:
        from google.colab import userdata  # type: ignore

        colab_tok = userdata.get("GITHUB_TOKEN")
        if colab_tok and str(colab_tok).strip():
            return str(colab_tok).strip()
    except Exception:
        pass
    if sys.stdin.isatty():
        entered = getpass.getpass("GitHub Personal Access Token (repo write scope, hidden): ").strip()
        if entered:
            return entered
    return None


def _run_git(args: List[str], cwd: Optional[Path] = None, secret_to_redact: Optional[str] = None) -> subprocess.CompletedProcess:
    proc = subprocess.run(
        ["git", *args],
        cwd=str(cwd) if cwd else None,
        text=True,
        capture_output=True,
    )
    if proc.returncode != 0:
        err = (proc.stderr or proc.stdout or "").strip()
        if secret_to_redact:
            err = err.replace(secret_to_redact, "***")
        raise RuntimeError(f"git {' '.join(args)} failed (exit {proc.returncode}): {err}")
    return proc


def _clone_or_update_repo(
    github_user: str,
    data_repo: str,
    branch: str,
    repo_dir: Path,
    token: Optional[str],
    dry_run: bool,
) -> None:
    if (repo_dir / ".git").is_dir():
        print(f"[git] Updating existing local repo at {repo_dir} ...")
        if not dry_run:
            _run_git(["pull", "--ff-only", "origin", branch], cwd=repo_dir, secret_to_redact=token)
        return

    if dry_run and repo_dir.exists():
        print(f"[git] Dry-run using existing directory {repo_dir}")
        return

    repo_dir.parent.mkdir(parents=True, exist_ok=True)
    if token:
        clone_url = f"https://x-access-token:{token}@github.com/{github_user}/{data_repo}.git"
    else:
        clone_url = f"https://github.com/{github_user}/{data_repo}.git"

    print(f"[git] Cloning https://github.com/{github_user}/{data_repo}.git -> {repo_dir} ...")
    _run_git(["clone", "--depth", "1", clone_url, str(repo_dir)], secret_to_redact=token)
    if branch:
        res = subprocess.run(["git", "checkout", branch], cwd=str(repo_dir), capture_output=True, text=True)
        if res.returncode != 0:
            subprocess.run(["git", "checkout", "-B", branch], cwd=str(repo_dir), check=True)


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="One-command Colab/CLI helper to build & publish 2D-maturity 10,000-level CDN packs."
    )
    parser.add_argument("--github-user", required=True, help="Your GitHub username (owner of the CDN data repo)")
    parser.add_argument("--data-repo", default="wordhunt-cdn-data", help="Public CDN data repo name (default: wordhunt-cdn-data)")
    parser.add_argument("--branch", default="main", help="Git branch to publish to (default: main)")
    parser.add_argument("--github-token", help="Optional PAT (prefer GITHUB_TOKEN env, Colab Secret, or hidden prompt)")
    parser.add_argument("--work-dir", default="/content/cdn_work", help="Working directory for cloned repo & checkpoints")
    parser.add_argument("--batch-start", type=int, default=1, help="1-based start batch (1..100, default: 1)")
    parser.add_argument("--batch-end", type=int, default=100, help="1-based end batch inclusive (1..100, default: 100)")
    parser.add_argument("--rebuild", action="store_true", help="Rebuild [--batch-start..--batch-end] cleanly while preserving other batches")
    parser.add_argument("--sample", action="store_true", help="Use offline sample mode instead of live web scraping")
    parser.add_argument("--curated-dir", help="Strict 1-to-1 curated batch directory (e.g. /content/WordHunt/tools/cdn_builder/curated_batches)")
    parser.add_argument("--auto-harvest", action="store_true", help="Auto-harvest 100 verified on-topic Wikipedia articles per batch (Batches 3..100, zero Gutenberg fallback)")
    parser.add_argument("--print-titles", action="store_true", help="Print all 100 selected titles per harvested batch")
    parser.add_argument("--audit-dir", help="Optional directory to save audit_batch_XXX.json reports (never pushed to CDN repo)")
    parser.add_argument("--allow-partial-audit", action="store_true", help="Allow partial curated results during dry-run inspection")
    parser.add_argument("--content-version", help="Override manifest contentVersion (default: YYYY.MM.DD.1)")
    parser.add_argument("--dry-run", action="store_true", help="Build & validate locally without git push")
    args = parser.parse_args(argv)

    work_dir = Path(args.work_dir)
    repo_dir = work_dir / args.data_repo
    checkpoint_file = work_dir / "levels_corpus_checkpoint.json"

    token = None if args.dry_run else _resolve_github_token(args.github_token)
    if not args.dry_run and not token:
        print(
            "[error] GitHub token not found. Set Colab Secret 'GITHUB_TOKEN', export GITHUB_TOKEN, or run interactively.",
            file=sys.stderr,
        )
        return 2

    _clone_or_update_repo(
        github_user=args.github_user,
        data_repo=args.data_repo,
        branch=args.branch,
        repo_dir=repo_dir,
        token=token,
        dry_run=args.dry_run,
    )

    fetch_argv: List[str] = [
        "--batch-start",
        str(args.batch_start),
        "--batch-end",
        str(args.batch_end),
        "--checkpoint",
        str(checkpoint_file),
        "--out-cdn",
        str(repo_dir),
    ]
    if args.rebuild:
        fetch_argv.append("--rebuild")
    if args.sample:
        fetch_argv.append("--sample")
    if args.curated_dir:
        fetch_argv.extend(["--curated-dir", args.curated_dir])
    if args.auto_harvest:
        fetch_argv.append("--auto-harvest")
    if args.print_titles:
        fetch_argv.append("--print-titles")
    if args.audit_dir:
        fetch_argv.extend(["--audit-dir", args.audit_dir])
    if args.allow_partial_audit:
        if not args.dry_run:
            print("[error] --allow-partial-audit is only permitted with --dry-run.", file=sys.stderr)
            return 2
        fetch_argv.append("--allow-partial-audit")

    manifest_file = repo_dir / "manifest.json"
    if manifest_file.is_file():
        fetch_argv.extend(["--preserve-manifest", str(manifest_file)])
    if args.content_version:
        fetch_argv.extend(["--content-version", args.content_version])

    rc = levels_fetcher.main(fetch_argv)
    if rc != 0:
        return rc

    built_manifest = json.loads(manifest_file.read_text(encoding="utf-8"))
    print(
        f"[summary] Manifest now holds levelBatches={len(built_manifest.get('levelBatches', []))}, "
        f"dictPacks={len(built_manifest.get('dictionaryPacks', []))}, "
        f"topicPacks={len(built_manifest.get('topicPacks', []))}, "
        f"newsPacks={len(built_manifest.get('newsPacks', []))}."
    )

    if args.dry_run:
        print(f"[dry-run] Skipping git commit/push. Output verified inside {repo_dir}")
    else:
        _run_git(["config", "user.name", os.environ.get("GIT_AUTHOR_NAME", "WordHunt Colab Builder")], cwd=repo_dir)
        _run_git(["config", "user.email", os.environ.get("GIT_AUTHOR_EMAIL", "wordhunt-bot@users.noreply.github.com")], cwd=repo_dir)
        stage_targets = ["manifest.json"]
        if (repo_dir / "levels").is_dir():
            stage_targets.append("levels")
        _run_git(["add", *stage_targets], cwd=repo_dir)

        diff_check = subprocess.run(["git", "diff", "--cached", "--quiet"], cwd=str(repo_dir))
        if diff_check.returncode == 0:
            print("[git] Level batches & manifest are already up-to-date; nothing to push.")
        else:
            commit_msg = f"Update campaign level batches {args.batch_start}..{args.batch_end} ({built_manifest.get('contentVersion', '')})"
            _run_git(["commit", "-m", commit_msg], cwd=repo_dir)
            _run_git(["push", "origin", args.branch], cwd=repo_dir, secret_to_redact=token)
            print(f"[git] Pushed level batches to {args.github_user}/{args.data_repo}@{args.branch}")

    cdn_base = f"https://cdn.jsdelivr.net/gh/{args.github_user}/{args.data_repo}@{args.branch}"
    purge_base = f"https://purge.jsdelivr.net/gh/{args.github_user}/{args.data_repo}@{args.branch}"
    print("\n=== WordHunt CDN Links ===")
    print(f"CDN_BASE_URL       : {cdn_base}")
    print(f"Manifest URL       : {cdn_base}/manifest.json")
    print(f"Purge manifest URL : {purge_base}/manifest.json")
    return 0


if __name__ == "__main__":
    sys.exit(main())
