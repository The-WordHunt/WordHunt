# WordHunt CDN Pack Builder (`tools/cdn_builder/`)

Builds static `.json.gz` dictionary & campaign level packs plus `manifest.json` (with SHA-256 checksums and `< 45 MiB` file-size verification) for hosting in a **separate public GitHub repository** (e.g., `wordhunt-cdn-data`) served globally via **jsDelivr CDN** or **GitHub Pages** — zero credit card required.

---

## 1. Quick Smoke Test (`--sample`)

Generate a self-contained sample dataset (`dict_a.json.gz`…`dict_z.json.gz`, `levels_0001_0100.json.gz`, and `manifest.json`):

```bash
python3 tools/cdn_builder/build_cdn_packs.py --sample --out /tmp/cdn_test
```

This verifies deterministic gzipping, SHA-256 integrity, and JSON schema structure in under 1 second.

---

## 2. Full Production Dictionary + Levels Build (Local PC or Google Colab)

### Recommended Single Dictionary Source (Kaikki / Wiktionary Combined English Dump)
Instead of clicking dozens of letter index links manually, download or stream **one** combined English JSONL file from Kaikki:
- **URL:** `https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl` (or `.jsonl.gz` if mirrored/compressed locally)
- Download locally or in Colab:
  ```bash
  curl -L -o kaikki-en.jsonl https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl
  ```

### Campaign Levels Folder (`--levels-input`)
Place curated `.txt` or `.txt.gz` files named `level_0001.txt` … `level_10000.txt` inside a folder (e.g., `./campaign_levels/`).
- Line 1 (if <= 14 words and no trailing `.`, `!`, or `?`) becomes the passage headline; remaining lines become paragraph body.
- Word counts are validated against the `LevelSpec.offlineCampaignWordCount` curve (`1,000` words at Level 1 → `20,000` words at Level 10,000). Pass `--allow-short-levels` only for local experiments.

### Build Command
```bash
python3 tools/cdn_builder/build_cdn_packs.py \
  --dict-input ./kaikki-en.jsonl \
  --wordnet-bin app/src/main/assets/wordnet_lexicon.bin \
  --levels-input ./campaign_levels \
  --out ./dist_cdn \
  --content-version 2026.12.17.1
```

Every output `.json.gz` file is automatically checked to stay under **45 MiB** (well below jsDelivr's 50 MB and GitHub's 100 MB per-file caps).

---

## 3. Hosting on a Separate Public GitHub Repo (`wordhunt-cdn-data`)

Keep CDN data in its own dedicated repo so the Android app repo stays small and fast:

```bash
# 1. Create/clone an empty public GitHub repo named wordhunt-cdn-data
git clone https://github.com/<your-username>/wordhunt-cdn-data.git
cd wordhunt-cdn-data

# 2. Copy generated manifest + dict/ + levels/ from dist_cdn
cp -r /path/to/WordHunt/dist_cdn/* .

# 3. Commit and push to main (and optionally tag a version for immutable CDN caching)
git add manifest.json dict levels
git commit -m "Publish WordHunt CDN packs v2026.12.17.1"
git push origin main

# Optional immutable release tag:
git tag v1
git push origin v1
```

---

## 4. Configuring `CDN_BASE_URL` in the Android App

Choose either **jsDelivr** (recommended) or **GitHub Pages**:
- **jsDelivr (`@main` or `@v1` tag):**
  `https://cdn.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main`
- **GitHub Pages (Settings → Pages → Deploy from `main` / root):**
  `https://<your-username>.github.io/wordhunt-cdn-data`

Set it in your root `.env` (or AI Studio Secrets panel):
```properties
CDN_BASE_URL=https://cdn.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main
```

### Cache Busting / Purging on jsDelivr
- If you overwrite `manifest.json` on `@main`, jsDelivr caches `@main` files briefly; you can purge immediately via:
  `https://purge.jsdelivr.net/gh/<your-username>/wordhunt-cdn-data@main/manifest.json`
- For large updates, bumping a Git tag (`@v1` → `@v2`) gives instant global cache updates without waiting for TTL expiry.
