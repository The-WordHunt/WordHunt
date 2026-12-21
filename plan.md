# Plan — GitHub Ownership Transfer (App + CDN Data Repos)

> **Purpose:** Checklist for updating **The WordHunt** codebase, workflows, and CDN URLs after transferring both repositories (`WordHunt` and `wordhunt-cdn-data`) from the old accounts (`chaptain-chamerica` & `abracadabluu`) into one official GitHub account.
> **Before starting execution:** Fill in the placeholders below.

## Target Repo Info (Fill before executing)
- **Official GitHub Owner / Org:** `<OFFICIAL_GITHUB_USER>`
- **App Repo:** `<OFFICIAL_GITHUB_USER>/WordHunt` *(previously `chaptain-chamerica/WordHunt`)*
- **CDN Data Repo (must stay Public):** `<OFFICIAL_GITHUB_USER>/wordhunt-cdn-data` *(previously `abracadabluu/wordhunt-cdn-data`)*
- **New `CDN_BASE_URL`:** `https://cdn.jsdelivr.net/gh/<OFFICIAL_GITHUB_USER>/wordhunt-cdn-data@main`

> **Important Guardrails:**
> - Do **NOT** change `applicationId`, `namespace`, `versionCode`, `versionName`, `signingConfigs`, or `debug.keystore`.
> - Keep `wordhunt-cdn-data` **Public** so jsDelivr can serve `.json.gz` packs cleanly.
> - If `WordHunt` (app repo) stays **Private**, configure a read-only token secret in `wordhunt-cdn-data` or keep `sync_news_topics.py` directly inside `wordhunt-cdn-data` so scheduled Actions can run.

---

## Checklist

- [ ] **Step 1 — Update Android runtime references & tests**
  - Update `User-Agent` repository URL in `app/src/main/java/com/example/data/remote/RemoteSources.kt` (line 30):
    `chaptain-chamerica/WordHunt` → `<OFFICIAL_GITHUB_USER>/WordHunt`
  - Update hardcoded CDN test URLs in `app/src/test/java/com/example/CdnPackManagerTest.kt` (lines 917 & 952):
    `abracadabluu/wordhunt-cdn-data@main` → `<OFFICIAL_GITHUB_USER>/wordhunt-cdn-data@main`
  - Confirm `app/build.gradle.kts` & `CdnPackManager.kt` continue reading `BuildConfig.CDN_BASE_URL` (no hardcoded username there).

- [ ] **Step 2 — Update CDN builder scripts, workflows & docs**
  - Update default `APP_TOOLS_REPO` in:
    - `tools/cdn_builder/cdn_repo_workflows/sync-daily-news.yml` (line 27)
    - `tools/cdn_builder/cdn_repo_workflows/sync-weekly-topics.yml` (line 31)
    (`chaptain-chamerica/WordHunt` → `<OFFICIAL_GITHUB_USER>/WordHunt`)
  - Update `User-Agent` URLs in:
    - `tools/cdn_builder/build_cdn_packs.py` (lines 253 & 298)
    - `tools/cdn_builder/fetch_levels_corpus.py` (line 46)
    - `tools/cdn_builder/sync_news_topics.py` (line 55)
  - Update `!git clone` commands in:
    - `tools/cdn_builder/colab_publish_dict.py` (line 8)
    - `tools/cdn_builder/colab_publish_levels.py` (line 8)
    - `tools/cdn_builder/colab_publish_topics.py` (line 8)
    - `tools/cdn_builder/README.md` (lines 26, 44, 74)
  - Check `docs/OPEN_DATA_ATTRIBUTIONS.md` (no old username expected; confirm placeholder wording stays clean).

- [ ] **Step 3 — Sweep for any leftover old account references & verify builds/tests**
  - Run `grep -rnIE "abracadabluu|chaptain-chamerica" . --exclude-dir=.gradle --exclude-dir=build --exclude-dir=.git` (including hidden files) and verify **0 matches** remain.
  - Run `compile_applet` and confirm green build.
  - Run pure JVM unit tests:
    `./gradlew :app:testDebugUnitTest --tests "com.example.PuzzleEngineTest" --tests "com.example.CdnPackManagerTest" --tests "com.example.ExampleUnitTest"`
  - Run Python CDN builder tests:
    `PYTHONPATH=tools/cdn_builder python3 -m unittest discover -s tools/cdn_builder -p "test_*.py"`

- [ ] **Step 4 — Manual GitHub, AI Studio & Secrets checklist (User actions after code updates)**
  - **AI Studio Secrets panel / local `.env`:** Update `CDN_BASE_URL` to `https://cdn.jsdelivr.net/gh/<OFFICIAL_GITHUB_USER>/wordhunt-cdn-data@main` *(note: `.env` is gitignored/environment-managed)*.
  - **App repo (`<OFFICIAL_GITHUB_USER>/WordHunt`) GitHub Actions:** Update repository variable/secret `CDN_BASE_URL` used by `.github/workflows/build-debug-apk.yml` (lines 57, 62) and `.github/workflows/build-release-apk.yml` (lines 82, 90).
  - **CDN data repo (`<OFFICIAL_GITHUB_USER>/wordhunt-cdn-data`):**
    - Confirm repo visibility is **Public**.
    - Confirm `Settings → Actions → General → Workflow permissions` is **Read and write permissions**.
    - Update repository variable `WORDHUNT_TOOLS_REPO` (if set) to `<OFFICIAL_GITHUB_USER>/WordHunt`.
    - Copy updated `sync-daily-news.yml` & `sync-weekly-topics.yml` into `.github/workflows/` of `wordhunt-cdn-data`.
    - Manually trigger both workflows once and verify `https://cdn.jsdelivr.net/gh/<OFFICIAL_GITHUB_USER>/wordhunt-cdn-data@main/manifest.json` loads in a browser.
  - **AI Studio GitHub Sync / local remotes:** Reconnect GitHub sync to `<OFFICIAL_GITHUB_USER>/WordHunt`.
  - **Test devices:** Reinstall a fresh APK built with the new `CDN_BASE_URL` (older APKs still point to `abracadabluu`).

---

## Progress Log
- **2026-12-20:** Created `plan.md` with exact file/line inventory from full repository scan (`abracadabluu`, `chaptain-chamerica`, `CDN_BASE_URL`). Pending official GitHub username and repo transfer.
