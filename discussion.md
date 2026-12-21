# The WordHunt — Economy & Multiplayer Design Discussion with studio.

> **Status:** Draft / Design Discussion (Not yet implemented in code)
> **Scope:** Complete redesign of solo-to-multiplayer economy, zero-sabotage gadget system, currency architecture, and multi-format competitive modes.

---

## 1. Design Goal

Build an economy where players stay strongly motivated to play **both Solo Modes (Levels & Hunt)** extensively because doing so earns meaningful tactical tools, charges, unlocks, and bankroll that help them compete and win in **Multiplayer**.

This design intentionally starts from first principles (not restricted by the current economy in the app) so we can lock down the cleanest long-term architecture before writing code.

---

## 2. Core Design Principles

1. **Zero-Sabotage (Reader-First Competitive Identity)**
   - Aggressive attack/trolling mechanics (blurring an opponent's screen, scrambling their clues, freezing their screen) were **explicitly rejected** because readers value focus, clarity, and calm intensity—not irritation.
   - Instead, Multiplayer creates nail-biting tension through a **"Silent Race"** (live progress bars like `4/6 words found`, speed multipliers, subtle status pulses like *"Opponent activated Flow Surge!"*) paired with **self-focused reading, tempo, clue, team, and meta gadgets**.

2. **Fairness Over Pay-to-Win (Skill Stays #1)**
   - Solo grinding should never create an unbeatable stat monster who crushes skilled newcomers.
   - Advantage comes from **variety, preparedness, stocked charges, pre-match strategy, and higher-stake table access**—all bounded by **equal per-match slot caps**, **charge limits**, and **cooldowns**.
   - Gadget upgrades (`Lv1 → Lv3`) provide small, crisp tuning margins (`~10–15%`) so progression feels rewarding without breaking competitive integrity.

3. **Solo = Income (Faucet), Multiplayer = Thrill & Sink**
   - **Levels + Hunt** are the primary sources of Coins, Gadgets, Upgrades, Tickets, and Milestones.
   - **Multiplayer Stakes + Refills + Upgrades + Cosmetics** act as redistribution and controlled sinks.
   - High-tier staked pots include a **5–10% house fee (coin sink)** to prevent long-term coin inflation.

4. **Zero-Bankruptcy Safety Net**
   - A **Free Casual Queue (0 stake)** and solo modes (**Hunt, Levels, 7-day check-in**) always stay open so a player who loses their staked Coins can always recover without quitting.

---

## 3. Current Implemented Baseline (Reference Only)

For context, the codebase currently runs a **2-Currency, Pure-Reading** solo economy (Stars and Shrink removed):
- **Currencies:** `Coins` (soft) & `Diamonds` (hard/multiplayer-ready).
- **Welcome Bonus:** `100 Coins` once on fresh install.
- **7-Day Check-In Streak:** `50c → 75c → 100c → 125c → 150c → 200c → 200c + 1 💎` (resets after Day 7 or `>48h` gap).
- **Solo Rewards:** Levels (`50–280c` by word count), Hunt (`50–280c` by LV 0–10), Daily Edition (`120c` + up to `+100c` streak bonus), custom pasted text = `0c`.
- **Multipliers & Anti-Farm:** `×1.25` for `≥90%` accuracy, `×1.5` for `0 hints` (both = `×1.875`); replaying cleared campaign levels pays `25%` coins.
- **Badges & Unlocks:** Unplayed / Cleared ✓ / Gold Pure Read (`0 hints` + `≥90% accuracy`); batch unlock at `80/100` clears or `2,500 Coins` early unlock.
- **Current Hints:** `0` free hints; doubling Coin cost (`25 → 50 → 100 → 200…`) + optional `1 💎` Exact Word Reveal.
- **Diamond Sources:** Day-7 check-in (`+1 💎`), every 25 Pure Reads (`+2 💎`), full 100-level batch clear (`+5 💎`), Shop exchange (`1,000c → 1 💎`).

---

## 4. Target Currency & Item Architecture (4 Clean Pillars)

| Pillar | Type | Role | Primary Sources | Primary Sinks |
|---|---|---|---|---|
| **Coins** | Soft | Daily engine & liquidity | Hunt, Levels, Stake Wins, Check-In | Entry Stakes, Gadget Charge Refills, `Lv1 → Lv3` Upgrades, Solo Hints, Cosmetics |
| **Diamonds** | Rare / Hard | Prestige & clutch utility | Knockout Wins, Full Batch Clears, Seasonal Rank Rewards, Pure Read Milestones, Optional Store | High-Tier Cup Entry, Exact Magnifier, Rank Shield, Cosmetics |
| **Knockout Tickets** | Event Key | Gates Elimination Cup spam | Daily Edition pieces (e.g. 2 days = 1 Ticket), Level Milestones, Shop (Coins/💎) | Entry to 8/16-player Knockout Rounds |
| **Rank Points (RP)** | Non-spendable | Competitive status & MMR | Pure Ranked 1v1, Ranked TvT, Knockout Finals | Seasonal Leagues (*Paper → Ink → Quill → Folio → Laureate → Grand Editor*) + End-of-Season Payouts |

> **Inventory Items (not a separate currency):** Gadget **Charges (ammo)** and **Upgrade Shards / Blueprints** live in the player's loadout inventory.

---

## 5. Solo → Multiplayer Supply Chain (Why Players Play BOTH)

Giving **Levels** and **Hunt** distinct jobs prevents players from endlessly farming a single fastest mode.

### A. Levels (Campaign: `1,000w → 20,000w`) — *Unlocks & Mastery*
- Permanently **unlocks Gadgets** as the player climbs.
- Unlocks **Loadout Slots** (example: Slot 2 at `Lv 50`, Slot 3 at `Lv 200`).
- Drops **Upgrade Shards / Blueprints** for `Lv1 → Lv3` gadget tuning (higher-word-count passages grant richer shard drops).
- Awards **Diamonds**, **Rank Shields** (rare milestones), and **Knockout Tickets** (batch milestones).

### B. Hunt (Fast, Fresh, Replayable Modes) — *Fuel & Ammo*
- Primary source of fast **Coins** to fund Entry Stakes and charge refills.
- **Theme-linked Gadget Drops** (makes every Hunt sub-mode purposeful):
  - **Word Swarm** → *Radar Pulse* & *Flow Surge* charges
  - **News & Topics** → *Topic Pick*, *Topic Veto* & *Clue Decoder* tokens/charges
  - **Gibberish / Lorem Ipsum** → *Focus Ruler* & *Precision Lock* charges
  - **Daily Edition** → *Knockout Ticket* fragment (e.g., 2 Daily Clears = 1 Ticket) + Streak Coins

### C. Daily Combo Quest
- Complete **1 Level + 1 Hunt + 1 Multiplayer Match** → unlocks a **Match-Ready Supply Crate** (Coins + random Gadget Charges + small chance of a Diamond or Ticket piece).

---

## 6. Complete 15-Item Zero-Sabotage Gadget & Token Catalog

All 15 items are strictly **non-aggressive** and enhance the player's own reading, clue decoding, tempo, teamwork, or pre-match strategy.

### Category A — Vision & Clue Gadgets (*Reading Tools / "Eyes"*)

| # | Gadget | Tier | Draft Cost | Effect | Best Used In |
|---:|---|---|---|---|---|
| 1 | **Radar Pulse** | Common | `40 Coins` | Softly highlights an off-center `75–120w` zone containing the next target word. | Long passages (2k–20k words), 1v1, FFA |
| 2 | **Focus Ruler** | Common | `25 Coins` | Translucent speed-reading strip keeps active lines crisp and softly dims surrounding text for `8–12s`. | Fast scanning, FFA races, Gibberish |
| 3 | **Clue Decoder** | Tactical | `60 Coins` | Converts a hard *Synonym / Definition / Context* clue into a partial blanked pattern (e.g., `C _ _ _ _ _ _ _`). | Hard vocabulary rounds & high ranks |
| 4 | **Exact Magnifier** | Rare | `1 💎` | Highlights the **exact single token** location of the next unfound target word. | Knockout Finals & clutch photo finishes |

### Category B — Tempo & Risk-Reward Power-Ups (*Skill Boosters / "Brain"*)

| # | Power-Up | Tier | Draft Cost | Effect | Skill Catch / Trade-Off |
|---:|---|---|---|---|---|
| 5 | **Flow Surge (2×)** | Tactical | `75 Coins` | Grants `2×` points on words found during the next `10–14s` (or next target hit). | **Breaks immediately on a mistap!** |
| 6 | **Precision Lock** | Common | `30 Coins` | Absorbs the next `1` wrong tap with no streak break and no accuracy penalty. | Protects Flow Surge & Pure Read pace |
| 7 | **Clutch Time (+8s)** | Rare | `120 Coins` | Extends the player's personal clock by `+8s` in timed rounds / Knockouts. | High value only in tight endgame clocks |
| 8 | **Streak Magnet** | Tactical | `65 Coins` | After `2` consecutive accurate hits, grants bonus speed points and/or auto-peeks the next clue category. | Rewards calm, disciplined readers |

### Category C — Team Synergy Gadgets (*TvT 2v2 / 3v3 Only*)

| # | Gadget | Tier | Draft Cost | Effect |
|---:|---|---|---|---|
| 9 | **Beacon Ping** | Tactical | `50 Coins` | Shares a discovered word's zone hint directly to a teammate's reading page. |
| 10 | **Relay Boost** | Tactical | `50 Coins` | When you find a target word, grants your teammate a `5s` `1.5×` speed/score boost. |
| 11 | **Shared Lock** | Tactical | `55 Coins` | A squad-wide mistake buffer that saves the next single wrong tap made by any teammate. |

### Category D — Pre-Match & Meta Strategy Tokens (*Zero In-Game Clutter*)

| # | Token | Tier | Draft Cost | Effect |
|---:|---|---|---|---|
| 12 | **Topic Pick** | Tactical | `80 Coins` | Request a preferred passage category (e.g., *Science, News, Literature, Word Swarm*) during matchmaking. |
| 13 | **Topic Veto** | Tactical | `80 Coins` | Ban a weak passage category before matchmaking begins. |
| 14 | **Title Peek (5s)** | Common | `35 Coins` | Grants an extra `5s` pre-round look at the passage title, theme, and length before the clock starts. |
| 15 | **Rank Shield** | Rare | `1 💎` *(or rare milestone)* | Protects **RP** from dropping after `1` Ranked 1v1 or Ranked TvT defeat. |

---

### Draft Upgrade Tuning (`Lv1 → Lv3`, Fair & Tight Margins)

Unlocked using **Coins + Upgrade Shards** earned from campaign **Levels**. Examples:

| Gadget | Lv 1 (Base) | Lv 2 | Lv 3 (Max) |
|---|---|---|---|
| **Focus Ruler** | `8s` duration | `10s` duration | `12s` duration |
| **Flow Surge** | `10s` window | `12s` window | `14s` window |
| **Radar Pulse** | `120w` zone | `100w` zone | `80w` zone |
| **Precision Lock** | Blocks `1` mistap | Blocks `1` mistap + faster recovery | Blocks `1` mistap + `+25%` bonus pts on next hit |
| **Clutch Time** | `+8s` | `+9s` | `+10s` |

*(Exact Lv1–Lv3 scaling for the remaining 10 items to be balanced during implementation.)*

---

### Optional Cosmetics Sink (Zero Gameplay Impact)

Ideal late-game **Coin & Diamond sink** that keeps whales and veterans excited without affecting fairness:
- **Paper Themes:** Parchment Gold, Night Folio, Sage Desk, Vintage Broadsheet
- **Ink Trails & Highlight Ripples:** Emerald Sweep, Amber Glow, Fountain Gold
- **Identity:** League Profile Frames, Knockout Trophy Badges, Titles (*"Hawk Eye"*, *"Pure Reader"*, *"Grand Editor"*)

---

### Rejected Mechanics (Archive Note)

During design discussion, the following **aggressive sabotage** mechanics were evaluated and **intentionally excluded**:
- *Ink Fog / Blur* (blurring an opponent's screen area for 3–4s)
- *Clue Jumble* (scrambling an opponent's active clue text)
- *Tempo Freeze* (pausing an opponent's streak/timer)

**Reason:** Readers prefer fair, high-focus duels over disruptive griefing mechanics.

---

## 7. Multiplayer Modes & Economy Rules

Every multiplayer format has a distinct risk/reward profile, entry rule, and loadout cap:

| Mode | Format | Entry | Gadget / Token Rules | Main Rewards |
|---|---|---|---|---|
| **Pure Clean Ranked** | 1v1 | Free (`0` stake) | **0 in-game gadgets** (max `1` pre-match *Topic Veto* or *Title Peek*) | Primary **RP / Rank Climb**, small Coins, End-of-Season **Diamonds & Badges** |
| **Tactical 1v1 Stakes** | 1v1 | Tiered Coins (`50c` / `200c` / `500c` / `1,000c`) | **2–3 Gadget slots**, equal match cap (`1` use/slot) + cooldown | Winner takes `2×` pot *(minus `5–10%` fee on mid/high tiers)* + Gadget Charge drops + minor RP |
| **TvT (Team vs Team)** | 2v2 / 3v3 | Free Ranked or Coin Stakes | Full Team Synergy (*Beacon Ping, Relay Boost, Shared Lock*) + Vision/Tempo slots; *Rank Shield* supported | Squad Coins, **RP**, Social Win-Streak bonus |
| **Free-for-All (FFA)** | 4–8 players | Medium Coin Stake (`150c` / `400c`) | **2–3 Gadget slots**, capped uses, live leaderboard race | Split pot *(example 6-player: 1st `50%`, 2nd `25%`, 3rd `15%`, House Sink `10%`)* |
| **Knockout Round** | 8 / 16 players (Elimination Cup) | `1` **Knockout Ticket** *(or Diamonds for Pro Cup)* | **Signature Twist — Fixed Cup Budget:** e.g. `3` total gadget charges across all 3–4 rounds (spend early to survive or save for Final!) | Cup Trophy, huge Coins, **Diamonds**, Rare Shards, exclusive Cosmetics/Titles |

> **Matchmaking Rule:** Always match primarily by **Rank / RP**, not just Coin balance, to prevent smurfing and high-level bullying.

---

## 8. Economy Risks & Guardrails

| Risk | Mitigation |
|---|---|
| **Coin Inflation** (infinite money from matches) | `5–10%` table fee (house rake) on mid/high-tier stake rooms + Charge refills + Lv1→3 upgrades + Cosmetics sink |
| **Bankruptcy Spiral** (player loses all Coins and quits) | Always-open Free Casual Queue (`0` stake) + solo Hunt/Levels income + 7-day check-in streak |
| **Easy-Level Farming** | Replay penalty (already `25%` coins on cleared campaign levels); rare shards/tickets tied to progression & fresh Hunt completions |
| **Pay-to-Win Backlash** | Equal match slot caps + charge caps + cooldowns + Pure Clean Ranked queue (`0` in-game gadgets) + tight `Lv1 → Lv3` margins |
| **Feature Overwhelm on Launch** | Phased rollout: build core loop first (`Coins + Diamonds + Charges + Pure 1v1 + Tactical 1v1`), then expand to `TvT`, `FFA`, and `Knockout Cups` |

---

## 9. Open Questions to Finalize Next

1. **Ranked Ladder Structure:** Should **Pure Clean Ranked 1v1** and **Tactical 1v1 / TvT** share **one global RP**, or have **separate Ranks** (e.g., *Pure Rank* vs. *Tactical Rank*)?
2. **Solo Hint Alignment:** Once *Radar Pulse* & *Exact Magnifier* become unified gadgets/inventory items, should solo Levels/Hunt also consume those same charges (with Coin buy fallback), replacing the current `25 → 50 → 100…` standalone hint pricing?
3. **Final Rollout Phases:** Which subset of the 15 gadgets ships in **Multiplayer v1** (e.g., launch with 6–8 first, then add TvT & Meta tokens as those modes launch), or do all 15 enter the economy table from Day 1?
4. **Exact Economy Numbers:** Lock final values for:
   - Table fees (`0%` Bronze / `5%` Silver / `10%` Gold?)
   - Exact Knockout Ticket drop rate (Daily Edition, batch milestones, Coin/Diamond price)
   - Exact `Lv1 → Lv3` upgrade costs (Coins + Shards) for all 15 items
   - Seasonal RP reset rules & league reward tiers
5. **Solo-to-PvP Balance Pass:** Tune Hunt & Level Coin rewards so players naturally refill `2–3` tactical charges after roughly `1` Hunt session without needing excessive grinding.
