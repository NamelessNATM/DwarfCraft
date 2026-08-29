# Founding a civilization

*How a civilization comes into existence: where it settles, who it starts with,
and what records that leaves behind. Changelog entry 59.*

**Status:** research closed. Design decisions D1–D20 taken. Nothing built.

**Research closed:** Q1, Q1a–Q1h, Q2, Q3, Q4, Q5, Q6, Q7, Q8, Q9, Q10, Q11, Q12, Q14, Q15/Q22 (same question, posed twice), Q16, Q17, Q18, Q19, Q20, Q21, Q23, Q24, Q25, Q26, Q27, Q28.
**Research open:** none. Q30 is closed by D20 — our birth quota is replaced rather than read.

One decision is still open and is marked **[OPEN]** where it sits.

---

## Scope

**In:** everything that happens between "this world wants N civilizations" and "a
civilization exists, standing on a site, with a government, a population and a
named founding cohort." Records only.

**Out, named rather than forgotten:**

- **Placing any block.** Site realisation is its own body of work.
- **Mapping DF's 11 site types onto vanilla's village/outpost/stronghold.** The
  changelog says this is its own entry pass and not to improvise inside another
  version. this entry records DF's type and stops.
- **Expansion after year 1.** The expansion entry. Different biome array, different callers,
  no crowding term — established as a separate mechanism by Q1d, not a re-run of
  this one.
- **The cave-adoption arm.** Kobolds and animal people. Held; see Holds.
- **The DarkFortress demon block.** Belongs to whichever entry takes demons.
- **Monuments and the type-8 Fortress birth.** Hardcoded-constant paths, out of
  scope for 59 and 60 both.

---

## The correction that reorders shipped work

**A site is not something a civilization does. It is a precondition for a
civilization existing.**

DF gates at `0xcc5052` on a per-civ "site secured" flag (`0x2812cdd`). The gate's
false branch is `xor %eax,%eax; jmp cbb548` — the **function epilogue**, not a
continue to the loop head. `civs_left_to_place--` and the entity factory call sit
in one basic block *below* the gate. So `civs_left_to_place` does not count sites
founded; it counts **civs minted after a site was secured**.

Our tree almost certainly mints the civ first and places it after. That is the
natural order and it is the wrong one. **This is a rework of Entry 58's founding
order under the design rule, not a note.**

**~~Consequence for failure: a civ that cannot secure a site ends placement for
every civ still in the pre-shuffled pool behind it, and the world is accepted
anyway.~~ Struck — there is no truncation.** I read a return-to-epilogue as
termination; it is a **cooperative yield**. See §15.

---

## The pipeline, mechanism-ordered

### 1. Region selection — integer score, no RNG except the tie-break

Candidate pool is `normal_regions` / `good_regions` / `evil_regions`, chosen by
template flag bits 21/30 (evil) or 31/32 (good). ***Still not split after F2.10,
and the reason has changed from "no input" to "wrong guarantee".*** *F2.2 declined
it because no region carried an alignment; regions carry one now, and the split is
still wrong. DF can split safely because **its generator makes evil regions on
purpose** and can be relied on to produce them; ours names them with a tag over
Minecraft biomes that may simply not occur inside a given world's civilized
extent. A hard split therefore hands an evil template an empty pool in some
worlds and no pool at all in others — the goblins unfoundable for a reason that
is nothing to do with the goblins, which is precisely the failure F1.2 deleted.
A split needs the pool to be **guaranteed** non-empty, not merely usually
non-empty, and worldgen we do not own cannot give that guarantee. The `+100000`
override does the same job — pull the aligned toward their own country — without
it, so it stays the whole of the alignment mechanism.*

```
cap = size − origsavagenum
cap = totalboundnum − savageboundnum      // if region type == 3 MOUNTAINS
cap >>= 2                                  // once per civs_received
cap += 100000                              // if region is good/evil, has received no civ,
                                           //   and the template uses matching animals-or-plants
```

Three things here are mechanics and not tuning:

- **MOUNTAINS is measured by boundary tiles, not area.** Dwarves are pulled to
  mountain *edges*. Adopt. *Adopted in F2.2, and the arm **replaces** the area arm
  rather than adding to it — DF computes the first and overwrites it — so the bulk
  of a massif is worth nothing and only its rim is worth anything. `RegionCharacter`
  holds both counts and the type; **F2.10 says which regions are mountains** — a
  strict majority of a region's habitable survey tiles being highland, off vanilla's
  own `is_mountain` and `is_hill` tags. The rim is counted with a one-tile apron
  sampled outside the region, without which a range that runs to the region edge
  would read as the interior of a massif and score zero.*
- **`cap >>= 2` per resident civ is the entire spreading mechanism.** One resident
  civ quarters a region's attractiveness; two sixteenths it. Cheaper than any
  exclusion radius and produces the same texture. *Adopted in F1.2, and it
  replaced an exclusive seat pool that was ours rather than DF's — which took
  `NO_PLACEMENT_LOCATIONS` with it, since a soft penalty cannot run out.*
  **F2.2 built the other three terms around it**, with their inputs arriving as a
  value (`RegionSurvey`) rather than as a query — F2.1's seam, one layer up — and
  **F2.10 filled that value in**, so the shift is no longer the whole of the
  observable spread. The base term now varies because habitable area varies: a
  region three quarters ocean is a small place.

  *The translation is the part worth recording. **DF's regions are irregular blobs
  and differ in size; ours are identical 512-block squares**, so transcribing
  `size` literally yields one constant for the entire world and a term that ranks
  nothing. What survives the fixed grid is not how big a region is but how much of
  it can be lived in, so the square is cut into 16×16 survey tiles and DF's arithmetic is
  run over our geometry. That is not the same act as copying DF's numbers across,
  and it is the only one of the two that produces a spread.*
- **The `+100000` override self-exhausts.** Gated on the region having received
  nobody yet, so it seats one evil civ in a virgin evil region and then stops
  mattering. It is not a special case in the code and must not become one in ours.
  *Adopted in F2.2, and it is not one: the counter the gate reads is the counter
  the shift reads, so nothing is cleared and nothing is bookkept. It is an override
  in the literal sense — a matching virgin region outranks every ordinary region
  however large — which only holds while ordinary regions score on DF's scale, and
  that is what fixed the unsurveyed base well below it. **F2.10 moved that base
  again**, from 4096 to 256, for a reason that outranks both: it is now the size the
  survey actually produces for a full region, and a stand-in on a different scale
  from the measurements it stands in for is not standing in for them. On the
  founder's side `CivTemplate.evil` is bits 21/30; nothing shipped declares the
  good flags, so `RegionAlignment.GOOD` is reachable from a region and not yet from
  a people — one line in a JSON file, and deliberately still outstanding.*

  ***What alignment is on our side, stated plainly.*** *Minecraft generates no good
  or evil country, so unlike area and relief this is not a reading of the world — it
  is a claim about it, shipped as the biome tags `dwarfcraft:evil_land` (pale
  garden, dark forest, deep dark) and `dwarfcraft:good_land` (flower forest, cherry
  grove, meadow, sunflower plains), where a datapack can disagree without touching
  code. A region takes an alignment when a quarter of its habitable tiles carry one
  and the two do not tie. The deep dark is a cave biome and invisible to a surface
  sample, so a second sample is taken underground and **only its alignment is
  kept** — what is beneath a place does not make it habitable or highland, but it is
  exactly where §S3.7 puts evil.*

New-best-clears-the-list, retain all ties, uniform tie-break. A losing region is
erased so a retry picks a different one. *All four in F2.2; the erasure drops the
region's resident count with it, because `take` records before the caller knows
the ground worked out. **Nothing produces a loss yet** — the tile selector is what
refuses a region — so `CivFounder`'s bounded loop returns on its first pass in
every world this build can generate. F2.10 gave that producer terrain to refuse on
and did not build it.*

**Savagery, and why it is the least honest of the four.** *DF's savagery is a
continuous 0–100 field generated independently of biome and laid over the map, and
its effect is wildlife that makes a place hard to settle. Minecraft has no
per-position hostility and every overworld biome shares essentially one monster
list, so there is nothing to translate. What F2.10 ships is not the field but its
**consequence named** — the country a settler would call wild, as the biome tag
`dwarfcraft:savage`. Two properties of DF's field survive and they are the two the
score depends on: it varies across the map, so it spreads regions rather than
shifting them all equally, and it is subtracted outright rather than weighted, so
savage ground is worth nothing rather than worth less. What does not survive is the
continuity — ours is a bit, DF's is a band — which is why nothing at this tier
reproduces DF's `savagery >= 66` cutoff. That belongs to §59.2, where a per-tile
number would have somewhere to come from.*

**Cost.** *The survey is one noise column per survey tile per civilized region,
taken from the chunk generator with nothing loaded or generated — asking what the
generator would put at a column, which is not the catch-up pass §S7.3 forbids.
The height lookup is unavoidable and is the whole cost: vanilla keys surface biomes
to a climate depth near zero, so a fixed-height sample under a peak comes back a
cave biome and **the cheap shortcut classifies mountains as caves**, which is the
one term the survey exists to make live. The 16×16 resolution is a budget argued
against that cost rather than a measurement; `CivFounding` logs the elapsed time so
it can be checked on real hardware, and `RegionSurveyor.TILE_CHUNKS` is the dial,
with cost moving as its square.*

**`has_site` must not be applied at this layer.** The one hard spacing rule is a
single-tile bit, and our site positions are region-granular because there is no
tile grid under them. Applying it to regions would deal each region to at most one
civ and rebuild, exactly, the exclusive seat pool F1.2 deleted. It is a tile rule
and it waits for tiles.

`civs_received` is **one-shot** — three 16-bit accesses binary-wide, all inside
civ placement, one increment. Stage 8 never touches it (Q1d).

### 2. Tile selection — weight, then filter, then the expensive check

Every tile pre-scored as the **3×3 neighbourhood sum** of a per-tile score whose
base term is `biome_support[biome]`, adjusted by river size, temperature, salinity
and evilness bands, and world size. **Savagery ≥ 66 zeroes the base term
outright.** Then `+40 − finder_rank`.

Hard rejects, cheapest first:

1. `region_map_entry.flags` bit 3 `has_site`
2. `start_biome[biome] == 0`
3. score below the running best
4. the selector `FUN_01ef9380`, which materialises the tile's `region_midmapst`

*Built in F2.3, as `TileSelector` over the same tile grid the region survey counts
in — `TilePos` defines it once and `RegionSurveyor` reads it, because DF measures a
region in world tiles and then founds on one of them, and two grids free to drift
would let a region be scored on ground the selector never looks at. The pre-score is
a bulk pass over the region **and a one-tile apron**, for the reason F2.10's survey
needed one: a rim tile's 3×3 does not fit inside the region, and without the apron
every region's own edge would score two thirds of its interior for being an edge.
The apron is weighed and never chosen.*

