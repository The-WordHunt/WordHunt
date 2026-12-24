# WordHunt CDN Pack Builder (`tools/cdn_builder/`)

Builds static `.json.gz` dictionary & campaign level packs plus `manifest.json` (with SHA-256 checksums, Kaikki noise filtering, and mobile RAM safety caps) for hosting in a **separate public GitHub repository** (e.g., `wordhunt-cdn-data`) served globally via **jsDelivr CDN** or **GitHub Pages** — zero credit card required.

---

## 1. Quick Smoke Test (`--sample`)

Generate a self-contained sample dataset (`dict_a.json.gz`…`dict_z.json.gz`, `levels_0001_0100.json.gz`, and `manifest.json`):

```bash
python3 tools/cdn_builder/build_cdn_packs.py --sample --out /tmp/cdn_test
```

This verifies deterministic gzipping, SHA-256 integrity, and JSON schema structure in under 1 second.

---

## 2. Mobile-Friendly 1-Command Google Colab (Production Dictionary Publish)

For Android phone / Google Colab users updating **only `dict/*.json.gz`** on an existing `wordhunt-cdn-data` repository while keeping existing `levels/` batches intact via `--preserve-manifest`:

Run these two flat lines in a Colab cell (no Python indentation needed; store `GITHUB_TOKEN` in Colab **Secrets** or enter when prompted):

```bash
!git clone --depth 1 https://github.com/The-WordHunt/WordHunt.git /content/WordHunt
!python3 /content/WordHunt/tools/cdn_builder/colab_publish_dict.py --github-user <YOUR_GITHUB_USER>
```

What `colab_publish_dict.py` automatically handles:
1. Clones `https://github.com/<YOUR_GITHUB_USER>/wordhunt-cdn-data.git`.
2. Downloads Kaikki's combined English JSONL (`kaikki.org-dictionary-English.jsonl`) with resume support.
3. Filters noisy `form-of` / `alt-of` / `obsolete` / `archaic` stubs & `[[wikilinks]]` (retaining words present in `wordnet_lexicon.bin`, `word_freq.bin`, and `cmudict_rhyme.bin`), merges WordNet baseline entries, and caps every `dict_<letter>.json.gz` at **<= 4 MiB compressed / <= 15 MiB uncompressed** for low-RAM Android phones.
4. Passes `--preserve-manifest` so existing `levelBatches` stay untouched.
5. Commits & pushes `manifest.json` + `dict/` and prints the jsDelivr **CDN** & **Purge** URLs.

---

## 2B. Mobile Colab: Publish Broad Topics & Initial 15-Day News (`colab_publish_topics.py`)

To build all **50 Knowledge Topics (`topics/topic_*.json.gz`)** plus initial **15-day Rolling News (`news/*.json.gz`)** on an Android phone in Google Colab while keeping existing `dict/` and `levels/` intact via `--preserve-manifest`:

```bash
!git clone --depth 1 https://github.com/The-WordHunt/WordHunt.git /content/WordHunt
!python3 /content/WordHunt/tools/cdn_builder/colab_publish_topics.py --github-user <YOUR_GITHUB_USER>
```

Useful flags:
- `--per-topic 25`: Number of articles per topic pack (resumable via `/content/cdn_work/topics_checkpoint.json`).
- `--days 15`: Rolling news retention window (articles older than 15 days are pruned automatically).
- `--skip-news` / `--skip-topics`: Update only one feed domain.
- `--dry-run`: Build and validate without pushing.

---

## 2C. Automatic Daily News Sync via GitHub Actions (`sync-daily-news.yml`)

Keep `wordhunt-cdn-data` updated every day automatically (with **15-day rolling deletion** so old news never piles up):

1. In your **`wordhunt-cdn-data`** GitHub repository, copy these files from `tools/cdn_builder/cdn_repo_workflows/`:
   - `.github/workflows/sync-daily-news.yml` (runs daily at `01:30 UTC` + manual `Run workflow` button, executes `sync_news_topics.py --build-news --days 15 --preserve-manifest manifest.json --out .`, pushes only changed `news/` + `manifest.json`, and purges jsDelivr cache).
   - *(Optional maintenance)* `.github/workflows/compact-git-history.yml` (manual `workflow_dispatch` workflow requiring typing `COMPACT` to squash commit history into a single clean snapshot if `.git` history grows large after months of daily runs).
2. Enable write permissions in **`wordhunt-cdn-data`**:
   - Open **Settings → Actions → General → Workflow permissions** → select **Read and write permissions** → **Save**.
3. Open **Actions → WordHunt Daily News CDN Sync → Run workflow** once to test immediately.

---

## 2D. Mobile Colab: Publish 10,000 Campaign Levels (`colab_publish_levels.py`)

Builds and pushes **2D Reading-Maturity** campaign batches (`levels/levels_0001_0100.json.gz` … `levels/levels_9901_10000.json.gz`, cycling across 20 reading domains and sorted from simplest → richest inside *every* batch) while preserving existing `dict/`, `news/`, and `topics/` via `--preserve-manifest`:

