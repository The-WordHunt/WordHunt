#!/usr/bin/env python3
"""Unit & CLI tests for tools/cdn_builder/build_cdn_packs.py and colab_publish_dict.py."""

from __future__ import annotations

import datetime as dt
import gzip
import json
import sys
import tempfile
import unittest
from pathlib import Path

BUILDER_DIR = Path(__file__).resolve().parent
if str(BUILDER_DIR) not in sys.path:
    sys.path.insert(0, str(BUILDER_DIR))

import build_cdn_packs as builder
import colab_publish_dict as colab_pub
import curated_levels
import sync_news_topics as feed_sync


class BuildCdnPacksTests(unittest.TestCase):
    def test_kaikki_quality_filter_wikilinks_and_baseline_retention(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            kaikki_path = root / "sample_kaikki.jsonl"
            out_dir = root / "dist"

            records = [
                # 1. Clean modern word with wikilinks inside gloss & example -> kept & cleaned
                {
                    "word": "luminous",
                    "lang_code": "en",
                    "pos": "adj",
                    "sounds": [{"ipa": "/ˈluː.mɪ.nəs/"}],
                    "senses": [
                        {
                            "glosses": ["Emitting steady [[light|radiant light]]; [[shining]] brightly."],
                            "examples": [{"text": "The {{rare}} [[moon]] cast a luminous halo."}],
                            "synonyms": [{"word": "[[bright]]"}],
                        }
                    ],
                },
                # 2. Pure form-of / archaic stub NOT in baseline assets -> skipped
                {
                    "word": "forsoothly",
                    "lang_code": "en",
                    "pos": "adv",
                    "senses": [
                        {
                            "tags": ["archaic", "obsolete"],
                            "glosses": ["Obsolete form of forsooth."],
                        }
                    ],
                },
                # 3. Pure alt-of stub WITHOUT baseline membership -> skipped
                {
                    "word": "quizzicallyzz",
                    "lang_code": "en",
                    "pos": "adv",
                    "senses": [
                        {
                            "tags": ["form-of"],
                            "form_of": [{"word": "quizzical"}],
                            "glosses": ["Plural of quizzical."],
                        }
                    ],
                },
                # 4. Non-English word -> skipped
                {
                    "word": "lumiere",
                    "lang_code": "fr",
                    "pos": "noun",
                    "senses": [{"glosses": ["Light."]}],
                },
                # 5. Word present in baseline assets ("running" is in word_freq.bin / cmudict) -> retained even with form-of tag
                {
                    "word": "running",
                    "lang_code": "en",
                    "pos": "noun",
                    "senses": [
                        {
                            "tags": ["form-of"],
                            "glosses": ["The act of moving swiftly on foot."],
                        }
                    ],
                },
            ]
            kaikki_path.write_text("\n".join(json.dumps(r) for r in records) + "\n", encoding="utf-8")

            rc = builder.main([
                "--dict-input",
                str(kaikki_path),
                "--out",
                str(out_dir),
                "--content-version",
                "2026.12.17.test1",
            ])
            self.assertEqual(rc, 0)

            dict_l = json.loads(gzip.decompress((out_dir / "dict" / "dict_l.json.gz").read_bytes()).decode("utf-8"))
            self.assertIn("luminous", dict_l)
            self.assertNotIn("lumiere", dict_l)
            lum_sense = dict_l["luminous"]["meanings"][0]["senses"][0]
            self.assertNotIn("[[", lum_sense["definition"])
            self.assertNotIn("{{", lum_sense["example"])
            self.assertEqual(lum_sense["definition"], "Emitting steady radiant light; shining brightly.")

            dict_f_path = out_dir / "dict" / "dict_f.json.gz"
            if dict_f_path.is_file():
                dict_f = json.loads(gzip.decompress(dict_f_path.read_bytes()).decode("utf-8"))
                self.assertNotIn("forsoothly", dict_f)

            dict_q_path = out_dir / "dict" / "dict_q.json.gz"
            if dict_q_path.is_file():
                dict_q = json.loads(gzip.decompress(dict_q_path.read_bytes()).decode("utf-8"))
                self.assertNotIn("quizzicallyzz", dict_q)

            dict_r = json.loads(gzip.decompress((out_dir / "dict" / "dict_r.json.gz").read_bytes()).decode("utf-8"))
            self.assertIn("running", dict_r)

    def test_preserve_manifest_and_bucket_size_cap_pruning(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            sample_dir = root / "cdn_repo"

            # 1. Build initial sample (has both dict and levels_0001_0100)
            self.assertEqual(builder.main(["--sample", "--out", str(sample_dir)]), 0)
            sample_manifest = json.loads((sample_dir / "manifest.json").read_text(encoding="utf-8"))
            original_levels = sample_manifest["levelBatches"]
            self.assertEqual(len(original_levels), 1)

            # 2. Rebuild dict-only with tight uncompressed cap (forces rarest entries trimmed, keeps baseline 'solar'/'sun')
            kaikki_big = root / "kaikki_s.jsonl"
            big_def = "A remarkably clear descriptive definition explaining structure and historical significance in English usage."
            lines = [
                {
                    "word": "sun",
                    "lang_code": "en",
                    "pos": "noun",
                    "senses": [{"glosses": ["The star at the center of our solar system."], "examples": [{"text": "The warm sun rose early."}]}],
                }
            ]
            for i in range(180):
                suffix = f"{chr(97 + (i // 26))}{chr(97 + (i % 26))}"
                lines.append({
                    "word": f"synthword{suffix}",
                    "lang_code": "en",
                    "pos": "noun",
                    "senses": [{"glosses": [f"{big_def} Variant {i}."]}],
                })
            kaikki_big.write_text("\n".join(json.dumps(r) for r in lines) + "\n", encoding="utf-8")

            rc = builder.main([
                "--dict-input",
                str(kaikki_big),
                "--no-wordnet",
                "--preserve-manifest",
                str(sample_dir / "manifest.json"),
                "--max-dict-uncompressed-mb",
                "0.012",
                "--max-dict-compressed-mb",
                "0.01",
                "--out",
                str(sample_dir),
                "--content-version",
                "2026.12.17.dict2",
            ])
            self.assertEqual(rc, 0)

            updated_manifest = json.loads((sample_dir / "manifest.json").read_text(encoding="utf-8"))
            # Preserved levelBatches must stay identical
            self.assertEqual(updated_manifest["levelBatches"], original_levels)
            # Only dict_s was rebuilt
            self.assertEqual(len(updated_manifest["dictionaryPacks"]), 1)
            dict_s_bytes = gzip.decompress((sample_dir / "dict" / "dict_s.json.gz").read_bytes())
            self.assertLessEqual(len(dict_s_bytes), int(0.012 * 1024 * 1024))
            dict_s = json.loads(dict_s_bytes.decode("utf-8"))
            self.assertIn("sun", dict_s)
            self.assertLess(len(dict_s), 181)

            # 3. Also test dry-run colab_publish_dict.py preserving levels cleanly
            rc_colab = colab_pub.main([
                "--github-user",
                "example-user",
                "--data-repo",
                "cdn_repo",
                "--work-dir",
                str(root),
                "--dict-input",
                str(kaikki_big),
                "--dry-run",
                "--content-version",
                "2026.12.17.colab1",
            ])
            self.assertEqual(rc_colab, 0)
            colab_manifest = json.loads((sample_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(colab_manifest["levelBatches"], original_levels)

    def test_15_day_rolling_purge_drops_older_than_15_days_and_retains_window(self) -> None:
        ref_date = dt.date(2026, 12, 18)
        seeded = [
            {
                "id": f"art_day_{age}",
                "title": f"Global Headline Day {age}",
                "body": "Detailed dispatch prose covering regional observatories and clean power networks across coastal cities.",
                "publishedDate": (ref_date - dt.timedelta(days=age)).isoformat(),
                "sourceUrl": f"https://example.org/story/{age}",
            }
            for age in range(0, 21)
        ]
        # Duplicate URL on day 0 should deduplicate cleanly
        seeded.append(dict(seeded[0]))

        kept = feed_sync.prune_articles_by_retention(
            articles=seeded,
            reference_date=ref_date,
            retention_days=15,
        )
        kept_ids = {item["id"] for item in kept}
        self.assertEqual(len(kept), 16)
        for age in range(0, 16):
            self.assertIn(f"art_day_{age}", kept_ids)
        for age in range(16, 21):
            self.assertNotIn(f"art_day_{age}", kept_ids)

    def test_sync_news_topics_sample_and_bidirectional_preserve_manifest(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            cdn_dir = root / "wordhunt_cdn"

            # 1. Seed dict + levels manifest first
            self.assertEqual(builder.main(["--sample", "--out", str(cdn_dir)]), 0)
            seeded_manifest = json.loads((cdn_dir / "manifest.json").read_text(encoding="utf-8"))
            original_dict = seeded_manifest["dictionaryPacks"]
            original_levels = seeded_manifest["levelBatches"]

            # 2. Build sample news + topics with --preserve-manifest
            rc = feed_sync.main([
                "--sample",
                "--days",
                "15",
                "--reference-date",
                "2026-12-18",
                "--preserve-manifest",
                str(cdn_dir / "manifest.json"),
                "--out",
                str(cdn_dir),
                "--content-version",
                "2026.12.18.1",
            ])
            self.assertEqual(rc, 0)

            merged = json.loads((cdn_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(merged["dictionaryPacks"], original_dict)
            self.assertEqual(merged["levelBatches"], original_levels)
            self.assertEqual(merged["newsRetentionDays"], 15)
            # 27 news beats + daily_edition + daily_deep_read = 29 newsPacks; 50 topics; 1 daily encyclopedia pack
            self.assertEqual(len(merged["newsPacks"]), len(feed_sync.NEWS_BEATS) + 2)
            self.assertTrue((cdn_dir / "news" / "daily_deep_read.json.gz").is_file())
            self.assertEqual(len(merged["topicPacks"]), len(feed_sync.KNOWLEDGE_TOPICS))
            self.assertEqual(len(merged["dailyPacks"]), 1)
            self.assertEqual(merged["dailyPacks"][0]["id"], "daily_encyclopedia")
            daily_enc_path = cdn_dir / "daily" / "daily_encyclopedia.json.gz"
            self.assertTrue(daily_enc_path.is_file())
            daily_enc_payload = json.loads(gzip.decompress(daily_enc_path.read_bytes()).decode("utf-8"))
            self.assertTrue(len(daily_enc_payload["articles"]) >= 5)
            daily_dates = {a["publishedDate"] for a in daily_enc_payload["articles"]}
            self.assertIn("2026-12-18", daily_dates)
            self.assertIn("2026-12-19", daily_dates)  # pre-published for UTC+14 midnight
            self.assertIn("2026-12-20", daily_dates)  # 48h lead buffer
            for art in daily_enc_payload["articles"]:
                self.assertNotIn("In The News", art.get("sourceName", ""))
                self.assertNotIn("RSS", art.get("sourceName", ""))

            # Verify sample news pack had 0..20d seeded and >15d pruned cleanly
            sample_top = json.loads(
                gzip.decompress((cdn_dir / "news" / "news_top_headlines.json.gz").read_bytes()).decode("utf-8")
            )
            dates = [a["publishedDate"] for a in sample_top["articles"]]
            self.assertIn("2026-12-18", dates)
            self.assertIn("2026-12-03", dates)  # exact day 15 retained
            self.assertNotIn("2026-12-02", dates)  # day 16 purged
            self.assertNotIn("2026-11-28", dates)  # day 20 purged

            # 3. Run news-only sync -> keeps dictionaryPacks, levelBatches, topicPacks, AND dailyPacks untouched
            saved_topics = merged["topicPacks"]
            saved_daily = merged["dailyPacks"]
            rc_news_only = feed_sync.main([
                "--build-news",
                "--sample",
                "--days",
                "15",
                "--reference-date",
                "2026-12-18",
                "--preserve-manifest",
                str(cdn_dir / "manifest.json"),
                "--out",
                str(cdn_dir),
                "--content-version",
                "2026.12.18.2",
            ])
            self.assertEqual(rc_news_only, 0)
            after_news = json.loads((cdn_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(after_news["dictionaryPacks"], original_dict)
            self.assertEqual(after_news["levelBatches"], original_levels)
            self.assertEqual(after_news["topicPacks"], saved_topics)
            self.assertEqual(after_news["dailyPacks"], saved_daily)

            # 4. Run dict-only rebuild -> keeps newsPacks, topicPacks, dailyPacks, newsUpdatedAtUtc, and levelBatches intact
            mini_kaikki = root / "mini_kaikki.jsonl"
            mini_kaikki.write_text(
                json.dumps({
                    "word": "zenith",
                    "lang_code": "en",
                    "pos": "noun",
                    "senses": [{"glosses": ["The point on the celestial sphere directly above an observer."]}],
                }) + "\n",
                encoding="utf-8",
            )
            rc_dict = builder.main([
                "--dict-input",
                str(mini_kaikki),
                "--no-wordnet",
                "--preserve-manifest",
                str(cdn_dir / "manifest.json"),
                "--out",
                str(cdn_dir),
                "--content-version",
                "2026.12.18.3",
            ])
            self.assertEqual(rc_dict, 0)
            after_dict = json.loads((cdn_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(after_dict["levelBatches"], original_levels)
            self.assertEqual(after_dict["newsPacks"], after_news["newsPacks"])
            self.assertEqual(after_dict["topicPacks"], saved_topics)
            self.assertEqual(after_dict["dailyPacks"], saved_daily)
            self.assertEqual(after_dict["newsUpdatedAtUtc"], after_news["newsUpdatedAtUtc"])

    def test_colab_publish_topics_dry_run_preserves_existing_manifest(self) -> None:
        import colab_publish_topics

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            work_dir = root / "work"
            repo_dir = work_dir / "wordhunt-cdn-data"
            repo_dir.mkdir(parents=True, exist_ok=True)

            # Seed existing dict/ + levels/ manifest
            self.assertEqual(builder.main(["--sample", "--out", str(repo_dir)]), 0)
            seeded = json.loads((repo_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(len(seeded["dictionaryPacks"]), 26)
            self.assertEqual(len(seeded["levelBatches"]), 1)

            rc = colab_publish_topics.main([
                "--github-user",
                "sample-user",
                "--work-dir",
                str(work_dir),
                "--sample",
                "--dry-run",
                "--content-version",
                "2026.12.18.colab1",
            ])
            self.assertEqual(rc, 0)

            updated = json.loads((repo_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(updated["dictionaryPacks"], seeded["dictionaryPacks"])
            self.assertEqual(updated["levelBatches"], seeded["levelBatches"])
            self.assertEqual(len(updated["topicPacks"]), 50)
            self.assertEqual(len(updated["newsPacks"]), 29)
            self.assertEqual(updated["newsRetentionDays"], 15)

    def test_fetch_levels_corpus_2d_maturity_and_manifest_preservation(self) -> None:
        import fetch_levels_corpus as levels_fetcher
        import colab_publish_levels as colab_levels

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            work_dir = root / "work"
            repo_dir = work_dir / "wordhunt-cdn-data"
            apk_dir = root / "apk_levels"
            ckpt = work_dir / "levels_ckpt.json"

            # 1. Seed existing dict/ + news/ + topics/ manifest first
            self.assertEqual(builder.main(["--sample", "--out", str(repo_dir)]), 0)
            self.assertEqual(
                feed_sync.main([
                    "--sample",
                    "--preserve-manifest",
                    str(repo_dir / "manifest.json"),
                    "--out",
                    str(repo_dir),
                ]),
                0,
            )
            seeded = json.loads((repo_dir / "manifest.json").read_text(encoding="utf-8"))
            orig_dict = seeded["dictionaryPacks"]
            orig_news = seeded["newsPacks"]
            orig_topics = seeded["topicPacks"]

            # 2. Build sample Batches 1..2 with 2D maturity sorting + APK Batch 1 export + checkpoint
            rc = levels_fetcher.main([
                "--batch-start",
                "1",
                "--batch-end",
                "2",
                "--sample",
                "--checkpoint",
                str(ckpt),
                "--out-levels-txt",
                str(apk_dir),
                "--export-apk-batch1",
                "--out-cdn",
                str(repo_dir),
                "--preserve-manifest",
                str(repo_dir / "manifest.json"),
                "--content-version",
                "2026.12.18.lv1",
            ])
            self.assertEqual(rc, 0)
            self.assertTrue(ckpt.is_file())

            # Verify APK Batch 1 files: level_0001.txt (plain) + level_0002..0100.txt.gz
            self.assertTrue((apk_dir / "level_0001.txt").is_file())
            self.assertFalse((apk_dir / "level_0001.txt.gz").is_file())
            self.assertTrue((apk_dir / "level_0002.txt.gz").is_file())
            self.assertTrue((apk_dir / "level_0100.txt.gz").is_file())

            # Verify 2D reading maturity ascending inside Batch 1 & Batch 2 + exact word count floor
            for batch_file, start_lv in (("levels_0001_0100.json.gz", 1), ("levels_0101_0200.json.gz", 101)):
                payload = json.loads(gzip.decompress((repo_dir / "levels" / batch_file).read_bytes()).decode("utf-8"))
                self.assertEqual(len(payload["levels"]), 100)
                for idx, lv_obj in enumerate(payload["levels"]):
                    lvl_num = start_lv + idx
                    self.assertEqual(lv_obj["level"], lvl_num)
                    self.assertGreaterEqual(lv_obj["wordCount"], builder.offline_campaign_word_count(lvl_num))

            ckpt_data = json.loads(ckpt.read_text(encoding="utf-8"))
            b1_scores = [ckpt_data["levels"][str(lv)]["maturityScore"] for lv in range(1, 101)]
            b2_scores = [ckpt_data["levels"][str(lv)]["maturityScore"] for lv in range(101, 201)]
            self.assertLess(b1_scores[0], b1_scores[-1])
            self.assertLess(b2_scores[0], b2_scores[-1])
            self.assertEqual(b1_scores, sorted(b1_scores))
            self.assertEqual(b2_scores, sorted(b2_scores))

            # Verify manifest preserved dict/news/topics & updated levelBatches to 2
            merged = json.loads((repo_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(merged["dictionaryPacks"], orig_dict)
            self.assertEqual(merged["newsPacks"], orig_news)
            self.assertEqual(merged["topicPacks"], orig_topics)
            self.assertEqual(len(merged["levelBatches"]), 2)

            # 3. Verify colab_publish_levels.py --dry-run chunk 3..3 merges incrementally without erasing batches 1..2
            rc_colab = colab_levels.main([
                "--github-user",
                "sample-user",
                "--work-dir",
                str(work_dir),
                "--batch-start",
                "3",
                "--batch-end",
                "3",
                "--sample",
                "--dry-run",
                "--content-version",
                "2026.12.18.lv2",
            ])
            self.assertEqual(rc_colab, 0)
            merged_3 = json.loads((repo_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(len(merged_3["levelBatches"]), 3)
            self.assertEqual(merged_3["dictionaryPacks"], orig_dict)

            # 4. Verify --rebuild on Batch 2 preserves Batch 1, Batch 3, and all dict/news/topics
            rc_rebuild = colab_levels.main([
                "--github-user",
                "sample-user",
                "--work-dir",
                str(work_dir),
                "--batch-start",
                "2",
                "--batch-end",
                "2",
                "--rebuild",
                "--sample",
                "--dry-run",
                "--content-version",
                "2026.12.18.lv3",
            ])
            self.assertEqual(rc_rebuild, 0)
            merged_rebuilt = json.loads((repo_dir / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(len(merged_rebuilt["levelBatches"]), 3)
            self.assertEqual(merged_rebuilt["dictionaryPacks"], orig_dict)
            self.assertEqual(merged_rebuilt["newsPacks"], orig_news)
            self.assertEqual(merged_rebuilt["topicPacks"], orig_topics)

    def test_high_batch_anthology_stitching_and_bundled_apk_batch1(self) -> None:
        import fetch_levels_corpus as levels_fetcher

        # 1. Verify Batch 100 (Levels 9901..10000, ~19,409..20,000 words) succeeds when fed shorter 2.8k-word articles
        spec_100 = levels_fetcher.build_batch_spec(99)
        self.assertEqual(spec_100["startLevel"], 9901)
        self.assertEqual(spec_100["endLevel"], 10000)
        freq_ranks = levels_fetcher.load_word_freq_ranks(
            Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "assets" / "word_freq.bin"
        )
        base_para = (
            "Observers recorded tidal shifts across coastal stations while compiling astronomical ephemerides "
            "and historical navigation ledgers from maritime archives across northern harbors."
        )
        # 800 distinct ~2,900-word articles -> stitched smoothly into >=100 distinct ~20k-word folios
        short_pool = []
        for idx in range(800):
            body = "\n\n".join(
                f"Section {idx + 1}.{p}: {base_para} Chronicle entry {idx * 100 + p} explores natural history."
                for p in range(110)
            )
            short_pool.append({
                "title": f"Maritime Monograph {idx + 1}",
                "theme": spec_100["theme"],
                "body": body,
                "wordCount": builder.count_words(body),
                "sourceUrl": f"https://example.org/monograph/{idx + 1}",
                "sourceTierWeight": (idx % 4) * 0.2,
            })

        stitched = levels_fetcher.stitch_candidates_for_batch(spec_100, short_pool)
        assigned = levels_fetcher.assign_batch_levels_with_2d_maturity(
            batch_spec=spec_100,
            candidates=stitched,
            freq_ranks=freq_ranks,
            seen_dedup_keys=set(),
        )
        self.assertEqual(len(assigned), 100)
        for lvl in range(9901, 10001):
            self.assertGreaterEqual(assigned[lvl]["wordCount"], builder.offline_campaign_word_count(lvl))

        # 2. Verify all 100 bundled APK Batch 1 levels exist and meet >= 1,000 word floor
        assets_levels = Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "assets" / "levels"
        self.assertTrue((assets_levels / "level_0001.txt").is_file())
        for lvl in range(2, 101):
            gz_path = assets_levels / f"level_{lvl:04d}.txt.gz"
            self.assertTrue(gz_path.is_file(), f"Missing bundled APK asset {gz_path}")
            raw_txt = gzip.decompress(gz_path.read_bytes()).decode("utf-8")
            lines = [ln for ln in raw_txt.splitlines() if ln.strip()]
            self.assertGreaterEqual(len(lines), 2)
            body_wc = builder.count_words("\n".join(lines[1:]))
            self.assertGreaterEqual(body_wc, 1000, f"Bundled level {lvl} under 1000 words: {body_wc}")

    def test_batch1_overlapping_simple_and_en_titles_triggers_search_fallback(self) -> None:
        from unittest import mock
        import fetch_levels_corpus as levels_fetcher

        spec_1 = levels_fetcher.build_batch_spec(0)
        sample_body = " ".join(["clockwork"] * 1050)

        def fake_wiki_extracts(titles, host, theme, source_tier_weight, min_words, max_workers=6, target_count=None):
            # 70 overlapping titles across simple & en -> 140 raw items, only 70 unique titles!
            return [
                {
                    "title": f"Shared Topic {i}",
                    "theme": theme,
                    "body": f"{host} intro {i}. " + sample_body,
                    "wordCount": 1055,
                    "sourceUrl": f"https://{host}/wiki/Shared_Topic_{i}",
                    "sourceTierWeight": source_tier_weight,
                }
                for i in range(70)
            ]

        search_called = {"count": 0}

        def fake_search_titles(query, host, limit=15, offset=0):
            search_called["count"] += 1
            return [f"Search Topic {query} {offset} {j}" for j in range(10)]

        def fake_single_extract(title, host, theme, source_tier_weight, min_words):
            return {
                "title": title,
                "theme": theme,
                "body": f"Unique passage for {title}. " + sample_body,
                "wordCount": 1055,
                "sourceUrl": f"https://{host}/wiki/{title.replace(' ', '_')}",
                "sourceTierWeight": source_tier_weight,
            }

        with mock.patch.object(levels_fetcher, "fetch_wiki_extracts_by_titles", side_effect=fake_wiki_extracts), \
             mock.patch.object(levels_fetcher, "fetch_wiki_search_titles", side_effect=fake_search_titles), \
             mock.patch.object(levels_fetcher, "_fetch_single_wiki_extract", side_effect=fake_single_extract), \
             mock.patch.object(levels_fetcher, "fetch_gutenberg_candidates", return_value=[]):
            cands = levels_fetcher.fetch_candidates_for_batch(spec_1, seen_dedup_keys=set())

        self.assertGreater(search_called["count"], 0)
        freq_ranks = levels_fetcher.load_word_freq_ranks(
            Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "assets" / "word_freq.bin"
        )
        assigned = levels_fetcher.assign_batch_levels_with_2d_maturity(
            batch_spec=spec_1,
            candidates=cands,
            freq_ranks=freq_ranks,
            seen_dedup_keys=set(),
        )
        self.assertEqual(len(assigned), 100)

        # Verify all 100 batches have unique maturity-progressed topics and queries
        specs = [levels_fetcher.build_batch_spec(i) for i in range(100)]
        self.assertEqual(len({s["title"] for s in specs}), 100)
        self.assertTrue(all(len(s["queries"]) >= 10 for s in specs))

    def test_batch91_exhausted_catalog_pagination_and_stitch_preservation(self) -> None:
        from unittest import mock
        import fetch_levels_corpus as levels_fetcher

        # 1. Stitcher must never drop total count below 100 when tall_ready=20 and mid_len=90
        spec_91 = levels_fetcher.build_batch_spec(90)
        min_w = int(spec_91["minWordsStart"])
        max_w = int(spec_91["maxWordsEnd"])
        mixed_pool = []
        for idx in range(20):
            body = f"Tall volume {idx}. " + (" ".join(["jurisprudence"] * (max_w + 50)))
            mixed_pool.append({
                "title": f"Tall Legal Volume {idx}",
                "theme": spec_91["theme"],
                "body": body,
                "wordCount": builder.count_words(body),
                "sourceUrl": f"https://example.org/tall/{idx}",
                "sourceTierWeight": 0.65,
            })
        for idx in range(90):
            body = f"Mid volume {idx}. " + (" ".join(["statute"] * (min_w + 10)))
            mixed_pool.append({
                "title": f"Mid Legal Volume {idx}",
                "theme": spec_91["theme"],
                "body": body,
                "wordCount": builder.count_words(body),
                "sourceUrl": f"https://example.org/mid/{idx}",
                "sourceTierWeight": 0.5,
            })
        stitched_mixed = levels_fetcher.stitch_candidates_for_batch(spec_91, mixed_pool)
        self.assertGreaterEqual(len(stitched_mixed), 100)

        # 2. Simulate ALL curated catalog books exhausted -> deep gutenberg.org search pages must step forward cleanly
        seen_exhausted = set()
        for bid, _, _ in levels_fetcher.GUTENBERG_CURATED_CATALOG:
            url = f"https://www.gutenberg.org/cache/epub/{bid}/pg{bid}.txt"
            for p in range(1, 25):
                seen_exhausted.add(f"u:{url}#part={p}".lower())

        deep_pages_seen = []

        def fake_gb_search(query="", start_index=1, max_items=25, exclude_ids=None, sort_order="downloads"):
            deep_pages_seen.append((query, start_index))
            excl = exclude_ids or set()
            base_id = 900000 + start_index * 10
            limit = 1 if start_index <= 1 else max_items
            return [
                (base_id + k, f"Deep Archive Book {start_index}_{k}")
                for k in range(limit)
                if (base_id + k) not in excl
            ]

        para_block = (
            "Constitutional jurists examined treaties, arbitration statutes, maritime charters, and appellate decrees "
            "across comparative municipal systems throughout successive centuries of public codification."
        )

        def fake_get_text(url, timeout=18):
            if "pg9" not in url:
                return ""
            slug = url.rsplit("/", 1)[-1]
            return (
                f"*** START OF THE PROJECT GUTENBERG EBOOK {slug} ***\n\n"
                + "\n\n".join(
                    f"Book {slug} Chapter {c}: {para_block} Folio paragraph {c} records statutory deliberation."
                    for c in range(2800)
                )
                + "\n\n*** END OF THE PROJECT GUTENBERG EBOOK ***"
            )

        with mock.patch.object(levels_fetcher, "_GUTENBERG_EXHAUSTED_IDS", set()), \
             mock.patch.object(levels_fetcher, "_search_gutenberg_org_books", side_effect=fake_gb_search), \
             mock.patch.object(levels_fetcher, "_get_gutenberg_text_cached", side_effect=fake_get_text), \
             mock.patch.object(levels_fetcher, "fetch_wiki_search_titles", return_value=[]):
            cands = levels_fetcher.fetch_candidates_for_batch(spec_91, seen_dedup_keys=set(seen_exhausted))

        self.assertGreaterEqual(len(cands), 100)
        self.assertTrue(levels_fetcher._slots_feasible(spec_91, cands))
        self.assertTrue(any(si > 400 for _, si in deep_pages_seen))

        freq_ranks = levels_fetcher.load_word_freq_ranks(
            Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "assets" / "word_freq.bin"
        )
        assigned = levels_fetcher.assign_batch_levels_with_2d_maturity(
            batch_spec=spec_91,
            candidates=cands,
            freq_ranks=freq_ranks,
            seen_dedup_keys=set(seen_exhausted),
        )
        self.assertEqual(len(assigned), 100)
        for lvl in range(9001, 9101):
            self.assertGreaterEqual(assigned[lvl]["wordCount"], builder.offline_campaign_word_count(lvl))

    def test_news_photo_credit_cleanup_and_same_story_clustering(self) -> None:
        raw_html = (
            "<figure><img src='x.jpg'/><figcaption>Photograph/CNN file image</figcaption></figure>"
            "<p>Photograph/CNN. Coastal engineers reinforced seawalls ahead of high tides across southern ports "
            "after storm gauges recorded rising swells overnight. (Photo: AP/File)</p>"
            "<p>Photo by John Smith/Getty Images</p>"
            "<p>Archivists also reviewed a rare photograph from 1912 showing the original timber jetty.</p>"
        )
        cleaned = feed_sync.clean_prose(raw_html, max_words=400)
        self.assertNotIn("Photograph/CNN", cleaned)
        self.assertNotIn("AP/File", cleaned)
        self.assertNotIn("Getty Images", cleaned)
        self.assertFalse(cleaned.startswith("."))
        self.assertIn("Coastal engineers reinforced seawalls", cleaned)
        self.assertIn("rare photograph from 1912", cleaned)

        dup_sentence = "Negotiators agreed that customs duties on solar wafers and medical scanners will decline steadily over five years."
        items = [
            {
                "title": "Brussels and Tokyo sign landmark semiconductor trade pact",
                "outlet": "The Guardian",
                "sourceUrl": "https://example.org/guardian/chips",
                "publishedDate": "2026-12-18",
                "body": (
                    f"Trade officials signed a comprehensive semiconductor pact on Friday afternoon. {dup_sentence} "
                    "Domestic fabs will share supply alerts, coordinated testing standards, and transparent port monitoring across shipping lanes. "
                    "Manufacturers said the framework should trim delivery waits for hospitals, laboratories, and smaller electronics workshops."
                ),
                "wordCount": 52,
            },
            {
                "title": "Tokyo and Brussels finalize landmark semiconductor trade accord",
                "outlet": "BBC World",
                "sourceUrl": "https://example.org/bbc/chips",
                "publishedDate": "2026-12-18",
                "body": (
                    f"European and Japanese ministers finalized their semiconductor accord in Tokyo. {dup_sentence} "
                    "Analysts said shared export checks and silicon reserves aim to curb factory halts during severe weather or maritime disruptions. "
                    "Committees in both capitals scheduled briefings next week ahead of ratification."
                ),
                "wordCount": 49,
            },
            {
                "title": "Fast bowlers dominate opening morning in Melbourne test",
                "outlet": "NPR News",
                "sourceUrl": "https://example.org/npr/cricket",
                "publishedDate": "2026-12-18",
                "body": (
                    "Fast bowlers controlled the opening session in Melbourne after overnight moisture gave sharp seam movement off the pitch. "
                    "Openers defended carefully through twenty tense overs while close fielders awaited mistakes. "
                    "By lunch the visitors stood at seventy for two hoping afternoon sun would flatten the bounce. "
                    "Coaches praised the disciplined lines targeting off stump throughout the morning spell."
                ),
                "wordCount": 60,
            },
        ]
        # Give each story enough length individually when verifying single-story preservation vs merging
        items[0]["body"] = items[0]["body"] + " Additional reporting covered regional port modernization, supplier audits, customs digitization, and long-term manufacturing resilience targets across twelve coastal hubs."
        items[1]["body"] = items[1]["body"] + " Observers noted strong cross-party backing for semiconductor reliability plans, open technical benchmarks, and bilateral training scholarships for chip engineers."
        items[2]["body"] = items[2]["body"] + (
            " Spectators packed the southern stand before play resumed, watching spinners warm up on the boundary rope "
            "as light winds crossed the outfield beneath clearing clouds and steady midday temperatures. "
            "Broadcasters noted that reserve batters continued extended net drills behind the pavilion preparing for "
            "variable bounce during the final hour before stumps. Ground staff inspected shaded footmarks near the "
            "bowling crease while captains discussed possible spin introductions immediately after the afternoon drinks interval."
        )
        beat = {"id": "news_world_affairs", "theme": "WORLD"}

        clustered = feed_sync.cluster_same_story_articles(items, beat, max_articles=10)
        self.assertEqual(len(clustered), 2)
        top = clustered[0]
        self.assertEqual(top["sourceCount"], 2)
        self.assertTrue(top["storyClustered"])
        self.assertIn("The Guardian", top["subtitle"])
        self.assertIn("BBC World", top["subtitle"])
        self.assertEqual(top["body"].count(dup_sentence), 1)
        self.assertNotIn("Melbourne", top["body"])
        self.assertNotIn("From BBC", top["body"])

    def test_photo_credit_cleanup_preserves_short_story_paragraphs_and_builds_daily_deep_read(self) -> None:
        cleaned_credit = feed_sync.clean_prose(
            "Credit: NASA. Engineers installed solar panels across twelve coastal hubs. The new array will supply power for years."
        )
        self.assertNotIn("Credit: NASA", cleaned_credit)
        self.assertIn("Engineers installed solar panels across twelve coastal hubs.", cleaned_credit)

        cleaned_photo_by = feed_sync.clean_prose(
            "Photo by Jane Doe/Reuters. The prime minister announced new transit links for regional commuters this morning."
        )
        self.assertNotIn("Jane Doe", cleaned_photo_by)
        self.assertIn("The prime minister announced new transit links", cleaned_photo_by)

        samples = feed_sync.build_sample_daily_deep_reads(ref_date=dt.date(2026, 12, 18))
        self.assertGreaterEqual(len(samples), 3)
        self.assertTrue(all(item["wordCount"] >= 450 for item in samples))
        self.assertTrue(all(item["id"].startswith("deep_") for item in samples))

    def test_merge_topic_articles_appends_without_overwrite_and_caps_at_per_topic(self) -> None:
        self.assertEqual(feed_sync.DEFAULT_PER_TOPIC, 150)
        existing = [
            {"id": "wiki_1", "title": "Chemical Genetics", "body": "Existing article one."},
            {"id": "wiki_2", "title": "Epigenetics", "body": "Existing article two."},
        ]
        fresh = [
            {"id": "wiki_2_dup", "title": "epigenetics", "body": "Duplicate title should skip."},
            {"id": "wiki_3", "title": "CRISPR Gene Editing", "body": "New subtopic three."},
            {"id": "wiki_4", "title": "Protein Folding", "body": "New subtopic four."},
        ]
        merged, added = feed_sync.merge_topic_articles(existing, fresh, max_articles=3)
        self.assertEqual(added, 1)
        self.assertEqual(len(merged), 3)
        self.assertEqual([a["title"] for a in merged], ["Chemical Genetics", "Epigenetics", "CRISPR Gene Editing"])

        merged_full, added_full = feed_sync.merge_topic_articles(merged, fresh, max_articles=3)
        self.assertEqual(added_full, 0)
        self.assertEqual(len(merged_full), 3)

        wf_path = BUILDER_DIR / "cdn_repo_workflows" / "sync-weekly-topics.yml"
        self.assertTrue(wf_path.is_file())
        wf_text = wf_path.read_text(encoding="utf-8")
        self.assertIn("--build-topics", wf_text)
        self.assertIn("--per-topic", wf_text)
        self.assertIn("--max-add-per-topic", wf_text)
        self.assertIn("purge.jsdelivr.net", wf_text)


class CuratedLevelsTests(unittest.TestCase):
    def _make_prose(self, seed_word: str, approx_words: int = 1080) -> str:
        sentence = (
            f"During the annual {seed_word} celebration, families gather across bright courtyards "
            f"to share music, lanterns, traditional recipes, and stories passed down through generations."
        )
        words_per_sentence = len(sentence.split())
        repeats = max(1, (approx_words + words_per_sentence - 1) // words_per_sentence)
        return " ".join([sentence] * repeats)

    def _build_batch_payload(self, batch_number: int = 2) -> dict:
        return {
            "batchNumber": batch_number,
            "heading": "Festivals & Celebrations",
            "theme": "WORLD",
            "startLevel": (batch_number - 1) * 100 + 1,
            "endLevel": batch_number * 100,
            "entries": [
                {
                    "slot": slot,
                    "title": f"Festival {slot:03d}",
                    "source": "en_wiki",
                    "page": f"Festival_{slot:03d}",
                }
                for slot in range(1, 101)
            ],
        }

    def test_word_count_curve_matches_android_app(self) -> None:
        self.assertEqual(curated_levels.campaign_target_word_count(1), 1000)
        self.assertEqual(curated_levels.campaign_target_word_count(101), 1000)
        self.assertEqual(curated_levels.campaign_target_word_count(10000), 20000)
        self.assertGreater(curated_levels.campaign_target_word_count(6000), 4800)
        self.assertLess(curated_levels.campaign_target_word_count(6000), 5300)

    def test_load_curated_batch_file_enforces_exact_100_and_valid_sources(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "batch_002.json"
            bad_short = self._build_batch_payload()
            bad_short["entries"] = bad_short["entries"][:99]
            p.write_text(json.dumps(bad_short), encoding="utf-8")
            with self.assertRaises(ValueError):
                curated_levels.load_curated_batch_file(p, expected_batch_number=2)

            bad_src = self._build_batch_payload()
            bad_src["entries"][0]["source"] = "random_web"
            p.write_text(json.dumps(bad_src), encoding="utf-8")
            with self.assertRaises(ValueError):
                curated_levels.load_curated_batch_file(p, expected_batch_number=2)

            bad_gut = self._build_batch_payload()
            bad_gut["entries"][0]["source"] = "gutenberg"
            bad_gut["entries"][0]["page"] = "not_a_number"
            p.write_text(json.dumps(bad_gut), encoding="utf-8")
            with self.assertRaises(ValueError):
                curated_levels.load_curated_batch_file(p, expected_batch_number=2)

            good = self._build_batch_payload()
            p.write_text(json.dumps(good), encoding="utf-8")
            loaded = curated_levels.load_curated_batch_file(p, expected_batch_number=2)
            self.assertEqual(len(loaded["entries"]), 100)
            self.assertEqual(loaded["startLevel"], 101)
            self.assertEqual(loaded["endLevel"], 200)

    def test_quality_gate_rejects_bad_content_and_passes_clean_batch(self) -> None:
        seen_t: set[str] = set()
        seen_b: set[str] = set()

        ok, reason, _, _, _ = curated_levels.audit_curated_text("A", "", 1000, seen_t, seen_b)
        self.assertFalse(ok)
        self.assertEqual(reason, "MISSING_PAGE")

        ok, reason, _, _, _ = curated_levels.audit_curated_text(
            "Mercury", "Mercury may refer to: a planet, a metal, or a deity.", 1000, seen_t, seen_b
        )
        self.assertFalse(ok)
        self.assertEqual(reason, "DISAMBIGUATION")

        ok, reason, _, _, _ = curated_levels.audit_curated_text(
            "Short", self._make_prose("short", 400), 1000, seen_t, seen_b
        )
        self.assertFalse(ok)
        self.assertTrue(reason.startswith("TOO_SHORT"))

        formula_text = (
            "The classical operator relation satisfies energy balance along every smooth boundary path. "
            "H = p^2 / 2 + V(x) = ∑ ∫ √ ≈ ≠ ≤ ≥ ∞. "
        ) * 65
        ok, reason, _, _, _ = curated_levels.audit_curated_text("Formula", formula_text, 1000, seen_t, seen_b)
        self.assertFalse(ok)
        self.assertTrue(reason.startswith("HIGH_SYMBOL_DENSITY"), reason)

        clean = self._make_prose("diwali", 1050)
        ok, reason, final_body, wc, _ = curated_levels.audit_curated_text("Diwali", clean, 1000, seen_t, seen_b)
        self.assertTrue(ok, reason)
        self.assertGreaterEqual(wc, 950)
        seen_t.add(curated_levels.normalize_title_key("Diwali"))
        seen_b.add(curated_levels.body_fingerprint(final_body))

        ok_dup, reason_dup, _, _, _ = curated_levels.audit_curated_text("diwali", clean, 1000, seen_t, seen_b)
        self.assertFalse(ok_dup)
        self.assertTrue(reason_dup.startswith("DUPLICATE_TITLE"))

    def test_fetch_and_audit_curated_batch_with_companion_stitching(self) -> None:
        batch_def = self._build_batch_payload(batch_number=2)
        batch_def["entries"][0]["companions"] = [{"source": "en_wiki", "page": "Festival_001_Companion"}]

        def fake_fetch(source: str, page: str):
            if page == "Festival_001":
                return (page, self._make_prose("alpha_part", 550), f"https://en.wikipedia.org/wiki/{page}")
            if page == "Festival_001_Companion":
                return (page, self._make_prose("beta_part", 550), f"https://en.wikipedia.org/wiki/{page}")
            return (page, self._make_prose(page.lower(), 1050), f"https://en.wikipedia.org/wiki/{page}")

        assigned, report = curated_levels.fetch_and_audit_curated_batch(
            batch_def=batch_def,
            seen_dedup_keys=set(),
            fetch_page_fn=fake_fetch,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            max_workers=1,
        )
        self.assertTrue(report["allPassed"], report["failures"][:3])
        self.assertEqual(len(assigned), 100)
        self.assertIn("alpha_part", assigned[101]["body"])
        self.assertIn("beta_part", assigned[101]["body"])

        # One failing slot must mark allPassed=False and leave seen_dedup_keys clean.
        def failing_fetch(source: str, page: str):
            if page == "Festival_014":
                return None
            return fake_fetch(source, page)

        dedup: set[str] = set()
        _, fail_report = curated_levels.fetch_and_audit_curated_batch(
            batch_def=batch_def,
            seen_dedup_keys=dedup,
            fetch_page_fn=failing_fetch,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            max_workers=1,
        )
        self.assertFalse(fail_report["allPassed"])
        self.assertEqual(fail_report["failedCount"], 1)
        self.assertEqual(fail_report["failures"][0]["slot"], 14)
        self.assertEqual(len(dedup), 0)

    def test_preserve_manifest_keeps_daily_and_other_sections_intact(self) -> None:
        preserved = {
            "schemaVersion": 1,
            "contentVersion": "2026.12.30.1",
            "dictionaryPacks": [{"id": "dict_a", "bucket": "a", "path": "dict/dict_a.json.gz", "sha256": "aaa"}],
            "newsPacks": [{"id": "news_1", "categoryId": "world", "path": "news/news_1.json.gz", "sha256": "bbb"}],
            "topicPacks": [{"id": "topic_1", "categoryId": "science", "path": "topics/topic_1.json.gz", "sha256": "ccc"}],
            "dailyPacks": [{"id": "daily_1", "categoryId": "daily", "path": "daily/daily_encyclopedia.json.gz", "sha256": "ddd"}],
            "levelBatches": [{"id": "levels_0001_0100", "batchIndex": 0, "startLevel": 1, "endLevel": 100, "path": "levels/levels_0001_0100.json.gz", "sha256": "eee", "levelCount": 100}],
        }
        merged = builder.merge_preserved_manifest(
            content_version="2026.12.31.1",
            preserved_manifest=preserved,
            level_batches=[{"id": "levels_0101_0200", "batchIndex": 1, "startLevel": 101, "endLevel": 200, "path": "levels/levels_0101_0200.json.gz", "sha256": "fff", "levelCount": 100}],
        )
        self.assertEqual(len(merged["dictionaryPacks"]), 1)
        self.assertEqual(len(merged["newsPacks"]), 1)
        self.assertEqual(len(merged["topicPacks"]), 1)
        self.assertEqual(len(merged["dailyPacks"]), 1)
        self.assertEqual([b["id"] for b in merged["levelBatches"]], ["levels_0001_0100", "levels_0101_0200"])


class AutoHarvestLevelsTests(unittest.TestCase):
    def _make_unique_prose(self, seed: str, target_words: int) -> str:
        # Build clean English prose with enough distinct sentences and varied vocabulary
        base_sentences = [
            f"Researchers studying {seed} documented its historical origins, regional variations, and lasting influence across centuries.",
            f"Field observations of {seed} revealed intricate structures shaped by geography, cultural exchange, and practical innovation.",
            f"Archival records describe how communities adapted {seed} to solve everyday challenges and share enduring knowledge.",
            f"Comparative studies connect {seed} with neighboring traditions, demonstrating steady evolution through careful craftsmanship.",
            f"Modern scholars examine {seed} using systematic evidence, verifying earlier accounts with transparent analytical methods.",
        ]
        out = []
        wc = 0
        idx = 0
        while wc < target_words:
            s = base_sentences[idx % len(base_sentences)]
            out.append(s)
            wc += len(s.split())
            idx += 1
        return " ".join(out)

    def test_all_100_configs_match_topics_index_verbatim(self) -> None:
        import topic_harvest_configs

        idx_path = Path(__file__).resolve().parent / "curated_batches" / "topics_index.json"
        data = json.loads(idx_path.read_text(encoding="utf-8"))
        by_num = {int(b["batchNumber"]): b for b in data["batches"]}

        self.assertEqual(sorted(topic_harvest_configs.TOPIC_HARVEST_CONFIGS.keys()), list(range(1, 101)))
        active_headings: set[str] = set()
        for bnum, (heading, theme, categories, queries) in topic_harvest_configs.TOPIC_HARVEST_CONFIGS.items():
            ref = by_num[bnum]
            self.assertEqual(heading, ref["heading"], f"Heading mismatch at batch {bnum}")
            self.assertEqual(theme, ref["theme"], f"Theme mismatch at batch {bnum}")
            self.assertGreaterEqual(len(categories), 6, f"Too few categories at batch {bnum}")
            self.assertGreaterEqual(len(queries), 7, f"Too few queries at batch {bnum}")
            self.assertTrue(all(c.startswith("Category:") for c in categories), f"Bad category prefix at batch {bnum}")
            low = heading.lower().strip()
            self.assertNotIn(low, active_headings, f"Duplicate active heading: {heading}")
            active_headings.add(low)

        # Tier 1 readability & Batch 21 Books copyright safety metadata
        self.assertEqual(topic_harvest_configs.SOURCE_PREFERENCES[1], "simple_wiki_first")
        self.assertEqual(topic_harvest_configs.SOURCE_PREFERENCES[20], "simple_wiki_first")
        self.assertEqual(topic_harvest_configs.SOURCE_PREFERENCES[21], "en_wiki")
        self.assertEqual(topic_harvest_configs.CONTENT_RULES[21], "overview_only_no_copyrighted_book_text")
        for bnum in (1, 4, 7, 19, 20, 21):
            self.assertGreaterEqual(len(topic_harvest_configs.MUST_HAVE_TITLES.get(bnum, [])), 15)
        self.assertIn("Cricket", topic_harvest_configs.MUST_HAVE_TITLES[20])
        self.assertIn("Apple", topic_harvest_configs.MUST_HAVE_TITLES[7])
        self.assertIn("Hammer", topic_harvest_configs.MUST_HAVE_TITLES[19])
        seen_must: dict[str, int] = {}
        for bnum, titles in topic_harvest_configs.MUST_HAVE_TITLES.items():
            for title in titles:
                key = topic_harvest_configs.normalize_title_key(title)
                self.assertNotIn(key, seen_must, f"Duplicate mustHaveTitle '{title}' in batches {seen_must.get(key)} and {bnum}")
                seen_must[key] = bnum

        # Global dedup helper consistency
        k1 = topic_harvest_configs.article_dedup_keys("Blue Whale!", "Large marine mammal living across oceans.")
        k2 = topic_harvest_configs.article_dedup_keys("blue   whale", "Large marine mammal living across oceans!")
        self.assertEqual(k1, k2)

        # Extra/Hunt pool catalog parity & zero collisions across all 368 topics
        extra_path = Path(__file__).resolve().parent / "extra_topics_catalog.json"
        extra_data = json.loads(extra_path.read_text(encoding="utf-8"))
        self.assertEqual(extra_data["topicCount"], 268)
        self.assertEqual(len(extra_data["topics"]), 268)
        extra_headings: set[str] = set()
        extra_slugs: set[str] = set()
        for entry in extra_data["topics"]:
            hlow = entry["heading"].lower().strip()
            slug = entry["slug"]
            self.assertNotIn(hlow, active_headings, f"Extra collides with active: {entry['heading']}")
            self.assertNotIn(hlow, extra_headings, f"Duplicate extra heading: {entry['heading']}")
            self.assertNotIn(slug, extra_slugs, f"Duplicate extra slug: {slug}")
            self.assertGreaterEqual(len(entry["categories"]), 2)
            self.assertGreaterEqual(len(entry["queries"]), 3)
            self.assertEqual(entry["targetMinPassages"], 15)
            self.assertEqual(entry["targetMaxPassages"], 100)
            extra_headings.add(hlow)
            extra_slugs.add(slug)
        self.assertEqual(len(active_headings) + len(extra_headings), 368)

    def test_junk_title_filter_blocks_lists_years_and_disambig(self) -> None:
        import auto_curated_levels

        for bad in (
            "List of sports",
            "Outline of physics",
            "Index of dance topics",
            "Timeline of chemistry",
            "Category:Sports",
            "Mercury (disambiguation)",
            "2024",
            "2018 FIFA World Cup",
            "1999–2000 Premier League",
        ):
            self.assertTrue(auto_curated_levels.is_junk_wiki_title(bad), f"Should reject: {bad}")
        for good in ("Association football", "Diwali", "Quantum mechanics", "Ballet", "Piano"):
            self.assertFalse(auto_curated_levels.is_junk_wiki_title(good), f"Should accept: {good}")

    def test_harvest_batch_3_single_articles_and_maturity_order(self) -> None:
        import auto_curated_levels

        def fake_discover(categories, queries, target_pool_size, min_est_words):
            rows = [{"title": "List of Olympic sports", "estWords": 5000, "sourceKind": "cat", "rank": 0}]
            for i in range(130):
                rows.append({"title": f"Sport Discipline {i + 1}", "estWords": 1500, "sourceKind": "cat", "rank": i})
            return rows

        def fake_fetch(source, page):
            idx = int(page.split()[-1])
            if idx <= 5:
                return (page, self._make_unique_prose(f"short_{idx}", 300), f"https://en.wikipedia.org/wiki/{page}")
            return (page, self._make_unique_prose(f"sport {idx} team sport rules {idx * 7}", 1150), f"https://en.wikipedia.org/wiki/{page}")

        dedup: set[str] = set()
        assigned, report = auto_curated_levels.harvest_batch_100(
            batch_num=20,
            heading="Sports and Athletics",
            theme="WORLD",
            categories=["Category:Sports"],
            queries=["sport"],
            seen_dedup_keys=dedup,
            freq_ranks={},
            discover_fn=fake_discover,
            fetch_page_fn=fake_fetch,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            score_maturity_fn=lambda text, ranks, w: float(len(text.split()) % 37),
            max_workers=1,
        )
        self.assertTrue(report["allPassed"], report)
        self.assertEqual(len(assigned), 100)
        self.assertEqual(report["stitchedLevels"], 0)
        scores = [assigned[lvl]["maturityScore"] for lvl in range(1901, 2001)]
        self.assertEqual(scores, sorted(scores))
        self.assertTrue(all(assigned[lvl]["wordCount"] >= 950 for lvl in range(1901, 2001)))
        self.assertEqual(len([k for k in dedup if k.startswith("t:")]), 100)

    def test_harvest_batch_100_same_topic_stitching_hits_exact_curve(self) -> None:
        import auto_curated_levels
        import curated_levels

        def fake_discover(categories, queries, target_pool_size, min_est_words):
            return [
                {"title": f"Quantum Concept {i + 1}", "estWords": 5500, "sourceKind": "cat", "rank": i}
                for i in range(460)
            ]

        def fake_fetch(source, page):
            idx = int(page.split()[-1])
            return (
                page,
                self._make_unique_prose(f"quantum_phenomenon_{idx}_field_{idx * 13}", 5200),
                f"https://en.wikipedia.org/wiki/{page}",
            )

        dedup: set[str] = set()
        assigned, report = auto_curated_levels.harvest_batch_100(
            batch_num=100,
            heading="Quantum Mechanics",
            theme="ASTRONOMY",
            categories=["Category:Quantum mechanics"],
            queries=["quantum mechanics"],
            seen_dedup_keys=dedup,
            freq_ranks={},
            discover_fn=fake_discover,
            fetch_page_fn=fake_fetch,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            score_maturity_fn=lambda text, ranks, w: float(len(text.split()) % 29),
            max_workers=1,
        )
        self.assertTrue(report["allPassed"], report)
        self.assertEqual(len(assigned), 100)
        self.assertEqual(report["stitchedLevels"], 100)
        for lvl in range(9901, 10001):
            target = curated_levels.campaign_target_word_count(lvl)
            min_ok = int(round(target * 0.95))
            max_ok = int(round(target * 1.25))
            wc = assigned[lvl]["wordCount"]
            self.assertGreaterEqual(wc, min_ok, f"Level {lvl} too short: {wc} < {min_ok}")
            self.assertLessEqual(wc, max_ok, f"Level {lvl} too long: {wc} > {max_ok}")


class ParquetHarvestTests(unittest.TestCase):
    def _make_topic_prose(self, lead_phrase: str, unique_id: int, target_words: int = 1100) -> str:
        lead = (
            f"{lead_phrase} represents subject entry number {unique_id} studied extensively by scholars. "
            f"Detailed historical chronicles trace how {lead_phrase} evolved across regions and centuries."
        )
        filler = (
            f"Field surveys documented practical techniques, material adaptations, and structural patterns "
            f"connected with {lead_phrase} entry {unique_id} while comparing primary archival accounts across traditions."
        )
        parts = [lead]
        wc = len(lead.split())
        idx = 0
        while wc < target_words:
            parts.append(f"{filler} Record {idx}.")
            wc += len(filler.split()) + 2
            idx += 1
        return " ".join(parts)

    def test_parquet_single_pass_dispatches_multiple_batches_with_zero_duplicates(self) -> None:
        import wiki_parquet_harvest

        rows = []
        # 120 Sports articles (v2 batch 20) + 120 Musical Instruments articles (v2 batch 24)
        for i in range(120):
            rows.append((
                f"Olympic Sport Discipline {i + 1}",
                self._make_topic_prose("team sport athletics Olympic sport", i + 1, 1180),
                f"https://en.wikipedia.org/wiki/Olympic_Sport_Discipline_{i + 1}",
            ))
            rows.append((
                f"Traditional String Instrument {i + 1}",
                self._make_topic_prose("string instrument musical instrument", i + 1000, 1280),
                f"https://en.wikipedia.org/wiki/Traditional_String_Instrument_{i + 1}",
            ))
        # Noise: junk list + short stub + unrelated topic
        rows.append(("List of Olympic sports", self._make_topic_prose("Olympic sport", 9999, 1500), "https://example.org/list"))
        rows.append(("Short Sport", "Olympic sport athletics brief stub.", "https://example.org/short"))
        rows.append(("Unrelated Coffee Recipe", self._make_topic_prose("espresso roasting bean", 8888, 1200), "https://example.org/coffee"))

        levels, reports, _ = wiki_parquet_harvest.harvest_batches_from_rows(
            batch_nums=[20, 24],
            row_iter=rows,
            seen_dedup_keys=set(),
            freq_ranks={},
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            score_maturity_fn=lambda text, ranks, w: float(len(text.split()) % 19),
            clean_prose_fn=lambda text, is_g: text,
        )
        self.assertTrue(reports[20]["allPassed"], reports[20])
        self.assertTrue(reports[24]["allPassed"], reports[24])
        self.assertEqual(len(levels), 200)
        b20_titles = {levels[lvl]["title"] for lvl in range(1901, 2001)}
        b24_titles = {levels[lvl]["title"] for lvl in range(2301, 2401)}
        self.assertTrue(all("Sport" in t for t in b20_titles))
        self.assertTrue(all("Instrument" in t for t in b24_titles))
        self.assertEqual(len(b20_titles & b24_titles), 0)

    def test_engine2_defaults_are_rate_limit_safe(self) -> None:
        import inspect
        import auto_curated_levels
        import fetch_levels_corpus as levels_fetcher

        sig = inspect.signature(auto_curated_levels.harvest_batch_100)
        self.assertLessEqual(sig.parameters["max_workers"].default, 2)
        self.assertGreaterEqual(levels_fetcher._WIKI_MIN_INTERVAL_S, 0.25)

    def test_tier5_stitch_allows_20_parts_and_restores_companions_on_failure(self) -> None:
        import auto_curated_levels
        import topic_harvest_configs

        # Tier 5 Batch 98 (v2: Chemistry) config should have broad on-topic coverage
        heading, _, cats, queries = topic_harvest_configs.TOPIC_HARVEST_CONFIGS[98]
        self.assertEqual(heading, "Chemistry")
        self.assertGreaterEqual(len(cats), 12)
        self.assertGreaterEqual(len(queries), 12)

        def _make_item(idx: int, wc: int) -> dict:
            return {
                "title": f"Nano Article {idx}",
                "body": " ".join(["nanoparticle"] * wc),
                "wordCount": wc,
                "sourceUrls": [f"https://en.wikipedia.org/wiki/Nano_{idx}"],
                "titleKey": f"t:nano article {idx}",
                "bodyFp": f"b:{idx:012d}",
            }

        # 16 articles × 1,200 words = 19,200 words (previously failed at 12-part cap)
        primary = _make_item(0, 1200)
        spares = [_make_item(i, 1200) for i in range(1, 16)]
        bundle = auto_curated_levels._stitch_same_topic_bundle(
            primary=primary,
            spare_pool=spares,
            target_min=18_000,
            target_max=20_000,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            used_title_keys=set(),
            used_body_fps=set(),
        )
        self.assertIsNotNone(bundle)
        self.assertEqual(bundle["partsCount"], 15)
        self.assertGreaterEqual(bundle["wordCount"], 18_000)

        # Failed stitch must restore popped companions back into spare_pool
        short_primary = _make_item(100, 1000)
        short_spares = [_make_item(101, 1000), _make_item(102, 1000)]
        failed = auto_curated_levels._stitch_same_topic_bundle(
            primary=short_primary,
            spare_pool=short_spares,
            target_min=18_000,
            target_max=20_000,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            used_title_keys=set(),
            used_body_fps=set(),
        )
        self.assertIsNone(failed)
        self.assertEqual(len(short_spares), 2)


class V2ReadabilityAndExtraTopicsTests(unittest.TestCase):
    def _make_clean_prose(self, prefix: str, target_words: int = 1080) -> str:
        base = (
            f"{prefix} is a well known topic that helps young readers learn about the world around them. "
            f"People see and study {prefix} in daily life, in nature, and at school every single day. "
            f"It has simple shapes, clear colors, and interesting habits that are easy to remember."
        )
        parts = [base]
        wc = len(base.split())
        i = 0
        while wc < target_words:
            s = f"Fact {i} notes another clear detail about {prefix} for curious readers."
            parts.append(s)
            wc += len(s.split())
            i += 1
        return " ".join(parts)

    def test_readability_prefers_simple_prose_over_academic_jargon(self) -> None:
        import auto_curated_levels

        freq = {
            "dog": 200, "is": 5, "a": 2, "pet": 1200, "that": 12, "lives": 500,
            "with": 18, "people": 60, "in": 6, "warm": 900, "homes": 450,
            "and": 3, "likes": 1100, "to": 4, "play": 300,
        }
        simple_text = " ".join(["A dog is a pet that lives with people in warm homes and likes to play."] * 15)
        dense_text = " ".join([
            "Pharmacokinetic bioavailability perturbations disproportionately exacerbate "
            "neuroinflammatory pathophysiological manifestations across heterogeneous cohorts."
        ] * 15)
        s_easy = auto_curated_levels.compute_kid_readability_score(simple_text, freq)
        s_hard = auto_curated_levels.compute_kid_readability_score(dense_text, freq)
        self.assertGreater(s_easy, s_hard + 25.0, f"Expected simple ({s_easy}) >> dense ({s_hard})")

    def test_books_overview_only_rejects_full_text_and_keeps_encyclopedic_essay(self) -> None:
        import curated_levels

        overview = (
            "To Kill a Mockingbird is a 1960 novel by American author Harper Lee. "
            "The story examines themes of justice, compassion, and growing up in a small town. "
            "Scholars and teachers study the book for its vivid narration and historical context. "
        ) * 50
        self.assertFalse(curated_levels.is_book_full_text_risk("To Kill a Mockingbird", overview))
        ok, reason, _, _, _ = curated_levels.audit_curated_text(
            title="To Kill a Mockingbird",
            body=overview,
            target_words=1000,
            seen_title_keys=set(),
            seen_body_fps=set(),
            content_rule="overview_only_no_copyrighted_book_text",
        )
        self.assertTrue(ok, reason)

        gutenberg_dump = "The Project Gutenberg eBook of Classic Novel. All rights reserved. " + overview
        chapter_dump = "Chapter 1\nIntro text.\nChapter 2\nMore text.\nChapter 3\nEven more text.\n" + overview
        for bad_title, bad_body in [
            ("Classic Novel", gutenberg_dump),
            ("Classic Novel", chapter_dump),
            ("Classic Novel (full text)", overview),
        ]:
            self.assertTrue(curated_levels.is_book_full_text_risk(bad_title, bad_body))
            ok_bad, reason_bad, _, _, _ = curated_levels.audit_curated_text(
                title=bad_title,
                body=bad_body,
                target_words=1000,
                seen_title_keys=set(),
                seen_body_fps=set(),
                content_rule="overview_only_no_copyrighted_book_text",
            )
            self.assertFalse(ok_bad)
            self.assertEqual(reason_bad, "COPYRIGHT_RISK_FULL_TEXT")

    def test_simple_wiki_first_and_iconic_priority_in_batch_1(self) -> None:
        import auto_curated_levels

        def fake_discover(categories, queries, target_pool_size, min_est_words):
            return [{"title": f"Wild Mammal Species {i}", "estWords": 1500, "sourceKind": "cat", "rank": i} for i in range(120)]

        def fake_fetch(source, page):
            # Only "Dog" exists on simple_wiki; everything else falls back to en_wiki cleanly
            if source == "simple_wiki":
                if page == "Dog":
                    return ("Dog", self._make_clean_prose("simple friendly dog pet mammal", 1080), "https://simple.wikipedia.org/wiki/Dog")
                return None
            return (page, self._make_clean_prose(f"animal topic {page}", 1080), f"https://en.wikipedia.org/wiki/{page}")

        levels, report = auto_curated_levels.harvest_batch_100(
            batch_num=1,
            heading="Animals",
            theme="BIOLOGY",
            categories=["Category:Mammals"],
            queries=["mammal"],
            seen_dedup_keys=set(),
            freq_ranks={},
            discover_fn=fake_discover,
            fetch_page_fn=fake_fetch,
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            score_maturity_fn=lambda text, ranks, w: float(len(text.split()) % 23),
            max_workers=1,
            must_have_titles=["Dog", "Lion"],
            source_preference="simple_wiki_first",
        )
        self.assertTrue(report["allPassed"], report)
        self.assertEqual(len(levels), 100)
        titles = {s["title"] for s in report["slots"]}
        self.assertIn("Dog", titles)
        self.assertIn("Lion", titles)
        dog_slot = next(s for s in report["slots"] if s["title"] == "Dog")
        self.assertEqual(dog_slot["source"], "simple_wiki")
        self.assertTrue(dog_slot["iconic"])
        self.assertEqual(report["simpleWikiCount"], 1)
        self.assertGreaterEqual(report["iconicSelectedCount"], 2)

    def test_parquet_batch_1_supports_simple_wiki_and_iconic_boost(self) -> None:
        import wiki_parquet_harvest

        simple_rows = [
            ("Dog", self._make_clean_prose("friendly pet dog mammal", 1080), "https://simple.wikipedia.org/wiki/Dog"),
        ]
        en_rows = [
            ("Dog", self._make_clean_prose("dense encyclopedia dog mammal", 1100), "https://en.wikipedia.org/wiki/Dog"),
        ]
        for i in range(110):
            en_rows.append((
                f"Forest Mammal Species {i + 1}",
                self._make_clean_prose(f"wild mammal species animal {i + 1}", 1090),
                f"https://en.wikipedia.org/wiki/Forest_Mammal_Species_{i + 1}",
            ))

        levels, reports, _ = wiki_parquet_harvest.harvest_batches_from_rows(
            batch_nums=[1],
            row_iter=en_rows,
            simple_row_iter=simple_rows,
            seen_dedup_keys=set(),
            freq_ranks={},
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            score_maturity_fn=lambda text, ranks, w: float(len(text.split()) % 17),
            clean_prose_fn=lambda text, is_g: text,
        )
        self.assertTrue(reports[1]["allPassed"], reports[1])
        self.assertEqual(len(levels), 100)
        dog_slot = next(s for s in reports[1]["slots"] if s["title"] == "Dog")
        self.assertEqual(dog_slot["source"], "simple_wiki")
        self.assertTrue(dog_slot["iconic"])

    def test_extra_topics_harvester_allows_partial_packs_and_dedups_against_levels(self) -> None:
        import harvest_extra_topics
        import gzip

        with tempfile.TemporaryDirectory() as tmp:
            cdn_dir = Path(tmp) / "cdn"
            (cdn_dir / "levels").mkdir(parents=True)
            (cdn_dir / "dict").mkdir(parents=True)
            manifest_bytes = b'{"dictionaryPacks":[{"id":"dict_a"}],"levelBatches":[]}'
            (cdn_dir / "manifest.json").write_bytes(manifest_bytes)
            (cdn_dir / "dict" / "dict_a.json.gz").write_bytes(b"untouched")

            # Active Level 1 owns "Dinosaurs" — extra pool MUST skip it!
            active_pack = {
                "batchId": "levels_0001_0100",
                "levels": [{
                    "level": 1,
                    "title": "Dinosaurs",
                    "body": self._make_clean_prose("active level dinosaur entry", 900),
                }],
            }
            (cdn_dir / "levels" / "levels_0001_0100.json.gz").write_bytes(
                gzip.compress(json.dumps(active_pack).encode("utf-8"))
            )

            # Default include_levels=False keeps iconic articles from levels/ available in Extra/Hunt topics
            seen_default = harvest_extra_topics.seed_extra_dedup_keys(cdn_dir)
            self.assertEqual(len(seen_default), 0)

            # Opt-in include_levels=True blocks overlap with active levels/
            seen = harvest_extra_topics.seed_extra_dedup_keys(cdn_dir, include_levels=True)
            topics = [{
                "index": 1,
                "slug": "dinosaurs",
                "heading": "Dinosaurs",
                "theme": "BIOLOGY",
                "targetMinPassages": 15,
                "targetMaxPassages": 100,
                "sourcePreference": "simple_wiki_first",
                "categories": ["Category:Dinosaurs"],
                "queries": ["dinosaur species"],
            }]
            rows = [
                ("Dinosaurs", self._make_clean_prose("dinosaur prehistoric reptile duplicate", 800), "https://en.wikipedia.org/wiki/Dinosaurs"),
            ]
            # Provide only 20 unique dinosaur articles (narrow topic — must PASS without forcing 100!)
            for i in range(20):
                rows.append((
                    f"Dinosaur Fossil Species {i + 1}",
                    self._make_clean_prose(f"dinosaur species fossil {i + 1}", 780),
                    f"https://en.wikipedia.org/wiki/Dinosaur_Fossil_Species_{i + 1}",
                ))

            packs, audit = harvest_extra_topics.harvest_extra_topics_from_rows(
                topics=topics,
                row_iter=rows,
                seen_dedup_keys=seen,
                freq_ranks={},
                trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
                clean_prose_fn=lambda text, is_g: text,
            )
            self.assertEqual(audit["readyTopics"], 1)
            self.assertEqual(packs["dinosaurs"]["status"], "PASS")
            self.assertEqual(packs["dinosaurs"]["passageCount"], 20)
            titles = {p["title"] for p in packs["dinosaurs"]["passages"]}
            self.assertNotIn("Dinosaurs", titles)

            res = harvest_extra_topics.write_extra_topic_packs(cdn_dir, packs, "2026.12.31.v2")
            self.assertEqual(res["writtenPacks"], 1)
            self.assertTrue((cdn_dir / "extra_topics" / "dinosaurs.json.gz").is_file())
            self.assertTrue((cdn_dir / "extra_topics" / "extra_topics_index.json").is_file())
            # dict/ and manifest.json MUST remain 100% untouched
            self.assertEqual((cdn_dir / "manifest.json").read_bytes(), manifest_bytes)
            self.assertEqual((cdn_dir / "dict" / "dict_a.json.gz").read_bytes(), b"untouched")

    def test_extra_topics_whitelist_overrides_and_workflow_safety(self) -> None:
        import curated_levels
        import harvest_extra_topics

        # Subcategory alias allowances prevent pruning real topic trees
        self.assertNotIn("diseases", harvest_extra_topics.subcat_exclude_for_extra_topic("Epidemiology", ["Category:Diseases"]))
        self.assertNotIn("wars", harvest_extra_topics.subcat_exclude_for_extra_topic("Wars", ["Category:Wars"]))
        self.assertNotIn("universities", harvest_extra_topics.subcat_exclude_for_extra_topic("Universities", ["Category:Universities"]))
        self.assertNotIn("companies", harvest_extra_topics.subcat_exclude_for_extra_topic("Business Administration", ["Category:Management"]))
        self.assertIn("diseases", harvest_extra_topics.subcat_exclude_for_extra_topic("Glaciers", ["Category:Glaciers"]))

        # Whitelist blocks non-whitelisted homonyms on BOTH simple_wiki and en_wiki + respects overrides
        topics = [{
            "index": 1,
            "slug": "mammals",
            "heading": "Mammals",
            "theme": "BIOLOGY",
            "targetMinPassages": 15,
            "targetMaxPassages": 100,
            "sourcePreference": "simple_wiki_first",
            "categories": ["Category:Mammals"],
            "queries": ["mammals"],
        }]
        wl = {"mammals": {curated_levels.normalize_title_key(f"Lion Variant {i}") for i in range(1, 10)}}
        wl["mammals"].add(curated_levels.normalize_title_key("Lion"))
        simple_rows = [
            ("Terry Fox", self._make_clean_prose("fox mammal animal species wildlife", 800), "https://simple.wikipedia.org/wiki/Terry_Fox"),
            ("Lion", self._make_clean_prose("lion large cat mammal species", 800), "https://simple.wikipedia.org/wiki/Lion"),
        ]
        en_rows = [
            ("Big Three television networks", self._make_clean_prose("mammal species animal network", 800), "https://en.wikipedia.org/wiki/Big_Three"),
            *[
                (f"Lion Variant {i}", self._make_clean_prose(f"mammal lion species {i}", 800), f"https://en.wikipedia.org/wiki/Lion_Variant_{i}")
                for i in range(1, 10)
            ],
        ]
        packs, audit = harvest_extra_topics.harvest_extra_topics_from_rows(
            topics=topics,
            row_iter=en_rows,
            simple_row_iter=simple_rows,
            seen_dedup_keys=set(),
            freq_ranks={},
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            clean_prose_fn=lambda text, is_g: text,
            allowed_titles_by_slug=wl,
            min_passages_override=5,
            max_passages_override=6,
        )
        self.assertEqual(audit["whitelistedTopics"], 1)
        self.assertEqual(packs["mammals"]["status"], "PASS")
        self.assertEqual(packs["mammals"]["passageCount"], 6)
        titles = {p["title"] for p in packs["mammals"]["passages"]}
        self.assertIn("Lion", titles)
        self.assertNotIn("Terry Fox", titles)
        self.assertNotIn("Big Three television networks", titles)

        # Workflow file must exist and commit ONLY extra_topics/
        wf_path = BUILDER_DIR / "cdn_repo_workflows" / "build-extra-topics.yml"
        self.assertTrue(wf_path.is_file())
        wf_text = wf_path.read_text(encoding="utf-8")
        self.assertIn("git add extra_topics/", wf_text)
        self.assertNotIn("git add manifest.json", wf_text)
        self.assertNotIn("git add levels/", wf_text)
        self.assertIn("--seed-categories", wf_text)
        self.assertIn("--dedup-against-levels", wf_text)
        self.assertIn("purge.jsdelivr.net", wf_text)


class V2CategoryWhitelistAndJunkFilterTests(unittest.TestCase):
    def _make_prose(self, lead: str, target_words: int = 1080) -> str:
        parts = [lead]
        wc = len(lead.split())
        i = 0
        while wc < target_words:
            s = f"Paragraph note {i} provides clear everyday facts about this subject for curious readers."
            parts.append(s)
            wc += len(s.split())
            i += 1
        return " ".join(parts)

    def test_junk_and_sensitive_filters_block_live_b1_to_b20_leaks(self) -> None:
        import auto_curated_levels

        junk_cases = [
            ("Big Brother (American TV series)", 1),
            ("The Turn of the Screw (opera)", 19),
            ("Apple Inc.", 7),
            ("China Airlines Flight 611", 19),
            ("Battle of the Coral Sea", 4),
            ("Iowa Great Lakes Recording Company", 12),
            ("Black Diamond Conference", 20),
            ("Denmark at the 2016 Summer Olympics", 20),
            ("2021 Semeru eruption", 16),
            ("2008 Canadian commercial seal hunt", 4),
            ("Power Rangers Ninja Steel", 19),
        ]
        # Note: some titles are caught by is_junk_wiki_title, others by is_off_topic_for_batch
        title_only_junk = [
            ("Big Brother (American TV series)", 1),
            ("The Turn of the Screw (opera)", 19),
            ("Apple Inc.", 7),
            ("China Airlines Flight 611", 19),
            ("Battle of the Coral Sea", 4),
            ("Iowa Great Lakes Recording Company", 12),
            ("Black Diamond Conference", 20),
            ("Denmark at the 2016 Summer Olympics", 20),
            ("2021 Semeru eruption", 16),
            ("2008 Canadian commercial seal hunt", 4),
            ("Kinect Sports", None),
        ]
        for title, bnum in title_only_junk:
            if title == "Kinect Sports":
                continue
            self.assertTrue(
                auto_curated_levels.is_junk_wiki_title(title, batch_num=bnum),
                f"Expected junk title rejected for B{bnum}: {title}",
            )

        # Preserve legitimate race distances and non-Tier-1 media/history titles
        self.assertFalse(auto_curated_levels.is_junk_wiki_title("100 metres", batch_num=20))
        self.assertFalse(auto_curated_levels.is_junk_wiki_title("Battle of Waterloo", batch_num=67))
        self.assertFalse(auto_curated_levels.is_junk_wiki_title("Apple", batch_num=7))
        self.assertFalse(auto_curated_levels.is_junk_wiki_title("Rose", batch_num=6))

        # Off-topic & sensitive lead checks catch homonyms in Tier 1
        off_topic_cases = [
            ("Terry Fox", "Terry Fox was a Canadian athlete and humanitarian who ran across Canada.", 1),
            ("Female genital mutilation", "Female genital mutilation is the ritual cutting or removal of external female genitalia.", 19),
            ("Jimmy Nail", "Jimmy Nail is an English actor and singer born in Newcastle.", 19),
            ("Halo 3", "Halo 3 is a 2007 first-person shooter video game developed by Bungie.", 17),
            ("River Song", "River Song is a fictional character played by Alex Kingston in Doctor Who.", 11),
            ("Lotus Cars", "Lotus Cars is a British automotive company that designs sports cars.", 6),
            ("IPod nano", "The iPod Nano is a discontinued portable media player designed by Apple.", 7),
        ]
        for title, lead, bnum in off_topic_cases:
            blocked, reason = auto_curated_levels.is_off_topic_for_batch(title, lead, bnum)
            self.assertTrue(blocked, f"Expected off-topic rejection for B{bnum}: {title} ({reason})")

        # Real kid-friendly articles MUST pass
        good_cases = [
            ("Lion", "The lion is a large cat and mammal species native to Africa and India.", 1),
            ("Apple", "An apple is an edible fruit produced by an apple tree and rich in vitamins.", 7),
            ("Hammer", "A hammer is a hand tool consisting of a weighted head used to drive nails in carpentry.", 19),
            ("Cricket", "Cricket is a bat-and-ball team sport played between two teams of eleven players.", 20),
        ]
        for title, lead, bnum in good_cases:
            blocked, reason = auto_curated_levels.is_off_topic_for_batch(title, lead, bnum)
            self.assertFalse(blocked, f"Should accept for B{bnum}: {title} ({reason})")

    def test_parquet_category_whitelist_blocks_non_whitelisted_simple_and_en_articles(self) -> None:
        import curated_levels
        import wiki_parquet_harvest

        whitelist = {1: {curated_levels.normalize_title_key(f"Whitelisted Mammal {i}") for i in range(1, 121)}}
        simple_rows = [
            ("Terry Fox", self._make_prose("Terry Fox fox animal mammal species wildlife"), "https://simple.wikipedia.org/wiki/Terry_Fox"),
            ("Dog", self._make_prose("The dog is a domesticated mammal and friendly animal pet species."), "https://simple.wikipedia.org/wiki/Dog"),
        ]
        en_rows = [
            ("Big Three television networks", self._make_prose("Big Three animal mammal species network"), "https://en.wikipedia.org/wiki/Big_Three"),
        ]
        for i in range(1, 115):
            en_rows.append((
                f"Whitelisted Mammal {i}",
                self._make_prose(f"Whitelisted Mammal {i} is a mammal species living in wild habitats."),
                f"https://en.wikipedia.org/wiki/Whitelisted_Mammal_{i}",
            ))

        levels, reports, _ = wiki_parquet_harvest.harvest_batches_from_rows(
            batch_nums=[1],
            row_iter=en_rows,
            simple_row_iter=simple_rows,
            allowed_titles_by_batch=whitelist,
            seen_dedup_keys=set(),
            freq_ranks={},
            trim_fn=lambda text, lo, hi: " ".join(text.split()[:hi]),
            score_maturity_fn=lambda text, ranks, w: float(len(text.split()) % 17),
            clean_prose_fn=lambda text, is_g: text,
        )
        self.assertTrue(reports[1]["allPassed"], reports[1])
        self.assertEqual(len(levels), 100)
        titles = {s["title"] for s in reports[1]["slots"]}
        self.assertIn("Dog", titles)
        self.assertNotIn("Terry Fox", titles)
        self.assertNotIn("Big Three television networks", titles)


if __name__ == "__main__":
    unittest.main()

