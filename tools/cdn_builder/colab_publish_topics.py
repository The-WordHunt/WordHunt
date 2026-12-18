#!/usr/bin/env python3
"""
WordHunt Zero-Indentation Colab Topics & Rolling News Publisher
===============================================================

Designed for mobile/Android Google Colab execution with two flat lines:

  !git clone --depth 1 https://github.com/chaptain-chamerica/WordHunt.git /content/WordHunt
  !python3 /content/WordHunt/tools/cdn_builder/colab_publish_topics.py --github-user <YOUR_GITHUB_USER>

What it does automatically:
1. Clones (or pulls) your separate public data repo (`wordhunt-cdn-data`) cleanly.
2. Builds all 50 evergreen knowledge packs (`topics/topic_*.json.gz`) with resumable checkpoints.
3. Builds initial rolling 15-day news packs (`news/news_*.json.gz` + `news/daily_edition.json.gz`), unless `--skip-news`.
4. Passes `--preserve-manifest` so existing `dict/` and `levels/` packs stay intact in `manifest.json`.
5. Commits & pushes `manifest.json` + `topics/` + `news/` (unless `--dry-run`) and prints jsDelivr CDN + purge URLs.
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

import sync_news_topics as feed_sync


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
        description="One-command Colab/CLI helper to build & publish broad Topics + 15-day News packs cleanly."
    )
    parser.add_argument("--github-user", required=True, help="Your GitHub username (owner of the CDN data repo)")
    parser.add_argument("--data-repo", default="wordhunt-cdn-data", help="Public CDN data repo name (default: wordhunt-cdn-data)")
    parser.add_argument("--branch", default="main", help="Git branch to publish to (default: main)")
    parser.add_argument("--github-token", help="Optional PAT (prefer GITHUB_TOKEN env, Colab Secret, or hidden prompt)")
    parser.add_argument("--work-dir", default="/content/cdn_work", help="Working directory for cloned repo & checkpoints")
    parser.add_argument("--per-topic", type=int, default=feed_sync.DEFAULT_PER_TOPIC, help="Articles per topic pack (default: 25)")
    parser.add_argument("--days", type=int, default=feed_sync.DEFAULT_RETENTION_DAYS, help="Rolling news retention days (default: 15)")
    parser.add_argument("--skip-topics", action="store_true", help="Skip building topics/ packs")
    parser.add_argument("--skip-news", action="store_true", help="Skip building news/ packs")
    parser.add_argument("--sample", action="store_true", help="Use offline sample mode instead of live web scraping")
    parser.add_argument("--content-version", help="Override manifest contentVersion (default: YYYY.MM.DD.1)")
    parser.add_argument("--dry-run", action="store_true", help="Build & validate locally without git push")
    args = parser.parse_args(argv)

    if args.skip_topics and args.skip_news:
        parser.error("Cannot pass both --skip-topics and --skip-news.")

    work_dir = Path(args.work_dir)
    repo_dir = work_dir / args.data_repo
    checkpoint_file = work_dir / "topics_checkpoint.json"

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

    sync_argv: List[str] = [
        "--out",
        str(repo_dir),
        "--days",
        str(args.days),
        "--per-topic",
        str(args.per_topic),
        "--checkpoint",
        str(checkpoint_file),
    ]
    if args.sample:
        sync_argv.append("--sample")
    if not args.skip_topics:
        sync_argv.append("--build-topics")
    if not args.skip_news:
        sync_argv.append("--build-news")

    manifest_file = repo_dir / "manifest.json"
    if manifest_file.is_file():
        sync_argv.extend(["--preserve-manifest", str(manifest_file)])

    if args.content_version:
        sync_argv.extend(["--content-version", args.content_version])

    rc = feed_sync.main(sync_argv)
    if rc != 0:
        return rc

    built_manifest = json.loads(manifest_file.read_text(encoding="utf-8"))
    topic_packs = built_manifest.get("topicPacks", [])
    news_packs = built_manifest.get("newsPacks", [])
    dict_packs = built_manifest.get("dictionaryPacks", [])
    level_batches = built_manifest.get("levelBatches", [])
    print(
        f"[summary] Built topicPacks={len(topic_packs)}, newsPacks={len(news_packs)} "
        f"(retention={built_manifest.get('newsRetentionDays', args.days)}d) while preserving "
        f"dictPacks={len(dict_packs)} and levelBatches={len(level_batches)}."
    )

    if args.dry_run:
        print(f"[dry-run] Skipping git commit/push. Output verified inside {repo_dir}")
    else:
        _run_git(["config", "user.name", os.environ.get("GIT_AUTHOR_NAME", "WordHunt Colab Builder")], cwd=repo_dir)
        _run_git(["config", "user.email", os.environ.get("GIT_AUTHOR_EMAIL", "wordhunt-bot@users.noreply.github.com")], cwd=repo_dir)
        stage_targets = ["manifest.json"]
        if (repo_dir / "topics").is_dir():
            stage_targets.append("topics")
        if (repo_dir / "news").is_dir():
            stage_targets.append("news")
        _run_git(["add", *stage_targets], cwd=repo_dir)

        diff_check = subprocess.run(["git", "diff", "--cached", "--quiet"], cwd=str(repo_dir))
        if diff_check.returncode == 0:
            print("[git] Topics, news packs & manifest are already up-to-date; nothing to push.")
        else:
            commit_msg = f"Update topics & {args.days}-day news CDN packs ({built_manifest.get('contentVersion', '')})"
            _run_git(["commit", "-m", commit_msg], cwd=repo_dir)
            _run_git(["push", "origin", args.branch], cwd=repo_dir, secret_to_redact=token)
            print(f"[git] Pushed updated topics/news packs to {args.github_user}/{args.data_repo}@{args.branch}")

    cdn_base = f"https://cdn.jsdelivr.net/gh/{args.github_user}/{args.data_repo}@{args.branch}"
    purge_base = f"https://purge.jsdelivr.net/gh/{args.github_user}/{args.data_repo}@{args.branch}"
    print("\n=== WordHunt CDN Links ===")
    print(f"CDN_BASE_URL       : {cdn_base}")
    print(f"Manifest URL       : {cdn_base}/manifest.json")
    print(f"Purge manifest URL : {purge_base}/manifest.json")
    print("Tip: Open the Purge manifest URL (and copy tools/cdn_builder/cdn_repo_workflows/sync-daily-news.yml into your data repo for automatic daily news updates).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