```bash
!git clone --depth 1 https://github.com/The-WordHunt/WordHunt.git /content/WordHunt
!python3 /content/WordHunt/tools/cdn_builder/colab_publish_levels.py --github-user <YOUR_GITHUB_USER> --batch-start 1 --batch-end 25
```

Because 100 batches (10,000 full passages scaling up to 20,000 words each) take time to fetch cleanly, run them in safe Colab chunks (`levels_corpus_checkpoint.json` resumes automatically if interrupted):
- Chunk 1: `--batch-start 1 --batch-end 25`
- Chunk 2: `--batch-start 26 --batch-end 50`
- Chunk 3: `--batch-start 51 --batch-end 75`
- Chunk 4: `--batch-start 76 --batch-end 100`

*(Note: Batch 1 `level_0001.txt` + `level_0002..0100.txt.gz` is already bundled inside the Android APK in `app/src/main/assets/levels/` as **Geography** for instant 100% offline launch; running `--batch-start 1 --batch-end 25` also publishes `levels_0001_0100.json.gz` on CDN cleanly alongside `levels_0101_0200.json.gz`+.)*

### Syncing Rebuilt Batch 1 (`Geography`) to `wordhunt-cdn-data`
After updating the bundled Batch 1 files in `app/src/main/assets/levels/`:

1. Build `levels/levels_0001_0100.json.gz` and automatically recompute its **SHA-256** checksum & byte size in `manifest.json` (preserving `dict/`, `topics/`, `news/`, and Batches `2..100`):
   ```bash
   python3 tools/cdn_builder/build_cdn_packs.py \
     --levels-input ./app/src/main/assets/levels \
     --preserve-manifest ./wordhunt-cdn-data/manifest.json \
     --out ./wordhunt-cdn-data \
     --content-version <YYYY.MM.DD.N>
   ```
2. Verify the updated `levels/levels_0001_0100.json.gz` entry (`sha256`, `compressedBytes`, `startLevel: 1`, `endLevel: 100`, `levelCount: 100`) in `./wordhunt-cdn-data/manifest.json`, commit & push both files to `wordhunt-cdn-data` (`main`), and purge jsDelivr:
   ```text
   https://purge.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main/manifest.json
   https://purge.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main/levels/levels_0001_0100.json.gz
   ```
   *(Current local build check: `compressedBytes = 260513`, `sha256 = 8b3ecf7979cb005a9b49c00da790887fe78993ca3c1229fdfdc0a4df75e7b71b`; verify manually with `sha256sum ./wordhunt-cdn-data/levels/levels_0001_0100.json.gz`.)*

---

## 3. Manual CLI Usage (Kaikki + Topics/News + `--preserve-manifest` + Levels)

### Dictionary-Only Incremental Build (Preserving Existing `levels/`, `topics/`, `news/`)
```bash
python3 tools/cdn_builder/build_cdn_packs.py \
  --download-kaikki \
  --preserve-manifest ./wordhunt-cdn-data/manifest.json \
  --out ./wordhunt-cdn-data \
  --content-version 2026.12.17.2
```

### Offline Sample Check for News & Topics (`--sample`)
```bash
python3 tools/cdn_builder/sync_news_topics.py --sample --out /tmp/cdn_feeds
```

### Campaign Levels Build (`--levels-input`, Preserving Existing `dict/`, `topics/`, `news/`)
Place `.txt` or `.txt.gz` files named `level_0001.txt` … `level_10000.txt` inside `./campaign_levels/`:
- Line 1 (if <= 14 words and no trailing `.`, `!`, or `?`) becomes the passage headline; remaining lines become paragraph body.
- Word counts are validated against `LevelSpec.offlineCampaignWordCount` (`1,000` words at Level 1 → `20,000` words at Level 10,000). Pass `--allow-short-levels` only for local experiments.

```bash
python3 tools/cdn_builder/build_cdn_packs.py \
  --levels-input ./campaign_levels \
  --preserve-manifest ./wordhunt-cdn-data/manifest.json \
  --out ./wordhunt-cdn-data \
  --content-version 2026.12.17.3
```

Every output `.json.gz` file is automatically checked to stay under **4 MiB compressed / 15 MiB uncompressed** (dictionary packs), **5 MiB compressed** (topics/news packs), and **45 MiB** (level batches, safely below jsDelivr's 50 MB and GitHub's 100 MB per-file caps).

---

## 4. Configuring `CDN_BASE_URL` & Purging jsDelivr Cache

- **jsDelivr (`@main` or immutable `@v1` tag):**
  `https://cdn.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main`
- **GitHub Pages (Settings → Pages → Deploy from `main` / root):**
  `https://<your-username>.github.io/wordhunt-cdn-data`

Set it in your root `.env`, AI Studio **Secrets**, or GitHub Actions Variables/Secrets:
```properties
CDN_BASE_URL=https://cdn.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main
```

### Cache Busting / Purging on jsDelivr
- After updating `manifest.json` on `@main`, purge immediately by opening:
  `https://purge.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main/manifest.json`
- Note: Use `@main` (not a frozen `@v1` tag) when using the daily rolling news workflow so players receive updated `news/` and `manifest.json` every day.