*The four rejects are the scan and the pre-score is not, which is what "cheapest
first" means in practice: `has_site` is a set lookup, `start_biome` reads ground
already in hand, the running best is an integer compare, and the fourth is the only
one that touches the world. **The bound on the expensive tier is the number of times
the best improves, not the tile count** — and ours also rejects an equal score, which
DF's wording does not, because a region of uniform ground is one long tie and keeping
them would pay the expensive reject once per tile. The tie-break becomes first in
scan order rather than last; both are deterministic, and **no random number is drawn
here** (§59.1's seat is still the only draw).*

*The savagery cutoff is the tag rather than the band. A per-tile 0–100 field still
has no producer, so `dwarfcraft:savage` zeroes the base term outright — the half of
DF's rule that carries the mechanic. The **river, temperature, salinity and evilness
bands, `finder_rank` and the world-size term are not reproduced and not faked**; see
the authoring bill and the holds table.*

*`has_site` lands at the granularity it belongs to. The set is the attempt's, like
the link book, and a rejected attempt drops it whole — it is not read back out of the
site store, and cannot be, because a stored site records its region and not its tile.
The finer position is a founding-time fact: it decides the mountain flag and it
spaces two civilizations in one crowded region apart, and a persisted tile position
is site realisation's bill to pay, along with the save migration.*

***The erasure has a producer at last.*** *A region whose every tile fails a reject
is refused, which is what erases it and sends the civilization elsewhere (§59.15) —
so `CivFounder`'s retry loop runs for the first time. One hole showed up when it did:
`CivSeats.erase` refuses to remove the last region in the world, and **a people whose
founding biome does not occur anywhere is exactly the caller that would try**. That
is a legal world rather than a defect, so the founder stops erasing at one remaining
region and proceeds short (D19). The failed seating's resident is released either
way, or the next civilization is quoted a crowded score for a founding that never
landed.*

**The two biome arrays are not interchangeable and their adjacency is a trap:**
*Closed by the type system in F1.4 and read for the first time in F2.3, each in its
own role: `BiomeSupport` is consulted for every tile of the neighbourhood, including
ones the founder could not itself stand on, and `start_biome` for the candidate alone
and absolutely. A weight read as a filter founds nothing; a filter read as a weight
founds everywhere; both are silent.*

| field | offset | type | role |
|---|---|---|---|
| `default_site_type` | +0x3658 | int32 | what a civ builds |
| `likes_site` | +0x365c | bool[11] | what it takes over |
| `tolerates_site` | +0x3667 | bool[11] | where its members will stay |
| `biome_support` | +0x3674 | int32[51] | **weight, never a filter** |
| `start_biome` | +0x3740 | bool[51] | **filter, never a weight** — founding site only |
| `settlement_biome` | +0x3773 | bool[51] | filter — every later site |

Parser lattice, four write instructions binary-wide, both bool arrays defaulting
all-zero:

- `START_BIOME` writes **both** — default is found-set equals settle-set
- `EXCLUSIVE_START_BIOME` narrows founding only
- `SETTLEMENT_BIOME` widens settling only

Vanilla uses the distinction exactly once, and it is dwarves: found only in
mountains, expand into forest, grassland, savanna, shrubland. One race
distinguishes the arrays and it produces the whole "dwarves come from the
mountains but you meet them everywhere" texture.

### 3. The selector — one derivable tier, and no more

**Corrected from "coarse on everything nameable," which was too strong.** The
selector reads `region_midmapst` at embark-tile resolution: elevation against 98
(sea level), and river presence via two int16 sentinel tests (`x_min` at 0x12F2,
`y_min` at 0x1A62, both `cmpw $0x8ad0` presence-only). Over the tile and its 16
neighbours.

It reads **nothing** below that — no seed, no biome, no edges, no features, no
lava_stone, no temperature. And the tier it does read is a **regenerable LRU
cache, not persisted state**.

**The correct statement is: founding needs exactly one derivable tier below the
world tile, and nothing below that.** That translates — a heightmap sample and a
river-presence query are density-function queries, not chunk generation. No
untranslatability argument is needed and none should be written.

The selector has a **deterministic median mode** (10th argument). Eleven of
thirteen call sites pass 0 (jittered); the two that pass 1 are both site
realization. **DF wants placement jittered and realization stable.** Carry that to
whichever entry takes realisation, because it is exactly the decision that entry
will otherwise make by accident.

### 4. The site mint — `FUN_008ad160`, 920 bytes, four callers

Read order, which is also the phase split:

```
_Znwm(0x540) → ctor
  type ← template.default_site_type                    // 15 bytes after the ctor
  resource_pile get-or-create                          // see Defects below
  seed, first_seed ← two mt_trandom           // realization handles; see D17
  name ← founder's lexicon, language_name_type 4 Site
  if type == 2 Cave: HIDDEN flag, size 0, added_size 3 + u(0..2)
  created_tick, created_year
  civ_id ← founder.id                                  // provenance, not ownership
  infrastructure[VILLAGE] = 7
  infrastructure_pop_level = 110 − u(0..20)             // 90..110
  farming/orchard ladder ← template flags 18/19, 51/52
  pos.x, pos.y
  id ← world_data counter++
  mid-map extents
  if type == 3 MountainHalls:
      mountain tile → PASTURE = SMALL_CROPS = 50, min_depth = max_depth = 1
                        // overwritten by the caller — see §9
      else          → PASTURE 70, MEADOW 10
```
*Both arms run as of F2.10. `FoundingTile.mountain` was hardcoded false from F1.2,
so the `else` was the only arm any world ever took and **every dwarven hall was a
surface settlement**; the region survey answers the flag now, and a hall founded in
the mountains gets the 50/50 pair above. The depth on that line is still stamped by
the caller regardless of ground (§9), which is why farming and not depth is where
the difference shows.*
```
  region_map_entry.flags |= has_site
  push_back → region_map_entry.sites, world_data.sites
```

**The transferable split: identity from the founder, elaboration from the tile.**
Type, seeds and name are all written before coordinates exist. Everything
terrain-conditional is applied afterward. So the type is regenerable from the
founder alone.

**The allocator is reason-agnostic.** Alloc, type, seeds, name, baseline
population. Every caller-specific meaning is stamped after it returns — including
the population, which stage 8 overwrites to 45–55. Our mint takes the same seam.

**Safety is unreachability, not ordering.** The pointer never escapes: no store to
memory anywhere in 920 bytes, no callee publishes it, one `ret` with all five
branches rejoining above the push_backs. Published once at the end.

That is the property to copy, because it survives someone adding a step in the
middle whereas a carefully-ordered sequence does not. Same class as the sealed
hierarchy and the package-private constructor — **make it unbuildable rather than
forbidden.**

#### DF defects here, recorded so they are not mistaken for mechanics

The adopt-as-is rule covers behaviour a player can experience. None of these is
that, and none is a fidelity question.

- **A child object is registered before its parent has an id.** The
  `resource_pilest` takes a global id and is pushed into `world_data.resource_pile`
  while the site is still private garbage.
- **The ctor's zero-init starts at +0x90**, and the uninitialised set is exactly
  `civ_id`, `type`, `pos` and `id` — a scalar tail after the bulk run does zero the
  depth pair, so depth is *not* garbage. `civ_id`, `type`, `pos` and `id` are. The site is *named* while its position and id are
  undefined.
- **The unwind path rolls nothing back** — frees the site, restores neither
  counter, orphans the registered resource pile. Our equivalent is a Java
  constructor that either returns or throws; the finding is already implemented by
  the language, and the `.gcc_except_table` decode is not worth doing.

**One real cost signal:** the mid-map extents call **frees every element of the
50-entry midmap cache and empties the vector, on every founding.** DF resolves the
cache-lifetime problem by nuking the cache. If we cache anything terrain-derived
across foundings, that is a lifetime inversion and this is the precedent for not
doing it.

### 5. Population — a scalar with a race tag

Exactly one `entity_population` (0xf0) and one `world_site_inhabitant` (0x3c) per
founded site. **Never one per race or caste** — provable from the allocation
census, and therefore assertable at the allocator rather than argued from the
design.

```
entity_population.races  = [entity.race]
entity_population.counts = [site.infrastructure_pop_level]     // 90..110
```

**Named figures are withdrawals from the scalar, with the scalar decremented.**
Same accounting `create_nemesis` uses. Nothing needs to exist before someone looks.

**The population scalar is a pair, and the second half is the floor.**
`infrastructure_pop_level` and `base_infrastructure_pop_level` are written by a
single 8-byte store on every arm — **always equal at birth, never set
independently.** The base is write-once at creation. The current value's only
post-creation writer is market promotion:

```
pop_level = base + 100 × infrastructure[TOWN]
```

**Monotone non-decreasing, with the floor fixed at birth.** That is the whole
growth mechanism for a site's headcount, and it is worth having because it is
*not* birth-driven.

**The default is 100, not 0** — the constructor writes `{0, 0, 100, 100}` across
size, added size and the pair *before* the zeroing run, so a fresh site is born at
100/100 and four creators ship exactly that. **Correction to the record:** the
constructor does not leave this region clear.

Five value families across nineteen arms — 90–110 for the raws helper and both
prehistory caves, 20–40 for every fortress arm, 20 for camps, 5 for lair shrines,
0 for monuments, and the constructor's 100. The two random families are literally
the same inlined instruction sequence differing by a subtract versus an add.

**It is not a per-type value and not a minimum**, despite the structure dump saying
so. Two counterexamples inside one build: a camp is 20 on one arm and 100 on
another, and a monument is 0 on two arms and 100/15/5 on a third. **The value is a
property of which routine built the site; type is merely correlated.** Lair shrines
survive the generalisation only because they have exactly one builder.

*Landed in F2.9 at the year-1 door: the 90–110 family, drawn per settlement and
stamped by the door rather than by the site type — the same shape `yearOneDepth`
has, and for the same reason.*

**This is a rework of what we ship.** ~~Our figures have no scalar behind them — a
site's population *is* its figure list.~~ **Struck at F1.3: wrong about our own
tree.** `PopulationPoolData` has been the scalar since §S3.1 and `RegionSites` has
always founded one people per settlement. What was actually missing is the rest of
this section — the **cardinality** (the layer stored a *list* of per-race
headcounts, so a two-race founding was a loop anybody could write) and the **pair**
(a capacity but no base, so "how many have been drawn out of this place" had no
answer). Both landed in F1.3. DF never materialises a population; it materialises a
**roster ceiling**, and that ceiling is why worldgen stays tractable — that half
was right.

### 6. Offices — before the cohort, and charged against it

Two calls to the **universal vacancy pass** (`FUN_010a7ae0`), one on the civ and
one on the SiteGovernment. Terminal fallback mints a figure from the anonymous
population and installs it.

**Entry 9b's expedition leader is not a founding special case.** It is the
ordinary seat-filling machinery running at founding.

This reconciles T3.6 rather than contradicting it: the derivation copy produces
offices with **zero incumbents**, and the vacancy pass fills them immediately
after. Derive empty, then fill. Both halves of Entry 9d's claim work-list are now
located.

*Landed in F2.9, and the honest statement of what landed is that our year-1 pass
runs the terminal fallback and nothing else: there is nobody to promote at year 1,
so the arm that mints out of the anonymous population is the only one reachable.
What changed at F2.9 is that it now **is** a withdrawal — the officeholder comes
out of the site's headcount, which is what makes him charged against the ten. The
universal pass over both the civ and the government, with its promotion arms, is
still one pass short: our government's roster is copied and left vacant.*

*The fallback became a door of its own in F3.2 — `VacancyPass`, over a civ's seats
— so it now runs in years the founding is long over, which is the only way it can
be the continuous supply D4 needs. Two halves are still owed and are named rather
than assumed: **the pass is not called from anywhere**, because what ends a tenure
and therefore what makes a seat vacant is succession's write and not this door's;
and **the government half is still copied and left vacant**, because an incumbency
is keyed by `CivId` and a government's seats have no record to be filled into.*

### 7. The founder cohort — ten unpaired adults

```
N = min(10 − |roster|, inhabitant.count / 2)
```

The right-hand term is 45–55 at year-1 founding and **cannot bind there**.

**~~The clause is dead in vanilla.~~ Struck — it binds hard elsewhere.** A lair
shrine's base of 5 allows two founders; a monument's 0 allows none, so the cohort
loop is skipped outright. **Only the 90–110 and 100 families can produce a full ten
figures.** So the `min` is not a defensive clause we build out of fidelity — it is
load-bearing on six of the nineteen creation arms, and folding it to a constant
would silently give monuments a founding population.

That also sharpens what year-1 founding *is*: one of only two arms that can seat a
complete cohort. Everything smaller is a place, not a settlement.

The `10 −` term is live because **step 6 already pushed onto that roster.** The
officeholder is charged against the ten. An implementation that mints the cohort
first and seats a ruler afterward gets eleven, and the test that catches it is a
roster-size assertion at ten, not a count of founders.

Per figure: race read back off `inhabitants[0].pop_spec.race`; caste and sex
rolled; age drawn in the STANDARD adult band; `MEMBER` links at strength 100 to up
to three entities; **one `DEITY` link at `uniform(0..99)+1`**; then
`inhabitant.count -= 1` and `entity_population.counts[0] -= 1`.

**Family structure at founding: none, and it is structural.** One `FUN_00a63640`
call in the whole 60 KB placement function (the DEITY one). Zero
`MOTHER`/`FATHER`/`SPOUSE`/`CHILD` writers — those links are structurally
unwritable on this path. Every founder self-seeds `family_head_id` to its own id.
No pairing step exists between draws.

**A site is founded by ≤10 unrelated, unmarried, childless adults of one race,
sitting on 90–110 anonymous people.** The first household in world history forms
in year 1 at the earliest, through the ordinary marriage scheduler.

Note for Entry 6: link strength is drawn **per figure**, not per civ, so worship is
heterogeneous inside one settlement from year 0.

*Landed in F2.9. Three things had to exist first and two of them are ours rather
than DF's. The **roster** was reigns and incumbencies — nine people who hold no
office would have been invisible to it, to `Dissolution` and to the ageing pass —
so `FigureEntityLink` is the third source and `MEMBER` is what puts somebody on a
list. The **deity** had no target: this tree ships no spheres, no worship and no
gods, so `Pantheon` is derived from the `CivId` and stored nowhere, its size is a
band we chose and stated, and its names come through the person grammar because
inventing a divine one is a bigger claim than reusing one. What is DF's and is
reproduced exactly is the **shape**: the min, the two memberships at 100, the one
worship draw at `uniform(0..99)+1` per figure, and the complete absence of a kin
writer anywhere on the path.*

### 8. The government mint — `FUN_00947d60`

Reads the site six ways (type, id, pos, min_depth, max_depth, flag) and pushes
into the architecture record. **But the snapshot is not taken here** — the entire
worldview copy is delegated, and the site contributes **exactly one bit**:
`sete(type == 8 Fortress)` → suppress the position deep-copy.

Everything else the site is read for is linkage. T3.6's specified "positions
deep-copied only for non-fortress governments" was right, and is now right for a
located reason.

**No gamemode, year or stage global is read anywhere in the function.** Civ
placement and both stage-8 callers pass identical arguments into an identical
body. **The year-1 path takes no shortcut the conquest path doesn't**, so T3.5 and
T3.6 build once and the conquest arm reuses rather than reproduces.

### 9. The entity-site links — one object, two indexes, a stamped meaning

**"Which side" is not a choice.** One writer (`FUN_00886f30`, 123 callers,
get-or-create by binary search on site id) mints **one link object** and files it
in **both** vectors — sorted-insert into `historical_entity.site_links`, plain
push_back into `world_site.entity_links`. What varies per call site is which
entity owns it.

The constructor sets **no type and no flag** — `type = −1 None`, `start_hr`/`end_hr`
`= −1`, `flags = 0`, `former_flag = 0`, `link_strength = 100`, site position
copied. Everything meaningful is caller-stamped after the creator returns. That is
T0.3's pattern, now confirmed at the founding path rather than inferred.

**Exhaustive negative: the allocator contains no link writer at all.** Zero direct
stores to the site's link vector in any of the four founding functions. **A freshly
allocated `world_site` has no entity affiliation whatsoever.** What the allocator
does write is `civ_id` — a permanent provenance stamp, not ownership. See the
scalar-fields correction below.

Year-1 founding writes **two link objects**, in fixed order:

| # | owner | flags | type | note |
|---|---|---|---|---|
| 1 | the new SiteGovernment | `residence` | 0 All | unconditional |
| 2 | the Civilization | `land_for_holding` [+ `central_holding_land`] | 0 All | conditional on `HAS_LAND_HOLDER` |
| — | the Civilization | `\|= capital` | — | **a get, not a create** — ORs into link 2 |

**Two objects, not three.** In civ placement the government mint's parent *is* the
civ, so the capital stamp binary-searches, finds the link just made, and ORs into
it. And where `HAS_LAND_HOLDER` is unset, the capital stamp is the call that
creates the civ link. **Either way exactly two — that is the invariant to guard.**

`type = 0 All` with `start_hr` still `−1` **is** the ownership predicate's triple.
The predicate is a test over a list, not a field read.

**`HAS_LAND_HOLDER` (template flag bit 46)** gates link 2's flags behind a type
ladder. For MountainHalls the test is `min_depth == 0 && max_depth > 0`.

**~~A MountainHalls on a mountain tile gets (1,1) and therefore fails the ladder;
the land-holder link fires only for one founded off a mountain tile, where both
stay 0.~~ Struck — wrong twice.** `(0,0)` fails too, because the test requires
`max_depth > 0`. **Only `(0,1)` passes, and the allocator never produces it.**

The depth pair is **caller-stamped**, and the allocator's own value fails the
allocator's own consumer:

| writer | value | when |
|---|---|---|
| ctor | `(0,0)` | unconditional — depth is *not* in the uninitialised set |
| allocator | `(1,1)` | MountainHalls on a mountain tile |
| year-1 placement | `(0,1)` | reads type back off the fresh site; type 3 |
| year-1 placement | `(0,4)` | type 1 DarkFortress |
| door B (expansion) | `(0,1)` | unconditional, seven instructions after the mint |
| **door A (expansion)** | **nothing** | five instructions, none touching depth |

So at year 1 the caller overwrites the allocator's `(1,1)` with `(0,1)`, and **the
land-holder link fires for MountainHalls and DarkFortress and for nothing else.**
A Town or a ForestRetreat carries `(0,0)`, fails, and gets no second link. The Town
arm of the ladder is a different branch, held behind the market gate.

**The doors are asymmetric and it must not be smoothed.** Same helper, same mint,
same arguments — door B stamps and door A does not, so **a site founded by settling
a remembered target never grants its parent civ a land-holding link, and an
expansion site always does.** Seven instructions of caller-side stamping is the
entire difference. Reproduce as two arms, per T3.5.

**This is the one thing in the entry that must be stored rather than derived.**
Because the pair is caller-stamped rather than computed from terrain, *is this a
land-holding site* **is not recomputable from the site's own ground** — it is a
fact about which founding door ran. Everywhere else this entry has pushed toward
deriving (§10 ownership, §11 territory, §12 the seat, D17 seeds); here provenance
has to be persisted, and the exception is worth naming loudly so it does not get
"simplified" into a terrain query later.

**Never written at founding on any path:** `start_hr`, `end_hr`, `former_flag`,
`entity_cache_index`. `position_profile_id` is written only on the civ link, and
only back to `−1`. The list is load-bearing — a field written at founding that DF
leaves alone is a field nothing reads.

**Correction carried in from the binary side:** the flag bits are **9
(`land_for_holding`) and 10 (`central_holding_land`)**, not 17/18. The earlier
reading took `%ch` for the low byte; `%ch` is bits 8–15. df-structures confirms the
semantics independently and they match the gates — bit 9 is "regular sites, if the
civ has nobles" (the `HAS_LAND_HOLDER` gate), bit 10 is "dwarf fortresses only"
(the type ladder).

### 10. The scalar ownership fields — one is provenance, the other is dead

**~~Founding civ and current owner are equal at year 0.~~ Struck. There is no
current-owner scalar at all, and I closed Q23 wrongly twice before this landed.**

| field | offset | written at founding | written on conquest | read anywhere |
|---|---|---|---|---|
| — | +0x74 | no | no | **dead 4-byte hole** — real drift vs df.site.xml |
| `civ_id` | +0x78 | **yes**, from `founder.id` | **never** | yes |
| `cur_owner_id` | +0x7c | no, stays `−1` | never | **nothing, anywhere** |

The behavioural discriminator settles the labels independently of df-structures:
**no conquest, coup, reclaim or embark path touches either field.** A field written
once at creation from the founder and never on ownership change is *who built
this*, not *who holds this*.

- **`civ_id` is a provenance stamp.** ~~Written once, never rewritten, never
  repaired.~~ **Struck — too strong.** Thirteen writers, and two of them stamp a
  site that already exists and already has a `civ_id`: the cave-adoption arm and
  the mythical-guardian takeover. **Both are worldgen civ placement, and neither
  is on a conquest, coup or reclaim path.** The field means *the entity that most
  recently established itself as this site's maker* — which for every site in an
  unmodded world is provenance, because the guardian path is dead code there.
- **`civ_id` is nullable and stays `−1` on seven creators** — prehistory caves and
  monuments, embark, and others. **A site with no maker is a normal state**, and
  anything reading provenance must handle it. Same shape as the seatless and
  siteless cases: the absence is a state, not an error.
- **`cur_owner_id` is vestigial in this build** — allocated, initialised to `−1`,
  serialized every save, consumed by nothing.
- **Actual ownership is the derived predicate** over `entity_links`: `residence` +
  `type == All` + `start_hr == −1`. That is why nothing needs to rewrite a scalar
  on conquest: **there is no scalar to rewrite.**

**The posture to copy, and it is the sharpest architectural line in the entry:**
**store provenance, derive ownership.** The one field DF actually maintains is a
maker id stamped at creation — immutable in practice, one integer, exactly what a
regenerating world needs to reproduce a site's origin without replaying history.
A regenerable region can re-derive who holds a site from its link list; it can
never re-derive who built it.

**`cur_owner_id` is the vestige of the design Bay 12 did not take** — allocated,
serialized in every save, never written once.

**And `cur_owner_id` is the trap.** DF declared a scalar current-owner field, wired
it to nothing, and kept persisting it. This project's own rule — *fields nothing
reads are not added* — is confirmed here by an independent instance of the cost:
**if such a field is declared, something eventually reads it as truth.** We do not
add it, and this is the reason recorded rather than the rule restated.

*Not fully settled:* that +0x78 is `civ_id` and +0x7c is `cur_owner_id` rather than
the reverse is inference — strongly supported by declaration order matching the
serializer's order and by the founder-stamp behaviour, but there is no name string
in the binary. Settling it outright needs a save-side read of both fields for a
site whose owner is known to have changed. **Nothing in our design depends on which
way round it is**, because we build one field and not the other.

### 11. Territory and the event — a two-call epilogue, not a system

**Founding is one of the 17 stamp sites, at every door.** The allocator itself does
not stamp — its full 12-call census contains neither the influence disc nor the
territory tile. **The stamp lives in the caller, immediately adjacent, on every
founding path.**

```
site = allocate(...)
influence_disc(entity, site.pos.x, site.pos.y, radius = 16)   // hardcoded
territory_tile(entity, site.pos.x, site.pos.y)                // + 3×3 frontier edge test
```

Door B is **provably atomic**: zero control-flow instructions and zero incoming
jump targets between the allocation and the stamp. One straight-line block. Both
stage-8 pairs read the operands straight off the site just made.

Year-1 placement is the same transaction in different clothing — it mints
`history_event_created_sitest` and stamps in the next four instructions. **That
event is T3.5's third member**, and its payload is worth noting: entity id, site
id, and **the ownership predicate evaluated at event time** rather than a stored
scalar. Consistent with §10 — even the history event derives ownership rather than
reading it.

*Landed in F2.8 as `CreatedSite`, and the ordering turned out to be the mechanism
rather than a detail of DF's codegen.* The event can only ask the link list because
the links were written two steps above it, and an event minted higher names a
builder and no owner **forever** — nothing re-derives a logged event. So a site
that names a maker and has no holder is refused at the mint. The builder comes off
`Site.maker` and the holder off `SiteLinks.holders`, which is store-provenance /
derive-ownership visible in one record.

So **T3.5's "site, government and event in one atomic block" is confirmed, and the
block is larger than specified**: site, government, two links, event, influence
disc, territory tile. All in one transaction, at every door.

**The only separately-scheduled piece in the whole mechanism is the yearly frontier
prune.** `areas` and `territory` have no erase path at all — they are append-only
and the frontier alone is maintained.

**D13. Territory is a derived index over site positions. Build one thing, not
two.** Stamping is a pure function of `(site positions, radius)`, so both bitmaps
are recomputable from the authoritative site list at any time. Nothing is lost
except the frontier prune's incrementality, and for on-demand regional generation
this is the better shape: **a region can compute the claims overlapping it lazily,
without replaying history.**

**The number to carry forward deliberately: influence extends 16 world tiles, far
past any settled tile.** A region's claim state therefore depends on sites well
outside it, and **the stamp radius sets our minimum neighbourhood-load distance.**
That is a concrete architectural constraint falling out of a hardcoded constant,
and it should be a named constant with this comment attached rather than a 16
appearing in two places.

**D17. We write no seed fields at founding, and derive them at realisation from
the site's key.** This is the second dividend of D6, and it falls out rather than
being chosen.

**What DF does.** Two seeds are rolled at birth and never re-rolled — one roll for
the world's lifetime, confirmed by a binary-wide store census. They are not
redundant, and the split is Entry 1e's rule applied *inside* a stored object:

- **`first_seed` — generate once, then it is data.** It feeds the block gated by
  the first-realization flag, whose outputs (resident count, brood creature, brood
  caste) are **written back onto the persisted site.** The roll is discarded; the
  result is kept as fact.
- **`seed` — generate every time, never data.** It feeds the passes that run
  unconditionally on every visit and write nothing back.

Both are consumed through scoped RNG regions with paired tags, two independent
regions per realization builder over the same subject. **Note the contrast with
§ placement:** founding shares one unscoped stream (D2), realisation scopes
everything. DF is deliberate about which of the two it wants, and the median-mode
finding says the same thing from the other side.

**What we do instead, and why the field is not added.** Our ids are keyed digests,
not counter draws. A seed is therefore **derivable from the site key at any later
moment**, so rolling one at founding buys nothing — and adding a field that only
realisation will ever read violates *fields nothing reads are not added*. The hold
on the seeds resolves to: **no field, no stub, derive on demand.**

**And that buys out DF's one real weakness here.** DF consumes a single stream in
collection order, so **adding one artifact shifts every later placement** — a
stored seed reproduces a layout only for a frozen content set. A mod under active
development is the opposite of a frozen content set. Deriving per-subject
sub-seeds — key the digest on `(site key, subject)` rather than walking one
stream — makes a site's layout stable across content updates, which DF cannot
offer and we get for free from a decision already made.

**The one thing that must still be stored is `first_seed`'s *output*.** Resident
count and brood identity are promoted to fact on first realization and are not
recomputable afterward, because the thing that made them was a roll. That is
realisation's field to add, not ours, and it is named here so realisation does not
have to rediscover the distinction.

### 12. The seat — a bit on the link, and a rework

**A civilization's seat is `entity_site_link.flags` bit 1 `capital`** — a flag on
the **join record** between the civ and a site, not a field on either. The site is
that link's target.

**Our shipped seat-as-a-region is a divergence with nothing behind it, and it is
reworked.** A civ is seated at a *site*, and that site is one it founded or took.

**A region could not host a seat in DF's model even in principle.** `world_region`
has no entity-facing field to hang one on — its only entity-ish member is a list of
deity ids — and a region carries no name, no language and no lexicon (see Naming).
Seat-hood in DF is a **property of a relationship between two named objects**,
which is why it moves for one bit and why a destroyed seat is archived rather than
nulled: **there is nothing to null.**

A region-level seat is defensible where regions are the referenceable political
units and *which settlement* is never asked. We lose two things by it, and the
second is what decides this:

1. **Relocation stops being a bit rewrite.** On the join record it is one clear per
   link plus one set, with no spatial recomputation anywhere.
2. **A seat stored on a regenerable region is a fact that must be persisted
   separately or lost.** Our regions are generated on demand. **This is the
   argument, and it is ours rather than DF's** — DF's regions are permanent, so it
   never has to have it.

**There is no scalar seat field anywhere.** `historical_entity` has none, and a
`world_site` never learns it is a capital. The seat is a query — *the link in the
civ's `site_links` with bit 1 set*. **Third instance of the same posture**, after
ownership (§10) and the created-site event's payload (§11). DF's consistent answer
to "who/what/where is X" is a predicate over the link list.

**`SeatOfPower` is a different record and is not the civ's seat.** It hangs off a
*historical figure*, carries site, entity, and an abstract-building sub-id, and
answers *where does this officeholder rule from*, down to the building. Minted by
someone taking a job — so a civ's seat cannot be read from it without first picking
a figure. **Two records that both read as "seat" and answer different questions**,
which is the fourth instance of this entry's label rule.

**The bit is movable.** ~~A whole-`.text` census finds nine setters and exactly one
clear site binary-wide.~~ **Struck — three clear sites, not one.** The first census
covered only immediate-form ops on memory; two of the three clears do the work in a
register and write back an 8-byte `{flags, former_flag}` pair, so no such
instruction ever appears. See the working-practices note.

The one that moves a seat is the fortress-mode relocation routine: clear bit 1
across every one of the entity's links, get-or-create a link to the current
fortress site, set it. **The monarch moving in relocates the capital by rewriting
one bit. No site object changes and no territory is recomputed.**

That is the whole capital-movement mechanism, and it is the strongest argument for
the derived-predicate posture in the entry: because the seat is a bit on a link,
moving a capital costs one clear and one set, with nothing downstream to repair.
Had it been a scalar on the site, every site would need touching.

**The stage-8 election, which closes an open thread.** A yearly pass runs **only
for a civ with no capital** — it bails on finding an existing bit-1 link, so stage
8 never *moves* a capital, only fills a vacancy. Candidates are scored by
`infrastructure_pop_level` with a `+100000` bonus for a surface-connected
MountainHalls, gated on the civ's own link carrying `residence`.

Note the `+100000`: the same magic number as region selection's good/evil override.
It is DF's idiom for "a hard preference expressed inside a scoring function," and
it appears twice in this entry.

**So the earlier open question resolves:** a door A/B settlement's civ link never
acquires `capital`, because year-1 founding always sets it and the election only
runs when it is absent. A civ's seat moves only by losing it or by a player
monarch arriving.

**One DF defect, recorded and not reproduced.** In the election block the scored
winner lands in one register that is only ever tested for null, while the id
written comes from another holding the *last-enumerated* site at loop exit — so
unless the winner is last in the vector, the flag lands on a site other than the
one scored. **This is a bug, not a mechanic.** The adopt-as-is rule covers
behaviour a player can experience by design; a register mix-up is not that. We
implement the scoring as written and use its winner. *If a later census shows the
mismatch is observable and actually shapes DF's worlds, revisit — but the burden is
on showing it, not on assuming it.*

**D14. The seat is a `capital` flag on the civ-to-site link, and it is a query.**
Rework of Entry 58's seat-as-region. No scalar seat on the civ, none on the site.
Capital movement is one clear plus one set.

### 13. Losing a seat — the archive idiom, and an invariant allowed to lapse

**Nothing is ever nulled and no link is ever deleted.** Losing a seat is a
rewrite:

```
former_flag |= (flags & REMOVED_MASK)      // bits 0,1,2,9
flags       &= ~REMOVED_MASK               // one 8-byte write of the pair
```

The link's target is untouched and the link is erased from neither vector. **The
seat is recoverable from `former_flag` forever** — the same never-free posture as
the dead flag on a figure.

**This is the idiom to adopt across the whole link layer, not just the seat.** It
gives *this was once the capital* for free, which is exactly the kind of history
this project exists to produce, and it costs one extra word per link. A lapsed
claim is a link with archived flags, not an absent link — which is what §9's
"no null state" was pointing at, now with the mechanism behind it.

**Two paths, and they are not the same shape.**

- **Worldgen destruction is surgical.** The destruction code touches no link at
  all. The chain is: site destroyed → its SiteGovernment dissolves → the parent civ
  loses the seat. Only the capital bit, and only on the link whose target is the
  dead site. **`residence` stays set, so the ownership predicate still resolves** —
  a ruined site still has an owner.
- **A player fortress ending is a full sweep**, clearing residence, capital,
  fortress and land-for-holding on every entity's link to that site.

**Four endings, and one is exempt:**

| end cause | event | severs? |
|---|---|---|
| DIED | site died, abandoned bit 0 | yes |
| INVASION | war destroyed site | yes |
| RETIRE | site retired | **no** |
| ABANDON | site died, abandoned bit 1 | yes |

**Retiring is the one ending that preserves both ownership and seat, which is
exactly what makes a retired fortress reclaimable.** That is a mechanic, and the
exemption is the whole reason the category exists.

**Re-election is asymmetric.** In worldgen, a capital-less civ is re-seated the
next year by the stage-8 election. In live play there is no such pass — the only
setter that re-stamps `capital` on a pre-existing civ is monarch relocation.
**A civ can sit capital-less indefinitely.**

**D15. The seat query must tolerate absence, and re-election is a query over
surviving sites rather than stored state.** DF gets away with a lapsing invariant
because worldgen re-elects on a schedule; our regions are generated lazily, so
inheriting the stored-state version inherits permanently capital-less civs into
live play.

Two consequences that must both be built, or neither works:

- **Nothing may assume a civ has a seat.** `/dwarfcraft civs` already prints a
  vacant office as the absence of a line rather than as a missing record; a
  seatless civ takes the same treatment. **An interregnum is a state, not an
  error.**
- **The election runs on demand.** Same scoring as DF — population, with a bonus
  for a surface-connected mountain hall, gated on the civ's own link carrying
  `residence` — but evaluated when asked rather than only once a year.

---

### 14. Dissolution — not site-based, and my claim was wrong

**~~Sites owned by civs is the missing writer for T4.1, and the two land
together.~~ Struck.** Stated confidently early in this entry and false. Site
ownership is not an input to DF's dissolution predicate at all, so wiring up the
site graph would not have made T4.1 fire.

The predicate, at worldgen stage 15, is two tests and nothing else:

```
survive if any figure on the roster has died_year == -1
survive if any population the entity owns has any count > 0
otherwise dissolve
```

**No site test, no territory test, no war or defeat test, no timer, no roll.** A
civ with ten sites and no living figures and zero counts dies. **A civ with zero
sites and one living figure lives** — which answers Q18 directly: a siteless
civilization persists, and the nomadic and outcast entries in the link enum are
not the explanation.

**What T4.1 is actually missing is a depopulation writer.** The counts census finds
four classes:

| class | effect on extinction |
|---|---|
| decrement-and-promote | **protects** — a head leaves the anonymous tier and lands on the roster alive, satisfying test 1 |
| casualty write-back | **the killer** — battle resolution and stage attrition |
| live-play batch subtract | unpinned |
| growth | the counterweight, all in stage 8 |

**Negative worth stating plainly: no site-destruction, conquest or abandonment path
zeroes counts or erases the record. Losing your last site does not depopulate you.**

**And the second test usually passes vacuously.** An entity owning no population
records — every derived type that was not handed one at founding — clears it for
free and dies the instant its roster has no living member. **That is the ordinary
death of a SiteGovernment, a military unit, or a religion.** Civilizations proper
are the only bodies where the population half does real work, because they are the
only ones §5 hands a population to.

That reframes §8's government mint: a SiteGovernment is a body whose liveness is
its officeholders, full stop. It has no population of its own and never will.

**Siteless is a normal state, and DF creates siteless entities on purpose.**

- **The one predicate that does read the link list demands it be *empty*, and is
  Outcast-only.** Three tests, all of which must be empty: roster, site links, and
  the law-making list. Because links are archived rather than erased (§13), **an
  entity that ever held a link can never satisfy the middle test.** So this is a
  *never-had-anything* cleanup, not a *lost-everything* condition — and the type
  guard keeps every civilization out regardless.
- **Nomadic groups and outcast bands are born siteless.** Their two creators are
  byte-identical call profiles differing only in the type immediate, with zero
  link writes and zero foundings. They enter the world with an empty link vector
  and are stepped like anything else. **Sites come later and only sometimes** —
  the bandit-gang former both links and founds.

**My reading of the link-type enum was backwards.** I took the nomadic and outcast
entries as evidence that a siteless entity might be a special case. They are
df-structures commentary — a player census of which entity types were *observed*
holding which link type — and they say nomads do hold ownership links. **The enum
points the other way: siteless entities acquire sites. DF imposes no site
requirement in either direction.**

**The archive idiom pays off here in a way worth noting:** because nothing erases,
*has this civ ever held a site* and *does it hold one now* are different queries
over the same vector, and both are answerable forever. An ex-site-holding civ
carries a full-length vector of dead links, which is a history rather than a leak.

**D16. Extinction stays local to the entity record — roster plus a small id list —
and is decidable without loading any region.** This is the property worth
protecting rather than a mechanic to copy. Making extinction site-based would make
it require terrain residency, which is exactly the coupling on-demand regional
generation exists to avoid. **Sites belong on the growth side, not the death side.**

The failure mode this buys out of is concrete: **an entity whose existence is
independent of any loaded region survives that region being discarded and
regenerated.** Had liveness been site-conditioned, unloading a region would have to
either keep simulating its sites or fake them, purely to stop their owners dying.
DF's posture is that **an organization is a membership set, not a territory
holder**, and that is the single most load-bearing thing this entry has found for
the lazy-generation architecture.

**One trap to copy deliberately.** The promote path drains the anonymous pool into
the named roster and *thereby keeps civs alive*. §7's founding cohort is one of
these writers — it decrements the count once per founder minted. **If a promotion
writer ever decrements a headcount without adding a live named agent, the result is
spurious extinction**, and it will look like a dissolution bug rather than a
promotion bug.

---

### 15. Placement is a resumable state machine, and there is no truncation

**Civ placement has no internal loop.** A whole-function branch census finds zero
backward edges to either the budget test or the phase ladder. **Every call places
at most one civ and returns.** The site-secured gate is not an error exit —
returning *is* the normal control flow. The only difference on failure is that the
decrement is skipped.

The driver sits inside a **100 ms busy loop**: call, check elapsed, call again.
The completion flag is set past the post-processing entry, so the early return
jumps over it. Net effect — the year does not advance, the flag stays clear, the
budget is unchanged, and **placement is re-entered microseconds later**, skips the
phases it already finished via the five-flag ladder, and retries the same civ.

**So the shortfall is not final because it never forms.** A non-zero budget *is*
the re-entry condition; it cannot survive into a finished world. The only exit that
completes placement requires the budget at zero.

**The one real truncation is the skip-reject exit, and the zeroing is the
mechanism rather than a side effect** — it makes the very next re-entry fall
straight through into post-processing and complete. Self-terminating by
construction. What triggers it is Q25.

**One downstream reader of the budget, and it is the progress bar.** Nothing
branches on it; no post-worldgen code reads it. Which corroborates the whole
reading — a progress readout is exactly what a time-sliced state machine needs.

**D18. Worldgen is a resumable state machine whose progress counter is also its
resume cursor.** This is the most directly adoptable pattern in the entry, and it
is one we need for reasons DF does not have: **we cannot block the server thread**,
so our founding pass has to be time-sliced regardless. DF's design gives us the
shape for free.

The properties that make it work, all of which must be built together:

- **The counter advances only on committed work.** Failure costs nothing, so
  *retry* and *resume* are the same code path — there is no separate retry
  mechanism to get wrong.
- **Re-entry is idempotent**, via a phase ladder that skips completed phases.
- **The only way to give up is to explicitly zero the cursor**, which converts the
  next re-entry into a completion. Abandonment is a positive act, not a fall-through.

**Consequence for our founding pass:** it must be written as *place one civ and
return*, not as a loop over civs. A loop is the natural implementation and it
forecloses time-slicing entirely — the sort of structural choice that is free now
and a rewrite once anything depends on it.

*Built in F2.4 as `PlacementPass`, and all three properties are one field: the
countdown `left` is the progress counter, the resume cursor and the completion
condition, so a step that placed nothing is a step that changed nothing and the
next one is the same civilization again. There is no phase flag beside it —
`phase()` is derived from the countdown and the pool — because a stored one would
be a second answer to where the founding is, and re-entry skips a finished phase by
reading that phase's own evidence: a cycle already dealt leaves a non-empty pool
and is not dealt twice. `abandon()` sets the countdown to zero and does nothing
else; the completion is on the next entry, which is what makes a founding that gave
up and a founding that seated its dial the same ending. `CivPlacement.place` is
still one call, and is now a `while (pass.step()) {}` driver over the machine with
its name on it — the caller that has to give the thread back writes its own.*

**Not settled: what bounds the retry.** Region erasure and RNG advance make retries
differ, but no explicit attempt counter was found on this path. **We bound it at 50 attempts per civ** — an unbounded retry on a server thread is
a hang, and DF's tolerance for spinning is not ours. Fifty is chosen so that a civ
failing that often has a real problem rather than bad luck, and fifty attempts is
imperceptible.

*Shipped in F2.4 as `PlacementPass.RETRIES_PER_CIV`, and building it settled what
kind of rule it is: **a cost bound, not the termination rule**. The stall detector
already ends every founding — one whole cycle that placed nothing — so nothing here
was spinning. What the stall detector does not bound is how expensive the ending
is, because a cycle is as long as the pool and the pool is as long as the loaded
packs make it. Fifty failed mints against one slot cuts short a founding that would
have ended anyway, one cycle later, having called the mint however many more times
the packs happened to allow. It is unreachable at the shipped three pairs, for the
same reason the placement quota is, and what it gives up on is the **founding**
rather than the civilization: skipping a slot and carrying on would put a gap in
the ordinals, and an ordinal is what a `CivId` is derived from.*

**Three tiers of failure handling, and only one is a retry:**

| tier | mechanism | effect |
|---|---|---|
| within one world | the resume cursor | **the only thing that retries founding** |
| ignore | the skip-reject exit destroys the cursor | world keeps whatever civs it got, undocumented |
| reject *(shipped default)* | whole world discarded, regenerated on a new seed | **not a founding retry** — nothing is carried forward |

Rejection is caller-side and uniform: check the per-code ignore flag, and either
carry on or stamp a reason, increment a counter, and return the discard signal.
Fifty-two of the fifty-three codes are guarded by that flag. Nine live in civ
placement — four prehistory-cave codes, and four about the entity pool being
unusable.

**One is unguarded and it is a DF defect: the bad-farmer code always rejects.** Its
Ignore toggle is drawn on the advanced-worldgen screen, written by the UI, and read
by nothing. **A control wired to nothing.** Recorded, not reproduced — same
treatment as the dead current-owner scalar, and the second instance in this entry
of Bay 12 shipping a surface for a decision that was never implemented.

**D19. We do not discard worlds. The ignore path is our only path, so recording is
mandatory rather than optional.**

DF can throw a world away and regenerate on a new seed because its worldgen is fast
and runs before play. **Ours cannot**: the terrain is Minecraft's, the seed is the
player's, and it exists before our simulation starts. Discard-and-regenerate is
untranslatable here — not because the mechanic is unclear, but because the thing it
discards is not ours to discard.

That forces the tier structure down to two: **retry via the cursor, or proceed
short.** And because proceeding short is no longer an opt-in a player chose but the
only available outcome, **the silence DF tolerates becomes unacceptable** — which
is D11.

**This is the entry's clearest untranslatability argument**, and worth writing up as
one: DF's rejection machinery presumes ownership of the world it validates. We
validate a world we did not make.

---

## Spacing — one hard rule, one tile

**Nothing anywhere compares a candidate against another civilization's sites.**
The single hard rule is `region_map_entry.flags` bit 3 `has_site`, granularity one
tile, same for same-civ and different-civ. Two civs may legally sit on adjacent
world tiles.

Founding has no radius of its own. The three things that look like spacing:

| rule | radius | scope | effect |
|---|---|---|---|
| `has_site` | same tile | every site in world | hard reject |
| reclaim window | 6 Chebyshev | any site there | **reclaim, not reject** |
| death-trap avoid | 5 Chebyshev | civ's own death-trap coords | skip tile |
| market shadow (expansion) | 4 Chebyshev | civ's **own** sites with a market | abort attempt |
| market grant (35b) | 7 Euclidean | every market in world | deny market |
| territory stamp | 16 disc | — | not a gate |

**My crowding-emergence guess was half right and the correction matters:** spacing
is emergent, but not from `civs_received` — that only shapes region choice at
year 1. It is emergent from tile scoring plus territory adjacency.

**The architectural consequence:** every founding rule is either a single-tile bit
or a ≤6-tile box. Both answerable from a small neighbourhood, **no world-wide
index required.** Founding stays cheap on our side for the same structural reason
it does in DF, rather than by our choosing a cheaper design.

`finder_rank` doubles as the visited marker and also appears in the tile score as
`+40 − finder_rank`. The field earns twice; do not add a separate visited set.

---

## Naming

Founder's language, **eager, at creation**, before pos and before id.

- Lexicon is the founder template's `[TRANSLATION:…]`, resolved by linear memcmp
  over the global translation vector, per name, cached nowhere.
- **Site names come from symbol slot 0 OTHER, not slot 2 SITE.** `language_name_type
  4` falls to the jump table's default arm. Slot 2 serves the site-*holding
  entity* at types 12/14/15/39. Vanilla confirms it: only PLAINS declares
  `SELECT_SYMBOL:SITE`, and that is a government name.
- Everything else feeds slot 0 through `SELECT_SYMBOL:REMAINING` minus
  `CULL_SYMBOL:ALL` — dwarves ARTIFICE+EARTH, elves NATURE+FLOWERY, goblins EVIL.
  Directly transcribable, and it is what makes settlement names read as belonging
  to their people.
- **Regions get none of this.** Region and river names pass `lang = −1`, which
  collects ≤20 non-`GENERATED` translations and picks **uniformly at random**. A
  valley is named in a coin-flip language, by different code, years earlier.

---

## Design decisions

### Taken

**D1. Site before civ, on the year-1 placement path.** Rework Entry 58's founding
order. No civilization is minted by *that pass* until a site is secured.

*Landed in F1.2, and it was larger than a reordering.* Sites were minted during
region founding, which runs after the world tier's years, so no site existed
during history at all — the task moved site creation into history rather than
merely ahead of the civ mint. `CivFounder` now runs the whole block: region score,
`SiteAllocator`, the depth stamp, `Civilization.founded`, `GovernmentMint`, the
two links, the territory pair. **The seat pool went with it** — see the guards
below and §1.

**Scope this deliberately.** It is a property of the year-1 placement transaction,
**not a global invariant on entities.** Nomadic groups and outcast bands are born
siteless by design (§14), and a civilization that loses every site persists. An
implementation that makes "no entity without a site" unbuildable at the type level
blocks those entity types permanently and will look correct until someone tries to
add them. **The site belongs to the year-1 constructor, not to the entity.**

**D2. The shared RNG stream is adopted.** The selector's draw count is
terrain-dependent and unbounded, so the tile pick sits behind a variable-length
prefix. DF ships isolation elsewhere (site realization, feature shells) and
**declines it here**, and the call-site census makes that a choice rather than an
oversight.

The bill is paid in test discipline instead: **civ placement is verified by
whole-run comparison against a stored census, never by counts.** This is the bond-drift
defect class exactly — pairings move without counts moving — and no test asserting
totals can see it.

**Census granularity — settled.** The census records, per world, an ordered list of
`(civ template, race, site key, site type, founder figure keys in mint order)`. Not
every field of every record, and not a subset chosen for stability.

The rule that picks that set: **a field belongs in the census if a change to it
would be a change to the world's history.** Site position, who founded what, and
which figures came out in which order all qualify. Derived indexes do not — they
are recomputable from what the census already holds, so including them only creates
a second thing to update. Fields written by later systems do not either, since a
census that moves whenever an unrelated entry lands is one people learn to
regenerate on sight, which is worse than having none.

**The census is regenerated only alongside a deliberate mechanic change, and the
regeneration is a changelog line.** A red census is a finding until someone writes
down which mechanic moved and why.

*Landed in F5.1. The tuple is recorded as written, with one field added rather
than substituted: the site's **position**. Our site key is
`SiteId.ofWorld(seed, ordinal)` — a pure function of the world seed and a dense
ordinal, so it is the same uuid whatever the founding does with it, and a census
carrying only the key would be blind to exactly the drift D2 is about. Where a
civilization was seated is the field this rule names first, so it sits beside the
key rather than in place of it. What the census cannot see is bounded and stated:
its worlds are surveyed as `UNSURVEYED` over a hand-written ground, because a unit
test has no chunk generator, so a change to the survey itself moves nothing here.*

**D3. Population is a scalar with a race tag; named figures are withdrawals.**
Rework. The anonymous layer and the population number are the same object, which
is what makes it cheap: we were going to build a population number anyway.

**D4. The vacancy pass may withdraw from the anonymous layer.** One call site, and
it buys continuous non-kin injection into the named population forever. This is
the piece with no counterpart in our tree and the one that still works at year 200.

*Landed in F3.2 as the fifth mint door: the decrement and the named figure are one
call, so an implementation cannot write half of it. What is ours rather than DF's
is the candidate test above the fallback — alive, adult, holding no office —
because DF scores against position requirements we have no table for; **one office
each** is what makes the fallback reachable at all, since a polity of ten with
three seats would otherwise seat the same person three times and never name a
stranger.*

**D5. Ten unpaired adults, not k couples.** See the ceiling section below.

**D6. Ids stay SHA-256 keyed digests.** DF's monotonic global counters plus a child
registered ahead of its parent with no rollback are exactly the state that cannot
be reconstructed in a regenerate-on-demand world. This divergence was already
shipped; it now has its argument written down instead of being a shipped decision
nobody questioned.

**D7. The lexicon lookup is keyed, not memcmp'd.** Divergence with an argument: DF
re-resolves the translation token on every name because its civ count is small and
bounded. Same result, different cost, no mechanic lost.

**D8. Templates are immutable after registry load, and hold every site-shaping
list.** `entity_raw*` is stored verbatim and never cloned — which is what makes
the civ quota count by pointer equality. A template is genuinely shared state,
dereferenced live at founding, never snapshotted onto the civ.

**D9. "Race → default site type" is retired as a mechanic.** Entry 34's five-row
mapping is a vanilla data coincidence. Nine animal-person races share one template
and all found Towns. The table stays in the docs as *what vanilla declares*, never
as *how the type is derived*. **Check what Entry 58 shipped:** if any site-shaping
default landed on `Race` rather than `CivTemplate`, that is a divergence with
nothing behind it, invisible until someone writes a mod with two templates on one
race.

**D10. A template omitting a list fails to load rather than defaulting to empty.**
The animal-people finding is a footgun: an all-false `likes_site` is **maximally
restrictive**, not neutral, so those civs can never pass the reclaim filter and
always create. **Absence of a declaration produces the most aggressive behaviour
in the game.** Our loaders already swallow validation silently in three places
(the open item from Entry 5b); this is what that costs.

**D11. A shortfall is recorded, always.** ~~The shortfall is order-dependent
because the pool is pre-shuffled.~~ Struck; the reasoning was wrong but the
decision survives, for a better reason.

Under-delivery is reachable by exactly one route: a player flipping a placement
failure from Reject to Ignore, which destroys the resume cursor and lets the world
proceed short. **DF's own handling of that route is the defect** — no reason is
stamped, no counter increments, no line is logged. *The only trace is a counter
that never went up.* Same class as the blank world 0.10.0 shipped: correct state,
no reader can see it.

So the report is not about the sizing screen after all. **Whenever the ignore path
is taken, what it cost is written down** — requested, placed, and why the rest were
not. That is the whole of D11 now, and it costs one log line.
**Decide after Q25, not before.**

**[PAID in F4.2], and it cost more than a log line.** A log line is the operator's
copy and there is no operator at world creation; the founding is over and the
loading screen is gone by the time anybody asks. So the three facts go to the save
(`FoundingOutcome`, its own small file beside the world's age) and are read back by
`/dwarfcraft sizing` and `/dwarfcraft civs`. **None of them is recomputable**: the
dial is a mutable game rule, and the cause was a reading of a pool and a terrain
that lived for one placement.

**The reason turned out to have two readings and F1.4 is what reopened the second.**
Nobody left to place is the loaded packs'; nowhere to stand is the world's. Writing
one sentence for both would send a player to edit a datapack about their terrain.
And the second reading was not proceeding short at all — it raised the packs' reject
reason, which the shipped policy Rejects and no attempt can stop raising, so it
*terminated world creation*. It raises nothing now, which is D19 taken literally:
there is no other world to go and get.

**D12. A link is one object with two indexes and a stamped meaning; ownership is a
predicate over a list, never a field.** Adopted, and it is the decision with the
longest reach in this entry.

The shape lets DF express provisional, lapsed and overlapping claims on one site
with **no null state** — a lapsed claim is a link with `former_flag` set, not an
absent link, and two entities may hold links to the same site simultaneously
without either being wrong. That is precisely what on-demand regeneration needs,
because a region can be re-derived before its claimants are.

The counterpart is that a site carries **one** scalar — `civ_id`, who built it —
and **no** current-owner scalar. Who holds a site now is derived from the link
list every time it is asked. Store what cannot be recovered; compute what can.

**Do not add a current-owner field "for convenience."** DF has one, wired to
nothing, persisted every save. It is the field that eventually gets read as truth.

### Candidate divergence, filed with the argument it would need

**Regional toponym coherence.** DF refuses to let a region and its settlements
share a lexicon, and that is a real missed affordance for a Minecraft-like.

**Not taken, and the untranslatability test does not apply** — DF's mechanic
translates fine, we just don't like the output. There is also a mechanism reason:
our regions exist before any civ does, so a region cannot borrow a founder's
language without inverting the order, and picking a region language up front means
the first civ to settle there either matches by luck or clashes. DF's answer at
least has the virtue that the clash is honest — the land was named by whoever was
there first, in their tongue, and the newcomers named their town in theirs. That
is the actual history of most toponyms.

*Revisit against a running world, not a prediction* — specifically, once a player
can walk from a region to a settlement and hear both names.

---

## The births ceiling — the diagnosis was one layer off

**Struck:** *"more founding couples per site"* as one of the two fixes on file. It
is the wrong fix. Seeding k pre-married couples produces exactly **k closed
lineages**, which is our current failure with a bigger constant.

DF's protection is four properties, none of them a tuning constant:

1. **The cohort is a pool, not pairs.** Ten unrelated mixed-sex adults is a
   near-complete marriage graph. The candidate pools are rebuilt from scratch each
   sweep and a random pair drawn. **Adopt — this is most of the fix.**
2. **Continuous non-kin injection into the named layer.** The vacancy pass mints a
   stranger out of the anonymous population, by construction. Not a founding
   event — it keeps working forever. ~~**We have no anonymous layer, so we have no
   strangers.**~~ **Struck at F3.2:** F1.3 made the layer and F3.2 made the door
   into it. See D4.
3. **The incest filter stops at siblings.** Parent↔child and shared-parent only,
   **cousins legal. Ours is already exactly this** — parent↔child, full and half
   siblings, no transitive walk, one eligibility reader, one rule shared by
   proposal and re-validation, and a named regression test pinning it. **Q27 closed:
   not the divergence, and no change.**

   **My suspicion was wrong and the inversion is the useful part.** I expected an
   over-deep filter strangling generation 3. The filter is correct, and *that is
   why the ceiling bites*: with one founding couple, every second-generation pair
   shares **both** parents, so a correct filter rejects all of them. **The gate is
   working; the pool is empty.** A shallower filter would not have rescued it
   either — by generation 3 of a closed lineage everyone shares a parent, not
   merely a grandparent, and sharing a parent is exactly what the rule catches.

   **This confirms D5 as the fix rather than leaving it hypothesised.** Ten unpaired
   adults is not a mitigation of a too-strict rule; it is the input the correct rule
   was always waiting for.
4. **The birth quota is site-scoped, not per-couple** — `min(30, infra/50 + 1) −
   |nemesis|`, drawn uniformly over all eligible couples. 2–3 pregnancies per
   sweep at founding. **Adopted (D20).**

**Sequencing note:** property 4 belongs to the births system, not to this entry. But
it is blocked on nothing, and it should be reworked **in the same version as
founding** — otherwise the founding change is measured against an unfixed
downstream and looks like it did less than it did.

**Where the ceiling now stands.** Properties 1 and 3 are settled — the pool fix is
D5, the filter is already correct. ~~**Property 2 is confirmed absent**~~ — it was,
and F3.2 built it: our top-up mints actors against category floors, which is DF's
*stages 6/7* and not the office-vacancy promotion, so the promotion is a door of
its own rather than a widening of that one. There is still no migration package at
all. **What is left of D4 is the caller**: the door works and nothing opens it
until a pass exists that knows which seats fell empty this year.

**D20. The birth quota becomes site-scoped, in the same version as founding.**

It is not a different rule from ours — it is ours with a budget on top. Both draw
couples at random; DF stops once a settlement already holds enough named people.

**Why the budget is the point.** Ours compounds: more couples, more births, more
couples, and across three hundred simulated years that curve does not flatten.
Every one of those people is a persisted record with parents and a lifetime. DF's
ceiling is tied to the site's development, so the cost of a settlement is knowable
in advance rather than a function of how the dice fell — **and a growing settlement
earning more named residents is a piece of story we currently get for nothing.**

**Nothing is lost at the small end.** One couple gets roughly one chance a year
under either rule. The divergence only appears at scale, which is precisely where
ours misbehaves.

**The wrinkle, recorded so it is not a surprise in a running world.** Because the
roster size is subtracted, births slow as a settlement fills and can stop outright.
A town where nobody has had a child in twenty years is odd to stand in. That is the
price of the ceiling and it is worth paying — **but if it reads badly once a player
can walk there, the fix is to let the ceiling climb faster with development, not to
remove it.** Revisit against a running world, not a prediction.

**Q30 is closed by this decision** — our quota does not need reading first, because
it is being replaced either way.

**The measurement that settles it, after implementation:** distinct figures ever
added to a site's marriage pool, against its founding cohort size. If the pool
never exceeds the founding families' closure, property 2 is the cause and no amount
of founding population fixes it. Run on our world, not parsed from DF.

**One thing already verified faithful:** proposal is one attempt per site per year
at roughly one in three with no re-rolls, and DF's phase 1 is the same shape and the
same rate. Rule and rate both correct, so the ceiling is not a throughput problem.

---

## Guards — written before the things they guard

- **Exactly four callers of the site allocator**, of which **exactly one passes
  `start_biome`** and three pass `settlement_biome`. A fifth caller, or one
  passing the wrong array, is the failure this exists for. Names the stage-8
  package that does not exist yet, so expansion lands already accounted for
  instead of someone widening the door later for good reasons.
- **No template declares the Cave default site type.** Fails when kobolds land and
  points directly at the adoption arm that is owed, rather than letting someone
  quietly reach the dispatch.
- **One `entity_population` and one `world_site_inhabitant` per founded site.**
  Assertable at the allocator. *Landed in F1.3, as the type rather than as a test:
  the establishing door takes one race beside one count, so there is no second
  record a founding could write.*
- **Founder roster is exactly 10 after founding, officeholder included.** Not a
  count of cohort members. *Landed in F2.9, and asserted twice: once against the
  founding's own roster and once against `WorldHistory.rosterOf` rebuilt from the
  committed record, because the two are different code over different data and an
  uncommitted cohort would make the first agree with itself.*
- **A site with no maker renders.** `civ_id` is nullable by design — seven of DF's
  creators leave it unset. Assert the site report and any provenance query survive
  it, alongside the siteless and seatless cases.
- **The depth pair is stamped by the caller, never by the allocator, and the two
  founding doors stamp differently.** Assert the values per door — the allocator's
  own value fails the gate that reads it, so a test that only checks "depth is set"
  passes on the broken case. *Landed in F1.2 for the year-1 door, per type:
  `(0,1)` for a mountain hall, `(0,4)` for a dark fortress, `(0,0)` otherwise, and
  the land-holder link asserted to agree with `Depth.holdsLand()` on each. The
  expansion doors' arms land with expansion.*
- **Every headcount decrement is paired with a live named agent.** Assert the pair,
  not the decrement — an unpaired decrement produces spurious extinction that
  presents as a dissolution defect and will be debugged in the wrong system.
  *Landed in F1.3, and first exercised by a founding in F2.9: the year-1 door
  seeds the headcount and every one of its ten names is a debit against it, so the
  `CivFounded` door's "nobody pays" arm is gone and the settlement is short exactly
  ten afterwards.*
- **`biome_support` is int32 and the two biome bool arrays are distinct types.**
  Confusing them should be a compile error, not a test.
- **Civ placement reproducibility is checked by whole-run census comparison**, never
  by counts. See D2. *Landed in F5.1 as `PlacementCensusTest` over four worlds,
  compared entry by entry on every build against the checked-in
  `placement.properties`.*
- **The year-1 placement pass mints no civ without a site.** Scoped to that pass —
  the site is a parameter of the year-1 founding transaction, not of the entity
  type. ~~No civ record exists without a site.~~ Struck: siteless entities are
  normal, and a type-level constraint would block nomads and outcasts forever.
  *Landed in F1.2 as both halves:* `TheYearOnePassSecuresASiteFirstTest` asserts
  every civilization the pass produced stands on a site it built, **and** that
  `Civilization` carries no `site` field for a later pass to require.
- **A siteless civ is renderable and live.** Assert the roster query, the report,
  and the dissolution predicate all survive a civ whose every link is archived.
  *Landed in F4.3:* `ASitelessCivIsRenderableTest` asserts all three against a
  civilization whose seat and land-holding have both been cleared, and the report
  gained a `sites:` block so that a civ tied to nothing and a civ whose ties lapsed
  no longer render identically.
- **The site allocator writes no entity-site link.** A freshly minted site has no
  affiliation. Assert it at the allocator, because the natural implementation
  stamps the founder's link while it has the founder in hand.
- **Territory is recomputable from the site list.** A test that rebuilds both
  bitmaps from scratch and asserts they equal the incrementally-stamped ones. If
  they ever diverge, something has written territory without a site behind it —
  which is the only way this mechanism can go wrong. *Landed in F2.7.*
- **A civ has no scalar seat and a site has no capital field.** The seat is the
  link carrying the `capital` bit. Assert the query exists and that at most one
  link per civ carries the bit — the relocation routine clears across *all* links
  before setting, and an implementation that sets without clearing gives a civ two
  capitals with no error anywhere.
- **No link is ever deleted and no flag is ever dropped without being archived.**
  A test that clears a flag and asserts it is readable from the archive word
  afterward. Written as a round-trip rather than as an absence, because "nothing
  deletes links" is green on a tree where nothing clears flags either.
- **A seatless civ is renderable.** Folded into the siteless-civ guard above —
  same defect class as the blank world: correct state that no reader can express.
  Interregnum and landlessness are both states, not errors. *Landed in F4.3, and
  seatlessness turned out to be two states:* `SiteLinks.everSeatedAt` is the archive
  word's reader, so a capital never held and a capital sacked no longer print the
  same line.
- **The stamp radius is one named constant.** A 16 appearing in two places is the
  defect; the neighbourhood-load distance and the influence radius are the same
  number and must be unable to drift apart. *Landed in F2.7:*
  `RegionNeighbourhood.LOAD_DISTANCE_REGIONS` is defined as
  `TerritoryStamp.RADIUS_REGIONS`, and a source scan asserts it reads it rather
  than repeating the literal.
- **Exactly two link objects after a year-1 founding**, whether or not
  `HAS_LAND_HOLDER` is set. Three means the capital stamp created instead of
  getting; one means the government link is missing. *Landed in F2.5 against the
  writer and in F1.2 against the real door; both are kept, because they fail on
  different changes — the writer's on the get-or-create, the door's on the call
  sequence.*
- **One link writer, get-or-create.** No second minting door. A caller that
  constructs a link directly bypasses the sorted insert and the site-side index at
  once, and the failure is invisible from either side alone.
- **A site has no current-owner field.** A source scan asserting the *presence* of
  the derived ownership predicate and the absence of any scalar it could shortcut.
  Written this way round because "no field stores the owner" is trivially green on
  a tree where nothing answers ownership either. *Landed in F2.5 at the site record
  and in F2.8 at the one reader that has a field to fill:* the created-site event's
  mint takes no `EntityId` at all — a reflection scan over its doors, beside a
  source scan for the `holders(` call — so an owner cannot be handed in even
  correctly.
- **Nothing writes `start_hr`, `end_hr`, `former_flag` or `entity_cache_index` at
  founding.** Same shape — assert the presence of the fields that *are* written
  alongside the absence of the ones that are not.

---

## Holds, with triggers

| held | trigger | note |
|---|---|---|
| Cave-adoption arm | kobolds / animal people | No vanilla-equivalent template of ours declares CAVE. No field, no stub. Guard above. |
| `[UTTERANCES]` name bypass | kobolds | Creature flag bit 88, raw generated string. |
| Death-trap avoidance | **conquest** (trigger now named) | A civ that loses a site to conquest marks that tile, then avoids it within Chebyshev 5 in future target searches. Complete loop, but the writer is conquest — held until conquest exists. |
| Town `HAS_LAND_HOLDER` arm | markets | Behind the market gate. |
| ~~The two site seeds~~ | **resolved — see D17** | No field, no stub. Derived from the site key on demand. What realisation *must* store is `first_seed`'s output (resident count, brood identity), which is promoted to fact and is not recomputable. |
| ~~Region survey — area, savagery, boundary, alignment, mountains~~ | **resolved — F2.10** | `RegionSurveyor` subdivides each region into 16×16 survey tiles and counts them off the chunk generator without loading a chunk. Area and mountains are read off Minecraft; savagery and alignment are shipped biome tags, because DF's fields for them have no counterpart at all. The `+100000` override and the mountain arm now fire in a generated world. **The pool split did not land with it** and now has its own argument (§59.1); the erasure's producer is still the tile selector. |
| Median-mode selector | site realisation | DF wants placement jittered and realization stable. Recorded so realisation does not decide it by accident. **F2.3 samples unjittered**, so there is nothing yet to stabilise. |
| River presence in the selector | knowing the term's sign | The entry records that `FUN_01ef9380` tests two int16 river sentinels and *not* what it does with the answer. Implementing it means choosing whether a river attracts or repels, which is design inside a transcription. F2.3's fourth reject is the elevation half alone. |
| A persisted tile position | site realisation | A site records the region it stands in; the selector's tile is founding-time only. Realisation is where a settlement needs a block, and it should pay for the save migration. |

---

## Authoring bill — transcription and mapping, not design

- ~~**`biome_support`: 51 int32s per template.**~~ **Paid in F1.4.** A weight
  table keyed by Minecraft biome id rather than 51 slots, crude values, its own
  type so it can never be read as a filter. **`origsavagenum` and `savageboundnum`
  are paid in F2.10** — counted off a real survey, with savagery standing in as a
  shipped biome tag because Minecraft generates no field like it. **`finder_rank` and
  the world-size term are still missing, and F2.3 shipped the tile scan without them
  on purpose** — a term invented to fill one of those slots would be a scoring rule
  derived backwards from whatever the world happened to be able to answer, which is
  the failure this document keeps naming. `savagery` as a *band* is still missing and
  is the same bill, because a per-tile 0–100 number needs a per-tile producer.
- ~~**`start_biome` / `settlement_biome` per template**, with the three-token
  lattice.~~ **Paid in F1.4.** Both arrays are authored and required; the lattice
  is not, because we have no tokens — a file writes the two lists it means. The
  dwarves are the one shipped people whose founding list is narrower than their
  settling list, which is the distinction vanilla DF also uses exactly once.
- ~~**`likes_site` / `tolerates_site`: 11 bools each per template.**~~ **Paid in
  F1.4**, as lists of site type ids rather than bools, there being no site-type
  table to index. A template must tolerate what it founds; nothing else is
  cross-checked.
- **Symbol selections per template** — ARTIFICE+EARTH, NATURE+FLOWERY, EVIL, and
  the `CULL_SYMBOL` subtractions. **Still owed.** It is a naming bill rather than a
  site-shaping one, and F1.4 deliberately did not take it.

**Also paid in F1.4, and it was not on this list:** DF's template flags 18/19 and
51/52, which gate the site mint's farming and orchard ladders. F2.1 shipped the
terrain arm without them and said why.

**The finding the authoring pass produced, worth more than the values.** DF's
biome and site arrays default all-zero and its tokens only ever set bits, so
**empty and unspecified are opposite**: an entity mentioning none of them may
found nowhere and will live nowhere. That is a real state and it is the one a
forgotten line produces, so every field is required and `[]` is a deliberate
"nowhere". `biome_support` is the exception and it is a *weight* — empty is
neutral there — which is why the two sit in different types.

---

## Open questions

**[RESOLVED in F1.4] — the authoring bill's depth.** The crude mapping, refined
once a running world shows where civs actually land. Structure was what the entry
could get right; a weight cannot be judged before a world uses it.



---

## Deferred to the expansion entry, recorded so it is not re-derived

**Note on ordering:** expansion no longer comes next. **Migration does** — a civ
founds a new town by moving ten to twenty people into it, so expansion is a
migration operation with a founding attached. Building expansion first would mean
building the moving part twice.

Two doors on **one allocator** (not two mechanisms end to end):

- **Door A** settles a **pending target** the civ remembers — a place it lost. Hit
  within a ±6 window → *reclaim* event on the existing site; miss → create. This
  is a mechanic with narrative output for free, and it lands on Q17/Q18: a civ
  holding a pending target is a civ with something left to do, which is not the
  same as a civ with no sites.
- **Door B** is expansion, dwarves-only in vanilla.

The gate, both doors, from a snapshot taken at function entry:

```
surplus += max(0, c − 20);  big += (c >= 50);  small += (c < 50)
found iff surplus > 54 AND big/2 >= small
```

- **The cap is the code shape** — two settlements per civ-year because neither door
  sits in a loop. No counter, no budget field. An implementer reading "max 2 per
  year" will reach for a counter, and the counter is the thing DF does not have.
- **New sites seed at 45 + u(0..10)**, straddling the 50 line on purpose: ~55% of
  the time the new site is immediately `big` and the civ may expand again, ~45% it
  is `small` and the civ is blocked until that site grows. **A stochastic growth
  brake with no random roll in the gate** — the randomness is in the seed, the gate
  is deterministic arithmetic over it.
- **The counting filter is stricter than "the civ's sites"** — only sites whose
  populace is the civ's baseline group count. Conquered sites with a foreign
  populace count toward neither. A civ that conquers widely does not thereby
  unblock its own expansion.
- **The emigration harvest is downstream of the decision**, not an input to it:
  10 + u(0..10) figures moved into the new site *after* the gate. `surplus > 54`
  and a harvest of 10–20 are the same currency — **an implementation that adopts
  the gate and skips the harvest gets a rule with no economy behind it.**
- **Q29, still open and the expansion entry's blocker:** what pushes an *existing* 45–49 site
  past 50? The harvest fills new sites. If nothing routinely moves that number,
  every civ founds one extra site and stops permanently — a world that looks like
  it has an expansion system and does not.
  **Candidate from Q26, not yet a claim:** market promotion adds 100 per town
  infrastructure level to the site's population scalar. That would clear the 50
  line in one step. **But the gate reads the inhabitant count, not the scalar**, and
  the two diverge after founding as withdrawals and casualties land on one and not
  the other. Whether promotion propagates is the thing to check — do not record it
  as the answer until it does.

Also deferred: the two founding populations differ 2:1 (90–110 at year 1, 45–55 at
stage 8), which is what makes the first site permanently `big` and every later one
marginal.

**Link ordering varies by birth, and the variants are not smoothable:**

- **Doors A and B add nothing beyond the government mint** — both tails run
  territory, then the inhabitant seed, and write no further links. **No capital
  stamp**; that is a separate, untraced pass.
- **A Monument gets one civ link and no government at all.** Out of scope for both
  entries, recorded so it is not assumed.
- **The Fortress birth inverts the order** — the civ link is written *before* the
  government mint, so there it is link 1 and the mint's parent call is the get.
  Reproduce as its own arm rather than smoothed, per T3.5.

**Closed by Q22:** a door A/B settlement's civ link never acquires `capital`. The
stage-8 election runs only for a civ that has none, and year-1 founding always sets
it. A seat moves only by being lost, or by a player monarch arriving.

**The pending target's full lifecycle, exhaustively censused:** ten write sites
across seven functions, and **exactly one of them sets a target.** Everything else
writes `−1` or `0`. So:

- **Nothing sets a target in response to losing anything.** Loss *is* a writer, but
  purely suppressive: when a site is conquered, the civ that owned it marks that
  tile a death trap and **drops its pending target if that target is within
  Chebyshev 5 of it.**
- **That closes the death-trap loop.** §Spacing had death-trap avoidance as a real
  mechanic with no known writer. The writer is conquest, and the two halves are one
  mechanism: *a civ steers away from where it was beaten, and abandons plans it had
  made near there.* Held until conquest exists, but no longer a loose end.
- **A civ that already has a target never re-searches** — the search routine
  tail-jumps into the revalidator, so an existing target is only ever re-tested.
  Intent is sticky.
- **The target tile is a uniform draw over the candidate arrays, not the
  best-scoring survivor.** Worth noting because year-1 placement scores then
  tie-breaks; DF is not uniformly score-based, and assuming it is would produce a
  reclaim mechanic that always picks the best site rather than a remembered one.

**And the target is not read by the dissolution predicate.** Liveness (§14),
siteless persistence (§14) and settlement intent are **three mechanisms sharing one
trigger, not one mechanism** — which is the same shape as this entry's other
label traps, one level up.

---

## T0.1 — Regenerable-object sweep

*Generalising the seat. Every field on every object the generator rebuilds, with a
verdict: move to the referenceable party, derive, or persist separately with a
reason.*

### What the sweep's universe is, established from the tree rather than the doc

`grep -rn "extends SavedData" src/main/java` returns **23 stores**. Everything this
mod persists is in one of them, and nothing else in the mod is durable. Against
that, `RegionCache` is the only thing that drops and rebuilds anything: `install`
evicts LRU, flushes if dirty, and re-entry re-runs `RegionGenerator.generate`
(§S6.3). `RegionStateData` is what a drop keeps, and it keeps **one integer per
region** — `lastSimulatedYear`.

So the regenerable set is exactly six types, and it is small enough to enumerate
completely:

| Type | Role |
|---|---|
| `RegionScratch` | the worker's buffer — where a pass writes |
| `RegionScope` | the annual machine's view of that buffer |
| `GeneratedRegion` | the frozen output, the only thing commit sees |
| `GeneratedRegion.PendingFigure` | one person in it |
| `SiteDraft` | one settlement in it |
| `LoadedRegion` | the resident handle over content + state |

`RegionState` is listed with them because it is the persisted *counterpart*, not
because it is regenerable.

**The test applied to each field is not "does it sit on a region."** It is: *is
this a pure function of (world seed, region pos, persisted Skeleton, the datapack
snapshot handed to the pass)?* A field that is may be derived. A field that is not
must be on the referenceable party or in a store — which is what the seat needed
and got.

**Coverage, stated because the negative claims rest on it.** Fields were taken from
the record headers and from every `private` declaration in `RegionScratch`,
`RegionScope`, `LoadedRegion` and `RegionState` — not from the design doc, and not
from a keyword search. Drains were checked by reading `RegionScratch.freeze()`
against `RegionScope`'s accumulator list, one by one. What the sweep does **not**
cover: vanilla chunk data — baked loot placement, physical shelves (§S2) — which is
regenerable in a different sense and is Minecraft's to own.

### `GeneratedRegion` — 14 components

| Field | Function of stable inputs? | Verdict |
|---|---|---|
| `pos` | yes — it is the key | **Derive.** The identity of the regenerable object, not a fact on it |
| `id` | yes — `pos.id(skeleton.worldSeed())` | **Derive** |
| `civilized` | yes — `skeleton.isCivilized(pos)`, off persisted `SkeletonData` | **Derive** from a persisted input |
| `simulatedTo` | **no** — depends on when a player walked in | **Persisted separately**, in `RegionStateData` (§S6.4). The rule's first application, predating the seat |
| `sites` | see `SiteDraft` below | **Derive**, with the pool as the persisted counterpart |
| `figures` | drafts; the delivery vehicle | **Persisted separately** — `FigureLedgerData` at install |
| `works` | global and permanent (§2.1) | **Persisted separately** — `ContentLedgerData` |
| `copies` | the whole of the copy count (§2.1) | **Persisted separately** — `CopyLedgerData` |
| `proxies` | the belief layer's bounded set (§2.4) | **Persisted separately** — `ArtifactLedgerData` |
| `displacements` | worked out where the dead are still visible | **Persisted separately** — `ArtifactLedgerData` |
| `bonds` | two ids and an int (§5.2) | **Persisted separately** — `RelationLedgerData` |
| `betrothals` | honoured by a later pass (§3.1) | **Persisted separately** — `MarriageQueueData` |
| `conceptions` | drained by the pass after (§4.3) | **Persisted separately** — `ConceptionQueueData` |
| `pregnancies` | carries the father's genes at conception | **Persisted separately** — `PregnancyQueueData`. The one row that is irrecoverable if dropped, and it travels |

Nine of the fourteen are already "persist separately with a reason," and every one
of those reasons is written on the record. This half of the tree has had the rule
applied to it exhaustively.

### `GeneratedRegion.PendingFigure` — 3 components

| Field | Verdict |
|---|---|
| `from` | **Derive/consumed.** Picks the door at install; a function of which of `origins`/`born`/`wild` holds the id |
| `origin` | **Consumed.** The debit target; the debit's result is in `PopulationPoolData` |
| `draft` | **Persisted separately** — `FigureLedgerData` |

### `SiteDraft` — 3 components

| Field | Verdict |
|---|---|
| `id` | **Derive.** `SiteId.of(regionId, ordinal)`, allocation-free and identical on every re-run |
| `capacity` | **Derive.** `SizingConstants.WORKSTATIONS_PER_SITE`, a constant, and mirrored into `PopulationPoolData.establish` at install |
| `population` | **Persisted separately** — the pool. **But drawn from the datapack snapshot rather than the seed**; see Watch item 1 |

### `RegionScratch` — 19 fields

| Field | Verdict |
|---|---|
| `pos`, `id`, `civilized` | **Derive** — as `GeneratedRegion`'s copies |
| `tables` | **Derive**, per-submit snapshot. Not seed-derived; see Watch item 1 |
| `owner`, `frozen` | Runtime guards. No world fact |
| `sites` | Drained to `GeneratedRegion.sites` |
| `unclaimed` | **Derive/consumed.** The pass's running headcount; its terminal value is the pool's |
| `people` | Drained to `GeneratedRegion.figures` |
| `origins`, `wild`, `born` | Drained into `PendingFigure.from`/`origin` at freeze |
| `nextFigureOrdinal`, `nextSiteOrdinal`, `nextWorkOrdinal`, `nextEventOrdinal`, `nextArtifactOrdinal` | **Derive.** Deterministic counters — the reason two workers building one region allocate identical ids |
| `simulatedTo` | Drained; persisted as above |
| `scope` | See below |

### `RegionScope` — 10 fields

| Field | Verdict |
|---|---|
| `region` | The buffer it is a view of |
| `name` | **Derive** from `pos` |
| `bonds` | Drained at freeze |
| `matches` | Drained at freeze |
| `bookings` | Drained at freeze |
| `expecting` | Drained at freeze |
| `library` | Drained at freeze — works, copy events, and the shelf the proxies are minted against |
| `mint`, `midwife` | Behaviour, not facts |
| **`roster`** | **Not drained. The sweep's one live hit — see below** |

### `RegionState` and `LoadedRegion` — the persisted counterpart

| Field | Verdict |
|---|---|
| `RegionState.lastSimulatedYear` | **Persisted separately** — `RegionStateData`, §S6.4 |
| `RegionState.everSimulated` | **Persisted separately.** Encoded as presence of the entry; empty and year-zero are different facts |
| `RegionState.dirty` | Runtime. Cleared by the flush that wrote the state and by nothing else |
| `LoadedRegion.pos` / `content` / `state` | The handle's three parts |
| `LoadedRegion.evicted` | Runtime. What makes a stale handle say so |

### The direction check — civ-layer facts that name a regenerable object

Every one of these runs from a **persisted party to a regenerable object**, and
none runs back. This is the shape the seat was reworked into, and it holds
everywhere else already:

| Fact | Held on | Store | Names |
|---|---|---|---|
| Where a civilization was founded | `Civilization.seat` | `WorldHistoryData` | a `RegionPos` |
| What a civilization claims | `Territory.Holding.regions` | `TerritoryData` | `RegionPos`es |
| Which seats are left | `CivSeats.remaining` | nothing — founding-attempt lifetime only; the outcome is `Civilization.seat` | `RegionPos`es |
| Where a figure lives | `FigureDraft.homeSite` | `FigureLedgerData` | a `SiteId` |
| A settlement's headcount | `PopulationPoolData` | its own | keyed by `SiteId` |
| Which regions are civilized at all | `Skeleton.extent` | `SkeletonData` | `RegionPos`es — and this is *why* a seat can be a region |

**Nothing in the region tier stores a `CivId`.** `grep -rn CivId src/main/java/com/dwarfcraft/sim/region src/main/java/com/dwarfcraft/sim/skeleton` returns three javadoc mentions and one `Optional.empty()` stub in `RegionScope`. The
seat was the only shipped civ-layer instance of the rule, and the sweep's live hit
is one layer down from the civ layer rather than in it.

### The finding — `RegionScope.roster`

**A fact stored on a regenerable object, not persisted, and by its own store's
admission not derivable.**

`ScratchActorMint.recruit` promotes somebody — a beast roused out of the wilds or a
hero recruited out of a village — and records the category and the year against
`RegionScope.recruited`. That roster lives in the scope. `RegionScratch.freeze()`
drains five of the scope's six accumulating stores and **not this one**; `GeneratedRegion` has no roster
component; `RegionCommitter` holds no `ActorRosterData`; and the figures themselves
go in through `QuotaMint`, which writes `FigureLedger` and nothing else.

The world-tier mint does the opposite. `LedgerActorMint` calls
`roster.assign(id, category, year)` into `ActorRosterData`. **The two mints
disagree about whether a promotion is a thing that happened.**

`ActorRosterData`'s own javadoc states both halves of the problem:

> Persisted rather than derived, by §S6.1's rule — a promotion is something that
> happened, and the whole point of §A3 is that the category is not recomputable
> from the figure's other fields.

and

> **Nothing writes it yet.** No shipped system promotes anyone.

The second sentence is false as written, and it is false in exactly the shape this
project's own rule warns about: *a guard asserting an absence is green in the
broken world it was meant to rule out.* `RegionFounding` runs every civilized
region's pre-history at world creation, those passes promote actors, and
`ActorRosterData` is empty afterwards.

**What it costs.** A hero recruited out of a village is a figure whose standing is
gone — their race is a people's, their profession is `UNEXPLAINED`, and nothing
else on the record says they were ever an actor. A beast's standing is
*coincidentally* recoverable today from the wild half of the race table, which is
precisely the re-derivation `ActorRosterData` says not to rely on and which this
project has already written a rule against.

**Verdict: move to the referenceable party.** The party is the figure and the store
is already built, already global, already resident, and already written by the
other mint. The shape is the one the other five have: `roster` drains
at `freeze()` into a `GeneratedRegion` component, and `RegionCommitter` installs it
into `ActorRosterData` behind the same idempotence — assigning a standing already
held is a no-op, so a region committed twice promotes once.

Not *derive*: the category is not a function of the draft, and the store says so.
Not *persist separately with a reason*: there is no reason to state, only a drain
that was never written.

**T0.1 is the sweep and the verdict. Building it is T0.3's**, and nothing about
whether that work builds or passes is claimed here.

### Watch items — same rule, different edge

**1. `SiteDraft.population` is drawn from the datapack snapshot, not from the
seed.** `RegionSites.found` draws races out of `RegionTables.races()`, which the
server resolves per submit. A pack that adds or drops a people changes what a
re-derived region founds. `RegionCommitter.install` skips an already-established
site outright and never compares the race mix; the pool keeps pack A's, the buffer
holds pack B's, and `RegionScope.races()` then describes people that region's pool
does not hold. The fact **is** persisted, so this is not a T0.1 defect — it is the
same rule's other edge: **a regenerable object rebuilt against different inputs is
not the object that was persisted.** Recorded here so the pack-reload pass has it.

**2. `References.Subjects.unsaved()` — the founding pass's subject pools die with
the worker.** Already accepted, with its recovery stated in `RegionScope`'s
constructor: the world's authors read history from the top the first time they
compose after the pass, which is one scan per author rather than one per work.
**Derive, with a stated cost.** No action.

### The rule, sharpened by having been applied

The seat's version was *a fact stored on a regenerable object is either persisted
separately or lost*. Running it over the whole regenerable set gives a sharper
form, and it is the form that found the roster:

**A fact enters a regenerable object through a writer and leaves it through a
drain. Count the writers and count the drains — a rule about where a field belongs
is checkable only as an equality between those two lists.** `RegionScope` holds six
accumulating stores; five drain and one does not, and no amount of reading what
each field *means* would have separated them; reading `freeze()` against the field list took
one pass and separated them exactly.

---

## T0.2 — When founding runs

*Naming the trigger point. Three candidates were on the table — world creation,
first load, first tick — and the tree already answers it; this section is the
census that reads the answer off the wiring rather than a choice made here.*

### The trigger, named

**The first server start of a level that has no world age.**

Concretely, and this is the whole of it: `ServerLifecycleEvents.SERVER_STARTED`,
registered in `DwarfCraft.onInitialize` after `SkeletonStorage.generateOnce` and
before the tick loop, calling `WorldFounding.foundOnce`. The event fires on
**every** start of every world; what makes it a founding is
`WorldAgeStorage.captureOnce` returning `founded`. So the trigger is a pair, and
both halves have to be named or the sentence is wrong:

| | |
|---|---|
| **when it is asked** | `SERVER_STARTED`, once per server start, always |
| **when it answers yes** | the overworld's `WorldAgeData` is absent — this start is the one that writes it |

**The event is re-armed, never consumed.** There is no "has founded" flag beside
the age, and there must not be: the age *is* the flag, asked of the record that
holds it. A second store able to disagree with the first about whether a world has
a history is the defect that store would exist to cause.

### Why not the other two

**Not world creation.** There is no level at creation time and therefore nothing
for a founding to be written into — no `ServerLevel`, no `SavedDataStorage`, no
stored Skeleton. The creation screen holds dials, and a dial is only a dial while
the world is being created; the moment it is written down it is the world's age.
The one thing that *does* happen before the level exists is
`reserveProgressOnce` on `SERVER_STARTING`, and it is not a founding — it derives
a throwaway Skeleton from seed and sizing purely to size the loading bar, because
the bar's denominator is fixed by the initial chunk load and a weight added after
that is a bar that steps backwards.

**Not the first tick.** By the first tick the initial chunks are loaded, the
loading screen is closing and a player is about to be in the world. Founding on a
tick would put the world's whole history behind the moment somebody could already
see the world lacking one — and it would spend that history inside a tick, which
on a dedicated server is what the watchdog kills. Every property the founding
relies on — no players, no tick rate to protect, a loading screen still open to
report into — belongs to the instant before the first tick, and `SERVER_STARTED`
is that instant.

### The second trigger, and it is not a start

A dedicated server has no world-creation screen, so its dials arrive at first
start as whatever the defaults are. `heldForOperator` — derived, never stored, and
exactly "a dedicated server whose world has never been founded" — makes the
`SERVER_STARTED` trigger fall through, and the real trigger there is an operator
running `/dwarfcraft pregen` (§A13). **So "when founding runs" has two answers,
one per distribution**, and they are one founding: both go through
`CivFounding.found`, in the same order, under the same streams. What differs is
only how the years are spent — one blocks the start, one slices across ticks.

### Compatibility with the resume model

The resume model is §15's D18 as built: a founding is a state machine whose
progress counter is its resume cursor, sliced under `PreGeneration.SLICE_NANOS`
on the command path. Four checks, and the trigger passes all four for one reason
— **it is a question asked of the save, not an event the save can miss.**

1. **The cursor's completion condition and the trigger's idempotence key are the
   same fact.** A founding is finished exactly when the world has an age, and that
   is what the next start reads. There is no second thing to keep in step.
2. **Nothing resumes *across* the trigger.** Within one run the cursor slices;
   between runs the founding starts again from year 1. That is safe because the
   founding is a pure function of the seed and the dials, committed over the top of
   itself — and it is *necessary* because the sliced path writes the age **last**,
   so an interrupted founding is a world with no age, which is precisely a world
   the trigger fires on again. Had the age been captured first, the trigger would
   read a founded world over a history that stopped halfway.
3. **The trigger, not a save, decides whether a founding is running.** Which is
   why the cursor is a non-persistent attachment: a save carrying one would restore
   a founding nobody started. This constrains the resume model rather than being
   constrained by it — **a resume cursor may never be persisted**, and the reason
   is here rather than in `PreGeneration`. *Held to in F2.4: `PlacementPass`
   has no codec, no `dataVersion` and no store — it is a local of whoever is
   founding, and the countdown that is its cursor lives and dies inside one run.*
4. **Anything a founding draws from is rebuilt per cycle, so there is nothing to
   resume.** The placement pool is refilled from the race registry each cycle
   (T2.4) and its quota tally lives with it; a rejected attempt writes nothing
   (`FoundingAttempts.Placing`), and the commit is on the far side of the verdict.
   Restart-from-year-1 is therefore not a lossy fallback — it is the same draw.

**The one asymmetry, and it is deliberate.** The blocking path does not restart:
`FoundingMarker` is raised before the years and cleared after the census, so an
integrated founding that stopped partway is **refused** on the next start rather
than founded again (§S3.2.4, T2.6g). Both paths agree that a half-founded world is
not a world; they disagree about whether it is worth re-founding, because on that
path the age was already captured and the client that created it is deleting the
level anyway. Resume is the command path's; refusal is the loading screen's.

### The rule

**A founding trigger must be a predicate over the save, evaluated on every start,
and its predicate must be the same fact the founding's last write establishes.**
An event that fires once is a founding that a crash can lose; a flag beside the
age is a second opinion about whether the world has a history.

---

## Working practices harvested from this entry

**In DF, a label is a naming convention, not a specification. Every scope, count
and slot is established by census.** Six instances in one entry:
`MaxSitePopulation` (not a cap), `settlement_biome` adjacent to `start_biome` (not
the same rule), `[CREATURE:…]` counted at file scope not template scope (14 vs 9),
symbol slot `SITE` (not for site names), `LIKES_SITE` (not a founding gate), and
`SeatOfPower` (a figure's workplace, not a civ's seat), and the per-type population
minimum (neither per-type nor a minimum).

**A structure dump's prose is a generalisation from correlated data, and it fails
where the correlation does.** "Monument 0, lair shrine 5, camp 20, others varying"
is an accurate observation of the immediates someone saw, and wrong as a rule:
camps take 20 on one builder and 100 on another. **The tell is that a claim of the
form *type X has value V* is checkable by finding a second builder for type X** —
and where there is only one, as with lair shrines, the generalisation is
unfalsifiable rather than confirmed.

**Adjacency of same-shaped arrays in the entity raws is not evidence of related
meaning — it is evidence they were added at the same time.** Twice here:
`likes_site`/`tolerates_site`/`biome_support`, and `start_biome`/`settlement_biome`.

**The cheap structural proxy returns something shaped like evidence, and only the
analysis that respects control flow separates structure.** Three instances now:
nearest-preceding-symbol address attribution (Entry 34c), backward-jump loop
counting and SCC (both this entry — 1,270 apparent loops, one 3,299-block
component; only dominator analysis separates real ones), and BFS reachability
inside a single SCC (returns true for every pair).

**A value read from one arm and generalised to all of them is a defect with a
signature.** Twice: the DarkFortress demon recorded as "the founding ruler," and
`symbols_major` base read off the Civilization arm alone.

**A bit index read off the wrong register half is off by eight and still
plausible.** `or $0x6,%ch` was recorded as bits 17 and 18; `%ch` is bits 8–15, so
it is 9 and 10. Both readings produce a sensible-looking flag pair, which is why it
survived. What caught it was an independent source agreeing on *semantics* rather
than on numbers — the named flags matched the gates they sit behind. **When a bit
index is load-bearing, confirm it against what the bit is for, not against another
transcription of the index.**

**A question can be closed twice and be wrong both times.** Q23 was closed on
"founded sites have no owner until conquest," reversed to "founding civ and current
owner are equal at year 0," and both were wrong because the field being reasoned
about was misidentified. Neither close was careless — each followed from a correct
reading of a real write. **What was missing was the census: one write does not tell
you what a field means, and a label from a structure dump is not a census.** The
thing that settled it was behavioural — no conquest path touches either field — and
that is the kind of evidence that identifies a field's meaning rather than its
contents.

**A census bounded by the pattern searched for is not a census.** Twice in this
entry, and the two failures are the same shape with different bounds.

*By encoding:* "exactly one clear site binary-wide" was wrong by a factor of three
— the scan covered immediate-form ops on memory, and two of the three clears
computed the mask in a register and wrote back a packed pair, so the instruction
being searched for never existed on those paths.

*By idiom:* the provenance-write census reported five non-constructor writers and
there are thirteen. The pass keyed on one addressing idiom and a couple of base
registers, so it missed both constant-store sites, the constructor's wide store,
and five ordinary ones.

**Both negatives were false and both looked rigorous** — a count, a scope, and the
word *binary-wide*. **When a negative claim rests on a search, the search's own
coverage is part of the claim and has to be stated with it.** A census that names
the instruction forms it covered can be checked; one that names only its result
cannot.

**An asserted count that happens to be right is still not a census.** The pending
target's write sites were on file as thirteen; the exhaustive pass found ten across
seven functions, and **the conclusion drawn from the wrong number was correct
anyway.** That is the dangerous case — the count was never load-bearing, so nothing
downstream broke, and the figure would have sat in the record indefinitely being
cited. Corrected counts matter even when no conclusion moves, because the next
question asked of that number may be one the number has to bear.

**A fact stored on a regenerable object is either persisted separately or lost.**
This generalises past the seat and is the sharpest test available for where a
field belongs in this architecture: if the object holding it can be discarded and
rebuilt, the field is not stored there — it goes on the referenceable party to the
relationship, or it is derived. DF never has to apply this rule, because its
regions are permanent; we have to apply it everywhere, and the seat is the first
place it caught a shipped decision.

**A return is not a termination when the caller is a loop.** I read civ placement's
early return as truncation — budget unspent, remaining civs lost — and built a
design decision on top of it. The function returns to a driver that calls it again
microseconds later, and the unspent budget is the *resume cursor*, not evidence of
abandonment. **Reading a function's exits tells you how it ends; only reading its
caller tells you what ending means.** The tell was available and I did not take it:
a state that is "left inconsistent" on failure but is also the thing controlling
re-entry is a cursor, not a leak.

**Safety by unreachability survives edits; safety by ordering does not.**
