# The WordHunt — Active Plan

**Status:** All scheduled steps (**Steps 1–19**) + **Option A Interactive Clue Helper** are complete.  
**Archive:** Completed steps checklist and full chronological **Progress Log** have been moved to **`discussion.md`** (Sections 6 & 7) to keep this file clean.  
**Safety Constraints:** Keep existing Firebase project (`gen-lang-client-0530616075` / secret-injected `app/google-services.json`), `applicationId`, signing configs, and `Shop` `1,000c = 1 💎` weekly exchange untouched.

---

## 1. Current Locked Specs Summary

### A. Global Header, Shop & Currency Visuals
- **Pinned Header (`NewspaperMasthead`):** Left **Settings** gear (`ROUTE_SETTINGS`), centered **app name**, right compact **Coins & Diamonds** pills with reusable Claymorphism icons (`ic_clay_coin`, `ic_clay_diamond`).
- **Shop Entry:** Full-width Clay card at the top of the **Hunt Tab** (`testTag("open_shop_button")`). Weekly `1,000c = 1 💎` exchange preserved.
- **3-Tab Dock Order:** **`Hunt | Levels | Online`** — **`Levels` default** (first-ever launch opens **Level 1** directly).

### B. Hunt Tab (Practice & Coin Generator)
- **Difficulty Dial (`LV 0–10`):** Uncluttered rotating arc dial (`HuntLevelArcDialCard`) with top-right `i` info pop-up (selected level only).
- **Stacked Full-Width Modes:** `Meaningful Words`, `Lorem Ipsum`, `Gibberish`, `Topics` (full-width stacked cards, no search box / quick pills).
- **Your Own Paragraph (Paste Text):** **`0c` playground**, dynamic minimum **`minWords = 80 + (72 × LV)`** (`80w → 800w`).
- **Saved Games:** Up to **`10`** checkpoints (`MAX_SAVED_HUNTS = 10`).
- **Interactive Clue Helper (Option A):** **LV 0** has **`0`** Clue Helpers (`LV 1+` unlock). Tapping **Clue** enters tap-to-solve mode: tap any highlighted non-`DIRECT` clue to reveal **`Solved: WORD`**; tapping a `DIRECT` or already-solved row shows a **"Pick a Non-Direct Clue"** info pop-up without charging.
- **Free Assists (`0c`) & Coin Bounds (`50%` Accuracy / `50%` Assist Discipline / `-30 pts` per Ad assist):**

| LV | Words | Targets | Free Assists *(H · C · R)* | Worst Coins | Best Coins |
| :---: | :---: | :---: | :---: | :---: | :---: |
| **0** | 350 | 4 | **1 · 0 · 0** | 20 | 60 |
| **1** | 480 | 4 | **1 · 1 · 0** | 28 | 84 |
| **2** | 650 | 5 | **2 · 1 · 0** | 36 | 108 |
| **3** | 850 | 6 | **2 · 1 · 0** | 44 | 132 |
| **4** | 1,150 | 7 | **2 · 2 · 0** | 52 | 156 |
| **5** | 1,550 | 8 | **3 · 2 · 1** | 60 | 180 |
| **6** | 2,050 | 10 | **3 · 2 · 1** | 68 | 204 |
| **7** | 2,650 | 11 | **3 · 3 · 1** | 76 | 228 |
| **8** | 3,350 | 12 | **4 · 3 · 1** | 84 | 252 |
| **9** | 4,150 | 14 | **4 · 3 · 2** | 92 | 276 |
| **10** | 5,000 | 15 | **5 · 4 · 2** | 100 | 300 |

### C. Levels Tab (Main Tab — Stars & Prestige Mastery)
- **Batch Heading:** Shown on Levels tab & dedicated `BatchLevelsScreen`, and in `GameScreen` only on each batch's first level (`level % 100 == 1`). Batch 1 = **`Geography`**.
- **Back Dialog:** On unfinished run with `>= 1` word found → **Save & Exit / Don't Save / Keep Playing** (direct exit on `0` words). Silent auto-save on `ON_STOP` unless explicitly discarded.
- **Paid Assists (Independent Uncapped Doubling, Coins Only):** `Hint` (`20 → 40 → 80 → ...`), `Clue Helper` (`40 → 80 → 160 → ...`), `Revealer` (`60 → 120 → 240 → ...`).
- **Mastery & Rewards (No Timer Penalty, `400★` Batch Gate, Option A PB Anti-Farm):**
  - `1★–4★`: Stars only (`Revealer` caps at `2★`).
  - `5★ Base` (`≥85%` & `0` assists, or `≥90%` & `≤1`): **`20c`**
  - `5★ Sharp` (`≥90%` & `0`): **`30c + 1 💎`**
  - `5★ Clean` (`≥95%` & `0`): **`40c + 2 💎`**
  - `5★ Perfect` (`100%` & `0`, or `≥95%` on `≥10,000w`): **`50c + 3 💎`**

---

## 2. Active / Pending Steps
*(None currently scheduled — add next agreed steps here before coding.)*

---

## 3. Next Discussion (Not Scheduled Yet)
- **Animations Phase 2:** Soft **SFX & Haptics** layer (+ Settings toggle), plus **Events / Gadgets / Gift Chest Claim / Streak Milestone** overlays built on `RewardFxHost`.
- **Online Tab:** Finalize **Daily Edition** rules (`1 try/day`, no replay, sign-in, Coin/Streak reward) + real **Multiplayer Diamond spend** sink.
- **Settings Screen:** Decide full settings options & layout.
- **Future:** Real **AdMob Rewarded Ads** SDK + consent flow for Hunt `"Watch Ad"` extra assists.
- **Manual One-Time Action:** Publish hardened `firestore.rules` to `gen-lang-client-0530616075` DB `ai-studio-android-wordhunt-4951a574-4d26-4e91-ad65-88b2346e90ef`.

---

## Progress Log
- **2026-12-25:** Archived completed **Steps 1–19** and prior chronological log entries into **`discussion.md`** (Sections 6 & 7).
