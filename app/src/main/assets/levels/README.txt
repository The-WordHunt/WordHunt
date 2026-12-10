WordHunt Offline Levels Folder
============================

Drop your offline level passages into this folder (`app/src/main/assets/levels/`).

Supported Filenames (per level 1..10000):
- level_0001.txt  (or level_1.txt)
- level_0001.txt.gz (or level_1.txt.gz — Gzip compressed for ~3x smaller APK size)

Format:
- Line 1: Optional Headline / Title (short line with no trailing period)
- Remaining lines: Paragraphs separated by blank lines.

Word Count Scaling Curve (1,000 words at Level 1 -> 20,000 words at Level 10,000):
- Level 1      : ~1,000 words
- Level 2,500  : ~1,297 words
- Level 5,000  : ~3,375 words
- Level 7,500  : ~9,015 words
- Level 10,000 : ~20,000 words

Any level without a file here automatically loads a deterministic non-repeating dummy passage
at the exact target length for testing gameplay.
