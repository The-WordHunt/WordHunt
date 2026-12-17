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
!git clone --depth 1 https://github.com/chaptain-chamerica/WordHunt.git /content/WordHunt
!python3 /content/WordHunt/tools/cdn_builder/colab_publish_dict.py --github-user <YOUR_GITHUB_USER>
```

What `colab_publish_dict.py` automatically handles:
1. Clones `https://github.com/<YOUR_GITHUB_USER>/wordhunt-cdn-data.git`.
2. Downloads Kaikki's combined English JSONL (`kaikki.org-dictionary-English.jsonl`) with resume support.
3. Filters noisy `form-of` / `alt-of` / `obsolete` / `archaic` stubs & `[[wikilinks]]` (retaining words present in `wordnet_lexicon.bin`, `word_freq.bin`, and `cmudict_rhyme.bin`), merges WordNet baseline entries, and caps every `dict_<letter>.json.gz` at **<= 4 MiB compressed / <= 15 MiB uncompressed** for low-RAM Android phones.
4. Passes `--preserve-manifest` so existing `levelBatches` stay untouched.
5. Commits & pushes `manifest.json` + `dict/` and prints the jsDelivr **CDN** & **Purge** URLs.

---

## 3. Manual CLI Usage (Kaikki + `--preserve-manifest` + Levels)

### Dictionary-Only Incremental Build (Preserving Existing `levels/`)
```bash
python3 tools/cdn_builder/build_cdn_packs.py \
  --download-kaikki \
  --preserve-manifest ./wordhunt-cdn-data/manifest.json \
  --out ./wordhunt-cdn-data \
  --content-version 2026.12.17.2
```

### Campaign Levels Build (`--levels-input`, Preserving Existing `dict/`)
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

Every output `.json.gz` file is automatically checked to stay under **4 MiB compressed / 15 MiB uncompressed** (dictionary packs) and **45 MiB** (level batches, safely below jsDelivr's 50 MB and GitHub's 100 MB per-file caps).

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
- For full production releases, tagging (`git tag v1 && git push origin v1`) and pointing `CDN_BASE_URL` to `@v1` avoids stale edge caches completely.
