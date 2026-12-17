#!/usr/bin/env python3
"""Unit & CLI tests for tools/cdn_builder/build_cdn_packs.py and colab_publish_dict.py."""

from __future__ import annotations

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


if __name__ == "__main__":
    unittest.main()
