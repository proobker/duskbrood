# 20 heroes with 25 upgrades each

**Why:** the Heroes screen is half empty and gold runs out of uses. More to unlock makes the game feel full.

- 20 heroes in 5 rows of 4 (8 existing, 12 new), each with its own art, strength and tap skill. Shown cheapest first.
- Every hero has 25 permanent upgrades bought with gold: 15 shared, 10 of their own.
- One Upgrades screen, opened from the menu, lists the chosen hero's 25 and the 10 general ones in the old row format, 35 in all, in three labelled groups with jump tabs. A tap selects; a panel below shows rank, scope and the total now and after buying, and only its Buy button spends gold. The Heroes screen has no upgrades.
- Ranks of the 10 general upgrades still help every hero. Existing saves carry over.
- Not included: new weapons, stages or foes.

**Approaches:** permanent upgrades per hero (picked: a long-term use for gold, fills the menus), or cards during a run (more varied runs, but the menus stay empty).

**How:** an upgrade is data (title, stat, amount). `World` sums the stats once per run, and hero strengths use the same stats.
Descriptions come from the numbers. A save holds one 25-bit mask per hero.
