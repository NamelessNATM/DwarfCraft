# DwarfCraft — S3: Civilizations

Design document for the civilization layer. Research basis: **Entry 58** (this
thread's binary batch), consuming Entry 7 / 24 (territory, ethics, values),
Entry 9b / 9c / 9d (positions), Entry 34 / 34b / 34c (site types), Entry 35d
(population caps), Entry 5c (language minting), Entry 1e (derive, don't store),
Entry 1h / 2c (never-free and the Tombstone pattern).

Status: **design only, nothing built.**

---

## Scope

Two entity kinds are founding-time in DF. **One is in scope; the other turned out
not to be reachable from this entry at all** (T3.1b):

- **Civilization** — minted at year 1, from raws, before any history stage runs.
  In scope, and built (§3).
- **SiteGovernment** — minted atomically with a civ-founded site. **Out of reach,
  not unstarted.** No site is founded by a civilization at any point in this
  build: at year 1 no site exists, and the region-tier settlements founded after
  the world tier's years have no owner and no type. §5 stands as the design and
  says so in its own header.

Nine other kinds share the same record and are **out of scope for this entry**:
Religion, Guild, MerchantCompany, NomadicGroup, Outcast, MigratingGroup,
PerformanceTroupe, MilitaryUnit, VesselCrew. Eight of those mint on a live clock
during play and belong to a later entry; VesselCrew has no mint at all in DF and
should not be built.

**Deferred, with the reason, so a later pass does not re-litigate:**

| Deferred | Why | Closes with |
|---|---|---|
| **§5 entire — site governments and their derivation** | **Out of reach rather than unstarted.** A site government governs a site, and the mint is atomic with founding a civ-owned one. There is no such site: year 1 has none at all, and the settlements `RegionSites` founds afterwards belong to no civilization and have no type to test §5's governed/ungoverned split against. Building the entity kind and the snapshot first would produce a mint with nothing to mint against | A pass that founds sites **owned by** civilizations — a record-level pass, and **not** the registry work §3.0a first named as the blocker |
| **§4's other two stores and its event** | Three separate reasons, not one (4.3). The **influence index** would hold byte-identical content to the ownership one while there is a single stamp per civilization; the **founding event** needs an event ledger, and this build has a read seam with no producer behind it; the **frontier store and its yearly re-test** are one thing with one cause — claims that grow — and nothing here grows a claim, so the frontier ships derived instead (4.4) | The influence index with a writer that fills one and not the other; the event with the event ledger; the store and its re-test with the civ-owned site pass |
| The eight live-clock entity kinds | All mint per living figure per year, none at founding | A live-entities entry |
| Underworld-breach civ minting | Needs a site on the ground and a resolved feature shell | Site realisation |
| Cultural identity tier | DF snapshots it after worldgen ends; our worlds do not end (see *Divergences*) | An explicit decision, not this entry |
| `EthicShift` rework | Pre-existing divergence, larger than this entry | Its own decision |
| Kobold utterance naming | No kobold race exists yet; held work gets no fields and no stubs | Kobold race landing |
| Human-dependent settlement texture | No human race exists yet (see *The three-race world*) | Human race landing |
| Player figure binding | DF's `NO_CONTROLLABLE` reject code is its worldgen half | Player figure entry |

---

## 1. The record

A civilization is **small**. Almost every property a civilization appears to have
lives on the shared race template and is dereferenced at point of use.

DF stores the template pointer verbatim and never clones it — confirmed
independently, because the placement quota tallies civs by pointer equality,
which only works on a shared pointer. Consequently `default_site_type`, spheres,
religion and the siege triggers **cannot diverge between two civs of one race**.
They are not per-civ state.

| Property | Where it lives | Per-civ? |
|---|---|---|
| Race / template | Reference to the race registry entry | No — shared |
| Ethics (stance per trigger) | Template, raw-verbatim | No — identical across civs of a race. Per-entity overrides exist in DF but every one of them is out of this entry's scope (O5/O6) |
| Language | Template's translation token, resolved by name at use | No |
| Default site type, spheres, siege triggers | Template | No |
| **Values (scored alignments)** | **Rolled at mint from declared ranges** | **Yes — the only one** |
| Id, name, ruler, sites, territory | The civ record | Yes |

### 1.1 Values are the one roll

The mint is a structure copy containing exactly one RNG call in 7.4 KB. Per value
slot:

- If the template declares **no range**, the value is the template's flat base —
  identical for every civ of that race.
- If it declares a range, the value is a uniform draw within it.

This is the mechanism, and it should be copied rather than replaced with a
separate "is this rolled" flag: **one field makes some values racial constants
and others per-civ character.** A race that declares no range for `LAW` has every
civ agreeing about law; a race that declares a wide one produces civs that differ.

DF reserves 64 slots and its parser stops at 33, so 31 slots are permanently
zero. We ship 33 value types already, arrived at independently. **Do not add the
dead 31.**

### 1.2 Storage: derive, do not store

Ethics dereference through the template, so they are not stored. Language is
resolved by string at every name generation, so it is not stored. Values were the
open case, and **O2 is answered: no writer targets a Civilization**, and there is
no runtime writer at all — the two kinds that overwrite values are both out of
scope. A civ's block is write-once at mint.

So values derive from `(civId, worldSeed)`, and the civ record stores *nothing*
beyond identity, the template reference, name, ruler and links. The seed is
already inside the id — a `CivId` is derived from `(worldSeed, ordinal)` — so the
derivation takes the id and nothing else.

**Do not add a stored value block against the day a religion needs one.** The
trigger is recorded here rather than pre-built: it reopens with the first entity
kind that overwrites values, which is a live-clock kind and out of this entry.

**The late-bound language lookup is deliberate.** Resolving the translation
token by name at each generation means nothing is cached and nothing can go
stale. The obvious optimisation — resolve once at mint, keep the index — is
exactly the cache that outlives its source. Note this at the resolver or someone
will "fix" it.

---

## 2. How many, and placement

### 2.1 The count is a dial, not a density

`REGIONS_PER_CIVILIZATION` is **deleted, not retuned.** DF has no civs-per-region
ratio anywhere; its realised density varies ~29x across world sizes, and it
divides by world tiles rather than by regions — the one quantity our constant
uses.

What ships instead:

- A worldgen dial, player-facing, range `{0, 300}`.
- A size-derived default with the same shape as DF's: a linear term bounded by a
  floor at the small end and a cap at the large end, saturating from mid-size
  upward. DF's is `min(40, 160 * tiles / 66049)` with floors 5 / 10 / 24, giving
  5, 5, 10, 40, 40 across its five sizes.
- **The constant itself is a measurement, not a decision.** DF's denominator is
  world tiles; ours is regions, and they are not the same unit. Pick the number
  by census against our own world sizes, in the AR15 pattern. Do not port 40.

**Copy the narrow band.** Three distinct values across five sizes, with the top
two-thirds flat, is deliberate. A smooth curve is exactly the improvement the
standing rule exists to prevent.

#### 2.1a What the census measured — **built (T2.2)**

`CivilizationCountCensusTest` founds every settlement of nine shapes at four
seeds each — the sizing menu's whole ladder, about 26,000 regions — and writes
the result to `civilizations.properties`. Ordered by civilized regions:

| Shape | Civilized regions | Settlements |
|---|---|---|
| small/sparse | 75 | 34 |
| small/normal | 120 | 120 |
| small/crowded | 168 | 335 |
| medium/sparse | **362** | 178 |
| medium/normal | 619 | 619 |
| large/sparse | 854 | 432 |
| medium/crowded | 877 | 1,755 |
| large/normal | 1,418 | 1,418 |
| large/crowded | 2,020 | 4,040 |

The ladder spans **26.9x**, against the ~228x DF's five sizes span in tiles.
That is why our band comes out narrower than 5 / 10 / 40, and it is a fact about
our worlds rather than a softening of DF's shape.

What ships: `default = clamp(round(9 x civilizedRegions / 362), 3, 9)`, giving
**3, 3, 4, 9, 9, 9, 9, 9, 9** — three distinct values, the top two-thirds flat,
saturating at medium/sparse.

Each number, and where it came from:

- **362** is the measured medium/sparse rung: the smallest shape that saturates,
  which is where "the top two-thirds are flat" puts the cap. The menu's own
  curve predicts 371 there; both produce the same band on every rung.
- **3** is the floor, and it was derived twice independently. It is the number of
  peoples that declare a civilization block, so the smallest world still shows
  each of them; and it is what the seating judgement allows, since small/sparse
  founds 34 settlements and a fourth capital among 34 is one in nine.
- **9** is the cap, and the census admits **8 to 10**: below 8 the third rung
  falls onto the floor and the band loses a value, above 10 the second rung
  lifts off it and the bottom stops being flat. Nine is the middle. It is the
  one number chosen rather than derived, and the interval it was chosen from is
  the measurement.
- **300** is the dial's ceiling, and it is the placement pool's rather than DF's:
  §2.2's quota erases a race at 100 civs of it, and three peoples can found one.
  DF stops at 300 too, on five templates — arithmetic, not a port.

**The one judgement, stated because it is not a measurement:** a founding site is
at most one settlement in ten. A civ is placed at a site and drawn from a pool of
them, so settlements bound the count; where inside that bound to sit is a
decision about what a world should feel like. At the shipped band it runs from
one capital in 11 at the smallest world to one in 449 at the largest.

#### 2.1b What the census pinned once placement existed — **built (T3.1)**

Settlements per civilization was the number 2.1a listed as unmeasurable, because
nothing placed a civilization and there was no occupancy to read. T3.1 built the
placement and the census now runs it: the real loop, the real pool, the real
seats, at each shape's default dial.

**Every rung seats the whole dial.** Nine shapes, four seeds each, and the
`seated` column equals the `expected` column everywhere — so the band's arithmetic
and the world's behaviour are the same number rather than two that agree by
inspection. Settlements per civilization, measured:

| Shape | Settlements | Civilizations | Settlements per civ |
|---|---|---|---|
| small/sparse | 34 | 3 | **11.3** |
| small/normal | 120 | 3 | 40.0 |
| small/crowded | 335 | 4 | 83.8 |
| medium/sparse | 178 | 9 | 19.8 |
| medium/normal | 619 | 9 | 68.8 |
| large/sparse | 432 | 9 | 48.0 |
| medium/crowded | 1,755 | 9 | 195.0 |
| large/normal | 1,418 | 9 | 157.6 |
| large/crowded | 4,040 | 9 | **448.9** |

The spread is **40x**, and it is density-driven rather than size-driven: the three
sparse rungs sit at 11 / 20 / 48 and the three crowded ones at 84 / 195 / 449.
That is a consequence of the band saturating at 9 while settlements keep growing
with the world, and it is the shape 2.1a's one stated judgement — a founding site
is at most one settlement in ten — put on the ladder without knowing where it
would land.

**What this is for.** It is what T5.1 reads when it decides whether the cap moves.
Nothing here argues that it should: the measurement is reported, and the decision
is that entry's.

**What it is not yet.** A civilization holds one seat, not a share of the
settlements around it, so "settlements per civilization" is a ratio of two
independent counts rather than an occupancy. It becomes an occupancy when site
realisation attaches sites to civilizations, and the number to re-read then is
this one.

#### 2.1c The cap, decided on the measurement — **built (T5.1)**

**The cap does not move. It stays at 9, and the band around it is unchanged.**
T2.2 chose it against the band's shape because that was the only thing available:
nothing placed a civilization, so settlements per civilization could not be
measured and the cap could not be chosen against it. It can now, and this is that
decision. Three readings, arrived at independently, and all three leave it where
it is.

**One — the seating judgement is not pressed.** The cap binds at medium/sparse,
the smallest rung that saturates, which founds 178 settlements. The one stated
judgement — a founding site is at most one settlement in ten — permits **17**
there. Nine is 53% of that. The judgement binds hard exactly once on the whole
ladder, and it is at the *floor*: small/sparse founds 34 settlements and permits
3, which is `FLOOR` to the number. So the measurement pins the floor and leaves
the cap loose, which is the opposite of what a cap chosen against the band would
be expected to produce, and is the reason it is worth having asked.

**Two — the band re-derived around a larger cap loses its shape, and loses it at
the bottom.** With `FLOOR = 3` and the measured saturation at 362 regions, a cap
of 8, 9 or 10 gives three distinct values with the top two-thirds flat. **At 11
the ladder splits into four**, and the value that appears is the second rung
lifting off the floor — so "the smallest worlds found one civilization per people"
stops being true of the bottom of the ladder rather than of one shape. Every
candidate the density argument produces (17, 18, 20, 24) is on the far side of
that. The admissible interval is therefore still **8 to 10**, re-derived against a
measured ladder that now includes the placement rather than against the sizing
menu's curve.

**Three — DF's per-template density does not port, and the census can now show
why.** DF caps at 40 across five or six templates and we cap at 9 across three:
8.0 or 6.7 per people against 3.0, so ours looks roughly half as dense. That
comparison assumes the two ladders are comparable and they are not — DF's spans
~228x in world tiles and ours spans **26.9x** in civilized regions. Normalise the
band's growth to the ladder it is measured against and the two nearly agree: DF's
band multiplies 8x over its ladder (the 0.383 power of it), ours multiplies 3x
over ours (the 0.334 power). **DF's own growth rate applied to our ladder gives a
cap of 10.6**, not 20 to 24. The honest size of the gap is one civilization, and
it points into the interval above rather than out of it.

At the *floor* the two are identical and always were: DF founds 5 across 5
templates, we found 3 across 3 — one civilization per people, in both. The whole
divergence is in the band's dynamic range, and that is the thing the ladders
differ by.

**What the extension added to the decision, and could not have before.** T5.1's
census also stamps the territory, and it changes what the cap's practical ceiling
is. At medium/sparse, nine civilizations already claim **68.5%** of the civilized
world, and the three small rungs run 83–89%. A cap of 17 there would take the
union to most of the extent and make *claimed* and *civilized* the same map. The
settlements bound admits 17; the ground does not obviously admit it, and nobody
had a number for that until this entry. It is recorded rather than acted on — it
argues in the same direction as the other three, and no cap is being chosen off
it.

**Recorded either way, per T5.1.** The cap was chosen once against the band and
has now been re-examined against the measurement it was owed. The answer is the
same number, and the reason it is the same number is different from the reason it
was picked.

### 2.2 A second, dormant cap — **built (T2.4)**

A per-template quota erases a race from the placement pool once that many civs of
it exist. In DF it is inert — 100 per template against a budget of at most 300,
and the shipped raws say so in their own margin.

Build it anyway, at DF's raws value, because the mechanism it implies **is** the
placement architecture (2.3), and because it makes an all-goblin world a data
configuration rather than a special case.

`PlacementPool` is the pool half of 2.3 and this quota together: a cycle deals each
people that declares a block once, a draw takes it out, and an empty pool refills
from the race registry without the templates whose quota is spent. The tally is an
identity map on the template instance, which is 1's shared pointer read from the
other end. The countdown and the stall detector are 2.3's and arrived at T2.5; the
mint is section 3's and has not.

### 2.3 Placement is a loop over a refillable pool — **built (T2.5)**

```
seed civsLeftToPlace from the dial
snapshot = -1
while civsLeftToPlace > 0:
    if pool is empty:
        if civsLeftToPlace == snapshot:   # a whole refill cycle placed nothing
            -> fail (2.4)
        snapshot = civsLeftToPlace
        rebuild pool from the race registry
        continue
    draw a template from the pool
    place a civ (section 3)
    civsLeftToPlace -= 1                  # same block as the mint; see below
```

Two properties to preserve:

- **The stall detector is the termination rule.** Not an attempt limit — snapshot
  the countdown at each refill and compare at the next. "The terrain cannot
  support it" is defined operationally as one complete refill cycle that placed
  nothing. It scales with the world instead of with a guessed bound. Same class
  as Entry 1e's RNG-scoping trick: copy it exactly.
- **The decrement is in the same block as the mint.** A slot is spent only on a
  completed civ; every upstream failure loops back undecremented. There is
  therefore **no partial or aborted civ object**, and none should be
  representable.

**This path matters more for us than for DF.** With three race templates instead
of five, the pool empties sooner, so refill-and-retry is an ordinary case rather
than an edge case. Build and test it as one.

**Two mechanisms bound the quota, and they are not one rule.** DF erases one pair
at a time: the draw tests the front pair, an over-quota one is deleted, and the
new front is tested, so the several pairs of a spent template come out across
successive iterations and the template-level effect is emergent from pairwise
deletion. 2.2's pool reaches the same end state from the other side — a refill
rebuilds without the spent templates, so those pairs are never dealt. **The
second does not subsume the first**: a template that spends its quota halfway
through a cycle still has its remaining pairs in the pool, and drawing one is an
over-quota placement. `CivPlacement` therefore carries DF's erase-and-retest as
well, written as a discard and a re-entry, and it is the one step above that the
pseudocode does not have — because DF's pool is one entry per template and ours
is one per (template, race) pair.

### 2.4 Failure is a world-scale outcome, and a player setting — **built (T2.6, T2.6b, T2.6c), abort hand-verified (T2.6d)**

Three failure reasons: no placement locations, no entity definitions, no
*controllable* entity definitions. Each has a Reject / Ignore toggle, defaulting
to Reject.

- **Reject** → discard the world and regenerate. Available to us, because our
  founding also runs before the player sees anything — **but only if the re-roll
  is derived.** A Minecraft player enters a seed and expects that seed's world.
  Derive attempt *N* from `(worldSeed, attemptIndex)` so the same seed always
  produces the same accepted world.
- **Ignore** → history starts with fewer civs.

**The verdict comes before the years, which is where DF puts it (T2.6c).** DF
rejects a world *before its history runs*: civ placement sits at year 1, ahead of
the stage dispatch, and it returns a failure the driver discards the whole world
on. The three hundred years never happen on a rejected attempt. So a founding is
two stages with the verdict between them — **place, decide, then run the years** —
and every one of the three reasons is knowable the moment 2.3's placement loop
ends. The verdict is a function of placement alone.

Three things follow, and they are why the seam goes here rather than after a
whole founding:

- **A discard is free and needs no undo.** Nothing has been written *by the
  attempt* when the verdict is reached, so there is nothing to unwrite. At the
  later seam the attempt has already committed its years to saved data and a
  Reject has nothing it can throw away. The qualifier is load-bearing and was
  found by hand (T2.6d): the world *directory* is not untouched, because the
  start-up listeners behind the founding — the language mint among them — run
  whether it was abandoned or not.
- **The attempt index only has to reach the placement's derivation.** The world
  tier's stream is rooted at the world seed and each region derives its own from
  that same seed, so `founding/attempt:N` at the later seam reaches neither and
  attempt 1 draws attempt 0's numbers. One stream has to move, and it is the one
  this loop owns.
- **A rejected attempt costs a placement, not a founding.** Which retires the
  arithmetic that used to be in this bullet list — a discard is a pool of pairs
  dealt, not eight seconds — and changes what the abort below is for: it guards
  the years, which are minutes, rather than the re-rolls, which are cheap.

**The silence is not copied, and this is not a divergence.** DF's Ignore branch
zeroes the countdown, returns success, and does not even bump its own counter.
Copying the mechanic means falling short when the toggle says fall short;
logging that it happened changes no simulation outcome. It is observability, not
behaviour. A founding that quietly produces fewer civs than the readout promised
is precisely the failure this project has recorded twice.

The third reason — no controllable entity — is the worldgen half of player figure
binding. **Build the slot, leave it unsatisfiable-by-construction for now.**

**A Reject is only a re-roll if the seed decides the reason, and two of the three
do not.** Terrain is the seed's, so *no placement locations* is worth another
attempt. *No entity definitions* and *no controllable entity* are the loaded
packs' — every derived attempt raises them identically, so rejecting on one is
not a regeneration but a session spent placing worlds to discard behind a
loading screen that never ends. `RejectReason.rerollable` carries the
split and `FoundingAttempts` refuses that loop out loud, naming the toggle and
the packs as the two things that can change.

**The re-rollable reason is bounded by the player, and by nothing else (T2.6b).**
No attempt cap is invented for it — a guessed bound is what 2.3 refused for the
stall detector, and no caller yet knows whether one more attempt helps. But
T2.6 read DF's mechanic as *unbounded* when it is unbounded **and watched**: DF's
player sees the reject count climb and stops it, and that bound is a person
rather than a number. Both halves are copied. `FoundingWatch` carries the attempt
out to the loading screen — which attempt, how long it has run, and why the last
one was thrown away — and `FoundingAbort` carries the player's answer back in,
asked between attempts and at every year boundary inside one. Abandoning throws
`FoundingAborted`, which is a decision and deliberately a different type from the
refusal above, and the creating client stops the server, deletes the half-founded
world and reopens the creation screen with every dial as it was. **Losing the
settings would make the abort a surrender**, and nobody would use it. Both of
those last two were walked by hand at T2.6d and both hold.

**What the abort does not yet do is get out of the way quickly.** Stopping the
server means vanilla's chunk save, measured at 56 seconds on a medium world, and
the client thread waits it out with one frame drawn — long enough for the OS to
call the window dead and for a player to kill the game. Killing it there is
precisely what leaves the half-written directory the delete exists to remove, so
the shutdown's cost is part of the abort's correctness rather than a separate
polish item.

**Why the abort is three mechanisms and not a button.** In 26.2
`Minecraft.doWorldLoad` shows the loading screen and then spins the client thread
until `isReady()`, and that loop never polls window events —
`RenderSystem.pollEvents` is called from `Minecraft.run` and nowhere else in the
game. For the whole of a world creation the window renders and hears nothing. So
the screen is not merely missing a control: it cannot receive one. The abort has
to pump the input, leave a loop whose only exit is a server that will never
become ready, and undo what that loop had already set up.

---

## 3. What a civilization gets at founding — **built (T3.1, T3.2, T3.3), all six steps**

Every founding civ, in order, all before year 1's first history stage:

1. **A template**, drawn from the pool, stored by reference. — built
2. **Values**, rolled (1.1). — built, as a derivation and no stored block (1.2)
3. **A name**, generated from the template's translation. — built, at the
   `civilization` name type, whose class C row had had no live consumer
4. **A founding site** — a region chosen by score, then a `Site` allocated on it,
   **secured before the civilization record exists** (3.0a). — built (F1.2). The
   `SiteGovernment` of section 5 is derived in the same block, and the two links
   over it are written before anything asks who holds it
5. **Territory**, stamped (section 4). — built (T3.3), around the site's position,
   at a radius measured in regions. The radius has its own measurement (4.2)
6. **A ruler**, seated in an office (section 3.1). — built. The backwards scan
   landed in T3.2 with the assignment store it was waiting for

`CivFounder` is the mint and `CivFounding` is the wiring; both founding paths —
the loading screen and `/dwarfcraft pregen` — go through the second, so they
cannot found different worlds.

### 3.0a The founding site is a site, and it is secured first — **reworked (F1.2)**

**~~A seat is a civilized region, not a settlement.~~ Struck.** The year-1 pass
now allocates a `Site` and mints the civilization underneath it. What the seat
was — the granularity the world tier could name a place at while settlements were
region-tier objects `RegionSites` founded *after* the world tier's years — is now
the region the site stands in, and `Civilization.seat` is that region rather than
a stand-in for a settlement.

**This is D1, and D1 is a reordering rather than a new record.** DF gates year-1
placement on a per-civ "site secured" flag whose false branch is the function
epilogue: the countdown decrement and the entity factory call sit in one basic
block *below* it. So the dial does not count sites founded — it counts
**civilizations minted after a site was secured**. Our tree minted the civ first
and had nothing to place it on, which is the natural order and the wrong one.

**Scoped to the pass, not to the type.** `Civilization` has no site field and must
not gain one. A type-level "no entity without a site" reads as the stronger
guarantee and blocks nomadic groups and outcast bands permanently — they are born
siteless by design — as well as a civilization that has lost every site it held.
What is unbuildable is a civilization coming out of *this* transaction siteless.

**The block, and the order in it is load-bearing.** Site, civilization,
government, two links, territory — one straight-line run with no legal
intermediate state (§59.11). The government's residence link goes down before the
civilization's, and the capital stamp is a *get* into the link the land-holder arm
made, so a founding leaves exactly two link objects on either arm of the gate. The
links go down before anything asks who holds the site, because ownership is a
predicate over them.

**The civilization does not own the settlement it built.** Its link carries the
seat and, where the depth pair allows, the land-holding; the residence tie that
makes an entity a site's holder belongs to the government. `Site.maker` is
provenance — stamped once, never rewritten on conquest — and it is the only
entity-facing scalar the settlement carries.

**Two absences, stated rather than papered over.**

- **Every founding tile is handed in as non-mountainous.** `FoundingTile` asks two
  questions and the second is terrain; there is no terrain query anywhere in this
  tree, and the tile selector that would answer it (§59.2, §59.3) has its
  per-template biome arrays now (F1.4) and still nothing to ask. So a dwarven hall founded in
  year 1 is a hall standing beside a mountain rather than one dug into it. It is
  one argument on one line when the selector lands.
- **Region-tier settlements are unchanged and still descend from nobody.**
  `RegionSites` draws each settlement's people from the global race table with no
  reference to who is seated there, so a dwarf civilization's seat region
  ordinarily holds elf and goblin settlements. What F1.2 adds is the *civ's own*
  site; it does not make the region's other settlements its.

**Built with it: the site government (section 5).** T3.1 called it out of reach
rather than deferred, because a site government governs a site and this build
founded none a civilization owned. It founds one now, so the mint has something to
mint against — `GovernmentMint` derives it from the civilization, its id comes off
the *site* so conquest's second government does not collide with this one, and its
roster is empty for a fortress seat and its people's otherwise.

**And it is not persisted, which is the same rule as everything else here.** A
year-1 government is recomputable: its id from the site's, its fortress arm from
the site's type, and its template, people and inherited value block from the
civilization `Site.maker` names. What goes on disk is its *id*, on the residence
link — the half that cannot be recovered. Its value block is the sharper half of
the argument: a civilization stores no values at all (1.2) and this project
asserts that no derived block reaches a save, so persisting one would have put the
first value block ever written to disk into the newest store in the tree. The
ledger that will have to hold a government is conquest's, whose parent is not the
site's maker.

**Built, and it was the store that was missing (T3.2): which office the ruler
holds (3.1).** T3.1 held the backwards scan back because there was nowhere to
write its answer, and the fix was to write the missing half rather than the scan.
`Incumbency` is 3.2's position assignment — one office of one civilization, its
holder, the link strength and a span — and a founding writes exactly one of them
per civ. `Reign` is untouched and still says who led the civilization; the
incumbency says which office they led it from, and the two diverge the moment a
seat fills that is not the throne.

**What the scan cannot say, stated rather than papered over.** DF takes the last
position carrying the law-making responsibility. We have no position definitions
at all — an office is an id a roster names — so no office can be asked whether it
makes laws, every entry is a candidate, and the scan terminates on the first one
it reads. *The law-making office is therefore defined as the last one declared.*
A predicate returning true for everything would have been a filtered scan wearing
a table's clothes. The shipped rosters were reordered to put their throne last —
`monarch`, `druid`, `demon` — and a test pins those three by name, because
without it moving `monarch` up a line is a diff that looks like tidying and a
world its hammerer rules.

### 3.0b Crowding replaced exclusivity, and took a rejection reason with it — **reworked (F1.2)**

**~~A world can be too small for its dial, and no attempt can fix that.~~ Struck,
along with the mechanism that made it true.** The seat pool dealt each civilized
region to at most one civilization, so a world asked for more civilizations than
it had regions fell short on every derived attempt — and `CivFounding` had to
refuse such a world outright, before the first attempt, because the default Reject
toggle would otherwise have re-rolled it behind a loading screen with no end.

**The exclusivity was ours and DF has none.** Nothing anywhere in DF compares a
candidate against another civilization's sites; the single hard spacing rule is
one *tile* already holding a site, and two civilizations may legally sit on
adjacent world tiles. What spreads them out is the region score: `cap >>= 2` once
per resident civilization — **one resident quarters a region's attractiveness, two
sixteenth it** — which is cheaper than an exclusion radius and produces the same
texture.

`CivSeats` is now that score. New best clears the candidate list, ties are kept,
the tie-break is one uniform draw. **A soft penalty cannot run out**, so:

- a world of one civilized region seats the whole dial in it, crowded and founded;
- the dial-larger-than-the-world refusal is deleted, and the sizing menu can no
  longer promise a count the founding falls short of;
- `NO_PLACEMENT_LOCATIONS` is deleted rather than kept. It said *no site this world
  could seat a civilization at*, and exclusivity was the only thing that made that
  state reachable. A reason kept alive past the mechanism it named is a toggle the
  player can set that decides nothing.

**The base term is uniform, and that is a stated absence.** DF's base is
`size − origsavagenum`, swapped for a boundary-tile count in mountains, plus the
`+100000` override for a virgin good or evil region matching the founder. None of
those inputs exists at our world tier — a region here is one tile with no area, no
savagery, no boundary and no alignment — so the crowding shift is the whole of the
scoring this build can honestly express. The biome and savagery terms land as
extra terms in the same function when there is something to ask — F1.4 authored
the biome half, and a region is still one world tile with no biome to look up.

**The consequence for the re-roll, stated plainly.** T3.1 already recorded that a
shipped world does not reach the re-roll. It is now stronger than that: **every
remaining reject reason is the loaded packs' rather than the seed's**, so a Reject
is always refused and the loop runs exactly one attempt. The discard, the
rejected-nanosecond accounting and the derived per-attempt stream are built,
handled and unreachable — the same posture `NO_CONTROLLABLE_ENTITY` has as a reason
nothing raises. None of it is deleted; it is what a seed-decided reason plugs into,
and a site-type table with terrain preferences is still the thing that would give
it one.

### 3.1 There is a ruler from day one, and it bypasses the position latch — **built (T3.1, T3.2)**

A real named figure holding the law-making office at link strength 100,
registered as a civ actor, cull-immune, profession reset.

**Unconditional.** Civ placement contains zero reads of the position population
requirement — the latch Entries 9b and 9c resolved governs *later* offices only.
So a civilization is never headless, and the bootstrapping problem that would
otherwise exist does not.

The incumbent is chosen by scanning the position roster **backwards**, so which
law-making position fills is registry order rather than precedence. Copied, and
**the note is at the registry** — `CivTemplate.positions`, which is the registry
in the only sense that exists here, since an office is an id a roster names and
no other table of positions is the authority instead. Otherwise a reordering that
looks cosmetic changes who rules.

Cull-immunity is structural rather than a flag: the ruler is minted at world
scale and never enters a region's scratch buffer, so §7.4's notability cut has no
path to them. The profession reset is `UNEXPLAINED` — nobody claimed a role — and
the civ-actor registration is a standing on the actor roster from year 1.

### 3.1a How old he is — **DF's rule, corrected (T4.1b)**

```
age at seating = social adulthood + uniform(0, (shortest lifespan - social adulthood) / 3)
```

A floor at the age the office opens at, and a span reaching only a third of the
way from there to the bottom of his people's death band (§A7.4). Dwarves are
seated at 36–74 and rule for about a century, elves at 68–145 and rule for
longer, goblins at 4–9 and rule for eleven to sixteen years.

**What the shape buys is that an over-age founding ruler is unrepresentable.** Our
first draw ran uniformly across the whole adult range up to the *longest* lifespan,
so a dwarf could be seated at 168 against a deadline drawn from 150–170 — minted
already past the year age alone would have killed him, and therefore dead in the
first year anything asked. The ceiling here is strictly below the bottom of the
band, so no draw outlives its own deadline and no guard is needed to say so. A
pack declaring adulthood at or past the bottom of its own band has said its people
can die before growing up; the draw degenerates to the floor and the pack keeps
what it asked for.

**The birth year and the death deadline come out of one read of one band**, which
is DF's coupling. It stays a coupling and not a stored pair: the deadline is still
derived from the figure's identity at every read and written down nowhere (§A7.2),
so what the two share is the band, not a rolled number.

**A draw and not a constant**, because their ages are the first thing succession
will run against. A people that declares no lifespan has no band to take a third
of and is seated at adulthood exactly — an invented span would be an invented
lifespan for a people that has none, and the constant costs nothing there because
age never kills them and their relative ages therefore decide nothing.

### 3.2 Offices exist; incumbents do not — **the store built with T3.2**

The derived-entity copy carries the position roster and never the assignments.
Every seat starts vacant except the one seated in 3.1.

`Incumbency` is that assignment store, and **a vacancy is the absence of a
record** rather than a record holding nobody: an office with no incumbent is not
a fact worth a row on an always-resident structure, and one row per office per
civilization would be the storage of nothing. It also means a history written
before the store existed reads as a world whose offices are all vacant — which is
what it was — so the field is an absent list rather than a save version. One
office held by two people in one year is refused where the record is built, on
the same terms as two rulers at once (§A8.3).

This closes a loop with Entry 9d: the `possible_claimable` work-list that
actually drains is what fills them. Offices-without-incumbents at creation and a
claim work-list at runtime are two halves of one mechanism.

---

## 4. Territory — **built (T3.3 stamp, T3.4 frontier, F2.7 the pair), stamped at the site**

Much smaller than Entry 7 implied. **Entry 7's "independent of settlement" is
falsified** — the claim is computed purely from where sites are.

Three stores, and they are not three radii of one thing:

| Store | Holds | Maintained? |
|---|---|---|
| Areas | Coarse block coords — an index into a full-map influence bitmap | Append-only, no erase |
| Territory | Coarse block coords — an index into a full-map ownership bitmap | Append-only, no erase |
| Frontier | World-tile coords, **derived**: claimed tiles with an unclaimed neighbour | Re-tested yearly, erased when no longer on an edge |

The mechanism, entire:

- **Per-site stamping at a fixed radius.** DF uses 16 world tiles, hardcoded, at
  all seventeen call sites. Every stamp is preceded by a history event carrying
  the site id (F2.8, and the order is the event's constraint rather than the
  stamp's: it reads the link list the founding wrote two steps earlier).
- **No diffusion, no contest, no border pressure.** No such step exists anywhere
  in the binary.
- **One yearly pass** re-tests stored frontier tiles and drops those no longer on
  an edge.

That is the whole system. Do not design around growth, pressure, or contested
borders — there are none to model.

Our radius is a **measurement**, not a port: DF's 16 is in world tiles and ours
would be in regions.

**The per-site stamp is two calls and they are different shapes (F2.7, §59.11).**
`influence_disc` takes the radius; `territory_tile` takes the position and stamps
the one tile under it. So *influence is reach* and *territory is ground held*, and
the row above that reads as though both were "coarse block coords at one radius"
is the earlier, coarser reading. What this build shipped as `Territory` from T3.3
onward was always the disc; the tile is what F2.7 added, and adding it is what
makes the second index a store rather than a copy (4.3).

**Both are stamped by the caller, immediately after the site exists** — never by
the allocator, whose 12-call census contains neither (§59.4, §59.11). The live
caller is still `CivFounder` at the seat, because a stamp needs a site only as a
**position** (4.1) and this build founds no site a civilization owns.

### 4.1 Not blocked on the missing site, and the reason is not the seat's availability

T3.1b established that a civilization holds no site at year 1, which put §5 out of
reach. **It does not put this out of reach, and the difference is what the missing
site would have been used for.** A site government takes a site as its **object**:
it governs one, its mint is atomic with founding one, its offices are conditional
on that one's type, and §5.1's snapshot is taken at the moment it is founded. A
stamp takes a site as a **position**: somewhere to be centred, and nothing else.
A civilization has such a position from year 1, exclusively and for keeps, and it
is its seat. So §5's refusal of a substitute site does not carry over here — it
turned on a proxy dropping the part that makes the mechanic worth having, and a
coarser coordinate for a centre drops resolution rather than the mechanic.

**This is a substitution and it is stated as one.** The unit changes from a site
position to a civilized region, and two things follow:

- **The radius is a count of regions around a seat**, which is a different
  quantity from the one this section called an unmeasured measurement, and it has
  now been measured against that different quantity (4.2).
- **The frontier (T3.4) inherits the change**: it derives from claimed *regions*
  with an unclaimed neighbouring region, and what is left of its yearly
  maintenance is a smaller question than it was (4.3).

**What is lost, said plainly.** Resolution, and multiplicity — one stamp per
civilization rather than one per site, for as long as a civilization has one
place. Neither is a step of the mechanism. The other sixteen call sites arrive
with the pass that founds civ-owned sites, and they arrive as more calls to the
same stamp, not as a different system.

**What must not be read into it.** Entry 7's decoupled claim layer stays
falsified: the claim is computed purely from where the civilization is, exactly as
DF's is. And a claim is not an assertion about the settlements standing inside it
— those are drawn from the global race table and descend from nobody (3.0a).
A claimed region is a region a civilization claims, and that is all.

### 4.2 The radius, measured — **6 regions**

The quantity that ports is neither DF's 16 nor its units: it is **how much of its
world a founding civilization's claim covers**, as a civilization's claim over the
map area per civilization. Above 1.00 means the world's claims overlap, which in
DF they very freely do.

DF's ladder, at a 33x33-tile stamp and the count its own formula gives (§2.1):

| Size | Tiles | Civs | Ratio |
|---|---|---|---|
| pocket | 289 | 5 | 18.84 |
| smaller | 1,089 | 5 | 5.00 |
| **small** | **4,225** | **10** | **2.58** |
| medium | 16,641 | 40 | 2.62 |
| large | 66,049 | 40 | 0.66 |

**The two ladders do not have the same shape, so the match is at one point.** DF
spans 228x in map area against 8x in count; ours spans 27x in civilized regions
against a band of 3 to 9. One radius cannot match both ends of the menu, and
fitting a curve to that would be fitting a coincidence. **The judgement, stated
because it is not a measurement:** the ladders are matched at their middles — the
middle rung of our menu claims the share of its world that the middle size of DF's
does. Both are medians of their own ladder rather than rungs picked for the
answer they give.

Our middle rung is medium/normal, at 619 civilized regions and 9 civilizations.
What each radius puts there, before the extent clips it:

| Radius | Regions claimed | Ratio | Of DF's |
|---|---|---|---|
| 4 | 81 | 1.18 | 0.46x |
| 5 | 121 | 1.76 | 0.68x |
| **6** | **169** | **2.46** | **0.95x** |
| 7 | 225 | 3.27 | 1.27x |
| 8 | 289 | 4.20 | 1.63x |

**6 wins outright** — 0.95x against 0.68x and 1.27x either side — so unlike §2.1a's
cap there is no interval to choose the middle of. Six regions is 6,656 blocks
across at the shipped region size.

**The number is derived and not written down.** `TerritoryRadiusTest` recomputes it
from the checked-in civilization census on every build and fails when the census
stops picking it, so a re-census that moves our ladder moves the radius with it.

**And what a founded world actually claims is lower, because the extent clips it.**
Measured over the nine shapes at four seeds (`TerritoryRadiusCensusTest`), the
middle rung stamps 1.29 rather than 2.46, and the share of the civilized world
claimed by somebody runs 90% at small/sparse, 69% at medium/normal and 42% at
large/crowded. The gap is our extent, which is a thinned, irregular blob rather
than DF's filled square: a seat anywhere near the frontier loses half its claim to
regions that are not civilized. The derivation deliberately reads the unclipped
number — DF's side of the comparison is unclipped too, and a radius read off the
clipped one would move when a seat did.

### 4.3 What is not built, each with the reason

- ~~**The influence index (`areas`).**~~ **Built at F2.7, on the condition this
  bullet named.** The argument for holding it was that one stamp per civilization
  at one radius makes the two bitmaps byte-identical forever, so a test of the
  second could only assert that it equals the first — and it becomes a store the
  moment something writes one without the other. §59.11's disc-and-tile pair does
  exactly that: the disc reaches 6 regions, the tile is the one region the site
  stands in. The store landed the way the bullet predicted it would — additively,
  with old saves reading as a world that holds no ground, which is what they are.
- ~~**The founding event.**~~ **The mint landed at F2.8; the ledger did not, and the
  two were separable after all.** §4 has every stamp preceded by a history event
  carrying the site id, and `CreatedSite` is that event: builder, holder, site,
  minted after the links and before the stamps. What the earlier reading conflated
  is a *record* with a *store* — a mint that returns an `Event` costs no disk
  layout, no `dataVersion` and no migration path, and it is the thing the ordering
  argument is actually about. `EventLog` is still a read seam, every shipped scope
  still answers `none()`, and the store lands behind it without this mint moving.
  **The event's owner is `SiteLinks.holders(site)` evaluated at the mint** — §59.11's
  own payload, and the third instance of the derived-predicate posture (§59.10, §12).
- **The yearly frontier pass (T3.4).** DF re-tests stored frontier tiles because
  its claims grow as sites are founded. Nothing in this build grows a claim: one
  stamp per civilization, at founding, never added to. A yearly pass over every
  civilized region of every world, forever, to re-derive a set that cannot have
  changed, would be the cost of the mechanism without the mechanism. See 4.4.

### 4.4 The frontier — **built (T3.4), derived, and there is no store**

4.3 asked whether it is a store at all, and the answer is no. **DF's third store
and its yearly pass are one thing with one cause: claims that grow.** Seventeen
stamp sites, a new one every time a civilization founds a site, so the frontier
changes under DF and a full-map bitmap is too expensive to re-derive on demand —
hence a stored set, and hence a pass to erase what stopped being on an edge.
Nothing in this build grows a claim: one stamp per civilization, at founding, into
an append-only record whose union has no counterpart. A yearly pass over a set
that cannot change is maintenance of nothing, and the store it would maintain is
the one thing DF needed that we do not (§1.2: derive rather than store).

So what ships is the question, computed when asked: **a claimed region with a
neighbouring region the same civilization does not claim.** A walk over a few
hundred coordinates.

- **Uncivilized is unclaimed**, so a claim clipped by the edge of the civilized
  world is on the frontier along the whole clip. Out there is ordinary Minecraft,
  which is as unclaimed as ground gets.
- **The edge is a claim's own, not the world's.** Claims overlap and nothing
  resolves the overlap, so a neighbour claimed by somebody else is still ground you
  do not hold: one region is interior to one claim and frontier to another, and
  both readings are correct. A world-level frontier would need a rule for whose
  edge it is; nothing asks that yet and it is not answered.
- **Neighbouring is all eight around**, distance 1 under the same metric the radius
  is measured in. A claim is a square under that metric, so its frontier is the
  square's outer ring — and where the extent has thinned it into a blob, a region
  attached to the rest only cornerwise is on the edge.

**Measured at T5.1, and it is not a ring.** The founding census stamps every claim
on the ladder and counts the edge of each. On the three **sparse** rungs
essentially every claimed region is on its own frontier — 100%, 100% and 99.8% of
claimed rows — and on the normal rungs 91–93%, falling to 63–67% on the crowded
ones. An unclipped claim of radius 6 is 169 regions with a 48-region ring, or 28%
edge; a real one is 47–123 regions of which nearly all are edge on a thin world.
**The frontier is what is left of a claim after the extent has eaten it, not the
outside of a square** — which is the same fact §4.2 records from the other side,
and it is why a stored frontier would have been storing almost the whole claim.

**What would build the store is what would grow a claim**, and that is the pass
that founds civ-owned sites — the same absence that holds §5. (The other half of
this sentence has been discharged: the influence index is no longer a copy of the
ownership index, because F2.7 gave the two different shapes rather than waiting
for a second stamp site to give them different contents.)

**The frontier is asked of the disc, and that is a divergence rather than a
transcription (F2.7).** DF runs its 3x3 edge test in the same breath as the
territory tile. At our resolution the ownership index is one region per
settlement, so every member of it borders on ground the civilization does not
hold and its frontier is itself — a question with no content. The disc is the
index with an interior, and the measurement above was taken over it. The maintenance arrives with
the growth it exists to service, and the definition above is what it would
maintain.

---

## 5. Site governments — **built (F2.6 the mint, F1.2 the door)**

**The door landed at F1.2 and the substitute-site argument was never spent.** The
mint takes a real site's type or it takes nothing, and it now takes a real one:
the year-1 pass secures a `Site`, derives its government from the civilization,
and stamps the residence link that makes that government the site's owner. Nothing
was built against a proxy — a seat standing in for a site, or the nearest
settlement in the seat's region — which is what the hold below was protecting, and
the reason it was worth holding is exactly what shipped: a government is seated
where a civilization actually founded something.

**What is still ungoverned, and it is most of the world.** The region tier's
settlements — everything `RegionSites` founds — have no owner and no type, so the
census ratio below is about one governed settlement per civilization against tens
of thousands of ungoverned ones. That gap is the region tier's and closes with the
pass that gives its settlements owners, not with this door.

**Censused at T5.1 against a world with none, and the zero is now stale.** The
founding census reported **0 minted, all 35,724 settlements ungoverned** at nine
shapes and four seeds each, and it was structural rather than a sample —
`CivFounder.Founding` carried a civilization, a ruler, a reign, an office and a
claim and no sixth thing. It carries a site and a government now, so the minted
column moves to one per civilization at the next regeneration. The number to watch
is unchanged and is the ratio.

A site government is a **separate entity derived from the civilization**, not a
field on the site.

- **Minted atomically with founding** — found site, mint government, mint event,
  in one block.
- **Not every site gets one.** Ten site-creating paths cannot mint one at all; the
  raws `default_site_type` path is governed, the seventeen hardcoded site types
  (camp, monument, lair, shrine, cave…) are not.
- **Conquest mints a fresh government rather than transferring the existing one.**
  Governments therefore accumulate; count is not a function of site count in
  either direction.
- **A government seated at a fortress inherits no offices at all** — a conditional
  arm in the copy, worth reproducing rather than smoothing.

### 5.1 Derivation is a one-shot snapshot — **built (F2.6)**

The copy has **no back-reference**: the parent is a parameter, used and
discarded. What an entity inherited is unrecoverable from the entity afterwards.
A separate parent link exists and is written by some callers; whether we write it
is open (O3).

**Copied:** template pointer (shared, not deep-copied), race, **exactly three flag
bits**, performed forms, ethics, values, scholar flag, permitted skills.

Flag inheritance is **opt-in per bit**: the snapshot masks down to three bits and
drops the rest, then a separate block re-adds specific ones — the dead bit among
them — as independent tests. Two steps, not one wider mask.

**Copied conditionally:** deities and worship are copied *unless* the child is a
Religion — a religion does **not** inherit its parent civ's gods. Positions are
deep-copied only for site governments not seated at a fortress.

**Not copied:** belief systems (inherits the gods, not the theology), the entire
resources block, position assignments, law, diplomacy, honors, artifact claims,
site links, entity links, id, name.

> A derived entity begins as its parent's worldview, never its estate.

**What F2.6 found when it transcribed this.** Most of the copy list is the template pointer on our
tree — ethics, the roster, the value declarations and the evil flag all live on the shared block, so
copying the pointer copies them and a second ethics block would be the divergence `CivTemplate`
exists to prevent. Performed forms, the scholar flag, permitted skills, deities and worship have no
counterpart here at all. **Values are the one item genuinely stored**, and the only one that could
have gone wrong invisibly: a civilization's block is a function of its *own* id (§S3.1.2), so a
government deriving one from its own id would roll a fresh character and produce a complete,
plausible profile that was nobody's inheritance. **The flag bits have nothing to propagate** — we
have no per-entity flag word — so the two-step shape is recorded rather than built, and it is what
goes here if an entity ever gains a flag of its own.

---

## 6. Death

### 6.1 The predicate — **built (T4.1)**

Once a year, over the civ list:

```
dissolve iff  no roster figure is alive
        and   every owned population counts zero
```

No defeat term, no timer, no roll. **Stateless and recomputable** — a civ can be
re-evaluated from its own stored aggregates at any time, with no requirement that
anything notified it. That property is why this transfers cleanly to
region-on-demand, and it should be preserved rather than optimised into an
event-driven update.

The rule is `Dissolution`, a pure function; the pass is `DissolutionStage`, which
walks the year's civ list at the close. They are separate so the rule stays
something anybody can recompute and the pass stays the thing that runs once a year.

**Measured across the whole ladder at T5.1, and T4.1b's finding is not a property
of one shape.** The founding census runs the world tier's three hundred years on
every rung: **every civilization founded dissolves — 256 of 256, at nine shapes
and four seeds each.** T4.1b measured one world at 500 years and found all 72
gone by year 241; this says the same thing about every shape the menu offers and
inside the shipped 300-year dial. Nothing here is a defect: no tier can fill the
vacancy a dead king leaves, which is §5's blocker, and the number closes when §5
does.

**The roster is what the civilization's record names** — its rulers and its
office-holders — and it takes no year, for the reason the line of succession does
not: a king who acceded in 25 and lives in 300 keeps his civilization standing in
300, and membership keeps its dead. It is derived from the always-resident history
rather than swept out of the figure ledger, because *its own stored aggregates* is
the property that has to survive, and a sweep of everybody in the world is the
shape §A7 rules out. Today it is also complete — the one figure whose
`primaryEntity` names a civ is the ruler it was founded with — and a test asserts
the two sets agree, so the pass that first enrols a member without seating them
fails on its own commit.

**Alive means positively alive.** Liveness is read by id, and anybody the asking
scope cannot resolve reads as *not dead*. That polarity is what lets one predicate
serve both tiers: a scope holding a fraction of a world can never conclude that a
civilization ran out of people it could not see, so the error is always towards a
civilization standing — the only direction a one-way latch (§6.2) may err in.

**Where liveness comes from at the world tier is the ledger.** The world steps no
people and has no book; it holds every record, and resolving one is a map probe
that never loads a region (§S2.3, §S6.2). A civ's roster is a handful of ids on an
always-resident record and each is one more probe, which is the whole cost of the
year's sweep.

**An empty roster dissolves**, vacuously, and that closes §9's settle-by: a
same-year founding and death is reachable *exactly* when a civilization is recorded
with no ruler, and the seated ruler is what prevents it on the real founding path —
not a guard, and not a special case in the predicate.

**The fall is dated to the year after.** A span ends exclusively, so a civilization
dissolved in the pass for year *Y* falls at *Y+1*: the last year it stood is *Y*,
the year it was on the list and was stepped. The fall also closes the open reign
and every open tenure, because a tenure outliving its civilization is exactly the
state §6.1a's gate stops reporting and the validator refuses. **An open war is not
closed and is left to fail** — nothing declares one yet, and a war whose belligerent
has dissolved is an answer the war system owes rather than one this pass should
invent.

### 6.1a Dead gates the simulation, everywhere — **audited and gated (T3.7)**

Not a label. The flag is read at 62 sites across 43 functions with uniform
polarity — **dead means the work is skipped**, either by returning at the function
head or by continuing the loop. It gates worldgen stages 8, 9, 10 and 12, the
global entity sweep, the birth and marriage scheduler, intrigue, gang formation,
conversation, and site realization.

For us most of this is free, because a tombstoned civ leaves the live collection
and iterating passes skip it without a gate. The sites that still need one are
those resolving an entity **by id**, since an id resolves across dissolution. Assert
the free case rather than assuming it.

**The audit found fourteen sites**, and the count is part of the result: this is
one entity kind, no site governments (§5, blocked at T3.1b) and none of DF's eight
live clocks, so a number in the sixties would have meant the wrong tree was
audited. In three parts:

- **Four iterate and need no gate** — `CivListProducer.produce` (the build, which is
  the year filter every pass below it inherits), `ActorStepStage.drift` (the step),
  `ValidateStage.checkCivilizations` (the close), and the declared-empty `per_civ`
  economy-sweep slot, which steps nothing.
- **Five resolve by id in a year and carry the gate** — `WorldHistory.rulerOf`,
  `.holderOf`, `.officesOf` and `.atWar` return at the head; `.officesHeldBy`
  continues the loop. Both of DF's arms, in DF's polarity.
- **Five resolve by id and are deliberately ungated**, each for a reason that would
  make a gate a defect — `WorldHistory.civilization` is the tombstone read itself
  (§6.3); `.lineOf` is a line rather than a point in time; `ValidateStage`'s span
  checks must see fallen civs or they stop checking the spans that ended;
  `CivEntityValues` derives a block that is a function of the id alone (§1.2); and
  `/dwarfcraft region` names a claimant from its record, which is the readability
  the tombstone exists to keep.

**The flag does not survive the port; the span replaces it.** `stoodIn(civ, year)`
is the gate, and it is a question about a year where DF's flag is a question about
now — the same substitution §A8.1 makes everywhere else. A region catching up at
year 40 and global history at 300 therefore disagree about exactly the
civilizations that fell in between, which a flag could not express.

**One hole was found and closed.** Reigns were checked for containment inside their
civilization's span; offices, which arrived at T3.2, were not. Left open, a tenure
running past the fall is state the new gate silently stops reporting — and from
outside, an absence of work and a loss of state look identical. `ValidateStage` now
refuses the year, which is what makes the gate's silence provably the first.

**Nothing can be dead yet**, so every assertion is against a hand-built fixture:
Phase 4 builds dissolution, and this is the guard written before the thing it
guards. **The first real dissolved civilization is owed at T4.1** and is not
discharged here.

The stores keyed by `CivId` — `Territory`, `Frontier`, `CultureBook`,
`ArtifactLedger`'s claims — were audited and are not sites. They hold no dated
question, and a fallen civ's claim is the same historical fact after the fall as
before it, which is the append-only posture §4 already commits to.

### 6.1b The writer that was missing — **built (T4.1b)**

T4.1 ended by naming what stood between the predicate and a world that buries its
own: nothing in the shipped tree could kill a founding ruler. It was one symptom
of three missing pieces, and all three landed together.

**The ledger's fifth door.** A region's people die as drafts and are installed
already dead, so every death the ledger had ever seen arrived through a mint; a
world figure never passes through a draft, so there was no write path onto a record
that already existed. `FigureLedger.record(Death)` is that path — a capability token
in the pattern of the four mint doors, buildable only by a figure book, which keeps
`FigureBook.recordDeath` the only writer of a death anywhere. It hands nothing back,
so obtaining a `Figure` remains the mint's alone.

**Its idempotence answer is its own, and had to be.** The mint doors are idempotent;
the draft book refuses a second death outright. Neither carries over unchanged,
because an interrupted founding re-mints its rulers over themselves and a re-run
year is a legitimate way to reach the same death twice. So: **the same death is
free, a different one throws.** Agreement is safe rather than lenient — the year is
derived from the figure's identity and never rolled, so a re-run cannot produce a
different one, and two answers that agree are one computation run twice.

**The world tier's book.** `LedgerBook` is a `FigureBook` over named membership
resolved against the always-resident ledger. The membership is the civilizations'
rosters — the same set this predicate already reads, so the year's aging and the
year's dissolution walk the same handful of ids. **It is never a sweep of the
ledger**: that holds every committed region figure, is the cost §A7 exists to rule
out, and would decide the dead of regions nobody loaded. Nor could it be filtered by
inspection — a `FigureId` is a hash, and the world-minted derivation differs only in
its preimage.

**And the aging stage did not change.** It reads a book, a race table and a roster,
and cannot tell which tier supplied them (§A1). What was missing was never a pass;
it was three accessors and a writer.

### 6.1c What a five-hundred-year world holds at the end — **zero, and that is correct**

Measured over eight worlds, nine civilizations each: **every civilization falls,
and the last one is gone by year 241.** Dwarf rulers reign 82–131 years, elves
159–239, goblins 12–19; the world stands empty for the remaining two-thirds of its
pre-history.

That is the honest output of a world without site populations, not a defect. Every
founding ruler now dies of age inside the pre-history, and no tier can fill the
vacancy he leaves: DF promotes from the appointing entity's roster, then from the
civilization's own, and failing both converts a population count into a person — all
three are empty here for one reason, that no civilization owns a site with people in
it. **That is §5's blocker, already the next entry, and not a family of unbuilt
systems.**

It is written down here, and asserted by a test, so that nobody opens an empty world
later and spends a day deciding the simulation is broken. The test fails if a
civilization *survives* — which would mean something filled a vacancy, and nothing
in this build can.

### 6.2 Dead is a one-way latch, and it is inherited — **latch built (T4.2); inherited blocked on §5**

Six set sites, zero clear sites. Same posture as cull-immunity and artifact
status.

**The latch is on the writer, and it is a refusal rather than an argument about
callers.** `WorldHistory.with(Civilization)` refuses a span that reopens, a fall
that moves and a founding year that moves; the one legal revision is an open span
gaining its end, which is DF's set site. It was reachable before that: the write
replaced by id, so a record with an open span over a closed one resurrected a
civilization, and nothing downstream would have said so — `ValidateStage` asks
whether a civ on the year's list stood in that year, and a reign or tenure inside a
*widened* span is still contained by it. **The prior safety was that no shipped
caller could write one** (the only writer of an open span is `CivFounder`, and
`CivFounding.found` takes its first ordinal from the count of records already held,
so a re-run mints fresh ids) — which is a property of the call graph and not of the
record, the same shape as §6.1's half-written founding, and it costs one comparison
to stop being one. `DeadIsAOneWayLatchTest` asserts both halves of the parity claim,
the second reflectively: `fallen` is the only method that produces another record,
so a `refounded()` added later fails on the commit that adds it.

**The inherited half has no subject, and it is blocked rather than done.** Nothing
in the tree derives an entity from another — no religion, no site government (§5,
out of reach at T3.1b), no split path — so "an entity split from a dead parent is
born dead" has nothing to be true of and nowhere to hold the propagation. It is
carried to §5 rather than closed with the latch: two things in one task, one built
and one with no subject, closed together is how a real blocker disappears into a
green checkmark.

**An entity split from a dead parent is born dead**, permanently — creation-time
propagation, not dissolution. A real mechanic; reproduce it. Direction is
**confirmed**, not inferred: five propagation reads with source and destination
registers distinct.

A second creation-inherited bit rides alongside in every one of those blocks and is
unidentified (O4). Do not model the lifecycle as a single flag until it is.

### 6.3 We tombstone; DF never frees — **satisfied by the closed span (T4.3)**

DF's teardown path exists and is unreachable — the destructor's only caller has
no callers itself. A dissolved civ stays in the registry forever, flagged, ids
still resolvable, paying twice: the live record and a permanent event.

**This does not transfer.** DF affords it because a world is bounded (~10,911
figures, 66 MB). Ours is not. Tombstone the record: ids stay resolvable, the
struct goes. This is the pattern Entry 2c validated against a concrete failure
DF has and we do not want, now applied at entity scale.

**But the two choices are coupled, and this was not visible when 6.3 was first
written.** DF's never-free posture is exactly what makes a one-instruction flag
test the right gate: the record is always resident, so 62 consumers each pay a test
rather than the engine paying for referential repair. Dropping the posture drops
that affordance. **The tombstone must therefore be resolvable and must answer
"dead" — not merely be absent.** A tombstone that reads as a missing entity
converts 62 uniform skip sites into 62 error paths, which is a worse trade than the
memory we saved.

**And that requirement is already met, which is the whole of what this section
owes.** T4.1's fall closes the span and leaves the record: `WorldHistory
.civilization` resolves the id (deliberately ungated — §6.1a audits it as the
tombstone read itself), `stoodIn` answers false after the fall and true before it,
and the name, seat and template are still readable. **The closed span is the
tombstone.**

**There is no stripper owed here, and the reason corrects §8.** The record is an id,
a template id, a race id, a name, a seat and a span; values are derived (§1.2) and
the template is shared by reference, so there is no struct to free — and the count
is bounded, because founding runs once at world creation against the dial. **DF's
never-free posture would have been fine at civ scale.** The unbounded-growth
argument belongs to figures and to the live-clock kinds (§8's last row), not here;
§8's tombstone row is narrowed rather than struck. One consequence, so it is not
carried as a phantom prerequisite: `TombstoneLedgerScaleTest` guards a million
figure stubs and nine civilizations never reach that regime — its flakiness is a
figure-ledger problem, still worth fixing and **not blocking anything in §6**.

### 6.4 Derive the dissolution event from the flag — **blocked on the event ledger (T4.4)**

DF maintains the dead flag and the dissolution event **separately**, so legends
and game logic read two records of one fact and can disagree. Do not copy this.
Derive one from the other.

**Blocked, and for the reason §4's founding event is:** `EventLog` is a read seam
with no producer behind it, every shipped scope answers `none()`, and `Event`
carries no codec and no store. Nothing to derive, and nowhere to put it.

**The instruction above is also stale in a way that matters, and the correction is
what should survive to whoever builds the ledger.** There is no flag to derive
*from*: the state is the span. So the shape is that dissolution **emits the event at
the single site that closes the span** (`DissolutionStage.dissolve`), or the event is
**projected from the span** and not stored twice. Writing "derive the event from the
flag" into a world with no flag is how DF's two-records-of-one-fact defect walks back
in through the front door.

---

## 7. The three-race world

We have dwarf, elf and goblin. Vanilla has five.

**There is no civilization tier, and none should be built.** The discriminator has
one value for Civilization. Goblins are drawn from the same pool, spend from the
same budget, take the same mint, and get the same ruler at strength 100. What
makes them primitive is **entirely raws data on the template** — a different
default site type, a permissive ethics block, a different position roster, the
evil flag. Same code path, different data. A tier field would be an original
design decision where DF has a mechanic.

Consequences of the two missing races, to be accepted knowingly:

- **No humans means no Towns**, and Entry 34 established that hamlet / village /
  city / metropolis are flavour text on one market boolean over the Town category
  alone. **The settlement-size texture is a human mechanic.** With three races the
  world has mountain halls, forest retreats and dark fortresses, and no hamlets.
- **No Towns means no bandit targets** — Entry 10b found banditry's filter is
  Town-only. Two systems go quiet from one absent race.
- **No kobolds means the utterance naming arm has no user.** The registry needs
  the translation token; it does not need the utterance arm. No fields, no stubs.

The evil flag ships now as **data with no consumer** — it is what the held
underworld-breach mechanic will read.

---

## 8. Divergences from DF

Each needs an untranslatability argument or gets reworked.

| Divergence | Argument |
|---|---|
| ~~**A seat instead of a founding site**~~ | **Retired at F1.2 — the row became a statement about scheduling, exactly as it predicted.** The constraint behind it is real and unchanged: a region is the unit of realisation and eviction (§S1, §S4.2), its generation runs on lockless parallel workers reading only what was fixed before they started (§S4.1, §S4.5), so site-*scale content* is region-owned. What the row got wrong is that this made a site *record* unavailable at year 1. It does not — a `Site` is world-tier data with a `RegionPos`, and the year-1 pass allocates one before it mints the civilization. The seat survives as what it always read as: the region the civilization began in. |
| **A settlement's ground is not read at founding** | What replaces the row above, and it is narrower. `FoundingTile` asks the position and whether the tile is mountainous; there is no terrain query anywhere in this tree, and DF's tile selector reads a heightmap sample and a river-presence query over a tile and its sixteen neighbours (§59.2, §59.3) against per-template biome arrays, which F1.4 has since authored and which still have no terrain to be read against. So every year-1 tile is handed in as non-mountainous and a dwarven hall stands beside a mountain rather than inside one. **Not untranslatable** — a heightmap sample is a density-function query and translates fine — so this is a bill rather than an argument, and it is one line at one call site when the selector lands. |
| **A territory stamp in regions** | ~~The same constraint as the row above.~~ The site half of this is spent: F1.2 gives the stamp a real site to centre on, and it reads the position off the `Site` rather than off the seat. What survives is the *unit*: the radius is a measurement rather than a port, because 16 world tiles and 16 regions are not the same distance, and it was taken against our own ladder (4.2). **Sound**: one stamp per civilization is what a world with one civ-founded site each has, and the other sixteen call sites arrive as more calls to the same stamp. |
| **Crowding replaces exclusivity — and no reason is re-rollable** | Not a divergence; the *removal* of one, recorded so it is not re-derived. The seat pool used to be exclusive, which is ours and not DF's, and that exclusivity was the only thing making `NO_PLACEMENT_LOCATIONS` raisable. DF quarters a crowded region's score per resident instead (§59.1), so the reason was deleted with the mechanism it named. **Consequence, stated rather than discovered later:** every remaining reject reason is the loaded packs' rather than the seed's, so a Reject is always refused and the re-roll loop runs exactly one attempt. It is built, handled and unreachable — the posture `NO_CONTROLLABLE_ENTITY` already has — and it becomes live again the moment placement gains an eligibility test a different draw could pass. |
| **Tombstone instead of never-free** | DF's worlds are bounded and end; a save does not. Unbounded retention is unbounded growth. Sound — **but narrowed at T4.3, because it was false at the one scale it was being applied to.** A civ roster is founded once and capped by the dial, so our civilization count is bounded exactly as DF's is and never-free would have been fine for it; what §6.3 actually needs is only that a dissolved record stay resolvable and answer dead, which the closed span already does. The unbounded argument holds for figures and for the live-clock kinds (last row) and is kept there. |
| **Cultural identity tier** | DF mints it in a finalizing phase *after all history*, from an entity immutable since mint — a terminal snapshot that exists because worldgen ends. Ours never ends, so there is no moment at which it could be taken. Genuinely untranslatable; the tier needs an explicit decision, not a port. Note that DF's "cultural drift" is representable in its schema and **never happens**. |
| **Logging the Ignore short-fall** | Observability, not behaviour. Not a divergence at all — stated so a reader does not record one. |
| **Derived world re-roll on reject** | DF regenerates from a fresh world; a Minecraft seed is a promise. Deriving attempt *N* from `(worldSeed, attemptIndex)` preserves the mechanic and the promise. Sound. |
| **Deriving the dissolution event from the flag** | DF's split lets two records of one fact disagree. Same defect class as stale cross-file assertions. Sound. |
| **A bound on live-clock minting** | Out of scope here, but flagged: eight entity kinds mint per living figure per year with nothing ever removed. DF affords it for the same reason it affords the unbounded live composition roll. **One mechanism for all of them**, not three separately-invented gates. |

---

## 9. Open questions

One still open, and it does not change the shape above.

| Id | Question | What it decides |
|---|---|---|
| ~~**O1**~~ | ~~Does anything read the dead flag besides the idempotency check?~~ **ANSWERED: read at 62 sites across 43 functions, uniform polarity, dead means skip.** Extinction is mechanism. The prior "only one read" claim was made with a census net that covered write forms only and could not have found reads — coverage narrower than its apparent scope, again. | Closed. Section 6 is mechanism. |
| ~~**O4**~~ | ~~Bit 26 rides with the dead bit — what is it?~~ **ANSWERED: a might-have optimisation hint, not a lifecycle state.** Co-occurrence was the inheritance mask, not shared meaning. Not built — it gates curse-checking during muster and we have neither. | Closed. No collapse risk. |
| ~~**O5**~~ | ~~Other creation-time ethic overrides?~~ **ANSWERED: seven non-canonical writers, all at `KILL_NEUTRAL`/`KILL_ENEMY`.** One is inside civ placement, on a site government, after the raws copy. Two are live-play runtime toggles on a personality-facet threshold. No writer targets a Civilization. | Ethics need a sparse per-entity override; §1's "never on the entity" was wrong for derived entities. |
| ~~**O6**~~ | ~~Which site government gets the militant override?~~ **ANSWERED: a guardian government that takes over a site it did not found, drawn from a template pool no vanilla entity declares and no generator fills.** Unconditional on its path, but the path is unreachable. | Closed. Founding governments are not militant; the override is not built, and neither is the entity-level override field. |
| ~~**O2**~~ | ~~Does anything write entity values after mint?~~ **ANSWERED: no writer targets a Civilization, and there is no runtime writer at all.** The two kinds that overwrite values are both out of scope for this entry. | Closed. Values derive from the id and the civ record stores no value block (1.2). |
| **O3** | At the underworld breach, which entity holds the parent link — parent's or child's? | Edge direction. The only place the parent edge is seen being written. |

One smaller settle-by carried from research: whether the no-translation-no-utterances template arm behaves as the resolver's miss path implies. ~~Whether a same-year founding-and-death is ever reachable (the seated ruler should prevent it).~~ **ANSWERED at T4.1: reachable, and the seated ruler is what prevents it.** An empty roster satisfies "no roster figure is alive" vacuously, so a civilization recorded without a ruler dissolves in its founding year — which is the correct reading and not a hole to be plugged in the predicate. Every real founding seats one in the block that mints the record (§3.3), so the reachable case is a caller that wrote half a founding.

---

## 10. What this unblocks

- **Deities (Entry 6).** A religion is the same record with a different
  discriminator value; the pointer every deity path needs is a Religion, not a
  Civilization. Both entries were blocked on the shared substrate, not on each
  other. **Correction carried forward:** a religion does not inherit its parent
  civ's gods (5.1) — design Entry 6 accordingly.
- Subject choice, repatriation, artifact claims, the civ-keyed ethics layer, and
  the CIV work-list stages — the five consumers already waiting.
- Site realisation gains a civ to attach to, which in turn unblocks the
  underworld breach and holy relic minting.
- **And what this entry does not unblock, named because it was assumed to:
  §5.** A civ to attach a site to is not the same as a site founded by a civ, and
  §5 needs the second. The dependency is also finer than "site realisation": the
  underworld breach and holy relic minting need something on the ground, and §5
  needs only ownership at the record level. Whether the owning pass rides with
  realisation or lands before it is an open choice, not a settled one.
