# The WordHunt — Pure Economy, Cloud Sync & Friend Multiplayer Design

> **Status:** Locked (Step 1 complete — gadgets, upgrade shards, knockout tickets, and seasonal vault removed).
> **Blueprint:** See `plan.md` for the step-by-step implementation checklist.

---

## 1. Locked Product Decisions

1. **Pure 2-Currency Economy (No Gadgets, Shards, or Tickets)**
   - Removed the 15-item collectible gadget vault, charge caps, overflow recycling, Upgrade Shards, Knockout Tickets/pieces, 6-week seasonal vault preview, and economy stage banners.
   - **Coins** (soft currency): earned from Levels, Hunt, Daily Edition, 7-day check-in, and anti-farm-capped 1v1 friendly win bonuses; spent on doubling-cost hints, early batch unlocks, weekly Diamond exchange, and 2v2 TvT stakes.
   - **Diamonds** (rare currency): earned from Day-7 check-in (`+1 💎`), every 25 Pure Reads (`+2 💎`), full 100-level batch clears (`+5 💎`), and weekly Shop exchange (`1,000c → 1 💎`, max `1/week`); spent on `1 💎` Exact Word Reveal.
   - **Legacy DataStore safety:** Existing gadget/shard/ticket keys on disk are simply ignored so returning players retain all Coins, Diamonds, Levels, Pure Reads, and streaks.

2. **Friend Multiplayer (`2,000`–`30,000` words, `LV 0–10`)**
   - **1v1 Friend Duel (`PvP`):** Free (`0` stake) with a small daily-capped bonus Coins reward for the winner.
   - **2v2 Team vs Team (`TvT`):** Equal Coin stake per player (`50c` / `100c` / `200c`); winning team splits the net pot (with draw refund and close-loss safeguard options).
   - **Synchronized CDN Passage & Identical Clues:** All players load the exact same CDN passage (`BuildConfig.CDN_BASE_URL`), verify `wordCount` + SHA-256 hash, receive the identical clue list, and start together on a synchronized countdown.
   - **Tie-Free Levels-Style Scoring:** Smooth formula scaling by word count, difficulty (`LV 0–10`), accuracy, and hint discipline, with completion time as the final tie-breaker.

3. **Cloud Sync & `@username` Friend Invites**
   - **Firebase Auth (Google Sign-In via Jetpack Credential Manager) + Cloud Firestore** acts as the Single Source of Truth for both reinstall restore (e.g., Level 700 scenario) and live multiplayer rooms.
   - Unique lowercase `@username` (`a-z`, `0-9`, `_`, `3–20` chars) claimed via Firestore transaction.
   - Real-time friend invites with expiration and lobby room code fallback.

4. **3-Tab Structure & Offline Rules**
   - **Hunt:** Online once to sync CDN packs (then cached locally). Keeps **Daily Edition** and **Daily News Desk** intact.
   - **Levels:** 100% offline; syncs to cloud when back online.
   - **Online:** Always online (Google Sign-In, `@username`, Invites, 1v1 Free Duel, 2v2 Coin-Stake TvT, Match History).

5. **Out of Scope (Deferred)**
   - Ranked ladder / RP / Leagues / Seasonal Pass / Knockout Cups.
   - Removing Daily News Desk.
   - Any gameplay gadgets, buffs, or sabotage mechanics.
   - Real-money Play Billing checkout.
