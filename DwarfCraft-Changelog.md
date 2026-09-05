# DwarfCraft — Changelog

Handoff document. Covers the sessions that designed and built the Substrate,
Ethics & Values, the Annual Cycle, and Literature.

---

## First step in a new thread

Ask Claude Code for the current state of implementation before planning anything.
This changelog records what was decided and what was reported done — it is not a
substitute for reading the tree. Several items below were reported complete in
passing and never re-verified.

Suggested prompt:

> Read `CLAUDE.md` and the design documents in the repo root, then report the
> current state of implementation: which systems are built and tested, which are
> declared but empty, and which known gaps are still open. Flag anything where the
> code and the design documents disagree.

That last clause matters — the docs were revised mid-session and the code was
brought into line afterwards, so drift is the expected failure mode.

---

## How this file is numbered

One version per body of work, cut **when the work is built and its suite passes**,
not when it is designed. Unbuilt work sits under `[Unreleased]` and takes the next
number on the day it ships.

Section shape is fixed: **Added, Changed, Fixed, Removed, Notes, Research,
Measured** — omit any that are empty, never invent a new one, and never repeat one within an entry.

**A version may be cut with deliberate failures**, provided each is a `fail(...)` naming what closes
it and the entry lists them at the top. A suite red on purpose is a record; a suite red by accident
is a defect, and the difference has to be legible on a first build without reading the code. Scope belongs at the
top of an entry, above the sections, along with any decision deferred to a later
entry so the later pass does not re-litigate it.

*0.7.0 was cut retroactively.* It sat under `[Unreleased]` carrying the line
"design and research only — nothing built" above three hundred lines of shipped
code, a duplicated `### Measured` heading, and its sections in an order no other
entry uses. The number is what makes a body of work closed; without it, finished
work keeps accumulating in the same open section and the entry stops being
readable at exactly the point it becomes the record.

`mod_version` in `gradle.properties` is the counterpart. ~~It is currently 0.1.0
against this file's 0.9.0 — eight versions of drift, past the point where catching
up is a decision.~~ **Caught up, and it stays caught up:** it was set to 0.9.0 with
that cut and moves to 0.10.0 with this one, in the same commit as the entry. A
number here that the build does not carry is a label pretending to be a release,
and the cheapest moment to keep them together is the cut itself.

---

## Where this is going

Not a roadmap and not for publishing — stated intent, recorded so a new thread
doesn't have to infer it.

**Villagers are replaced, entity and all.** Dwarves, elves, humans, goblins and
the rest, with models and textures authored for this project. Vanilla breeding
goes with them — feeding two of anything produces no child, and births come from
the annual sweep and nowhere else.

*This overrides an earlier decision recorded here, and the reasoning behind that
decision still holds — it was simply outweighed.* Keeping the vanilla entity as a
carrier preserved trading, workstations and points of interest for free. The races
have to fight, mine and build, and a villager does none of those. **The bill is
therefore real and should be paid deliberately rather than discovered:** a
surveyed race mod that registered its own entities had to rebuild trading from
scratch and lost profession levelling, restock cycles, price drift, the Hero of
the Village discount and finite stock; jobs became a menu choice rather than a
workstation claim, so no lectern-to-librarian pathfinding and no job loss when a
block breaks. Each of those is its own decision — rebuild, or drop and say so. The
failure mode is not choosing, and learning which were dropped by playing.

*What survives from the villager work:* the race table is keyed by entity uuid
rather than by villager, so it carries across, as does forgetting a race when its
entity dies. The zombification carry becomes moot rather than wrong.

*And worth keeping in view:* the birth pipeline is complete and measured and
touches no entity at all. A world founds, marries, conceives and bears children
with nothing rendered anywhere. The entity work gives those people somewhere to
stand; it is not what makes them exist.

**NPCs have to leave home.** A knowledge pool is only as good as what gets into
it, and today nothing walks anywhere — so nobody sees a ruin, nobody hears a
rumour at second hand, and a book about a lost hoard has no author who could have
known. Travel is what makes the literature system's non-omniscient narration mean
something rather than merely be true: a writer who never left produces a thin
book because they know little, which is correct and dull. The interesting case is
the one who went, saw part of it, and got the rest wrong. This lands on the
rumour work in Entry 53 and on whatever gives a figure a position in the world.

**Races need to fight, mine and build**, none of which a villager does. Two of
those — live warfare and villager construction — are already deferred features.
The likely shape is extending the villager brain rather than replacing the
entity: activities, tasks and memory modules can be added by mixin, and mods do
this routinely. The parts that will actually hurt are that villagers carry no
attack attributes, that vanilla's panic and flee tasks run at high priority and
would need suppressing for anyone holding an axe — surgery on vanilla behaviour
rather than addition — and that mining needs block-breaking and pathfinding to a
target block, which the villager brain has no notion of.

*The animations are not part of that cost.* Swinging, mining and placing are all
animated on the player already; the work is driving those poses from a mob rather
than authoring them. Worth knowing before anyone budgets art for it — the
expensive half here is behaviour, not animation.

**Whichever entry takes that on must re-examine §9.1 explicitly rather than
inherit it.** If extending the brain turns out to cost more than a purpose-built
entity, that is a finding with an argument behind it. If it is inherited silently
and then quietly worked around, it is the drift this project treats as the
expected failure.

**Each race gets its own architecture.** Dwarven halls, elven settlements and so
on, rather than one village layout reskinned — which lands on the same site work
as the settlement layer below, and on Entry 34's finding that a site's type is
decided by which code path built it.

Art spec, so it is drawn once: a full-colour 64×64 base skin per race for
identity, plus **fully greyscale** part overlays — hair, beard, ears at minimum —
tinted at runtime. Greyscale is what lets one hair file serve every hair colour a
gene will ever produce. Drawn flat, with no shading baked toward a hue, or every
tint renders muddy.

**Villages become settlements inside civilizations.** Hamlets, towns, fortresses,
kingdoms — a village that belongs to something, has a history, and is named by
it. Most of this layer exists already: sites founded before the years run, reigns
and wars as dated spans. ~~Civilizations~~ ~~— **struck 2026-08: no civilization is
ever created outside a test.** The type, the work-list producer and the stages
that walk it all exist, and in every real world they iterate an empty list. Five
consumers are already waiting on it, and three files document the gap in place
rather than stubbing around it.~~ **Unstruck at 0.10.0: every world founds them, and
the work-list stages walk a roster.** What is still missing is the layer's connection to
the ground, and that is **site realisation**, already the largest item in *Not
working* and the same blocker that keeps books unfindable. It is one piece of
work that unblocks two systems — and it is now the only thing standing between a
civilization and a settlement that belongs to it.

**And it now carries the ceiling on births.** A settlement founded by one couple
cannot have a third generation — 84% of settlements are one couple, their
children are all full siblings, and the kin filter refuses every pair the site can
offer. This is not a marriage problem or a birth problem; both were measured
working. It is that a site holds seventeen living residents descended from one
pair with nothing moving between sites. The two fixes are **more founding couples
per site** and **migration**, and DF has both — its sites are founded with
populations across many households, and Entry 35c found household migration
between them. Whichever entry takes site population on should expect births to
start compounding the moment it lands, and should measure that rather than assume
it.

The open design problem there: vanilla ships villages, outposts and strongholds,
while Entry 34 finds eight site types decided by which code path built the site.
Mapping eight onto three under the adopt-don't-replace rule is its own entry
pass, not something to improvise inside another version.

---
## [Unreleased] — Two zeroes that are not the same zero, and nine settlements paying for thirty-six seats (V10.3)

V10.3. **The last two of the five things §11 owes at close, and with them the section is closed.**
This is the only one of the five that is a reading rather than a measurement: V10.1 wrote the rows,
and this is what they say. **No code changed except the regeneration's own log** — the two folds
V10.3 is owed were logged over the fills, and the finding in both of them is a thing the fills
cannot state: a seat nobody took writes no row (§7.5), so a
share of 402 cannot say that 72 offers came back empty, and a drain reported as one total cannot say
which rung of the ladder paid it.

### Changed

- **`SuccessionCensusTest#report` states the shares over offers and the drain per rung.** The arm
  shares now carry the 474 offers as their denominator with the 72 empty ones beside them, rather
  than dividing the 402 rows; the drain line splits the pools' counter into what the founding took
  and what the promotions did, reports the stock it was taken from, and counts the settlements
  standing at zero. **What the founding took is derived rather than read from a constant** — the
  counter's total less the mints — which makes it a check on the rows as well as a number: it comes
  out at 90 across nine settlements, which is §S3.3.1's officeholder and the nine founders beside
  him, once each. The checked-in file is unchanged by all of this, which is the point of the folds
  living in the log.

### Measured

- **Arm shares over 474 offers: heir 0, by-position 0, tier 2 61, tier 3 341, and 72 left empty.**
  **The two zeroes have different causes and are not interchangeable.** The **by-position zero is
  §1.2's shipped behaviour**: the arm requires a candidate to already hold one of the office ids the
  position names, no shipped office names a source, and an office naming none admits nobody through
  it — a gate with no producer, written down on `Office` rather than a template somebody forgot to
  fill in. The **heir zero is a world-tier fact, not a template one**: the arm was taken 19 times,
  on the two hereditary offices — 12 monarch, 7 druid — and all 19 read `no_children`, never a gate
  refusal and never a dead child. §11's worry ("if the heir arm is under a few percent, that is a
  finding about our office templates") is therefore **answered in the negative**: the templates and
  the gate list are not what holds the arm at zero, the absence of descent at the world tier is. The
  question this census cannot settle is whether the arm fires in production, where `CivSuccession`
  is handed the server-wide relation ledger, and that is worth answering before the arm is judged.
- **341 tier 3 fills is 85% of every fill — §1.2's "the cascade is the main road", measured** — and
  **every one of the 341 met a tier 2 pool of exactly zero.** Not once did the pool hold people and
  refuse all of them, which is what makes the mint rate a **population** fact rather than a filter
  fact, and hands the finding to the drain.
- **The drain per rung: 431 withdrawn of 908 established across nine settlements = 90 the founding
  took + 341 the promotions did.** Ten a settlement at year 1, one a mint thereafter. **The
  denominator is nine settlements, not the world's 614 sites** — succession reaches only a
  civilization's own sites (§7.3), and each of this world's nine holds one, so a promotion draws
  from a pool of one site with no second to fall to. A small number here is **narrow, not broken**.
- **Three of the nine are drained to zero** (94/94, 105/105, 99/99); the other six keep 65–86% of
  what they established. **That is where the 12 vacant seats and the 72 empty offers come from** —
  tier 3 has nobody left to sell, so tier 4 exits — and the 12 are exactly the four seats each of
  the three fallen polities, against 24 held by the six standing.
- **The three drained settlements are the three goblin civilizations, and 268 of the 341 mints are
  theirs** — which the rows and the pools' own counter agree on independently (66+66+66+70 tier 3
  fills; 298 withdrawn less their 30 founding). A goblin reign has a median of ten years against the
  dwarves' fifty-two (V10.2), so each of their four seats is re-sold about every twelve years while
  a dwarf seat is re-sold twice a century. **The drain is fast turnover meeting a settlement that
  establishes slowly**, not a demand no settlement could meet — a rate to tune, and the first thing
  a site population that grows will move.

### Notes

- **§11 is closed.** All five of what this entry owes at close are struck: the census (V10.1), the
  five-hundred-year measurement (V10.2), the drain and the arm shares (V10.3), and draw-count
  parity (V10.4). Two of the five carry a question forward rather than a task — whether the heir
  arm fires in production, and whether the drain is too hungry or the settlement too slow — and
  both are written into §11 beside the answer rather than left in a changelog. Neither is tuned
  here: a settlement establishes about a hundred people in three centuries and a goblin
  civilization asks for one a year, which is arithmetic for whichever entry takes site population
  on.
- The suite is 2271 tests, **9 failing — the nine standing `fail(...)` holds**, unchanged by this
  entry, which adds no test.

---
## [Unreleased] — Every seat this world fills is written down, and a world of one candidate spends nothing (V10.1, V10.2, V10.4)

V10.1, V10.2, V10.4. **Three of the five things §11 says this entry owes at close.** The pass has had
a caller since V7.5 and nothing measuring it: the arms were each tested alone, the world tier ran
them, and no file recorded what came out. This is the record — a whole-run census compared on every
build — plus the measurement it makes possible and the parity claim §10 has been pointing at since
the first tier landed. **No production code changed.** Everything here is a test, a harness or a
checked-in file, which is what a body of work that is entirely measurement should be.

### Added

- **`SuccessionCensus` and `SuccessionCensusTest` (V10.1), in `PlacementCensus`'s shape.** 402 fills
  across 300 years of the shipped world tier's nine civilizations, one line per seat filled, compared
  entry by entry on every build; regeneration behind `DWARFCRAFT_SUCCESSION_CENSUS`. Ordered and
  exhaustive rather than counted, for D2's reason applied to this pass: **it shares one stream per
  entity per year**, and §4.1's seat order decides which seat spends the first draw — so a wrong sort
  direction moves every draw without moving any total, and the same nine civilizations fill the same
  thirty-six seats with different people. A red census is a finding until somebody writes down which
  mechanic moved.
- **Three fields beside §11's six, none of them a fold over the others.** *Which gate refused on the
  heir arm* — an empty `HeirArm#gather` is "no children", "all dead" and "all refused" at once, and
  V5.1 made the refusal a reason rather than a boolean precisely so those can be told apart. *The
  tier 2 pool size* — an empty pool and a pool that refuses everybody both produce a mint and the
  identical row otherwise. *The draws each fill spent* — §10's parity is what the shared stream makes
  fragile, and a moved draw surfaces there first. The arm shares, the per-office totals and the mint
  count are **not** in the file, because they are recomputable from the rows; a regeneration logs
  them instead.
- **The observer wraps the production cascade rather than restating it.** `CivSuccession#arms` still
  answers with the real `WorldgenFill`; the census sits around it and recomputes only the pure halves
  — `HeirArm#gather`'s walk with `CandidateGates#refusal` where the predicate sits, and
  `RosterTier#pool` — so the censused world is the shipped world by construction, not by a restated
  draw the way `MarriageCensusTest`'s observed stage had to be. Every label is checked against
  production's own answer as it is written: a heir fill must be in the gathered generation, a tier 2
  fill in the observed pool, and a mint must have met an empty one, since tier 2 fills whenever its
  pool holds anybody. `theObservedFillRunsTheShippedWorld` is the other half, and it is the failure a
  whole-run comparison cannot catch alone — the stored file would have been written by the same
  drifted observer.
- **`TheFiveHundredYearMeasurementTest` (V10.2).** The same founding run twice, once under
  `CivSuccession` and once under `Succession.none()`, reporting reign lengths, ages at seating and
  the polities alive at 300 and 500. Reigns are observed through a `SeatFill` wrapper because there
  is no store to read them from: `SuccessionStep` deliberately writes no `Incumbency` for a fill,
  since `Incumbency` is typed on a civilization and a government's fill would have nowhere to go.
  What is asserted is the mechanism, never the numbers — seats change hands, nobody is seated below
  their own people's `adult_age`, and a civilization the record calls standing is exactly one with
  somebody alive on its roster (§S3.6.1's two halves, now written by different systems).
- **`AParityRunSpendsNoRandomnessTest` (V10.4).** §10.1's rule holds in three places and each already
  had its own test; **this is the run-level claim none of them makes.** The whole body — drain,
  residue, resignation recursion — over an entity whose every seat has exactly one taker, through the
  real `WorldgenFill`, with the stream required to sit where it started. It covers the walk as well
  as the arms: a pass that consulted the generator once to break a tie is invisible to every per-arm
  assertion. Tier 4 is in the same pass, because a draw spent discovering a seat is unfillable would
  be spent in exactly the years a polity has nobody left. The control is one extra candidate, which
  must move the stream.

### Removed

- **`RulersDieOfAgeTest#whatAFiveHundredYearWorldHoldsAtTheEnd`.** It asserted that every
  civilization is gone by year 500 and said in its own message that a survivor meant something had
  filled a vacancy and this measurement had not been revisited. Something did (V7.5). §11 asked for
  it to be *revisited rather than silently inverted*, and the difference is real: "at least one
  survives" is the same assertion with its sign flipped and goes green on a world limping to year 500
  with one polity holding one seat. **The old world is now the control rather than the deleted
  assertion** — the empty end is asserted in `TheFiveHundredYearMeasurementTest` on the run with no
  succession under it, so a survivor is a finding about the pass rather than a number somebody
  refreshed. V7.4's shape for asserting an absence, applied to a measurement.

### Notes

- **Tier 3 is the named exception to parity, not an avoided one.** The site pick obeys §10.1 — one
  settlement is taken without touching the stream — but the mint after it draws a name and an age,
  because somebody who did not exist has to be given both. So a world that mints is not a parity
  world, which is what the census shows in a real one: 341 mints at four draws each, against 7
  single-candidate tier 2 fills that spend nothing at all.
- The suite is 2271 tests, **9 failing — the nine standing `fail(...)` holds**, unchanged by this
  entry.

### Measured

- **The heir arm filled nothing in three hundred years.** It was taken 19 times, on the two
  hereditary offices, and every one of those 19 rows reads `no_children` — never a gate refusal. The
  §11 worry ("if the heir arm is under a few percent, that is a finding about our office templates")
  is therefore *not* about the templates or the gate list: the world tier writes no descent at all,
  so the walk has nothing to walk. **What this census cannot settle** is whether the arm ever fires
  in production, where `CivSuccession` is handed the server-wide relation ledger — that depends on
  whether a region-tier birth ever writes descent for somebody on a civ roster, and it is worth
  answering before the arm is judged.
- **Arm shares, over 474 offers: heir 0, by-position 0, tier 2 61, tier 3 341, and 72 left empty.**
  The by-position zero is §1.2's shipped behaviour rather than a gap — no template names a source.
- **Every one of the 341 mints met a tier 2 pool of exactly zero.** Not once did the pool hold people
  and refuse all of them, which is the reading that makes the mint rate a population fact rather than
  a filter fact.
- **431 withdrawn across nine settlements = 90 the founding took + 341 the promotions did.** Three of
  the nine are drained to zero (94/94, 105/105, 99/99), and that is where the 72 empty offers and the
  12 vacant seats at year 300 come from: tier 3 has nobody left to sell.
- **Six of nine polities are alive at both year 300 and year 500**, against nought and nought on the
  control, with 36 seats standing and 24 held, over 461 tenures. **The three that fall are the three
  drained settlements** — the drain, and no longer age, is what ends a civilization.
- **Reigns and ages at seating, min/median/max:** goblins reign 1/10/19 and are seated at 4/11/19
  (288 tenures), dwarves 1/52/128 and 36/100/151 (132), elves 10/90/229 and 74/171/303 (41).
- **A dwarf was seated at 151 against a people whose earliest death by age is 150.** Tier 3 draws a
  stranger's age across the *whole* adult band with no seniority bonus — deliberate, and documented
  on `MintTier` as the difference from a founding ruler's narrower draw — so a mint can seat somebody
  with no reign left. That is most of why the goblin median reign is ten years.
- **1418 draws across the whole 300 years**, all of them on fills: 1364 are the mints at four each,
  54 are tier 2 picks, and 7 tier 2 fills spent nothing because their pool held one person. §10.1
  visible in a real world rather than in a fixture.

---

## [Unreleased] — F3.2's pass is deleted, both its arms superseded (V7.6)

V7.6. **A removal, and nothing else.** F3.2's `VacancyPass` was the first shape of "a seat fell empty
and nobody named can take it": one pass that resolved a settlement, then chose between a local
candidate and a promoted stranger. Both halves were superseded by the residue cascade, and V7.5 gave
the cascade a caller — so the pass has no reader, and a superseded pass left standing beside the tier
that replaced it is a second definition of the same mechanic waiting to be called by mistake.

### Removed

- **`VacancyPass`** — F3.2's whole pass. Its *candidate arm* (a roster walk that skips whoever
  already holds an office) is **V7.2's `RosterTier`**, which does the same walk against the pass's own
  seat records rather than against the incumbency ledger. Its *promotion arm* is **V7.3's
  `MintTier`**, which draws the settlement inside the pass — one uniform draw over the entity's sites,
  no retry — instead of being handed one resolved by the caller. Its *stoodIn gate* is the caller's:
  `CivListProducer` steps the civilizations standing in the year being run.
- **`Vacancy`** — the record it took, naming a seat by `(civ, position, site, year)`. Replaced by
  **`Opening`**, which names the seat record itself and carries the year off the polity — the
  distinction §2.1 is about, since "nobody holds this" and "no seat was ever materialised here" are
  the same absence to a tuple and two different states to a record.
- **`AVacancyPromotesFromTheHeadcountTest`** — the pass's own guard. What it asserted is asserted
  against the cascade: the pool filter by `TheRosterPoolIsTheLivingWhoHoldNothingTest`, the one-draw
  site and the drained settlement by `TheSiteIsOneDrawAndAnUnpayableOneAbandonsTheSeatTest`, and the
  pairing of the debit with the name by both of those and by V7.5's end-to-end run.

### Changed

- **`MintCallSiteTest` names one file for the fifth mint door again.** V7.3 wrote the pair with the
  note that it goes back to one on the day a shipped world runs the cascade, written as two names
  rather than as "anything in the vacancy package" precisely so that collapsing it would be a thing
  somebody had to do on purpose. This is that.

---

## [Unreleased] — The pre-history steps its own offices (V7.5)

V7.5. **The cascade is wired into a shipped world.** Everything the last six entries built — the
declared rule, tier 2, tier 3, the absence that is tier 4 — was unreachable from any world anybody
could play, because every scope in the tree inherited `Succession.none()`: the per-civ step asked
whether the scope held any offices, was told no, and returned. `CivSuccession` is the world tier's
answer to that question, assembled out of stores a founded world already keeps, and `Succession#arms`
now hands back `WorldgenFill`. No stage moved.

### Added

- **`CivSuccession`, the world tier's succession.** Six answers in one object, for the reason
  `Succession` is one interface: a scope that declared the office table without the arms could step
  entities against a table nothing fills. The roster comes off the civ template at use, the figures
  and candidates off the figure ledger and the link list together, descent off the relation ledger
  through `Descent::children`, and the arms are `WorldgenFill` over tier 3's `MintTier`.
- **`SeatBookData` and `SeatBookStorage`, the store the pass was written against and nothing had.**
  Only the seats and the queue are persisted, because they are the only two components of a `Polity`
  that cannot be recomputed — a seat because "nobody ever held this" and "somebody was carried out of
  it" are two states of one record, and a queue entry because it is a seat and a figure paired at the
  moment a tenure ended. Always-resident, for the link store's reason (§S6.2). `Departure` gained a
  codec and `SimIdCodecs` a `SEAT`.
- **`SiteHoldings`, tier 3's settlements in production.** An entity's own live site links, and
  deliberately **not** `EntitySiteLink#holding()`: ownership is `ALL` + `RESIDENCE`, which at year 1
  the site *government* carries while the civilization that founded the place carries `CAPITAL` and
  `LAND_FOR_HOLDING` (§59.11). A holdings built on ownership answers nothing for every civilization
  in the world — which presents as a working cascade with a broken tier 3: population reads zero, so
  only the offices with a threshold of zero are ever active, and the other 27 of 36 seats in a
  nine-civilization world are never scanned. Found by running it.
- **`TheShippedPreHistoryRunsTheCascadeTest`**, which runs the shipped machine over the world scope a
  founded world builds and asserts what the stores carry afterwards: seats materialised and held
  beyond the thrones the founding filled, and tier 3's three marks as a set — a name that did not
  exist, a settlement one person lighter, and a membership link — because a run that produced two of
  the three is a defect rather than a partial success. **The control is the same years with
  `Succession.none()`**, which must write no seat, name nobody and drain nothing (V7.4's shape).

### Changed

- **`Succession#arms` takes the year's stream.** A scope outlives the year and a fill does not, so
  the fill is built per pass and carries the stage's stream; a scope that captured one at
  construction would hand year 300 the stream year 1 was built with.
- **`Polity#population` at this tier is the sum of the headcounts of the settlements the entity
  holds**, read through the same `Holdings` seam tier 3 draws from, so the two cannot disagree about
  what a polity holds. Not `CivPopulations`, which is the dissolution predicate's term and answers
  zero by construction.
- **The world scope's figure ledger can debit.** It was given a region storage that threw, on the
  argument that nothing on that path mints. Tier 3 mints, and the debit and the name are one
  operation, so it is now `PopulationRegionStorage` — which reaches the resident pools and still
  loads no region (§S2.3).
- **`FoundingCommit` (test harness) writes the settlement record**, because tier 3 draws over the
  link book and a mirror without it makes the tier unreachable in the tests written to reach it.

### Notes

- The suite is 2270 tests, **9 failing — the nine standing `fail(...)` holds**, unchanged by this
  entry.

---

## [Unreleased] — The seat nobody can take is left exactly as it stood (V7.4)

V7.4. **Tier 4 of the residue cascade, which is the absence of one.** The cascade is bound —
`WorldgenFill` is both arms of `SeatFill`: the declared rule for a seat something pushed, and tier 2
then tier 3 for one nothing did — and when all of them decline, nothing happens. No incumbency, no
figure, no debit, no membership link, no flag on the seat, no queue entry, and no draw spent. The
seat stays vacant and active, so next year's Pass B scans it as a vacancy again and the whole thing
is walked from the top.

### Added

- **`WorldgenFill`, and tier 4 is the line that is not in it.** §7.5 is "advance to the next seat", so
  `byCascade` hands back whatever tier 3 answered and an absence reaches the pass as the empty
  install. **There is no fourth arm returning empty**, because a fourth arm is the same behaviour
  with a place for somebody to hang a parking list, a flag or a retry counter on later. DF's contrast
  is deliberate and is not a simplification: its *live-play* office router parks a failure in a
  candidate list and comes back to it; the worldgen pass does not, and building the parking structure
  here would be importing the other function's shape into the one we are running.
- **The absence is asserted against a producer, not against a fixture.**
  `AnUnfillableSeatWritesNothingAndIsRetriedTest` binds the real cascade to the real
  `SuccessionPass` over a world that really has nobody: a roster holding one corpse and one child, so
  tier 2 builds its pool and rejects both, and one settlement drained to zero, so tier 3 draws it and
  cannot pay. A `SeatFill.NOBODY` bound to the same pass produces the same empty year while proving
  nothing, because the tiers would never have run.
- **And the comparison is of whole records rather than of the fields the test thought of.** The
  entity is compared as a `Polity` — seats, queue, superseded offices and all — and the world as its
  four stores encoded whole through their codecs. A figure, a tombstone, a debit, a link, an
  incumbency or a bit on the seat all fail it, **and so does the write nobody thought to look for**,
  which is the entire reason for encoding the stores instead of reading six accessors off them.
- **The guard exercises what replaces the absence, in the same test class.** The same fixture with a
  settlement credited back fills the seat, and both comparisons must move — a snapshot that cannot
  tell a fill from a refusal would make "nothing was written" trivially true. Same reading the
  changelog already records for *no field does X* scans.
- **The retry is a property of the seat record, not of anything the pass remembers.** Asserted by
  crediting the settlement one resident and stepping the following year: the same seat id is filled,
  by the cascade rather than by the drain, with the stranger that settlement paid for.
- **A year in which every tier declines consumes no randomness at all.** §11's parity census in
  miniature: an empty pool is taken without a draw, a single site is taken without a draw, and tier 4
  is not a roll. Measured against a reference stream, because the outcome cannot tell the difference.

### Notes

- **`WorldgenFill` lives in `com.dwarfcraft.sim.vacancy` and the package census is what asked.**
  Membership of that package is minting rights: it calls the tier that mints, so a binding that sat
  beside the pass would be a pass able to construct its own way to mint. It builds no `Promotion`
  itself, which is a separate assertion in `MintCallSiteTest` from the whitelist that caught the new
  file.
- **The stream is carried by the fill rather than passed per arm**, because `SeatFill` takes none and
  the pass body spends nothing. A fill is built for the year it steps, which is what makes §4.1's
  seat order decide who spends the pass's first draw.
- **Nothing wires it into a shipped world yet.** `Succession#arms()` still answers `SeatFill.NOBODY`,
  so a stepped polity still drains its queues and fills nothing; the scope that hands the pass a
  ledger, a chronicle and the year's stream is the census work of §11, not this entry. **F3.2's
  `VacancyPass` still stands beside `MintTier`**, and `MintCallSiteTest` still names both files: the
  set goes back to one name on the day a shipped world runs the cascade, and that is deliberately a
  thing somebody has to do on purpose.
- **The suite is 2267 tests, 9 failing — the nine standing `fail(...)` holds**, unchanged by this
  entry.

---
## [Unreleased] — The tier that honours a promise is not built, and the token that names it fails the load (V7.1)

V7.1. **Tier 1 of the residue cascade is deliberately absent, and the guards are the entry.** No arm,
no stub, no field, no proxy condition. The tier draws its candidates out of the appointer's own
revealed promises of office — *the seat goes to somebody who was owed it* — and this world has no
agreements, no intrigue perspectives and no promises to read. What ships is the pair of guards that
keeps the absence safe, plus the ruling on where the cascade's two per-seat entry gates actually sit.

### Added

- **A red marker naming what closes the tier.** `TierOneIsHeldOnAnAgreementSystemTest` is V7.1's
  `fail(...)`, in the form `NothingHeldIsForgottenTest` keeps for the four held branches of Artifacts
  — same refusal as holy relic minting, now with the same shape. It states the mechanic, states that
  every proxy available today (the senior officeholder, a kinsman, the entity's roster) drops the
  promise and is a reseeded tier 2, and states that those were **rejected rather than deferred**.
  **It checks the block is still real before reporting it**, and behaviourally rather than by
  scanning: a datapack declaring the token goes through the load the server runs and has to be
  refused, so a build where that pack loads is a build where somebody has started the arm, and the
  marker fails differently — naming the tests to write instead.
- **The loader refuses a held token differently from a misspelled one.** `precedance` is somebody
  reaching for a field that exists and still gets the list of what an office accepts. The appointer
  token is understood perfectly well and refused on purpose, so it gets its own sentence: which tier
  it feeds, that the tier is not in this build, that the cascade's entry gate is an `else` and the
  seat would therefore be filled by nobody every year, and that an agreement or promise system is
  what closes it. Both messages are asserted, because a loader that gave both the same one would be a
  loader where §7.1's ruling was written down where nobody reads.

### Notes

- **The loud failure is at the loader because that is the only door the token has.** The entry gate
  cannot make §1.4's choice: `Office` carries no component an appointer could live in, so no office
  value in any world this tree can build declares one and there is nothing to branch on. A runtime
  branch would first require the field — and the field *is* the half-built arm V0.1's scan exists to
  catch. So the refusal moved one layer earlier and one layer louder: the world fails to load rather
  than one seat failing quietly at fill time, forever.
- **The two guards are not each other's spare.** `NoOfficeDeclaresAnAppointerTest` is green and says
  the token is nowhere — no shipped template, nothing in `src/main/java`, and the whitelist has not
  grown the field. The marker is red and says why that has to stay true. A scan that finds nothing
  reports nothing; a marker on its own would go on being satisfied by a world that had quietly grown
  the field.
- **Both per-seat entry gates were already placed, and this is where that was established rather than
  assumed.** *Active* is asked once at Pass B's enqueue, so an inactive seat is never on the worklist
  the residue walks, and again structurally by `Opening`, which refuses to be constructed around one
  — no draw rides on either, which is the property §1.4 is about. *The tier choice* has nothing to
  branch on, per the note above. The throttle roll (§8.4, no markets) and the landed-title detour (no
  holdable land) stay absent with their own censuses. **So a cascade bound to `SeatFill#byCascade`
  opens at tier 2 unconditionally**, which is a fact about this build and not a simplification of DF;
  it re-arms with the tier, and the marker is what will say so.
- **Falling through would have been worse than the silence, which is why neither is reachable.** A
  seat that stays empty forever is at least the failure §7.5 already has a vocabulary for. A
  fall-through seats a roster draw under a rule saying the office was owed to a particular person,
  and the only symptom is that the succession census stops being explicable.
- **The suite is 2263 tests, 9 failing — the standing `fail(...)` holds are now nine.** The eight
  unchanged, plus this one. A version may be cut red provided every failure names what closes it.

---
## [Unreleased] — One site is drawn, the drained one keeps its seat empty, and a stranger is named (V7.3)

V7.3. **Tier 3 of the residue cascade exists.** `MintTier.fill` collects the entity's sites, draws
one, and mints a stranger out of it through F3.2's promotion door — the mechanism D4 calls the world's
continuous supply of unrelated people, reached from the cascade instead of from F3.2's pass. Three
claims: a drawn site that cannot pay abandons the seat rather than trying another, the debit and the
mint are one pair, and the site is chosen inside the pass by a draw.

### Added

- **One draw, no retry, and it is asserted twice.** If the drawn settlement holds nobody the seat is
  left vacant for this pass and retried next year — **even when another settlement of the same entity
  is standing there full**. Not a simplification of "try the next site": a tier that walked on would
  let whichever place happens to be enumerated first among the payable ones decide every seat in every
  world where one settlement has been drained, which is site-list order wearing a draw's clothes. The
  behavioural half is a two-site entity, one drained and one full, which must answer with nobody a
  share of 64 passes. **The arithmetic half is two drained sites, which must cost exactly one draw** —
  a retry spends a second reaching the second site and a loop spends more, and all three return the
  same empty answer, so it is measured against a reference stream rather than against the outcome.
- **`Holdings`, the seam, and it is forbidden to filter.** It answers with the entity's sites, the
  payable and the drained alike, in a stable order. A seam that answered with the payable ones only
  would make the drained site unreachable and every draw a guaranteed mint — the retry written one
  layer down where no test of the tier can see it. **The site's people is on the same seam rather than
  beside it**, because the pool refuses a debit against a race the site does not hold: a site drawn
  from one source and a race read from another is a thrown accounting error at the mint rather than a
  wrong answer.
- **The debit and the mint are one pair, and the population count agrees arithmetically.** One head
  leaves the settlement and one name appears in the same call; "the pool went down by one" is true of
  the defect as well as of the mechanism, and a headcount drained with nobody to show for it presents
  as spurious extinction and gets debugged in the dissolution system rather than in this one (D16).
  DF debits a per-race vector's index 0; ours is one scalar with a race tag, so index 0 is the only
  count there is — **recorded as an agreement and not as an identity**, because the day a settlement
  holds two peoples they stop agreeing and that sentence is what says which of them §7.3 meant.
- **The site draw obeys §10.1 like every other pick.** One site is taken deterministically with the
  stream untouched — rule 1 is stated for the heir arm *and the tiers*, and this is a tier — while
  rule 3's "one draw" is about the absence of a second, which the two-drained-sites measurement is
  what pins. An entity holding no site at all spends nothing finding out, and a site named twice is
  one settlement, because the draw is uniform over places and not over positions in a list.
- **A promoted stranger is an ordinary adult of the settlement that paid for them.** Race from the
  site's spec rather than from the entity — which is also what makes the debit legal — a name from
  that people's language, an age across the whole `AdultBand` with no seniority bonus (the narrower
  draw is a founding ruler's, who has an office to outlive by a reign), a birth year stamped against
  the year the seat actually fell empty, and a home at the site. Their sex is written nowhere: it is
  derived from the id wherever it is asked for, as everywhere else in this tree.
- **The membership is written, and V5.1b is why it matters now.** A figure with no entity link is
  invisible to the roster, to dissolution and to the ageing pass, and a minted figure is one of the
  few people who reliably belongs to anything — a promoted officeholder visible through their
  incumbency alone would vanish from the world that named them the day that tenure ended. It is
  written to the entity whose seat was empty, which may be a site government.

### Changed

- **`FigureId.ofCivilization` widened to `FigureId.ofEntity`.** The cascade is typed on `EntityId`
  because a site government is the same kind of thing to a seat as a civilization is, so tier 3 mints
  into whichever of them the empty seat belongs to; a civ-typed preimage would have been right until
  the second caller. **Nothing derived before this moved** — a `CivId` hashes here exactly as it did
  through the door this widened — so every id in every save written before it is byte-identical.

### Notes

- **A god is declared absent.** F3.2's arm drew one from the civilization's pantheon; a pantheon is
  derived from a civilization and this tier is handed an entity, so writing one would mean deciding
  what a site government's gods are. §7.3 enumerates what the mint writes and a worship link is not
  on it. Re-arms on a pantheon reachable from an `EntityId`.
- **The fifth mint door is held by two files, and the guard says so out loud.** `MintCallSiteTest`
  pins `Promotion.of` to `MintTier.java` and `VacancyPass.java` — the tier and F3.2's pass, whose two
  arms are recorded as falsified (§2.1, §2.2) and which nothing calls. It is written as two names
  rather than relaxed to "anything in the vacancy package" precisely so that going back to one is a
  thing somebody has to do on purpose, on the day the cascade is bound.
- **The package census caught both new files, which is what it is for.** `Holdings` mints nothing and
  is exactly the kind of file that list exists to have somebody look at.
- **Nothing calls it yet.** `SeatFill#byCascade` is still `NOBODY`; the entry gates are V7.1's and the
  binding lands with them.
- **Every claim about the draw runs one stream forward, not many seeds** — V4.3's trap, recorded for
  the fourth time: a legacy source's first value over a pool of two is constant across small seeds.
- **The suite is 2261 tests, 8 failing — the eight standing `fail(...)` holds**, unchanged by this
  entry.

---
## [Unreleased] — The roster is walked, the officeholders are out, and one candidate is free (V7.2)

V7.2. **Tier 2 of the residue cascade exists.** `RosterTier.pool` builds the pool out of the entity's
own roster and `RosterTier.fill` takes one out of it — the tier the main road runs through, because
24 of DF's 30 offices declare no succession token and tier 1 is held for want of an agreement system
(§7.1). Three claims: the winner is not the first eligible figure, a single candidate spends no draw,
and the "holds no office" filter is a different rule from the precedence gate.

### Added

- **`Roster`, the seam: the entity's people, living and dead.** Satisfied in production by
  `WorldHistory#rosterOf`, which derives the list from the entity's own stored records rather than
  sweeping the world for whoever names it. **It keeps its dead on purpose** — membership is
  cumulative and nothing removes from it — so liveness is the pool builder's test, and a seam that
  filtered would be a second definition of who belongs to a polity from the one that decides whether
  it has dissolved.
- **Membership is not asked of the pool, because the pool *is* the roster.** A figure that reaches
  the tier is on it by construction and one that is not is unreachable from it, so a member gate here
  would be the same fact read twice through a table the tier was not handed. Asserted with a roster
  member the link table holds no tie for at all.
- **The tier takes no `Offices` and wants none.** Precedence is the gate list's rule; this one
  refuses every officeholder outright, so a tier that could resolve a rank would be a tier that could
  start comparing them (§7.4).
- **The pick is §10.1's third writing.** One candidate is taken deterministically with the stream
  untouched — DF's `n <= 1` branch never reaching the generator — and more than one is a uniform draw
  over the pool, never a score, never the first eligible and **never roster order**, which is §2.2 in
  the place F3.2 was wrong. Asserted by stream position for the single case, because a pool of one
  answers with the same person either way; and by running one stream forward 64 times for the draw,
  never by varying seeds, which is V4.3's trap recorded for the third time.
- **The erasure is the office filter rather than a second structure.** DF removes the drawn figure
  from its pool vector; ours is rebuilt per opening off `Opening#seats()` **as they stand at this
  point in the pass**, so the figure the residue seated two seats ago holds an office by the time the
  next seat asks. One rule doing both jobs rather than a vector and a rule that have to agree — and
  it is what §4.4's one body buys, asserted as a second opening whose seat list carries the first
  one's winner.

### Notes

- **The fast path is the only path, and it is asserted as one.** DF selects the slow path when any of
  the office's four allowed/rejected creature and class lists is non-empty, and **the fast path never
  calls the eligibility predicate** (§1.4). Nothing declares those four, so the slow path is a branch
  no world enters and is not built. The guard scans the tier's own source for a `CandidateGates`
  call, because a pool that ran the gate list would answer identically for every world this tree can
  build — the two agree everywhere except the one case below — and would have turned §7.4's accident
  into the mechanism.
- **What the tier shares with §6.2 is two readings, not two gates.** What counts as a religion is one
  definition (`CandidateGates#isReligion`, now package-private with the reason on it): two answers
  would admit a priest on one path and refuse them on the other for the same seat. Childhood is the
  race file's own `adult_age`, which is also what the marriage gate reads. The filters are duplicated
  on purpose; the definitions under them are not.
- **§7.4's trap is asserted from both sides, in the file that owns each rule.** The separating fixture
  is a candidate holding an office *junior* to the seat: the gate list admits the promotion and tier
  2 refuses the man, because its rule is one seat each and not only move up. V5.2 established the two
  agree on everything shipped data can produce, so this is the only shape that tells them apart —
  and the senior-office case, where they agree, is asserted as proving nothing about either.
- **Two absences, with different censuses.** The slow path re-arms on a template declaring one of the
  four lists, so its guard is over the office record's fields — a pack has nowhere to put one — plus
  a scan for an allowed or rejected list half-built in code. The mercenary, slave and prisoner
  exclusions re-arm on a *link kind*, so their guard is `EntityLinkKind`'s own census plus a scan:
  member and worship are shipped because those are the two the founding writes. Ghost and curse are
  absent one level further out and stay `TheDeadGatesAreDeclaredNowhereTest`'s, unrepeated, because
  two guards over one scan are two things to keep in step.
- **Nothing calls it yet.** `SeatFill#byCascade` is still `NOBODY`: the entry gates are V7.1's, the
  mint is V7.3's and the binding lands with them. A tier that answers with nobody advances to tier 3
  rather than retrying itself, and the empty pool is asserted to cost no randomness on the way there.
- **The suite is 2249 tests, 8 failing — the eight standing `fail(...)` holds**, unchanged by this
  entry.

---
## [Unreleased] — Two arms, one bit, and the holder comes off the entry (V6.1)

V6.1. **The declared-rule function exists.** `DeclaredRule.fill` is the switch of §60.4: a departing
holder *and* an office declaring hereditary succession takes the heir arm (V4.1, V4.2); everything
else — no departing holder, or an office that does not declare it — takes the by-position arm
(V4.3). Four criteria, and the fourth is where the version's finding is.

### Added

- **`Office#hereditary`, a fifth defaulting-to-false field, whitelisted by the loader.** The bit is a
  declaration a template author writes and nothing ever changes at runtime — §2.5's finding is that
  DF has no appointed-to-hereditary transition and its landholder titles carry both tokens
  statically. So a hereditary office whose seat nobody has held is filled *by position* this year and
  by descent the year after its first holder dies, and neither is a special case: the bit did not
  move, the departing holder appeared. That case is a criterion of its own, not a corollary.
- **The two thrones a mortal people sits its ruler in declare it** — `monarch` and `druid`. The
  goblin `demon` does not: an immortal at the head of a civilization has no line to pass anything
  down. That is a stated reading rather than a raws citation, and it re-arms on a census of the
  goblin leader's succession token.
- **Which arm ran is asserted on the seams, not on the answer.** The two arms agree almost
  everywhere — the by-position arm admits nobody in the shipped world (§1.2) and a dry heir search
  falls through into it, so "empty" is what both give for most seats of most years, and a fixture
  comparing returned ids would pass for a switch wired backwards. The fixture gives the arms
  different *living* answers — a king with one eligible child, an unrelated hammerer in the office
  the castellan names by position — and each criterion also asserts whether the lineage was walked at
  all and whether the by-position pool ever asked the world to produce the hammerer. The
  fall-through keeps its own criterion: a hereditary office with a dry line reaches the second arm
  *through* the first, which is the same answer and a different call graph.

### Changed

- **The departing holder is the queue entry's, and `Seat#lastHolder` has no reader.** The queue was
  a list of seat ids; it is now a list of `Departure` — the seat *and* the figure who left it, both
  written by `Polity#vacate`, in one call, about one event. §1.7 and §3 said the last-holder field
  was what the heir arm switches on; it is not, and it never was in DF either, where the field is
  carried with no traced reader. The field stays, because a model that discards it cannot tell a
  never-occupied seat from a vacated one — it is simply not what anything asks.
- **Which is a distinction with a fixture, because otherwise it is a preference.** The two name the
  same figure in every world this tree can build, so a switch reading the field passes every
  behavioural test above. The guard hands the drain an entry naming somebody the seat does not — a
  state the one vacate cannot produce, assembled precisely because it is the only shape that
  separates the readers — and asserts the arm was handed the entry's figure.
- **`ProvenanceIsAQueryTest`'s file allowance shrank rather than grew.** `SuccessionPass` was on the
  list of files permitted to read a `lastHolder` because the drain resolved one off the seat; it
  reads the entry now, so the allowance is back to the record that declares the field, which is the
  narrowest it goes.

### Notes

- **The enqueue has exactly one caller, asserted as a scan.** `Polity#vacate` writes the seat empty
  and pushes the pair in one call (V2.1), and `TenureEnd` — the routes of §5 — is the only file that
  calls it. That is what makes the heir arm's one-shot shape a fact about the call graph: one entry
  per departure, offered once, consumed however it went. A second pusher would be a second heir
  search for one death, silently. Written as a scan for `ThereIsOneVacateAndItEnqueuesTest`'s reason
  — three routes exist and five are held with a named trigger (§1.7), so the call sites are still
  arriving, and a behavioural test only binds the route it was written against.
- **The recursion does not go through the queue.** V2.3 hands the promotee down directly at the
  moment the seat falls, because the figure is in hand there; a route through the entry would be a
  second reader of a fact the call already has.
- **Still nothing wires it into a pass.** `SeatFill` is two methods and the cascade is V7.1–V7.4's,
  so a stepped polity is still handed `SeatFill.NOBODY`; the binding that carries both arms lands
  with the second one. `DeclaredRule` is a function over the same arguments `SeatFill#byDeclaredRule`
  takes, which is what that binding will be one line of.
- **The suite is 2222 tests, 8 failing — the eight standing `fail(...)` holds**, unchanged by this
  entry.

---
## [Unreleased] — One heir is free, several are a draw, and none is the other arm's opening (V4.2)

V4.2. **The heir arm's pick exists, and `HeirArm.fill` is the arm as a caller sees it.** Gather down
the line (V4.1), then take one from the generation the walk stopped at. Three claims: one candidate
is taken deterministically and **consumes no draw at all**, more than one is a uniform draw over the
whole generation, and zero is not an answer to the caller at all.

### Added

- **One candidate never reaches the generator.** That is DF's `n <= 1` branch rather than an
  optimisation of a uniform draw over a pool of one, and it is the rule the by-position arm and the
  cascade's tiers are already written to — the third of the three places it applies, because §11's
  draw-count parity is one measurement across all of them. A world where every seat has exactly one
  candidate must consume no randomness in this pass.
- **Asserted by stream position rather than by outcome.** A pool of one answers with the same person
  whether or not a draw was spent on it, so an assertion on the returned id measures nothing: the
  source handed to the arm is compared afterwards against an untouched one of the same seed, and a
  draw spent anywhere inside the arm moves it. The complement is asserted the same way — a generation
  of two *does* move the stream, so the pick is a draw rather than a position.
- **The uniform draw is asserted by advancing one stream, not by varying seeds.** This is V4.3's
  trap, hit once already and written down here so it is not hit a third time: a legacy source's
  *first* value over a small pool is constant across small seeds, so a fixture built out of seeds
  0..63 measures that scramble instead of the arm and reports an eldest-first pick as uniform. One
  stream run forward 64 times is the arm's own sequence. The draw is also asserted over a
  *grandchild* generation, because the pool is whichever generation the walk stopped at.
- **The empty gather is not returned — it falls through to `ByPositionArm`.** A line that ran out, a
  line every generation of which was refused, a line that is all dead and a childless holder are one
  outcome, and that outcome is the second arm's opening. A `fill` that handed the emptiness back
  would make the choice between the arms something two callers each get to make, and the second one
  written would make it differently. This is why V4.3 landed before V4.2.
- **The fall-through is asserted where it happens, not inferred from the return value.** An empty
  answer is what a dry search and a bare `return heirs` both look like from outside. So what is
  asserted is that the by-position arm *built its own pool* — it resolved, through the `Candidates`
  seam, a figure holding the office the source names whom no lineage reaches — and that it did so
  even in the case where it then declines the man and answers with nobody. The complement is the half
  that makes it a fall-through: with a living heir in hand, that same figure is never resolved at
  all, so the second arm is not a second opinion on the first.
- **The stream crosses into the fall-through unspent**, because a walk that answered with nobody
  spent nothing. A dry heir search into a by-position pool of one seats its holder for free through
  both arms at once.

### Notes

- **Nothing calls it yet.** The bit that chooses between the two arms is V6.1's, and a stepped polity
  is still handed `SeatFill.NOBODY`. `fill` takes the departing holder by value rather than as an
  optional: the absence of one is not this arm's case at all — a seat nobody ever held and a holder
  the ledger has forgotten are by-position openings, and the bit that says so is the caller's (§4.3).
- **The walk's gate is still a test predicate and the fall-through's is the real list.** The
  assertions here are about where the pick sits, so the walk is driven through a predicate that
  refuses exactly the people the fixture names; the arm being fallen *into* runs §6.2 for real,
  against a castellan loaded from a pack, because a by-position source is a thing only a datapack
  declares.
- **The suite is 2215 tests, 8 failing — the eight standing `fail(...)` holds**, unchanged by this
  entry.

---

## [Unreleased] — The line is walked a generation at a time, and the dead are spent (V4.1)

V4.1. **The heir arm's walk exists.** `HeirArm.gather` is the first of the declared-rule function's
two arms (§6, §1.6) — taken when a departing holder exists *and* the office declares hereditary
succession — and the walk is the whole of the arm. Generation 0 is the departing holder; their
children are examined; whoever passes the gate list accumulates, whoever fails contributes their own
children to the next generation, and **the walk returns the moment a generation produced anybody**.

### Added

- **The four properties are properties of the walk, and all four are asserted.** A dead child is
  consumed. A disqualified child's children are examined and a qualifying child's are not. Children
  and grandchildren never appear in the same candidate set. And the departing holder is stamped with
  the seed, so a lineage that loops back terminates here rather than on the guard that refuses to
  write one.
- **The stamp goes on before the resolve and before the liveness test**, which is DF's ordering
  rather than an accident of ours. A dead child is spent out of the search, and a second path down to
  it — the other parent's line, any lineage that converges — finds it stamped and does not
  reconsider it. Asserted as a resolution count rather than an outcome: stamping after the liveness
  test answers the same thing for this tree and resolves the figure twice, and a walk whose answer
  depends on how many ways down the tree reach somebody is not reproducible in the way §11's parity
  census needs.
- **A dead figure contributes nothing, its own children included.** §1.6 records two dispositions —
  passed and failed — and a dead child reaches neither, so the line through a predeceased child is
  cut rather than walked around. That is a stated reading of the finding rather than an incidental
  one; it is written into the class doc with what re-arms it, and a test asserts it so that changing
  it is a decision.
- **`Lineage` is a new seam**: the child links, read and never written. `Relations` is the pass's
  *write* surface — it can relate two figures and widow a marriage — and nothing about a succession
  may author descent. Production binds `Descent::children`, which reads the `MOTHER`/`FATHER` rows
  the children themselves stored; there is no child record and none is needed (§5.2).
- **`HeirGate` is the other, and it is the one the tests need.** The gate list behind a predicate,
  bound per opening by `HeirGate.declared` because the seat, the year and the mid-pass seat list are
  the same for every figure the walk reaches — a lineage of forty is forty gate runs against one
  opening. This is V1.3's `SeatFill` seam one layer down, and for the same reason: a fixture driving
  the walk through `CandidateGates` fails a candidate for being nine, being a stranger, being a
  priest or already outranking the seat, so every assertion would hold for either reason — the
  walk's or the gate list's. A predicate refusing a marked figure and nothing else separates them.
- **A child the world cannot produce is skipped**, not thrown over: resolution always answers and may
  answer with nothing (§S2.3), and one forgotten figure does not abort an entity's year.

### Notes

- **The pick is not built and neither is `fill`.** One candidate is taken deterministically with no
  draw consumed, several are a uniform draw (§10.1), and zero falls through to `ByPositionArm` —
  which is why that arm landed first. No randomness is spent in this file at all, so §11's draw-count
  parity still measures the arms and not the walk.
- **Nothing calls it yet.** The bit that chooses between the two arms is V6.1's, and a stepped polity
  is still handed `SeatFill.NOBODY`.
- **The suite is 2204 tests, 8 failing — the eight standing `fail(...)` holds**, unchanged by this
  entry.

---

## [Unreleased] — The arm that admits nobody is built, and an office can now name a source (V4.3)

V4.3. **The by-position arm exists.** It is the second of the declared-rule function's two arms
(§6, §1.2) — taken when there is no departing holder to search from, and when the office does not
declare hereditary succession — and it is where the heir arm's search lands when it comes up dry.
`ByPositionArm.fill` builds the pool, runs the full gate list over it through **V5.1's second entry
point**, the one that declares the by-position requirement rather than waiving it, and takes one.

**On the shipped data it seats nobody, and that is the entry rather than a shortfall.** A candidate
has to already hold one of the offices the position names, and no shipped office names one — so the
arm runs for every seat of every entity, builds an empty pool, spends no draw and answers with
nobody. DF does the same thing for 24 of its 30 offices, where every worldgen fill is the residue
cascade instead. **Built anyway**, because an arm that is absent rather than empty makes "the heir
search found nobody" and "the office has no declared rule" the same event, and §6 records that they
are not.

- **`Office` grew a fourth field, `by_position`,** a list of office ids defaulting to empty. It is
  the one field on the record that defaults, and the reason is that its default is not a guess: an
  office declaring nothing about seniority is a half-written file, and an office declaring no
  by-position source is DF's ordinary case and ours. The loader's whitelist accepts the token, so a
  copied raws line naming a source now *loads* — unlike `appointer`, which still hard-fails, because
  that one has no arm behind it (§7.1).
- **An office naming itself is refused by the load.** The arm would require a candidate to already
  hold the seat being filled, and the precedence gate refuses the equal rank — so the declaration
  reads as a rule and admits nobody, silently. That is exactly the unfillable-seat failure the
  appointer guard exists for, one field over, and it fails loudly instead.
- **The pool is read off `Opening#seats()` and loses nobody.** The by-position gate refuses everyone
  not sitting in a named office, so a roster walk's survivors are a subset of those seats' holders;
  reading the seats is that answer without the scan. It is read mid-pass on purpose, so somebody the
  drain seated three entries ago is a candidate now — the same state §7.2's pool filter sees them
  as an officeholder in.
- **`Candidates` is a new seam**, one call producing a record *and* its ties. `SuccessionPass.Figures`
  answers what is known about an id; the gate list needs the memberships too, and a caller handed the
  two loosely could assemble one figure's record with another's links — which `Candidate` already
  refuses, because every gate would then answer correctly about two different people. A holder the
  ledger can no longer produce is skipped, which is the drain's own degrade one table across.
- **The draw discipline is §10's, written the same way in the third place it applies.** One candidate
  is taken deterministically and consumes no draw at all; more than one is a uniform draw over the
  pool. One person holding two of the named offices is one candidate, not two — a pool listing them
  twice is a draw that is uniform over seats rather than over people.
- **Nothing calls it yet.** The declared-rule function's bit — heir arm or this one — is V6.1's, and
  `SeatFill.NOBODY` is still what a stepped polity is handed. This is the landing site, built first.

**The done-criterion is both halves.** `TheByPositionArmAdmitsNobodyUntilAnOfficeNamesOneTest` walks
the shipped table, offers every office to somebody already holding every other one, and asserts
nobody is seated — beside the cause, which is that no shipped office names a source, read off the
loaded table rather than asserted as a constant. Then a datapack names one and its holder takes the
seat. The first half alone would go on passing if the arm were deleted.

**One guard moved:** the record-component census in `TheDeadGatesAreDeclaredNowhereTest` now expects
four components. `byPosition` is not a sixth dead gate — it has a reader and a producer, and an
office leaving it empty is *refused* by the by-position gate rather than passed by it.

---
## [Unreleased] — The precedence gate is walked over the whole table, and says what it covered (V5.2)

V5.2. **The precedence rejection is asserted over every ordering the shipped office table
declares.** The rule itself landed in V5.1 — a candidate already holding an office of this entity at
or above the target's rank is refused, so figures only ever move up (§7.4) — and so did its
separation from tier 2's "holds no office" pool filter, which the V5.1 suite asserts by admitting a
candidate who is holding an office while passing (`thePrecedenceGateIsNotTheHoldsNoOfficeFilter`).
The two rules agree on every case this tree can currently produce and are not the same rule; that is
§7.4's trap and it was already guarded. What V5.2 adds is that the guard's *coverage* can no
longer lapse in silence.

**Three named pairs cover the rule and not its boundary.** The V5.1 fixture names monarch over
broker, diplomat under it, and hammerer beside lasher. The "at" in "at or above" therefore rests
entirely on hammerer and lasher happening to be declared at precedence 40 apiece. Move either one in
the office files and that assertion goes on passing — as a demotion, which is refused for a different
reason — while the boundary it was written for is exercised by nothing. Nothing fails, nothing warns,
and the suite still reports the gate as covered. That is the census record's failure mode wearing a
fixture's clothes: a number that is merely stale looks exactly like a number that is right.

**So the gate is walked rather than sampled.** The new fixture —
`everyOrderingTheShippedTableDeclaresIsGatedOnTheDeclaredNumber` — asks `CandidateGates.refusal`
about every ordered pair of offices the table holds,
and then asserts what it found: at least one promotion, at least one demotion, and more
equal-precedence pairs than there are offices. The last one is the boundary check — every office ties
itself, so that many sideways pairs prove nothing, and anything above it is two distinct offices
declared at one rank. A pack that flattened every precedence to the same number would satisfy the
loop without ever reaching the gate, and this is what says so.

- **The oracle is the precedence integer, not `Office#outranks`.** The gate is written in terms of
  that method, so an expectation built on it would be the gate agreeing with itself. The integer is
  what the office file declares and sits one level below anything the gate reads it with — which is
  the same discipline the rest of this suite applies, each gate driven from its own producer.
- **Checked by mutation, because a walk that asserts nothing new is just slower.** Dropping the
  equal-rank boundary is caught by the named pairs *and* the walk. Making the gate blind to
  precedence 20 — general, ranger_captain and warlord, none of which the named pairs mention — is
  caught **only** by the walk. That is the difference the entry is for.
- **The standing seat is materialised at index 1**, so an office walked against itself does not put
  one seat in the list twice, once vacant and once held. The answer would have been right either way;
  the state is one the pass cannot produce, and a fixture asserting on it is asserting on nothing.
- **Nothing in `src/main` changed.** The gate was already correct. This is a test-only entry, and it
  says so rather than implying a fix.

**Still forward-looking:** tier 2's pool builder does not exist yet — the arms are still
`SeatFill.NOBODY` — so the filter this is kept distinguishable from is a rule on paper. The guard has
to hold for whatever V6.1 and V7.x turn out to build, which is why it is asserted now and not then.

---
## [Unreleased] — The census is re-run, and everything taken on it moves with it

**The checked-in founding census was sixty-odd commits stale, and four constants were taken on it.**
Re-running `FoundingCensusTest` at the shipped seed and dials reproduces the working tree's numbers
exactly, twice, so the record is what this world produces and everything derived from it is
re-derived. No single commit explains the drift; the record simply had not been re-run since
*Births, literature, artifacts, names, and race entities*.

**The world it describes is smaller and less of it is written down.** 36,703 simulated against
48,078; 15,503 recorded against 22,759. The share that matters is `RECORDED_SHARE_OF_CIVILIZED`,
which was `1.0` with a note explaining that the cut kept every civilized figure after F2 — and is
0.675 now. A third of a settlement's people reach year 300 with no counter against their name and are
dropped. The note under that constant said it was written as a constant rather than an inlined 1.0
against exactly this day, and the day arrived.

**`SizingConstantsCensusTest` holds no numbers of its own.** It asserts the literals in
`SizingConstants` against the record and its failure message says to re-derive the constant or say in
its javadoc why the census disagrees. So four are re-derived at the shipped seed —
`FIGURES_PER_SITE_YEAR` 0.0665 → 0.0602, `BEASTS_PER_REGION_YEAR` 0.195 → 0.1391,
`RECORDED_SHARE_OF_CIVILIZED` 1.0 → 7,486/11,087, `RECORDED_SHARE_OF_BEASTS` 10,514/35,833 →
8,017/25,616 — and
`BYTES_PER_FIGURE_ON_DISK` goes 65 → 63 on the same run. Each carries a four-seed spread rather than
a single draw.

- **Recruitment is the larger half again**, which is a reversal: 0.0345 recruited against 0.0257
  born, where births used to be two thirds of the rate. The two are not independent — the founding
  stock is what births are drawn out of — and the census's 183 exhausted sites of 614 are where that
  shows.
- **The seed spread is quoted honestly rather than as "about a percent".** Three constants sit inside
  two percent across four seeds; `BEASTS_PER_REGION_YEAR` spans 0.1307 to 0.1391, six percent,
  because the beast floor is a per-region minimum and how many regions sit under it is a property of
  the draw. The five-percent tolerance still covers it, and the test's javadoc now says why that is
  survivable rather than lucky: `FoundingCensusTest` refuses to rewrite the record at anything but
  the shipped seed, so the comparison is seed-stable by construction.
- **`RegionByteCostTest` failed in the fixture, not on a band.** The census's social web is more
  concentrated than it was (6.23 ends per bonded figure) while bonds per figure fell, so the cold
  load's bonded set rounded to two — and the stride writer cannot lay a single pair across two
  figures, since `stride <= (bonded - 1) / 2` is an empty range there. The floor was a literal `2`
  and is now asked of the writer: the smallest set that can actually hold the target. It went unseen
  only because every load used to round to three.
- **Spreading a light load's links a figure or two wider than the census's concentration is a real
  distortion**, and it is written down as one. It is bounded, it only touches loads too light to
  realise the ratio, and the alternative is not a truer measurement — it is no measurement.

**Which guard caught this, and which one could not.** `CensusRecord` refuses a record taken under a
different counter registry than the build ships, and it was silent here — correctly: the trace ids
were unchanged, and that guard was only ever written for the change that renames or drops one. What
caught the drift is the guard from the other side, `SizingConstantsCensusTest`, which compares the
literals against whatever record is on disk and fails with both numbers in the message. It could not
tell that the record itself was old — it can only say the constants and the record disagree, which on
this occasion they did because the record was the newer of the two. Nothing short of re-running the
census notices a world that moved underneath an unchanged registry, and `build` has to stay a build.

**So the honest state is that the record can still go stale, and the window is one build.** A census
run rewrites the file; the next build then fails on every constant taken on it. That is drift which
announces itself rather than drift that does not, which is all this pair of guards was ever claimed
to buy.

---
## [Unreleased] — A village belongs to whoever holds the ground it stands on (V5.1b)

V5.1b. **A founded site's residents are seeded with the civilization holding their ground**, which
gives V5.1a's copy a source. V5.1a made a child take its mother's affiliation; outside a
civilization's own ten founders, no mother had one. `RegionSites` founds settlements with a people
and a headcount and no maker, and `FigureBook.primaryEntity` said so in as many words — a region
founds nobody into anything — so the entire population three centuries of pre-history produced was
refused by the member gate for every seat of every entity. That is the same inertness §6.2's gate
list exists to be distinguishable from, one tier down and three orders of magnitude wider.

**Held, not influenced, and the distinction is one §59.11 already draws.** A founding stamps the
region its site stands in, which it holds, and the disc it reaches, which it influences. `Territory`
is read for the first; reading the disc instead would hand every village within six regions of a
capital to whichever civilization was nearest, which is a conquest system's answer arrived at
without a conquest system, and would make a person's polity a function of a radius nobody chose for
that purpose. The honest cost is stated rather than smoothed: a village outside anybody's held
ground still belongs to nobody, exactly as it did before, and it re-arms the day a claim can grow
with a civilization rather than being stamped once at its founding.

**Contested ground seeds nobody.** `Territory.claimants` is explicit that two civilizations may hold
one region and that nothing resolves it, so `RegionOwners` does not resolve it either. Taking the
first would make a villager's polity a function of founding order — an answer nobody can find the
cause of a century later.

**Two columns, because there are two doors.** A resident reaches the ledger through the profession
door and a child through the birth door (§S3.2, §A6.4, §7.1), and `CommitReport` now counts
`residentsSeeded` and `childrenSeeded` apart. A seed that reached one and not the other would be a
first generation that belongs to something and a second that does not — a lineage the heir arm walks
off the end of one hop from the throne. `AFoundingSeedsItsResidentsTest` reads both and asserts both
off zero, and the founding's own log line reports them.

- **The seed is on the draft, before any door sees it**, so the record the ledger mints and the link
  world history records come from one value. A person the gate admits and the ledger says belongs to
  nobody is not a state the commit can produce. The birth door writes its own tie off the draft
  (V5.1a); the profession door is shared with live play, whose tier holds no chronicle, so its tie is
  written beside the mint rather than inside it — the one place V5.1a's "one call" does not hold, and
  the reason the two lines are adjacent.
- **A beast is not a resident** (§A6.5). It came out of the wilds and pays nobody, and an affiliation
  would be the first thing this world had ever said about whose people a monster is.
- **One writer, and a source scan holds it.** `RegionOwners.holding` has exactly one call site, in
  `RegionFounding`; the play path commits against `RegionOwners.nobody()`, so somebody recruited in
  year 305 belongs to nothing. That is a stated shortfall with a re-arming condition — live
  membership — rather than a second writer. A second writer would not crash or count wrong: it would
  produce two populations founded on two rules, and the only symptom would be that the heir arm's
  answers stopped being explicable. `TheGroundIsReadOnlyByTheFoundingTest` is what keeps it at one.
- **`RegionOwners` is a constructor parameter with no default**, on the terms `NotabilityFilter` is:
  seeding is what a founding does and not what a commit does, so the choice is made at the call site
  rather than inherited by every caller that did not think about it.

---
## [Unreleased] — A child belongs to what its mother belongs to (V5.1a)

V5.1a. **Births write entity membership**, which closes the finding V5.1 produced before it had a
caller. The gate list was right and the producer was missing: the founding writes memberships and a
birth did not, so *every* child the heir arm could ever gather failed `Gate.MEMBERSHIP` (§6.2). This
lands before V6.1 rather than after, because an arm built on top of that would have seated nobody
for a reason nothing in its own code could be pointed at — and a wiring mistake in V6.1 or V4.1
would have been indistinguishable from the known inertness.

**The copy is DF's, and it is the second of three finally having somewhere to go.** DF moves race,
civilisation id and population id as one block from the parent it is stepping; §5 makes that the
mother, always. Race was already copied and the population id is the mother's settlement paired with
her race — the civilisation id was the one with no field on any figure record, which stopped being
true when the affiliation slot arrived with T3.1 and `CivFounder` started writing it. So `Newborn`
copies it, and the child's draft carries the polity its mother belongs to.

**The door writes the tie in the same call it mints the person.** A membership is a
`FigureEntityLink` in world history rather than a field (§59.7), so a draft's slot alone would have
put the child on no roster and in front of no gate. `BirthMint` therefore took a `Chronicle`
alongside its ledger, and there is no arrangement of that class in which a child exists and the link
does not — the same shape the vacancy pass already has for a stranger promoted in year 200, and the
shape that makes forgetting it unrepresentable rather than merely unlikely. Both are idempotent per
person, so a replayed pass records one child and one membership.

**Nothing else descends, and the two absences are decisions.** The father supplies an id so the
child can name him and a genome so half the face is his; there is nothing else on him to read, so a
child cannot be born into the wrong parent's polity even by mistake. And **no worship link
descends** — a god is drawn per figure and never per civilization, which is what makes one
settlement's faith heterogeneous from year 0 (§59.7), so an inherited god would be the one thing
that rule exists to prevent and a drawn one would make a birth a consumer of randomness the year it
happens. A newborn worships nobody until something that converts people exists.

**One membership descends and the founding writes two.** A figure record holds one primary entity,
so a child born to a founder inherits the civilization and not the government of the site she was
founded at. That is a carrier shortfall with a re-arming condition — the day a record carries its
whole tie list, a birth copies the list — and not a gate that has been quietly relaxed: a heir at a
site government's seat is still refused by the member gate, now for a stated reason rather than for
every seat at once.

### Added

- **`FigureBook.primaryEntity`** — what a figure belongs to, as a probe on the same terms as
  `genes`: read once per birth rather than once per figure per year, so the universal pass does not
  grow a field for it (§A7). Defaulting to empty, overridden by `DraftBook` off the draft and by
  `LedgerBook` off the committed record — a region catch-up reads drafts and global scope reads
  records, and a birth cannot tell which tier it is on. An absence is somebody who belongs to
  nothing, which is every person a region founds, and it is also the answer for somebody the book
  has never heard of; the two are the same answer on purpose.
- **`Newborn.Mother.entity`** — the mother's affiliation, assembled by the caller out of whatever
  its tier holds. `BirthProcedureScanTest`'s component census is widened deliberately rather than
  loosened: the guard's subject is inheritable *capability*, and a membership is a tie that confers
  nothing anybody could breed for.
- **`ABirthWritesTheMembershipTheHeirArmReadsTest`** — the done-criterion, driven from the producers
  on §6.2's terms. Two children who differ only in what their mothers belonged to, put in front of
  the real gate list over the shipped office table: the child of a member is admitted, the child of
  a stranger is refused **by name**. That contrast is what makes V6.1's arm distinguishable from
  this gate.

### Changed

- **`RegionCommitter` takes a `Chronicle`**, with no default, for the reason the notability filter
  has none: a committer without one would install three centuries of children who belong to nothing,
  every one of them refused for every seat their parents held, and a heir arm that seats nobody looks
  exactly like a world with no heirs. Production passes `WorldHistoryStorage.chronicle(server)` at
  both sites; the founding committer and the pipeline's stay separate, as §S7.4 requires.

### Notes

- **Region-scope mothers still belong to nothing today**, because nothing but the founding and the
  vacancy pass writes an affiliation and a worker holds no world (`RegionScope`). So the shipped
  pre-history writes no birth memberships yet and nothing about it changes — what changed is that
  the moment a mother has one, her children have it too, which is the thing V6.1 needs to be able to
  assume.

---
## [Unreleased] — A gate says which one it is, and the five that are absent say why (V5.1)

V5.1. **The gate list is built, and it answers with a name.** `CandidateGates.refusal` runs the four
gates §6.2 keeps — child/baby, religious profession unless the entity is a religion, member link,
precedence — and hands back the gate that refused rather than a false. That is not only legibility.
§7.4 records the trap: the precedence rejection and tier 2's "holds no office" pool filter agree on
every case this tree can currently produce and they are different rules, so a predicate that could
only say *no* would be tested through one fixture and would be found, on the day a pool admitted an
officeholder, to have been agreeing by accident for three hundred years.

**Each gate is driven from its own producer**, which is the criterion and also the only way the
agreement above can be pulled apart. Childhood is an age against the `adult_age` the race file
declares — the boundary is read out of the loaded people rather than written into the test, so a
pack moving it moves both fixtures. The profession is the one the mint wrote, for both candidates,
through `ProfessionMint`. The membership is a `FigureEntityLink` of the kind the founding writes,
with a worshipper of the civilization's own god as the case that makes the gate read the kind. The
precedence is the number the shipped office templates declare: the monarch is refused the broker's
seat, the diplomat is admitted to it, and the hammerer and the lasher are declared at the same rank
and a sideways move is not moving up.

**A god is what a religion is in this tree**, and the exception is written even though nothing can
reach it. It is the entity a worship link names (§59.7) and the only kind a figure belongs to that
is not a polity; nothing steps a deity as a `Polity` today. An exception that was absent rather than
false would refuse every candidate for every seat a religion ever declares, silently, on the day one
does — the same shape as the appointer's unfillable seat, one gate over.

**The by-position requirement is a second entry point, not a nullable argument.** Waived and
declared-and-empty are opposite outcomes for the same candidate: the heir arm and both residue tiers
pass nothing and the gate is not asked, and V4.3 passes the office ids the position names, where a
source naming none admits nobody. That is DF's behaviour for 24 of its 30 offices, and it is why the
arm is built rather than skipped.

**And the five that are absent are absent with a census behind each.** Sex requirement, creature
list and class list are declared by nothing in vanilla, so the guard scans the shipped office files
*and* the office record's components — there being nowhere else a pack could declare one. The ghost
bit and the active curse have no writer here, so that guard scans the code instead: half a system is
a field, a flag or a call named for one, and §10.7's rule is that a gate reads no field with no
producer. Two absences, two different failure modes, two different scans.

### Added

- **`CandidateGates`** — the gate list, pure and static for `MarriageGate`'s reason: several callers
  and no copies. Refuses a stripped record first and reports it as such, because a tombstone carries
  no race and no profession, the gates that keep children and priests out of thrones therefore
  cannot be asked, and "nothing is known about them" is not a qualification. Unreachable today
  (§S8.4), and the branch is the sanctioned exhaustive switch rather than an instanceof chain.
- **`Gate`** — which gate refused, as a named value with a translation key.
- **`Candidate`** — a figure and their entity ties, refusing a pair that names two people. A
  candidate assembled out of one record and another's memberships is a stranger who passes the
  member gate, and every gate answers correctly about two different people.
- **`ReligiousProfessions`** — one id, `minecraft:cleric`. Written as an id rather than as
  `VillagerProfession.CLERIC` because that type reaches trade sets, points of interest and sound
  events on the way in, and the gate is a pure predicate; one test touches the type and pins the two
  together, so a vanilla rename fails the build rather than silently emptying the set. **It lives
  beside the gate and not beside the professions**: membership of `com.dwarfcraft.sim.profession` is
  minting rights, and `MintCallSiteTest` reviews that list — a file added there is a new way for the
  world to produce people, and this one reads a profession and mints nobody.
- **`EachGateIsAssertedAgainstItsOwnProducerTest`** and **`TheDeadGatesAreDeclaredNowhereTest`** —
  the done-criterion and its other half.

### Notes

- **Liveness is not a gate, here or in DF.** The heir arm tests it itself, after stamping the figure
  so a dead child is consumed rather than revisited through another path (§6), and the residue tiers
  draw from the living. A gate here would be a second answer in a third place and the arm would still
  need its own ordering.
- **A finding the gate list produces before it has a caller: births write no entity membership.** So
  as things stand every heir the arm gathers fails the member gate. The gate is right and the
  producer is missing — the founding writes memberships and birth does not — and V6.1 lands on a
  heir arm that seats nobody until it does.
- **Nothing calls this yet**, and that is V6.1's and V7.1–V7.4's. The arms are still `SeatFill.NOBODY`
  in every shipped world.
- **DF's ninth gate is a caste bit, `CAN_LEARN`.** We have no castes, so it is absent one level
  further up than the other five and is recorded in §9 rather than guarded: there is no file it could
  be declared in to scan.

---
## [Unreleased] — The drain sits at the head of the step, and the year between is where it sits (V3.1)

V3.1. **The succession pass is called, and the interregnum is the placement.** `PerCivStage` runs
`SuccessionPass.of` at the head of every civilization's annual step, and `PerGovernmentStage` runs
the same body over every site government directly after it. The deaths run in the universal phase,
below both. So a figure who dies in year N dies with that year's steps already behind them: the
vacate writes their seats empty and pushes them, and the first pass that can drain them is the head
of that entity's step in year N+1.

**Nothing anywhere waits.** There is no timer, no pending list, no year stamped on a queue entry and
no branch that refuses a year. The vacancy DF has is exactly one year long because of where two
calls are, and it would be zero years long if either moved — filling at the death site is the
obvious tidy-up and it deletes the mechanic silently.

**F2.4's owed second call is discharged, and it is not a second call.** What was owed was that a
site government's offices be stepped as a civilization's are. What would have discharged it badly is
a second pass taking a government: §4.1's sort direction is counterintuitive and invisible in the
output, so two bodies would agree the day they were written and diverge the day one was fixed. Both
stages consume their own work-list and call one body over a bare `Polity`; neither holds an office
table, an arm, or a walk the other does not.

**The per-civ step is not a new slot.** It has held the name since §A4.1 as a declared no-op, and
the stage that replaces it keeps the name — a stage's random stream is addressed by name (§S5.3), so
every existing world draws in the years above it exactly what it drew before. The economy sweep is
still absent, below the succession call rather than instead of it.

**The government list is appended everywhere it is registered**, which is what keeps adding a second
entity kind free: consumer registration order is build order is the order the shuffle draws in
(§S7.7), so a list declared last is built last, shuffled last, and moves no existing list's
permutation. `OneWorldPerSeedTest` pins that as a fact rather than as a promise.

### Added

- **`Succession`** — the seam a scope declares to step offices: the entity as the pass reads it
  (`at`), what a pass or a route left (`store`), and the pass's other three inputs — the shared
  office table, the figure resolver, and the arms. One accessor rather than four, because they are
  the pass's inputs rather than the world's: a scope that declared them separately could declare two
  of the three and step entities against a table nothing filled. `Succession.none()` knows no entity
  and throws on a store, for `Chronicle.none()`'s reason — a dropped vacate is a tenure that ended
  with nothing left saying so.
- **`SuccessionStep`** — the body both steps reach, and the death route's call site. `over` runs the
  pass per entity and stores the seats and the queue; `died` walks the dead figure's entity links,
  asks the scope for a polity per named entity, and puts them through `TenureEnd.byDeath`.
- **`PerCivStage`**, **`PerGovernmentStage`**, **`WorkListKeys.GOVERNMENT`**,
  **`GovernmentListProducer`**, **`WorkListScope.governments()`** and **`WorkListScope.succession()`**.
- **`TheDrainIsAtTheHeadOfTheStepTest`** — the done-criterion, asserted on the year boundary and not
  on a stage index. A king who is his civilization's monarch and his town's mayor dies of age in a
  year the universal pass decided; both seats are empty for the whole of that year, both queues carry
  them, nothing is filled, and both are resolved by the *drain* at the head of their own entity's
  step in the next one. A stage-index assertion would pass in a build that filled the throne in the
  same breath as burying him.

### Changed

- **`AgingAndDeathStage` and `ActorStepStage` reach the vacate at the death.** §5's first route was
  built by V2.2 and called by nothing; both places a death is written now call it. A beast belongs to
  nothing and so leaves no seat, and routing the actor step's kill through the route anyway is what
  keeps that a fact about beasts rather than a rule that stage knows. Both gates — a scope that steps
  no offices, and a figure who did not die — are ahead of the history walk, so the universal pass
  stays the cheap half of the year (§A7).
- **`per_civ` is no longer a `DeferredStage`.** Same name, same phase, same position; `per_religion`
  is now the only slot in §A4.1's list.

### Notes

- **The arms are `SeatFill.NOBODY` in every shipped world**, so a world stepping this drains its
  queues, retries its seats and fills none of them. That is a real year rather than a placeholder —
  it is what a polity with nobody left answers — and it is the state entry 59's five-hundred-year
  census says every civilization ends in. The declared rule is V6.1's and the cascade is V7.1–V7.4's.
- **The government list is empty in every shipped world**, because `GovernmentMint` derives a
  government at founding and no store commits one. The step is §A4.1's declared-empty slot: it exists
  now so that a government store, when it arrives, changes no ordering — and therefore no random
  stream — above it.
- **A step does not record an incumbency, and that is a finding.** `SuccessionPass.fills()` is the
  pass's output and `Incumbency` is typed on a civilization, so a government's fill has nowhere to be
  written — and a step that recorded one entity kind's tenures and dropped the other's would be
  exactly the divergence the one body exists to prevent. It costs nothing today because the shipped
  arms fill nobody. §12 already carries the seat/incumbency reconciliation; this is the second place
  it is load-bearing.
- **A promotee's office elsewhere is not resigned yet.** `SuccessionPass.of`'s reach is the caller's
  link walk, and a civilization holds no link to the governments it founded (§S3.5.1) — so a monarch
  crowned at the per-civ step stays mayor until that government's own step comes round, which is the
  behaviour the four-argument overload documents for a caller with no walk. The walk arrives with a
  government store, and it is one argument.
- **The death route's walk is membership**, because membership is the walk this tree has. DF reaches
  a dead figure's offices through position links on the figure; two entity-link kinds are shipped and
  neither is one (§59.7), so the entities asked are the ones the figure belonged to — which is where
  a founder's civilization and the government of the site they were founded at both are.

---
## [Unreleased] — A civilization's fall ends every tenure under it, and nobody has to die for it (V2.4)

V2.4. **Route 3 of §5, and the one that is not about a figure.** `TenureEnd.byDissolution(polities)`
walks the entities handed in rather than one figure across them, and puts every seat any of them has
a holder in through the one vacate. A civilization's fall takes its own offices *and* the offices of
the site governments it founded — separate entities in a separate store — because a fall that ended
only the civ's seats leaves every mayor of every hillock serving a polity that no longer exists. He
is not reachable afterwards by anything: a fallen entity is never stepped again, so his seat is on
no worklist, nothing throws, and the record simply keeps saying he is mayor for the remaining three
centuries and in every query about them.

**It reads no liveness, and that is §2.8 rather than an omission.** Everybody sitting in a seat
leaves it, alive or dead, and the route is handed nothing it could ask. Six of DF's eight
tenure-ending routes leave the whole roster alive (§1.7) and dissolution is one of them; that *our*
dissolution predicate happens to require a dead roster today is a fact about the predicate, not
about the seats. A test asserts the fall against a polity whose every officer is alive and stays
alive, and a scan pins that the route reaches for no liveness once somebody has one to hand.

**Which governments fall is the caller's link walk**, the same rule V2.2 wrote for death and V2.3
for promotion. A `GovernmentId` carries no back-reference to the civilization that minted it, by
design (§S3.5.1), so nothing here can find one and nothing here scans for one. An entity the caller
did not name keeps its officers, and the honest consequence is that the walk decides how far the
fall reaches.

**The entries it pushes are never drained, and they are pushed anyway.** No pass reads them — the
queue dies with the record that holds it. Suppressing the push to keep the record tidy would be a
second way to write a seat empty, which is the half-pair the one instruction exists to make
unbuildable (V2.1). Nothing is deleted and nothing is dated either: the seats stay as records
carrying the officers who last held them, because that is what a query about year 40 reads while
history sits at 300 (§A8.1), and when the fall happened is `DissolutionStage`'s to record.

### Added

- **`TenureEnd.byDissolution`** — §5's third route. Returns the same entities in the same order,
  each with every seat empty and its own queue carrying what fell in the entity's own seat order; an
  entity that seated nobody comes back the record it was handed. Refuses the same entity twice, for
  `byDeath`'s reason. A seat that was already empty is not pushed a second time, because the vacate
  refuses one — so a fall following a death appends only what it actually emptied.
- **`ADissolutionEndsEveryTenureUnderItTest`** — the done-criteria: every seat of the dissolved
  civilization vacated with its last holder kept, the government's mayoralty ended on the
  government's own queue, every officer alive throughout, the inactive and superseded seats ended
  the same way (a holder left in one is unreachable forever), nothing filled and the year unmoved,
  the same entity twice refused, and the route scanned for any liveness read at all.

### Changed

- **`VacancyPass`'s fallen-civilization gate keeps its behaviour and loses its reasoning.** The
  comment claimed the candidate arm would find nobody in any case, because a dissolved
  civilization's roster is dead by definition. Struck through in place per the house rule and
  corrected under §2.8: liveness is not what empties a seat, the fall is, and a live member of a
  fallen polity is exactly what that arm would have seated. Both arms are gated there, not one.
- **`TenureEnd`'s duplicate-entity refusal now names the occasion** rather than the figure, since
  the third route has no figure to name.

### Notes

- **Still unwired, in the same sense V2.1 through V2.3 are.** `DissolutionStage` closes the reign
  and the incumbencies a fall was holding open and knows nothing about seats, because nothing in the
  annual cycle steps a `Polity` yet. The route exists first so that the stage, when the seat layer
  is wired into it, arrives through it rather than growing a walk of its own — and so that the walk
  it will need (the civ plus its governments) is already the thing the route asks for.
- **The fall is not a second mechanic on the office.** What ends is the thing that had one, which is
  `DissolutionStage`'s existing wording and is why this route deactivates nothing, supersedes
  nothing and deletes nothing. A seat of a fallen entity is an ordinary vacant seat that no pass
  will ever visit again.

---
## [Unreleased] — A successor leaves everything else behind, and the seats refill before the next entry (V2.3)

V2.3. **Route 2 of §5, and the one recursion in the pass.** A successor resigns every office they
were already holding, and those seats are refilled *immediately* — depth-first, across entities,
before the drain reaches its next queue entry. A general crowned monarch leaves a generalship whose
own successor may leave a mayoralty in a different entity, and all of it resolves inside the one
call that crowned him.

**The route is the death walk with one seat held back.** `TenureEnd.byPromotion(figure, taken,
polities)` is `byDeath` minus the seat the promotion was into, because a promotion is a figure
leaving everything *except* the office that promoted them. One argument is the whole difference, so
there are not two walks that have to keep agreeing about what a seat is (§2.8). It returns the
vacated entities beside the resigned ids in the order the walk found them, and it fills nothing — a
route that filled would need the arms, the office table and the year, which is the whole pass
smuggled into a route.

**Immediate rather than enqueued, and that is not tidiness.** The seat is vacant from the moment of
the promotion, and every later question in the same pass is asked against the state it left: §7.2's
pool of figures holding no office at all, §7.4's rejection of anyone already outranking the seat.
Deferring the refill to next year is a different world, not a slower one — the residue would spend
this year's draws over a roster still counting the promotee as seated. The order the seats are
offered in is therefore what the test asserts, not the set of them: this is the bond-drift class,
where a count comes out identical either way.

**The reach is the caller's link walk, and it is stated as a criterion rather than a limitation.**
The pass is handed the other entities alongside the one being stepped, the same rule V2.2 wrote for
death. A promotee's office in an entity nobody named is not resigned; the alternative is scanning
every polity in the world to find one new monarch's hillock, which is the whole-world scan this
project does not write. A seat elsewhere is only offered if that entity's own pass would have
visited it — active, declared, not superseded — which is Pass B's skip list read at the door rather
than a second rule that would have to be kept in step.

**Termination is a bound, not a hope.** A seat may be resigned once per pass, so each level consumes
at least one out of a fixed set and the depth cannot exceed it. A second resignation of the same
seat is refused loudly: it is a tenure with no year in it, and it is the shape a cycle between two
figures arrives in. Nothing about the arms is relied on for the bound, which matters because neither
arm exists yet — the guard has to hold for whatever V6.1 and V7.x turn out to answer.

### Added

- **`TenureEnd.byPromotion`** and **`TenureEnd.Resigned`** — §5's second route, sharing one walk with
  `byDeath`. Refuses a figure who is not sitting in the seat it names: the seat being kept is the
  whole of what this route holds back, so a call that cannot find it would vacate everything the
  figure holds, which is the death route wearing this one's name.
- **`Realm`** (package-private) — the seat state as the pass walks it, which is more than one entity
  because a resignation is. Mutable for the length of one call and never stored; every write still
  produces a new `Polity`. Holds the entities the caller named and no others.
- **`SuccessionPass.of(polity, offices, figures, fill, elsewhere)`** and
  **`SuccessionPass.elsewhere()`** — the other entities in, the other entities out. **All of them
  are the caller's to store**; dropping one leaves a figure holding an office they resigned in the
  same breath as taking another. The four-argument form still exists and means "no other entity is
  reachable from here".
- **`SuccessionPass.Route.RESIGNATION`** — the third walk. The arm is the declared rule, as the
  drain's is; what the route says is that the seat was on no worklist when the pass began, because
  somebody was sitting in it.
- **`Polity.with(Seat)`** (package-private) — how the pass writes an install back into the state it
  is walking. It cannot become a second vacate: producing a vacant seat needs either the seat's own
  `vacate`, which is package-private with one call site, or the constructor, which nothing outside
  `Seat` reaches.
- **`ASuccessorResignsAndTheSeatsRefillAtOnceTest`** — the done-criteria. A generalship opened and
  filled in the same call; a three-deep chain that terminates where the chain does; the drain's
  second entry waiting for everything the first set off; the mayoralty in another entity filled in
  that entity; the entity nobody named left untouched; a resigned seat nobody takes carried forward
  on the queue and resolved the following year; a seat of an office its own entity skips resigned
  but never offered; and the double resignation refused.

### Changed

- **`SuccessionPass.queue()` is no longer empty-always.** Every entry the pass was *handed* is still
  consumed however it went. What can be on the queue it returns is an entry the pass itself pushed —
  a seat resigned mid-pass, offered once at the moment it fell. Filled or not it goes forward: next
  year's drain consumes it doing nothing if somebody is sitting there, and a seat still empty is one
  Pass B scans into the residue anyway. This is not the accumulation V1.3 ruled out, which was an
  entry surviving *its own* pass unresolved.
- **The pass's mid-pass state is a `Realm` rather than a map of one entity's seats.** The drain and
  the residue read and write the stepped entity through it and are otherwise unchanged.

### Notes

- **A resigned seat is not in `stillVacant()`, and that is correct.** That list is Pass B's
  worklist, and Pass B saw somebody sitting in the seat. The seat gets its declared-rule offer at
  the resignation and its cascade offer next year, which is the same sequence every other vacancy
  gets — one of each, in order, straddling a year boundary.
- **Still unwired.** Nothing in the annual cycle steps a `Polity`, so no promotion in a generated
  world reaches this. What the wiring will have to decide is which entities the link walk hands in,
  because that is now the thing that decides how far a promotion reaches.

---
## [Unreleased] — A death ends every tenure the figure was serving, and fills none of them (V2.2)

V2.2. **Death is the first route into the one vacate.** `TenureEnd.byDeath(figure, polities)` walks
the entities the caller's link walk named, finds every seat the dead figure is sitting in, and puts
each one through `Polity.vacate` (succession.md §5). A king who is his own general leaves both
seats; a king who is also mayor of a hillock leaves seats in two entities that live in two stores
and cannot see each other's records.

**The walk is out on the route because the links are not the entity's.** `Polity.vacate` takes a
seat id on purpose — it is one instruction about one seat, and an entity is in no position to know
that the figure leaving it is sitting somewhere else too. A death is the opposite shape: one figure,
however many seats, however many entities. So the route owns the walk and the entity owns the
instruction, which is the split V2.1's notes predicted this version would need.

**A seat is found by reading it, and only where the caller pointed.** Who is sitting in a seat is
what the seat says (§2.8), never what a roster or a link list says. And the search is over the
polities handed in rather than over the world: a route that scanned every entity to find one dead
king is the whole-world scan this project does not write.

**Nothing here fills, and that absence is the interregnum.** No pass call, no arm, no draw, and no
year parameter — a vacate is not dated. A figure dying in year N has their seats resolved at the
head of that entity's step in year N+1, because the drain is what fills them and the drain runs
where the annual cycle puts it (§4.3). Filling at the death site is the obvious tidy-up and it
deletes a year of vacancy DF has, silently and while looking better.

### Added

- **`TenureEnd`** (`sim.office`) — §5's routes, with death built. `byDeath` returns the same
  entities in the same order, each carrying its vacated seats and the entries pushed for them; an
  entity the figure held nothing in comes back the record it was handed. Refuses the same entity
  named twice: both copies would be vacated from the state before the death and only one can be
  stored, so the other's queue entries would be lost while looking like a year in which nobody
  qualified.
- **`ADeathVacatesEverySeatAndFillsNoneTest`** — the done-criteria: two seats of one entity both
  vacated and both queued in the entity's own seat order, two seats across two entities both
  vacated onto their own queues, the seats of the living untouched (and the same records, not
  copies), an inactive seat's holder carried out the same way, and nothing filled in the year of
  the death — with the next year's pass run afterwards to show the vacancy was real and was
  resolved by the drain the death had pushed.

### Changed

- **`ThereIsOneVacateAndItEnqueuesTest`'s scan now pins the seat's own vacate** (`vacate()`, no
  argument) rather than every call spelled `vacate`. `Polity.vacate(SeatId)` having callers is the
  point of it existing, and this is the first of them; what may have exactly one call site in the
  build is the half that writes a seat empty without pushing it.

### Notes

- **Still unwired, in the same sense V2.1 was.** Nothing in the annual cycle steps a `Polity` yet,
  so no death in a generated world reaches this — `FigureBook#recordDeath` remains the only writer
  of a death and it knows nothing about seats. The route exists first so that the handler, when it
  is wired, arrives through it instead of growing a walk of its own.
- **The route reports nothing but the polities.** Which tenures ended is derivable from the queues
  it pushed, and the succession event (§1.8) is a write the caller makes; a route that returned a
  narrative would be deciding what a death means to the chronicle before the chronicle asks.

---
## [Unreleased] — A tenure ends in one place, and the queue entry is written in the same breath (V2.1)

V2.1. **There is one vacate, and it enqueues.** `Polity.vacate(SeatId)` writes the seat empty,
leaves the departing figure on it as its last holder, and pushes the seat onto the entity's queue —
one call, because a holder leaving is one event (succession.md §5). Death, resignation on promotion
and entity dissolution are the three routes whose generating condition exists here, and five more
are held with a trigger; all eight arrive at this call or they do not happen.

**The count is the criterion, and the reason is that half of it is silent.** A seat written empty
and never queued waits for the residue to notice it — a year late, a tier down, and reported
nowhere. A seat queued and never emptied is a drain entry offering an occupied seat, consumed doing
nothing (V0.3 made the install unwritable, so it cannot even go wrong loudly). Neither throws and
both look exactly like a year in which nobody qualified, which is the failure this project keeps
having to tell apart from "the pass did not run" (§7.5).

**So the second call site is unwritable rather than forbidden.** `Seat.Held#vacate` is
package-private, `Polity.enqueue` is gone, and nothing outside `Seat` constructs the vacant state by
hand — the three ways to get half the pair, closed structurally and asserted by scan, in the shape
V0.3 already used for the install.

### Added

- **`Polity#vacate(SeatId)`** (`sim.office`) — §5's whole instruction. Refuses a seat this entity
  has no record of (nothing deletes a seat, so the id names another entity's, and vacating it here
  would leave *that* tenure open) and refuses a seat nobody is sitting in (the empty seat is retried
  by existing, so a second push resolves nothing and hides a route that has lost track of whose
  tenure it was ending).
- **`ThereIsOneVacateAndItEnqueuesTest`** — the done-criterion as a source scan: exactly one
  `.vacate(` call site in `src/main/java` and it is inside `Polity#vacate`, nothing outside `Seat`
  builds a `Vacant` by hand, `Seat.Held#vacate` is not public, and `Polity` offers no `enqueue`.
  Plus the behaviour: the seat goes empty and keeps its last holder and its active flag, the entry
  is pushed by the same call, the entry the vacate pushed is the one the drain asks about, and
  nothing else about the entity moves.

### Changed

- **`Seat.Held#vacate` is package-private.** It is half of the pair, and a route that could reach it
  from another package could write that half alone.
- **`Polity#enqueue` is removed**, folded into the vacate. It was the other half, offered on its
  own.
- **`TheDrainClearsAndTheSeatPersistsTest` vacates through the shipped instruction** instead of
  assembling a vacated polity by hand, so a drain criterion cannot be met against a queue the test
  wrote itself. Its double-push case builds the doubled queue directly and says why: two routes
  reaching one seat in a year is two pushes of one id, and the second *vacate* is refused.

### Notes

- **No route calls it yet, and that is the point of building it first.** Nothing in the tree ends a
  tenure against a seat today — dissolution closes `Incumbency` spans and no seats exist under it —
  so V2.1 ships the instruction before the callers, and the scan is what makes the callers arrive
  through it rather than each growing its own.
- **The vacate takes a seat id, not a figure.** A death handler walks the departing figure's office
  links and vacates each seat it finds; putting the walk in here would make the one instruction
  route-shaped, and the entity that owns the seats is not the thing that owns the links.
- **The interregnum is still stage ordering and not a rule (§5).** This pushes; nothing here fills.
  A figure dying in year N has their seat resolved at the head of that entity's step in N+1, which
  is a year of vacancy DF has and a fill-at-the-death-site would delete.

---
## [Unreleased] — The queue is drained and the empty seat is what is left behind (V1.3)

V1.3. **The four steps are one call over a bare entity.** Succession's drain and residue
(succession.md §4.3, §4.4) join Pass A and Pass B in one body, and the per-civilization step and
the per-site-government step now have the same thing to call. That was F2.4's owed second caller,
and it is a seam rather than a tidiness: §4.1's sort direction is counterintuitive and invisible in
the output, so two bodies would agree on the day they were written and diverge silently on the day
one of them was fixed.

**The queue clears every pass, and it clears whether or not anybody was found.** Every entry is
consumed — consumed when the arm answered with nobody, consumed when an earlier entry had already
filled the seat, consumed when Pass B skipped the office out from under it. What persists is the
seat: still vacant, still active, still naming the holder who left it, and first in line for the
residue in the same pass. A walk that cleared its queue only when somebody was found would pass a
suite written against a full world and accumulate in exactly the years a polity has nobody left,
which is the state entry 59's five-hundred-year census says every civilization ends in.

**This is what §2.1 bought.** A queue carrying the vacancy would have to keep entries alive across
years to retry them, and an entry that survives its pass can be pushed twice — a seat empty for
forty years arriving at year 41 as forty entries naming it. A seat that carries its own vacancy is
retried by existing, and there is nothing to accumulate.

### Added

- **`SuccessionPass`** (`sim.office`) — the whole pass, as a pure function of a `Polity`, the office
  table, a figure lookup and the two arms. Sorts, materialises, drains, walks the residue, and
  returns the seats to store, an empty queue, who took what and by which route, and the seats it
  left empty. Mutates nothing, stores nothing, spends no randomness.
- **`Polity`** — the bare entity the pass is handed and the whole of what it reads: id, year,
  declared roster, seats, headcount, retired offices, queue. `after(...)` writes the seats and the
  cleared queue back together, because storing one half is the accumulating queue this entry rules
  out; `enqueue(...)` is §5's push.
- **`SeatFill`** — the two arms as one interface: `byDeclaredRule` for the drain (§6) and
  `byCascade` for the residue (§7), both answering with a figure or with nobody. `SeatFill.NOBODY`
  answers nobody to both, which is a real year rather than a stub — a polity with nobody left gives
  exactly that answer, and it is the fixture the drain's own criteria are stated against.
- **`Opening`** — one vacant seat as the arm asked about it sees it: the seat, its resolved office,
  every seat of the entity *as it stands mid-pass*, and the year. Refuses an inactive seat and a
  seat/office mismatch at construction.
- **`TheDrainClearsAndTheSeatPersistsTest`** — the three done-criteria, each asserted against an arm
  that fills nothing as well as one that fills things, plus the pairs that keep them honest: ten
  consecutive passes never accumulate, a seat the drain declines goes through the cascade in the
  same pass, one it fills is not offered to the cascade at all, the residue walks least-senior-first
  whatever order the queue was in, a superseded and an inactive seat's entries are consumed with no
  arm asked, a second entry for a filled seat is consumed with no arm asked, a figure seated earlier
  in the pass is visible to every later arm, and a site government is stepped through the same call.

### Notes

- **The degrade is on the departing holder, not on the seat.** §S2.3 says resolution always answers
  and may answer with less, and the heir arm's whole input is somebody to gather child links from —
  so a figure the ledger has forgotten and a seat nobody ever sat in are deliberately the *same*
  empty, and the arm has one case rather than two. The alternative is aborting an entity's year over
  a figure the world has stopped remembering.
- **Three entries are consumed with no arm asked, and each is an absence rather than a rule.** A
  superseded office's seat is not in Pass B's worklist, so it is not visitable. An inactive seat was
  never enqueued, so no draw is spent finding out. And a seat an earlier entry already filled is
  `Seat.Held` by the time the second reaches it — the duplicate push DF resolves by silently
  clobbering an incumbent is not a call this can make, because `install` does not exist on a held
  seat (V0.3).
- **A queue naming a seat the entity has no record of throws.** Nothing in this tree deletes a seat,
  so an id with nothing behind it is another entity's queue — and dropping it quietly would leave a
  real seat unresolved in the entity it does belong to.
- **The body stays in `sim.office` on `OfficeOrder`'s terms.** Membership of `sim.vacancy` is
  minting rights (`MintCallSiteTest`), and the pass that decides *when* a seat is filled has no
  business being able to mint the person who fills it. Everything that chooses a person is behind
  `SeatFill`; the cascade's tier 3 implementation of it is what will go in that package, and it will
  be added to that test's list when it does.
- **Every arm is handed the seats as they stand at the moment it is asked.** §7.2's pool filter is a
  candidate holding no office at all, and a pool built against the seats the pass *started* with
  would offer a second seat in the same year to the figure the drain just seated. Copied per call
  rather than handed as a live view — an arm reading a list that changes underneath it is the same
  bug with no line of code to point at.
- **`Fill` records the route, not the arm.** Which of the declared rule's two arms answered, and
  which tier of the cascade paid, are V6.1's and V7.x's to report. What the body knows is which
  worklist the seat was on, and it says that and no more.
- **`ProvenanceIsAQueryTest`'s allowance is now a list of files rather than one file, and that is
  the second guard this tree has met on its own vocabulary.** The scan forbids a stored "place a
  thing has been", and `lastHolder` matches it because a previous carrier is where an object has
  been under another name — while a seat's last holder is a *person who sat in an office*. The drain
  reads that field, so the pass matched. Renaming past the grep is the move this project treats as
  the opposite of compliance, so the guard was rewritten instead: the exemption is a named list, a
  file joins it by claiming it reads who sat in an office, and what keeps it narrow is unchanged —
  the pinning test still asserts the field's shape and type, so a `SiteId` arriving under that name
  fails on every file on the list. The list will grow as V6.1's heir arm lands, and the diff that
  adds a name is the review.
- **§4.3 and §4.4 in succession.md are rewritten with what this settled**, including why the residue
  walks Pass B's worklist rather than the drain's leavings and why the two steps are one body.

---
## [Unreleased] — An office is a declaration until the pass runs, and only the shortfall is built (V1.2)

V1.2. **Pass B exists, and it is the door every later tier comes through.** Succession's second step
(succession.md §4.2) turns an entity's declared offices into seat records, activates the ones whose
population requirement is met, skips the ones a ladder has retired, and hands the drain and the
residue the only worklist they get. An office Pass B skips is invisible to the entire cascade — not
filtered later, absent at the door.

**Creator and scanner in one, deliberately.** Which of an office's seats already exist is what
decides both how many to allocate and which to enqueue, so splitting the two would put them on
either side of a question neither could answer. Existing seats are counted: an occupied one counted
and dropped, a vacant one counted and enqueued, and only the difference allocated. The second year's
pass therefore allocates nothing, which is what makes the same seat retryable in year 41 that was
vacant in year 40 rather than a fresh record being invented annually.

**The two absences this entry has to keep apart.** A seat whose threshold is unmet and an office
that was superseded are both "no tier sees it", and they are not the same nothing: the first is a
record with an identity that is retried every year until its settlement grows, the second was never
materialised at all. A pass that produced no record in either case would still satisfy three of the
four done-criteria and would lose a seat's history the first time a town crossed a threshold.

### Added

- **`SeatScan`** (`sim.office`) — Pass B, as a pure function of `(entity, Pass A's order, the
  entity's existing seats, a headcount, the offices retired for it)`. Returns the seats the entity
  has after the pass, the vacant-and-active ones as a worklist in Pass A's order, and whether the
  entity received any offices at all. Writes nothing and reads no world state, so the step that
  drives it decides when a year happens.
- **`PassBMaterialisesOnlyTheShortfallTest`** — the four done-criteria and the pairs that keep them
  honest: a second pass allocates nothing, a held seat is never re-offered, a vacated seat is
  enqueued as the *same* record so the heir arm still has its departing holder, the seat that waited
  is the seat that activates, and the shipped mountain roster materialises five seats queued
  diplomat to throne.

### Notes

- **The shortfall is allocated at the indices nothing occupies, not at `count`.** A seat's id is
  derived from `(entity, office, index)` (§60.1), so allocating a taken index is not a duplicate
  record — it is one id naming two, and no later pass could say which one it filled. Two seats
  arriving at one index, or another entity's seat arriving in the count, are both refused where they
  are readable rather than at the fill that would pick one of them.
- **How many seats an office demands is one, because nothing declares otherwise.** No shipped
  template carries a count. Re-arms on one that does, at which point the demand becomes a read off
  `Office` and the loop is unchanged. Recorded in §4.2.
- **The active gate sits at the enqueue rather than at each tier's entry.** DF asks it per seat as
  the cascade opens; asking it once as the worklist is built is the same question with one asker,
  and it makes "a seat no tier visits" a property of the queue instead of a check three tiers have
  to keep agreeing on. No draw rides on it either way — an inactive seat is refused before the
  cascade spends anything (§1.4). Activation is set and never cleared (§8.1): a settlement that
  empties out un-seats nobody, and the test walks a town up past a threshold and back down again.
- **Supersession is flagged per (entity, office) and not per seat, and §8.3 now says so.** The seat
  is the obvious place for the bit and it is the wrong one: the skip's strongest case is an office
  retired before anybody materialised a seat for it, and a seat-carried flag cannot write that case
  down. A skipped office produces no seat, no queue entry, and no stamp when it is the whole roster.
  The setter stays held on a template declaring a superseding office; the skip is built regardless,
  because the skip is what a later tier's invisibility is made of.
- **Nothing here deletes a seat.** Seats of offices the pass did not visit — retired, dropped from a
  roster, or named by no pack — are carried through untouched, because a pass that dropped what it
  did not recognise would lose who last held an office a template stopped declaring.
- **The parameter is `supersededOffices` and the name is doing work.** A bare `superseded` is the
  word `EditionsAreAQueryTest`'s build-wide scan owns for one written work replacing another, and it
  went red on the first run. Renaming past a guard is the move this project treats as the opposite
  of compliance, so the fix is the one that is true rather than the one that is quiet: this is a set
  of offices, the identifier says which subject it belongs to, and the reason is written into the
  javadoc where the next reader of either file will find it.

---
## [Unreleased] — What these four worlds were founded as, written down (F5.1)

F5.1. **The placement census exists**, which is the baseline D2 owes. Placement draws every
civilization out of one shared stream whose per-civilization prefix is terrain-dependent and
unbounded, so a change anywhere under the tile selector moves what every later civilization draws.
That is the bond-drift defect class exactly — **pairings move without counts moving** — and no test
asserting totals can see it. Until now nothing checked it at all: the suite asserted that a founding
seats its dial, names ten people each and puts them somewhere legal, all of which stay true through
a founding that has silently rearranged itself.

**Nothing here counts anything.** Four worlds are founded through the production path and compared
entry by entry against a checked-in file: per world, an ordered list of `(template, race, site key,
site type, site position, founder figure keys in mint order)` and nothing derived. A red census names
the first civilization that moved, what it is now and what it was.

**A red census is a finding, not a fixture to refresh.** The regeneration is behind
`DWARFCRAFT_PLACEMENT_CENSUS=1` and never happens as a side effect of a build, because the thing
that makes this a census rather than a golden file is that somebody writes down which mechanic
moved. Regenerating it is a changelog line.

### Added

- **`PlacementCensus`** (test harness) — the record and its file, `placement.properties`. Loads,
  writes, and refuses a malformed or absent record by name rather than by a parse error.
- **`PlacementCensusTest`** — the comparison, on every build. Founds through
  `FoundingAttempts.found` under `RejectPolicy.DEFAULT` over `CivFounding.place`, so a re-roll, a
  shortfall or a changed reject policy all move the census. Four worlds rather than one:
  `medium/normal`, `medium/sparse`, `small/normal` and `small/crowded`, the first at the seed every
  other census in the tree founds at. Under five seconds — the skeleton is a few thousand hashes per
  world and nothing founds a region's settlements, because a civilization is placed before year 1's
  first history stage runs (§S3.3).

### Notes

- **The site position is in the census and the design's tuple did not name it.** The tuple names the
  site key, which in DF is where a site is; ours is `SiteId.ofWorld(seed, ordinal)`, a pure function
  of the world seed and a dense ordinal, so it is the same uuid whatever the founding does with it.
  A census carrying only the key would be green through a change that moved every capital in the
  world. The key is kept — it says which record — and the position is written beside it, which is
  the field the granularity rule names first.
- **What the census cannot see, stated rather than discovered later.** Its worlds are surveyed as
  `RegionSurvey.UNSURVEYED` over `TestGround`, because a unit test has no chunk generator. So a
  change to the survey or to real terrain moves nothing here, and the census is a function of this
  repository rather than of a world generator — which is what a baseline has to be.
- **The founder keys are derived too, and they are recorded anyway.** A roster of ten uuids that are
  each a function of the civilization id and a cohort index says nothing on its own; what it says is
  *how many came out and in which order*, and the mint order is the mechanism (§59.6 before §59.7).
  A cohort that shrank, or an officeholder that stopped being charged against the ten, moves it.

---
## [Unreleased] — A civilization that has lost everything is still something the world can talk about (F4.3)

F4.3. **The three absences render as states.** A civilization with no capital, one tied to no
settlement, and a settlement whose builder was never written down are all ordinary — the design
entry says so of each of them, in three different places — and none of the three had a reader that
could say which one it was looking at. `/dwarfcraft civs` printed one line about the seat and
nothing at all about the ties, so a civilization whose every link had lapsed was rendered exactly
like one founded seatless a moment ago, and `Site.maker`'s "absent is legal and normal" was carried
by no output anywhere.

**A blank is what a reader that failed to look also prints, and that is the whole argument.** §S3.6.2
forbids a simulated state a player can be affected by that nothing in the game can express; a report
that prints nothing for a lost seat is not expressing landlessness, it is failing to distinguish it
from a bug in the report. So each absence says which absence it is, in words, with the section that
makes it legal.

**The archive word finally has a reader.** F2.5 bought *who once held this* for a word per link and
nothing outside the test suite has asked since. The seat line and the new sites block are what it
was bought for: a seat that lapsed reads as lapsed, a tie that means nothing now says what it used
to mean, and a civilization tied to nothing says that no tie was ever made — which is a different
world and now looks like one.

### Added

- **`SiteLinks.everSeatedAt`** — every site an entity has ever carried the capital bit for, live or
  lapsed. The sibling `seatOf` has needed since F1.1: one empty answer covered both "never had a
  capital" and "capital sacked", and a report cannot narrate a state it cannot ask about. Not
  single-valued, and that is not the laxity `seatOf` refuses — a capital that moved three times
  leaves the bit archived on three links and all three are true; what at most one link may carry is
  the *live* bit, still asserted at the writer.
- **The `sites:` block on `/dwarfcraft civs`** — every link the civilization holds, live and lapsed,
  each with what it means now, what it used to mean, and who built the settlement. Deliberately not
  ownership: at year 1 the holder of a site is its government rather than the civilization that
  founded it (§S3.5), so a block printed off `holders` would name the wrong entity on every line.
- **`ASitelessCivIsRenderableTest`** — the design entry's own guard, which asked for the roster
  query, the report and the dissolution predicate to be asserted together against a civilization
  whose every link is archived. Also the two seatless states apart, the two siteless states apart, a
  maker-less settlement, and a maker no history has a record of.

### Changed

- **`CivsCommand.report` takes stores and renderers instead of a `CommandSourceStack`.** The states
  this entry is about are the ones no world reaches on purpose, and a report exercisable only by
  founding a world and waiting for one is a report nothing checks. The two renderers move into a
  `Naming` record handed in, so the report reaches no static loader — which is what made the test
  above possible at all, the loaders throwing before mod initialisation.

### Notes

- **Nothing here dates anything.** A link's archive word says a bit lapsed and not in which year, so
  "the seat lapsed" is as much as this can say under any year argument, and the report says so rather
  than implying a date it does not have. The date arrives when a link gets one.
- **A seat that lapsed and a seat that moved are the same shape to this report**, because they are
  the same shape on the link: `SiteLinks.seat` is a clear across every link then one set, so a
  relocation archives the bit on the site it left. A civilization seated now prints its seat and its
  former ones are visible in the sites block; one seated nowhere prints every site it ever was.

---
## [Unreleased] — A seat nobody can fill is filled by somebody nobody has met (F3.2)

F3.2. **The vacancy pass may withdraw from the anonymous layer**, transcribing §59.6's terminal
fallback and closing D4. When an office falls empty and nobody the world has already named can take
it, one of the settlement's ninety anonymous residents is given a name and takes it — and the
headcount goes down by one in the same call.

**This is the piece with no counterpart in our tree, and it is the one that still works at year
200.** F2.9's ten strangers are a near-complete marriage graph in year 1 and a single closed lineage
by generation 3, at which point a correct incest filter — ours is already exactly DF's — rejects
every pair in the settlement. The gate is working and the pool is empty. What refills it is a layer
the founding barely touched: the eighty or ninety who were never named. Without this door the
cohort's size is a one-off injection and the marriage pool closes over the founding families whatever
that size was.

**Nothing calls it yet, and the scope of that is stated rather than left to be discovered.** Which
seats are vacant in a year, and what ends the tenure that made one vacant, is the succession pass's
question; this is the door it will use. The pass is driven by an explicit `Vacancy` handed in
from outside, which is why nothing in the annual cycle changed with this entry.

### Added

- **`com.dwarfcraft.sim.vacancy`: `Vacancy`, `Promotion`, `VacancyPass`.** A vacancy is not stored
  and this does not store one — an office with no incumbent is the *absence* of an `Incumbency`
  (§S3.2), so a vacancy is a question asked for the length of one call. It carries the **site**,
  which DF's pass does not have to: DF reaches the anonymous population through the entity's own
  site list, and our pool is keyed by site (§59.5), so which settlement a seat is filled out of is
  resolved before the pass is asked rather than inside it.
- **`FigureLedger.mint(Promotion)`, the fifth mint door.** The same code and the same guarantees as
  the other four — the debit, the idempotence, the refusal to re-mint someone stripped — and the
  same payer as the fourth. **A promotion *is* a withdrawal**, which is the whole of what D4 buys,
  so the site is required rather than optional: there is no promotion that costs nobody the way a
  beast does. `Promotion` cannot be built outside its package, so the set of ways the world produces
  people is still small, named and enforced by the compiler.
- **`Headcounts`**, the third read surface over the statistical layer. `Settlements` answers what a
  settlement was founded to hold and `CivPopulations` what a civilization owns; a promotion needs to
  know whether anybody is left at one place *now*. **Not a second method on `Settlements`**, and the
  reason is which tier can answer: a region buffer holds its own site drafts and has no record of
  who has been drawn out of them since, because a withdrawal is a mint and mints are the world's
  (§S3.4). The answer it would have to give — zero — is indistinguishable from a drained settlement,
  which is the one case a promotion must refuse to run on.
- **`AdultBand`**, which is `CivFounder`'s founder-age draw with one caller added rather than
  copied. A stranger promoted in year 200 is an adult of their people on the same terms a founder is,
  and two definitions of that would drift into two kinds of person.
- **`AVacancyPromotesFromTheHeadcountTest`** (6 assertions). The pair is asserted **as a pair**, for
  F1.3's reason: "the pool went down by one" is true of the defect as well as of the mechanism, and
  an unpaired decrement is D16's spurious extinction, which presents as a dissolution bug in a
  system that has nothing to do with this one. The world it runs in is a real founding fifty years
  on, with its cohort buried and its ruler alive in the one office the founding filled — which is
  the ordinary state that makes the fallback the only reachable arm.

### Changed

- **`FigureId.ofCivilization` names promoted figures too, and its ordinal is the roster's size.** The
  founding cohort numbers `0..k` and every promotion continues that sequence, which cannot hand an
  ordinal out twice because a roster is cumulative and keeps its dead (§S3.6.1). **No counter is
  stored**, which is what lets a promotion in year 200 be derived from the committed record alone —
  and the failure it avoids is silent, since the mint is idempotent per person and a repeated ordinal
  would hand the second vacancy the first stranger while charging the settlement once.
- **`FigureEntityLink.WORSHIP_STRENGTHS`** moved off `CivFounder`, where it was private. A stranger
  promoted centuries later must be indistinguishable from a founder in what they believe and how
  strongly — the draw is per figure in both, which is what keeps a settlement's faith heterogeneous
  rather than a number the founding decided once.
- **`MintChokepointTest` and `MintCallSiteTest` count five doors.** Both are the review a new way of
  producing people is supposed to get, including the package-membership list: `sim.vacancy` is the
  smallest of the five and the most likely to grow, because succession, deposition and the claim
  work-list will all want to live in it, and every file added beside `Promotion` can mint a person
  whatever it was added for.

### Notes

- **The candidate arm is ours and it is deliberately shallow:** alive, adult, and holding no office
  in the year being run. DF scores candidates against a position's own requirements — standing,
  land, kinship, the site the office is exercised at — and we have none of those to read. What makes
  the fallback reachable anyway is that a civilization's named population is small and its offices
  are not: a polity that has buried its founders and seated the survivors has nobody left to qualify.
  **One office each is the load-bearing half** — without it a polity of ten with three seats would
  seat the same person three times and never name a stranger.
- **Roster order decides between qualifying candidates, and it is not a draw.** The roster is rebuilt
  in a defined order from the stored record, so two runs of the same year seat the same person; a
  draw would be a random number spent on a choice nothing in the design distinguishes.
- **A seat that stays vacant is the third outcome and writes nothing at all.** A drained settlement
  with no candidates fills nothing — no incumbency, no figure, no debit. The headcount is asked
  *before* the mint, which is `ActorDrafts`' ruling: answering with a draft the site cannot pay for
  pushes an ordinary outcome of the sim into the mint, where it arrives as a thrown debit and reads
  as an accounting defect.
- **A promoted figure gets one membership where a founder gets two**, and the difference is not an
  omission: a founding creates two entities and enrols its people in both, while a promotion creates
  none and writes the one tie it has. The membership is what puts them on the roster, which F2.9
  found is not decoration — an officeholder visible only through their incumbency vanishes from the
  world the day that tenure ends.
- **No save format moved.** A promotion writes an `Incumbency`, a `FigureEntityLink` and a `Figure`,
  and all three already persist; there is no new record and no migration.
- **The base is still the bound.** §59.5 reserves moving a base to market promotion, and this is not
  that promotion — this one moves `current` only, in the one direction a withdrawal moves it.

---
## [Unreleased] — A settlement is founded by ten strangers standing on a hundred (F2.9)

F2.9. **Population, offices, cohort — in that order**, transcribing §59.5, §59.6 and §59.7. A
year-1 founding now seeds its settlement's headcount, fills its one office out of that headcount,
and mints nine more people beside the officeholder. **What comes out is a roster of ten**, not a
cohort of ten: DF's `10 − |roster|` subtracts a list the vacancy pass has already pushed onto, and
an implementation that mints the cohort first and seats a ruler afterwards produces eleven while
every test written as `cohort.size() == 10` passes on it.

**The finding this is built around is that the roster was reigns and incumbencies.** Nine founders
hold no office and lead nothing, so before this entry they would have been minted, committed, and
invisible — to `WorldHistory.rosterOf`, to `Dissolution`, and to the ageing pass that walks
`everyRosterFigure`. A civilization would have fallen the year its king died with nine living
citizens standing in it. So the entry's real work is the **figure-entity link**, and the cohort is
what needed it.

### Added

- **`FigureEntityLink` and `EntityLinkKind`** — what one figure is to one entity, and how strongly.
  The other half of the pair `EntitySiteLink` started: that ties an entity to a place, this ties a
  person to an entity. Two kinds, because two are written — `MEMBER` puts somebody on a roster,
  `DEITY` never does, and the roster query reads the kind rather than assuming it. No span: a
  membership at year 1 has no end anybody has written, and nothing in the build ends one.
- **`WorldHistory.rosterOf` reads memberships**, as its third source after reigns and incumbencies.
  Members are unioned last and in write order, so the officeholder — already added under his own
  office — is deduplicated rather than counted twice. That is what makes him *charged against* the
  ten.
- **`com.dwarfcraft.sim.deity`: `Deity` and `Pantheon`.** Two fields per god and no more; DF's
  spheres, domain, sex, shape and pantheon graph have no reader here and a field for each would be
  five fields nothing writes. **Derived from the `CivId` and stored nowhere**, rooted at its own
  stream rather than at the founding's, so a reader five hundred years later rebuilds the same gods
  from an id alone — which is what "derived" has to mean if it is not to be "recomputed only where
  it was first computed".
- **`DeityId`, the third `EntityId`.** Named by the civilization and an ordinal, the shape
  `GovernmentId` takes over a site. Adding it stopped `CivEntityValues` compiling, which is exactly
  what that sealed switch is for; its arm answers empty and says why — a god has no value block, in a
  store or by derivation.
- **`FigureId.ofCivilization`** — a third id space. The ruler is the world's n-th world-scale figure;
  the nine beside him are not the world's n-th anything, and numbering them out of the world's space
  would interleave two counters that both start at the civilization ordinal.
- **`AFoundingNamesTenOfItsOwnPeopleTest`** (8 assertions) and
  **`APantheonIsRebuiltFromItsCivilizationTest`** (3). Each of the first four fails on a different
  implementation of the same feature: an eleven-person civilization, a paired cohort, a folded `min`,
  a cohort with no memberships.
- **`FoundingCommit`**, a test-side mirror of `CivFounding.commit`. Three tests were already carrying
  their own copy of that loop, each with a comment saying which stores it had left out; the part that
  is easy to get wrong is the order, and a test free to get it right by luck is testing a commit the
  production path does not perform.

### Changed

- **`CivFounder` runs three steps where it ran one.** `yearOnePopulation` draws the 90–110 family —
  **a property of the door and not of the site type**, which is §59.5's correction to DF's own
  structure dump (a camp is 20 on one arm and 100 on another). Then the ruler, now a withdrawal.
  Then `cohortSize(rosterSize, available)`.
- **`CivFounded` carries its site, and the fourth mint door debits.** ~~Nobody pays, because year 1
  has no settlement.~~ **Struck.** D1 moved the site above the civilization and F2.9 seeds its
  headcount above the ruler, so at the moment the door is called there *is* a settlement holding a
  hundred people. A door that recorded a figure for free would be the unpaired decrement's mirror
  image — a named agent with no headcount behind him.
- **The founding ruler now lives somewhere.** His home site was empty, which was true of a ruler
  nobody paid for and is false of one drawn out of a settlement's population.
- **Save format `world_history` v2 → v3.** v3 adds the link list. The frozen v2 reader returns an
  empty one, which is the true statement about a world founded before civilizations had members —
  its one named figure per civilization is on the roster through the reign and the incumbency that
  were always there.
- **`/dwarfcraft civs` prints a roster line and `/dwarfcraft figure` prints its subject's
  memberships and god.** §S3.6.2's legibility rule, and not decoration: a worship link is an id and a
  strength with a derived god behind it, so nothing else in the game renders one. The living count is
  the dissolution predicate said out loud — both come off `rosterOf`, so the report cannot disagree
  with the rule.
- **`RulersDieOfAgeTest` and `RulersWriteBooksTest` assert different things now, and both said in
  advance that they would.** A civilization no longer falls with its king — it falls with the last of
  its founders, which is §S3.6.1's predicate finally being able to differ from "the king is dead".
  And the world tier's authors are no longer all kings: it holds nine commoners per king, so its
  literature is ordinary by default rather than royal by accident of who existed. The old test's own
  failure message asked for exactly this.

### Notes

- **The `min` is load-bearing and is tested where it binds, which is not here.** On this door
  `available` is 89–109, so the right-hand term is 44–54 and the nine always wins — which is exactly
  the shape that tempts an implementation to write the nine and delete the arithmetic. It binds on
  six of DF's nineteen creation arms: a lair shrine founded at five allows **two** founders, a
  monument founded at zero allows **none**. So `cohortSize` is package-private and driven directly at
  populations this door cannot produce, with a source scan beside it — because the arithmetic passes
  on an implementation that computes the right answer from two hardcoded numbers.
- **Family structure at founding is none, and it is structural.** DF's 60 KB placement function
  contains exactly one relationship call and it is the worship one: zero `MOTHER`/`FATHER`/`SPOUSE`/
  `CHILD` writers and no pairing step between draws. A founding that paired its founders would hand
  the marriage system a settlement whose candidate pool was already spent. The absence is enforced by
  having nothing to enforce it with — `FigureDraft` carries no descent, and the cohort touches no
  relation ledger.
- **Caste and sex are rolled by not being rolled.** Sex is derived from the figure's id and stored
  nowhere, so ten ids are ten independent draws already; a roll here would be a second answer to a
  question the id answers. Caste has no counterpart in this tree.
- **Two memberships and DF allows up to three, and that is not a missing link.** A year-1 founding
  has exactly two entities to belong to — the polity and the body that lives at its site. DF's loop
  writes what it has and stops at three; the third slot fills the day a founding creates a third
  entity.
- **The pantheon's size band and its grammar are ours, and are stated as ours.** DF mints one god per
  sphere its raws declare; we ship no spheres, so nothing a template says could produce the count.
  5–15 is chosen so a ten-figure cohort neither converges on one god nor scatters one worshipper per
  god — the interesting state, a settlement with a majority faith and a minority one, only exists
  between those. Gods are named through the person grammar because authoring a name type and a word
  palette for a two-field record is a bigger claim than reusing one.
- **The officeholder gets no deity link, and the asymmetry is DF's.** §59.7's one relationship call
  is inside the cohort loop; the vacancy pass that mints him runs above it. Asserted rather than left
  to chance, because "give everybody a god" is the obvious tidy-up and it is wrong.
- **The vacancy pass is still one pass short.** Our year-1 path runs the terminal fallback and
  nothing else, which is correct at year 1 — there is nobody to promote. The universal pass over both
  the civilization *and* the site government, with its promotion arms, is not built: a government's
  roster is copied by `GovernmentMint` and left vacant.

---
## [Unreleased] — A founding places one civilization and comes back (F2.4)

F2.4. **The gate, and the resumable pass.** §15's D18 is the entry's most directly adoptable
finding and the one we need for a reason DF does not have: **we cannot block the server thread.**
DF's civ placement has no internal loop — a whole-function branch census found zero backward edges
to either the budget test or the phase ladder — and every call places at most one civ and returns to
a driver that calls it again microseconds later. The unspent budget that looked like truncation is
the *resume cursor*. Our founding has to be spent a slice at a time on the command path regardless
(`PreGeneration`, against a sixty-second watchdog), so the shape is free and the loop was the thing
foreclosing it: **a loop's only yield point is between two of its own iterations, and the state that
would have to survive the yield is its locals.**

**One field is the progress counter, the resume cursor and the completion condition.** `left` is what
the founding still has to place, and it is also the whole of where the founding is. A step that
placed nothing leaves it untouched, so the next step retries the same civilization — *retry* and
*resume* are one code path rather than two that can disagree, which is the property D18 says has to
be built with the rest or not at all.

**Re-entry skips a finished phase by reading that phase's own evidence.** `phase()` is derived from
the countdown and the pool, never stored: a cycle already dealt leaves a non-empty pool and is not
dealt twice; a spent countdown is completed rather than re-run. A stored phase flag would be a second
answer to where the founding is, and §S3.6.4 keeps refusing those.

**Giving up is a positive act.** `abandon()` sets the countdown to zero and stamps the cause, and it
does *not* end anything — the next step falls through into the completion, which is the only exit the
machine has and is reachable only at a countdown of zero. That is DF's skip-reject exit copied
exactly, and what it buys is that a founding that gave up and a founding that seated its whole dial
are **the same ending with different arithmetic behind it**. A shortfall cannot be produced by
falling off the end of anything.

### Added

- **`PlacementPass`** — §S3.2.3's placement as the state machine. `step()` deals a cycle, discards a
  spent pair, mints one civilization, or ends the founding — one of the four, and then returns. No
  backward edge in it. The stall detector, the two quota mechanisms and the decrement rule moved here
  with the placement they describe.
- **`PlacementPass.RETRIES_PER_CIV`** — §15's fifty, and building it settled what kind of rule it is:
  **a cost bound, not the termination rule.** The stall detector already ends every founding, so
  nothing was spinning; what it does not bound is how expensive the ending is, because a cycle is as
  long as the pool and the pool is as long as the loaded packs make it. Fifty failed mints against one
  slot cuts short a founding that would have ended one cycle later having called the mint however many
  more times the packs allowed. Unreachable at the shipped three pairs, like the placement quota.
- **`PlacementPass.Phase`** — where the next step picks the founding up, for a driver reporting
  progress. Derived, four values, and `COMPLETING` is the one worth naming: it is what an abandoned
  founding looks like between the zeroing and the ending.
- **`PlacementPassTest`** — the machine's own properties, which `CivPlacementTest` cannot see through
  the driver: no step places two civilizations, a failed step leaves the cursor and the ordinal where
  they were, the step after a deal does not deal again, the zeroing does not end the founding and the
  next step does, a founding ends only at a spent countdown, and the fiftieth failed mint proceeds
  short while a placement that lands hands the next slot the whole fifty back.

### Changed

- **`CivPlacement.place` is a driver over the machine and says so.** Its body is
  `while (pass.step()) {}`. Every existing caller and all thirteen of `CivPlacementTest`'s cases are
  untouched, which is the point: the founding a world gets is the one it got, and what changed is
  where the loop is allowed to be. A caller that has to give the thread back writes its own.
- **`PlacementPool`'s references to the countdown and the erase-and-retest** now name `PlacementPass`,
  which is where they went.

### Notes

- **Nothing here is persisted and nothing here may be.** The trigger decides whether a founding is
  running (T0.2), and a founding is finished exactly when the world has an age — the cursor's
  completion condition and the trigger's idempotence key are the same fact. A saved cursor would be a
  second opinion about that one question, and a save carrying one would restore a founding nobody
  started. `PlacementPass` has no codec, no `dataVersion` and no store.
- **The slicing is not wired yet, and that is the whole of what F2.4 left.** Both callers still drain
  the pass in one call, because slicing placement across ticks means slicing the *attempt* around it
  — `FoundingAttempts` re-rolls a whole placement and commits on the far side of the verdict — and
  that is a change to the verdict's shape rather than to the placement's. What F2.4 buys is that the
  change is now a new driver rather than a rewrite of the placement.
- **The retry bound gives up on the founding, not the civilization.** Skipping a slot and carrying on
  would put a gap in the ordinals, and an ordinal is what a `CivId` is derived from — a gap is an id
  nothing holds.

---
## [Unreleased] — A world that comes up short says so, and says which world it is (F4.2)

F4.2. **The shortfall report.** D11 says a world that seats fewer civilizations than the dial asked
for writes down what it cost — requested, placed, and why the rest were not — because DF's own
handling of that case is the defect the entry keeps naming: no reason stamped, no counter
incremented, no line logged, *the only trace a counter that never went up*. Every input to that
sentence is gone by the time anybody can ask. The dial is a game rule a player or an operator can
turn at any time; the cause was a reading of a pool and a terrain that existed for the length of one
placement. So it is written down at the founding, to the save, and read back by two commands.

**The reason had two readings and the code had one, and the one it had was wrong.** F1.2 collapsed
the stall to a single sentence — the exclusive seat pool went, placement could no longer fail for
want of a seat, so a barren cycle had to be an empty one and that is always the loaded packs'
doing. F1.4 reopened it from the other end: a template declares the biomes its people found in, and
a people this world has no ground for is refused by every region it is offered. Two different worlds
with two different fixes, and a report that said "no template/people pairing" about a world full of
templates would send a player to edit a datapack about their terrain.

**A world short of ground was not proceeding short — it was crashing world creation.** Following the
old single reading, such a founding raised `NO_ENTITY_DEFINITIONS`; the shipped policy Rejects every
reason, the reason is not re-rollable, and `FoundingAttempts` throws rather than re-roll forever
against something a new attempt cannot change. So the arm the F1.4 notes described as "proceeds
short" terminated a world creation with an `IllegalStateException` and told the player to go and
change their packs. **The terrain reading now raises nothing at all**, which is D19 taken literally:
there is no other world to go and get — the terrain is Minecraft's and the seed is the player's — so
putting the Reject default in front of a legal world refuses it on behalf of a toggle that could not
have fixed it. The packs reading still raises the reason and still refuses out loud, because that one
*is* answerable by changing what is loaded.

### Added

- **`ShortfallCause`** — the two readings, named. `NO_CANDIDATE_PEOPLES` is the packs' (nothing left
  to draw, whether none ever existed or every quota is spent — §S3.2.3 argues those are one
  observation) and `NOWHERE_TO_STAND` is the world's. Stored by name, so a third reason inserted
  later cannot silently re-label worlds already on disk.
- **`FoundingOutcome`** — three scalars and its own save format: asked, placed, cause. The count and
  the reason are refused at construction if they disagree, because a shortfall record whose whole
  value is being the only surviving answer is the worst place in the tree for a second one.
- **`FoundingOutcomeStorage`** — the `founding_outcome` file, hung off the overworld beside the
  world's age, which is the record it is the other half of. Refuses implicit creation, like the age
  and the Skeleton; unlike them, **absent is a legal answer** and the read hands back an `Optional`.
  A world founded by an older build has no record, which is a different statement from "it fell short
  by zero", and neither is worth inventing on the other's behalf.
- **`CivPlacement.Report.unseated`** — how many drawn pairs the founder could seat nowhere. A number
  for the report and not for the verdict: a founding that seats its whole dial can still have failed
  mints on the way, so this is neither the shortfall nor the cause.
- **`AWorldShortOfCivilizationsSaysWhyTest`** — the shipped founding over a world of nothing but
  plains: nobody is seated, the cause is the ground, and the world is kept. Plus
  `FoundingOutcomeTest` for the record and its format.

### Changed

- **`CivPlacement.Report` carries a cause**, stated by the loop at the instant it reads the stall and
  derived by nobody afterwards. It is the one thing in that record that could not be recomputed —
  the counts are visible from outside, *why* is visible only from inside.
- **`RejectReason.raisedBy` reads the cause rather than `stalled()`**, which is the whole of the
  behaviour change above.
- **`CivFounding.commit` writes the record before its empty guard.** A world that seated nothing is
  the loudest thing that method could have to say and is exactly the case the early return swallowed.
- **`/dwarfcraft sizing` gains a measured line under the `civilizations:` dial** — what the founding
  actually seated, and the reason when they differ. The dial is `as set` and the founding is
  `measured`, kept on two lines for the reason the extent and its estimate are: the changelog has
  already been misread once by a report that ran a projection and a result together.
- **`/dwarfcraft civs` names the founding when it fell short.** "9 standing of 9 ever recorded" is
  indistinguishable between a world that asked for nine and a world that asked for twelve, and
  nothing else in the game could tell a player which one they were in.

### Notes

- **Nothing recomputes the count of civilizations from this record, and nothing should.** `placed` is
  a fact about the founding, not a census: a world that later gains a civilization (§S3.7's held
  underworld breach) or loses one does not rewrite it. `/dwarfcraft civs` is the census.
- **The packs reading still throws at world creation**, and that is deliberate — it is a data problem
  with a message naming the fix, and failing loudly in dev is the house rule. It also means the cause
  a real save carries is `NOWHERE_TO_STAND` or nothing, until somebody sets that toggle to Ignore.

---
## [Unreleased] — A tile is worth what is around it, and the four refusals are priced (F2.3)

F2.3, F4.1. **Tile selection.** F2.10 gave region selection terrain to score and left the tier below
it empty: a civilization was seated in a region and then stood on the whole of it, its mountain flag
answered by the region's majority, its founder's own biome tables — authored in F1.4 — read by
nothing. `TileSelector` is DF's tile scan: every tile of the chosen region pre-scored as the **3×3
neighbourhood sum** of `biome_support[biome]`, then four hard rejects cheapest-first, then the tile
the site stands on.

**One tile grid, because DF has one.** DF measures a region's size as a count of world tiles and then
founds on one of those tiles, so the two are the same unit. `TilePos` is that unit and
`RegionSurveyor`'s constants are now *defined from* it rather than repeating it. Two grids free to
drift would let a region be scored on ground the selector never looks at, and the disagreement is
invisible from either side.

**A tile is worth what is around it, not what is on it** — which is what stops a civilization being
founded on the single meadow in a desert. A rim tile's 3×3 does not fit inside its region, so the
pre-score walks a one-tile apron outside it, exactly as F2.10's survey does and for the same reason:
without it the edge of every region would score two thirds of its interior for being an edge, and
every civilization in the world would be pushed toward the middle of its region by where we drew the
grid. **The apron is weighed and never chosen.**

**Cheapest-first is a mechanic and it is observable rather than asserted.** The pre-score is a bulk
pass and the four rejects are the scan: `has_site` is a set lookup, `start_biome` reads ground already
in hand, the running best is an integer compare, and DF's fourth — the selector materialising the
tile's mid-map — is the only one that touches the world. So a region full of ground its founder
refuses costs **zero** reads of the expensive tier, and a region of uniform ground costs exactly one:
the bound is the number of times the best improves, not the tile count. Ours rejects an *equal* score
as well as a lower one, which DF's wording does not; that is what keeps a long tie from paying the
expensive reject once per tile, and it makes the tie-break first-in-scan-order rather than last. Both
are deterministic, and **the scan draws no random numbers** — the seat is still the only draw in a
founding (§59.1).

**DF's adjacency trap, sprung on purpose and closed.** `biome_support` and `start_biome` sit next to
each other in the raws and are read for opposite purposes. Here the weight is consulted for the whole
neighbourhood *including tiles the founder could not itself stand on* — a people is pulled toward
country it likes even when the tile it takes is only beside it — and the filter for the candidate
alone and absolutely. Three tests state it from three sides, because a weight read as a filter founds
nowhere, a filter read as a weight founds everywhere, and neither says anything when it happens.

**The erasure has a producer at last, and it found a hole.** A region whose every tile fails a reject
is refused, which erases it and sends the civilization somewhere else — so `CivFounder`'s retry loop,
built in F1.2 and never once entered, runs. The hole: `CivSeats.erase` refuses to remove the last
region in the world, on the argument that a founding which has rejected everywhere has a defect in
whatever is rejecting. **A people whose founding biome does not occur anywhere in the world is exactly
that caller and is not a defect** — it is a legal world — so the founder stops erasing at one
remaining region and proceeds short (D19) instead of throwing.

**What is not built, so a later pass does not read it as an oversight.** The river, temperature,
salinity and evilness bands have no per-tile producer, and `finder_rank` and the world-size term are
the authoring bill's. None is faked: a term invented to fill one of those slots is a scoring rule
derived backwards from whatever the world could answer. Savagery is still the shipped tag rather than
DF's 0–100 band, which zeroes the base term outright — the half of the rule that carries the mechanic.
River presence is now a named hold with its trigger: the entry records that DF's selector *reads* two
river sentinels and not what it does with the answer, and implementing it means choosing whether a
river attracts or repels.

### Added

- **`TileSelector`** — the scan. Pre-score, apron, four rejects in DF's order, `has_site` for the
  attempt, and the one door that builds a `FoundingTile`. Returns nothing when a region has no ground
  its founder will take, which is the refusal §59.15's retry was waiting for.
- **`TilePos`** — the one definition of the tile grid, two chunks on a side, 16 to a region edge.
  World-wide coordinates rather than region-local, which is what lets the apron be ordinary
  arithmetic instead of a special case.
- **`TileProbe` / `TileTerrain`** — two methods, because there are two prices, and the ordering the
  scan depends on would be invisible behind one. `TileTerrain` *composes* `TerrainClass` rather than
  widening it: the region survey still counts four terms and cannot reach a biome id, because a biome
  id is the key the *founder's* tables are read with and a region is the same region whoever is
  looking at it.
- **`CivSeats.release`** — the resident a refused seating recorded, given back. `erase` already drops
  it with the region; this is the same sentence for the one region that cannot be erased, and without
  it the next civilization is quoted a crowded score for a founding that never landed.
- **`TileSelectionTest`** — 13 cases over stated worlds, no generator anywhere. The ones worth naming
  are the lone rich tile losing to the middle of a mediocre patch, the two rejects that cost nothing,
  and the region whose one foundable tile founds once and then refuses.
- **`TestGround`** — the fixture the other founding tests needed once the founding filter became real:
  a world holding a quarter of each shipped template's founding country, plus a quarter nobody founds
  in so the filter is not trivially satisfied.

### Changed

- **`FoundingTile.position` is a `TilePos`.** `Site.position` stays a `RegionPos` — the world tier
  names places by region and every reader of a site is keyed that way — so **there is no save format
  change and no migration**. The finer position is a founding-time fact, and it is not decorative: it
  answers the mountain flag and it spaces two civilizations apart inside one crowded region.
- **`FoundingTile.mountain` is the chosen tile's answer**, not its region's majority. F2.10 read it at
  region granularity because the position *was* a region; a hall on the one meadow in a range was dug
  into rock and one on the one peak in a plain was not.
- **`CivFounding.place` takes a `TileProbe`**, required for the reason the survey is: a founding path
  that could reach the selector without a world would be back to the hardcoded terrain F2.10 removed.
  Two parameters rather than one, because they are read at different tiers — the survey is a finished
  measurement of every civilized region, the probe is a live query inside the one region a
  civilization was seated in.
- **`LevelRegionProbe` implements both probes.** One class, because the expensive half is the same
  expensive half: the survey and the selector run the same noise column and differ only in whether
  they are told the biome's id. Two classes would have paid for it twice.
- **`RegionSurveyor`'s tile constants are defined from `TilePos`**, not repeated from it.

### Removed

- **`CivSeats.characterOf`.** F2.10 added it so a caller handed a seat would read the ground off the
  same survey the seat was chosen from rather than a second reference that could disagree. Its one
  caller was `CivFounder`'s mountain answer, and that question is the tile's now — so it is a public
  method nothing reads, which is the shape this tree keeps deleting.

### Notes

- **A dwarven hall founded at year 1 is now always dug into a mountain**, and that is the data
  agreeing with itself rather than a special case: every biome the mountain template may found in is
  in the mod's `mountainous` tag. The allocator's surface arm stays reachable — by a datapack whose
  people founds a hall in the meadows — and is still tested at the allocator, where the tile is stated
  rather than scored.
- **A people can now fail to be founded for a reason about the world.** If a founding biome does not
  occur in a world's civilized extent, that civilization proceeds short. It is DF's behaviour and it
  is the point of `start_biome` being a filter, but it is the first time terrain can cost a world a
  civilization, and the shortfall is reported rather than silent.
- **No persistence.** The selector is the attempt's, like the link book; a rejected attempt drops
  every tile it marked. Nothing points at a tile afterwards, so §S6.1 does not make it state.

### Measured

`./gradlew build`: 1985 tests, 8 failed — the same eight pre-existing deliberate `fail(...)` markers
as before this work, verified against a stashed tree. The 14 new tests pass, and two existing ones
changed meaning rather than breaking: the allocator's source scan follows `tile.position()` to
`tile.region()`, and `CivFoundingTest`'s mountain contrast is now drawn between two *tile* probes
differing in one bit rather than between two surveys.

**Cost, argued rather than measured, and it is the same soft spot F2.10 left.** The cheap tier is one
noise column per tile of a region and its apron — 324 — per founding attempt per civilization. The
expensive tier is 16 columns per improvement of the running best, worst case 256 improvements. Against
F2.10's survey of 256 × ~1,400 columns for a large world, a founding of twenty civilizations is a
fraction of it. Nobody has read either number off real hardware yet.

---

## [Unreleased] — The world is asked what it looks like, and two of the four answers are ours (F2.10)

F2.10. **Region selection reads terrain.** F2.2 built DF's whole score and handed it a
`RegionSurvey` in which every region was `UNSURVEYED`, so three of the four terms were present and
unreachable: the mountain arm, the alignment override and the base term's spread had never executed
in a generated world, and neither had `SiteAllocator`'s terrain branch one layer down. `RegionSurveyor` is the producer. `CivFounding.place` now *requires* a survey
rather than writing `UNSURVEYED` into its own body, so there is no founding path that reaches region
selection without having looked at the world — a caller with no terrain has to say so by name, and
only the tests do.

**DF counts tiles; our regions are all the same size, so the square is subdivided.** This is the
translation the entry turns on. A DF region is an irregular blob and its size is the count of its
world tiles, which is why `size − origsavagenum` spreads at all. A region of ours is a fixed
512-block square, so transcribing `size` literally yields one constant for the whole world and a term
that ranks nothing. What survives the fixed grid is not how big a region is but **how much of it can
be lived in**, which does differ — a region three quarters ocean is a small place. So each region is
cut into 16×16 survey tiles and DF's arithmetic runs over our geometry. That is a different act from
copying DF's numbers across, and it is the only one of the two that produces a spread.

**Two of the four inputs are measured and two are declared, and the entry is careful about which.**
Habitable area and relief are things Minecraft says about itself. **Savagery and region alignment
have no counterpart anywhere in Minecraft's generator** — there is no per-position hostility field
and no good or evil country — so they ship as biome tags (`dwarfcraft:savage`, `evil_land`,
`good_land`) that a datapack can disagree with. A tag is the honest home for a judgment: it is
visibly the mod's opinion rather than an arithmetic dressed up as a reading. What survives of DF's
savagery is the two properties the score depends on — it varies across the map, and it is subtracted
outright rather than weighted. What does not survive is the continuity, which is why nothing here
reproduces DF's `savagery >= 66` band; that needs a per-tile producer and belongs to §59.2.

**The mountain rim needed an apron.** Boundary tiles are mountain tiles touching something that is
not mountain, so an edge tile cannot be judged without looking past the region. Sampling only a
region's own tiles would score a range that runs to the region edge as the interior of a massif —
zero — even when it ends in plains one region over. A one-tile apron is sampled outside and read for
adjacency only; it never counts toward area, savagery or alignment, because those are facts about the
region and the apron is not in it.

**The height lookup is the whole cost and it is not optional.** The cheap classification is to sample
the biome at a fixed height, and it fails in exactly the place that matters: vanilla keys surface
biomes to a climate depth near zero, so a sample at sea level under a jagged peak is two hundred
blocks underground and comes back a cave biome. **The shortcut classifies mountains as caves**, and
the mountain arm is the term the survey exists to make live. So the surface is found first with
`ChunkGenerator.getBaseHeight` and the biome read there. Nothing is loaded or generated — the
generator is asked what it *would* put at a column, which is not §S7.3's forbidden catch-up pass.

**Deliberately not built, so a later pass does not read these as oversights.** The alignment *pool
split* stays out and now has a stronger argument than F2.2's: DF can split into `evil_regions` safely
because its generator makes evil regions on purpose, and ours names them with a tag over Minecraft
biomes that may not occur inside a given world's extent. A hard split hands an evil template an empty
pool in some worlds — the goblins unfoundable for a reason nothing to do with the goblins, which is
the failure F1.2 deleted. A split needs the pool *guaranteed* non-empty, not usually non-empty. The
`+100000` override does the same job without the assumption. `RegionAlignment.GOOD` stays reachable
from a region and from no template, because no shipped template declares DF's good flags — one line
in a JSON file. And the **erasure's producer is still the tile selector (F2.3)**: F2.10 gave it
terrain to refuse on and did not build it.

### Added

- **`RegionSurveyor`** — the producer. Walks each region's grid, counts habitable tiles, savage
  tiles, mountain rim and savage rim, decides the mountain type on a strict majority and the
  alignment on a quarter-share with ties going to normal. Pure arithmetic with no Minecraft type in
  reach, so it is driven by a hand-written grid in tests rather than by a world.
- **`RegionProbe` / `TerrainClass`** — the one question the survey may ask the world, and the four
  terms it may be answered in. A fifth scoring term cannot appear without a field appearing here
  first, which is the same seam `RegionCharacter` draws one layer up. `TerrainClass` refuses a water
  column that claims to be mountainous, savage or aligned: every term below land is counted *out of*
  the habitable area, so such a column would be counted into an area it is not part of.
- **`LevelRegionProbe`** — the entire Minecraft half. Surface height, biome there, tag checks. Takes
  a second sample deep underground and **keeps only its alignment**, because the deep dark is a cave
  biome invisible to a surface sample and is the one place Minecraft itself builds that reads as evil
  country; what is beneath a place does not make it habitable or highland, but it is where §S3.7 puts
  evil.
- **`ModBiomeTags`** and five shipped tag files — `uninhabitable`, `mountainous`, `savage`,
  `evil_land`, `good_land`. `mountainous` is vanilla's `is_mountain` *and* `is_hill`: vanilla splits
  the highland band for reasons about biome placement rather than relief, and the mod's own mountain
  template already treats windswept hills as founding country, so the narrower tag would have region
  selection and site shaping disagree about where the mountains are.
- **`RegionSurveyorTest`** — 14 cases. The two worth naming are the massif interior scoring zero and
  the apron making its rim reappear, which is the mountain arm's entire point stated twice from
  opposite sides.
- **`/dwarfcraft region` prints terrain** — habitable tiles, savage count, which arm is in force and
  what the other arm *would* have said, alignment, and the region's worth before crowding. Re-surveyed
  on the spot rather than stored, and the line says outright that savagery and alignment are
  DwarfCraft's tags rather than Minecraft's terrain, because a readout that presented all four in one
  voice would make a judgment look like a measurement.

### Changed

- **`CivFounding.place` takes a `RegionSurvey`.** The parameter is the deliverable: an absence that
  was a constant inside the method is now something a caller must supply.
- **`RegionCharacter.UNSURVEYED_SIZE` is 256, from 4096.** It answers to a third constraint now, which
  outranks the two it already had: it is the size the survey actually produces for a full region, and
  a stand-in on a different scale from the measurements it stands in for is not standing in for them.
  Costs two of the six resident depths under the crowding shift; four is more than any shipped density
  puts in one region, and `RegionSurveyor` holds a static check that the two constants cannot drift.
- **`FoundingTile.mountain` comes off the survey**, where F1.2 hardcoded it false. This is the
  marker that had been inert since F1.2: `SiteAllocator`'s terrain arm is one branch inside one site
  type, and with the flag always false **every dwarven hall in every world was a hall standing beside
  a mountain rather than one dug into it** — surface farming, nothing below. A hall founded in the
  mountains now gets DF's `PASTURE = SMALL_CROPS = 50` instead of `PASTURE 70, MEADOW 10`, which is
  the spec's own pair. Read at region granularity because `FoundingTile.position` *is* a `RegionPos`:
  asking the region is asking the tile, not approximating it. What the tile selector will add is a
  finer position inside the region, not the flag.
- **`CivSeats.characterOf`** — so a caller that has just been handed a seat reads the same survey the
  seat was chosen from, rather than holding a second reference that could disagree with it.
- **`ApproachIsNotChunkLoadTest` admits `ChunkGenerator`**, and gains a second test pinning it to
  `LevelRegionProbe` alone. The generator is not an event and cannot be subscribed to; the difference
  between querying it and driving it is invisible in an import list, so the admission is bounded by a
  file name rather than left as a standing licence.

### Notes

- **No persistence, deliberately.** The survey is a pure function of the generator and the shipped
  tags, consumed once at founding, and no record points at it afterwards — so §S6.1's referenceability
  rule does not make it persistent state, by the same argument that keeps a year-1 site government
  recomputed. No save format, no `dataVersion`, no migration.
- **Draws no random numbers.** The survey runs before the founding's stream is touched. A
  terrain-shaped prefix in front of everything a world draws would make the survey part of the seed
  rather than a reading of it.
- **The resolution is a budget, not a measurement**, and this is the entry's one soft spot. Cost is
  one noise column per survey tile per civilized region — 256 × ~1,400 at the largest world the menu
  offers. Measuring a chunk generator means standing up a world, which this machine will not do inside
  a test, so `CivFounding` logs the elapsed survey time instead and `RegionSurveyor.TILE_CHUNKS` is the
  dial, with cost moving as its square. **Someone should read that log line on a real large world
  before this is called done.**

### Measured

`./gradlew build`: 1971 tests, 8 failed, all eight the pre-existing deliberate `fail(...)` markers
(AR14 ×4, C1b ×2, C4c, and `PerSiteCopyingTest`'s spread) this file's numbering rule allows —
verified against a stashed tree to be the same eight as before this work. The 17 new tests pass: 15
in `RegionSurveyorTest`, one pinning the chunk generator to the survey's probe, and one founding the
same seed over flat ground and over mountains and asserting the two worlds differ.

**Depth is not what the mountain flag changes, and the test says so.** Year-1 founding stamps `(0,1)`
on every mountain hall whatever its ground (§59.9) — DF's own behaviour, and a test that asserted on
depth would have passed against a flag that never arrived. What the ground decides is what the hall
eats.

---

## [Unreleased] — A region is worth its edge, its quiet and how few already live there (F2.2)

F2.2. **Region selection is DF's whole score rather than its third line.** `CivSeats` computed
`base >> 2` per resident and nothing else; it now computes the base term, swaps it for the boundary
arm on mountains, shifts it per resident and adds the virgin good/evil override, in DF's order. The
tie-break and the crowding shift were already right (F1.2) and are unchanged — what F2.2 adds is the
three terms around them and the erasure that makes a retry pick somewhere else.

**The terrain arrives as a value, which is the seam F2.1 drew one layer down.** There is still no
terrain query anywhere in this tree, so the scoring is handed a `RegionSurvey` and every region in it
is `RegionCharacter.UNSURVEYED`. The mechanism is the half that cannot be recovered afterwards; a
spread invented from a seed digest would be terrain nobody generated, and the absence is now a named
constant at one call site rather than a paragraph on `CivSeats` explaining why four terms are
missing.

**A mountain region is measured by its edge, not its bulk.** DF computes `size − origsavagenum` for
every region and then *overwrites* it with `totalboundnum − savageboundnum` where the region type is
mountains. The interior of a massif is worth nothing to anybody and its rim is worth all of it, which
is the whole of why dwarves come from the places where the mountains stop.

**The override self-exhausts, and that is why it is not a special case.** `+100000` is gated on the
region having taken nobody yet, so it seats one evil civilization in a virgin evil waste and then
never fires there again. No flag is cleared and nothing is bookkept: the counter the gate reads is
the counter the shift reads, so the two terms cannot disagree about how crowded a place is.

### Added

- **`RegionCharacter`** — DF's four counts, the mountain type and the alignment, as one immutable
  value with `attractiveness()` on it. The two subtractions are validated rather than clamped: a
  region worth a negative amount would rank below a region quartered into the ground, which reads as
  a sentence and is not a score.
- **`RegionAlignment`** — good, evil or neither, with `matches` asserting *agreement and alignment*.
  Two normals agree and earn nothing, because DF's gate is on the region being aligned before it is
  on the two matching.
- **`RegionSurvey`** — the per-region characters, total: an unmeasured region is unsurveyed rather
  than absent, because a candidate that could not be scored would have to be dropped, and an
  exclusion is what F1.2 established this mechanism does not have.
- **`CivSeats.erase`** — a losing region leaves the pool for good, taking its resident count with it.
  §59.15's retry is erasure plus an RNG advance, and re-scoring alone would return the same answer
  and spin on one place.
- **`RegionSelectionTest`** — 18 cases, all against a *surveyed* world, which no running world is.
  That is the point of testing here rather than through a founding: a suite that could only see the
  flat world would stay green against a class that dropped every arm but the shift.

### Changed

- **`CivSeats.score` takes the founder's alignment**, and `take` with it. It is read by exactly one
  term — the override — so alignment is a bonus on a match and never a filter on this path.
- **`CivFounder` secures a seat in a bounded loop** rather than in one call: score, take, try the
  ground, and on a failure erase the region and go round again, fifty times. Exhausting it returns no
  civilization, which the placement loop already reads as a stall and reports as a shortfall (D19's
  proceed-short).
- **The unsurveyed base is 4096, down from `1 << 20`.** The old number was chosen when the shift was
  the only term there was and nothing else had a scale to be wrong against. `+100000` is an override
  in the literal sense — a matching virgin region outranks every ordinary region in the world however
  large — and that only holds while ordinary regions score on DF's own scale of hundreds to a few
  thousand tiles. 4096 is `4^6`, so six residents can still be told apart before a region reaches zero
  and ties with every other overrun region, which is DF's depth too and for the same reason.
- **`CivTemplate.evil` has a consumer**, and it is DF's own rather than one invented to justify the
  field: entity flag bits 21/30 are what region selection matches a founder against. The note saying
  the field is deliberately unread is struck; the held underworld-breach reader is still owed and is
  still the second one.

### Notes

- **The candidate pool is not split by alignment, deliberately.** DF chooses between
  `normal_regions`, `good_regions` and `evil_regions` by the founder's flags before it scores
  anything. Transcribing that line into a world where every region is normal would hand an evil
  template an empty pool and make the goblins unfoundable — a world broken by copying a rule whose
  input does not exist. It lands with the survey, which is the same trigger the override waits on.
- **`has_site` must not be applied at this layer, and the reason is worth writing down.** DF's one
  hard spacing rule rejects a tile that already holds a site, at single-tile granularity. Our site
  positions are region-granular because there is no tile grid under them yet, so applying it here
  would deal each region to at most one civilization and rebuild, exactly, the exclusive seat pool
  F1.2 deleted. It is a tile rule and it waits for tiles.
- **Nothing produces a failure for the erasure to consume.** The tile selector is what refuses a
  region and it does not exist, so the securing loop returns on its first pass in every world this
  build can generate. The loop is here rather than deferred because the erasure, the retry and the
  scoring are one mechanism, and a selector landing into a straight-line call would have to
  reconstruct it from the entry.
- **`RegionAlignment.GOOD` has a producer on neither side, and the two absences are different.** No
  region carries an alignment until something surveys the world; on the template side nothing shipped
  declares good-aligned animals or plants, because `evil` is the only alignment flag a file can
  write. The rule is written whole so that authoring the flag is all the second one costs.
- **`capacity()` is not reduced by an erasure.** It is how much room the world had to spread over
  before it started stacking, which is what the founding log reports it as; an erasure is a fact
  about one attempt and would make that line disagree with itself between two attempts of one world.
- **No save migration and no persisted state.** A survey is built for a founding and dropped with it;
  nothing here reaches disk, and no world generated by the previous build changes — every region was
  worth `1 << 20` and every region is now worth 4096, which is the same flat world.

### Measured

`./gradlew build`: 1954 tests, 8 failed, all eight the pre-existing deliberate `fail(...)` markers
(AR14 ×4, C1b ×2, C4c, and `PerSiteCopyingTest`'s spread) this file's numbering rule allows. The 18
new tests pass.

---

## [Unreleased] — Where a people may stand is written on the template, and blank means nowhere (F1.4)

F1.4, F4.1. **The authoring bill's site-shaping half is authored**: the two biome arrays, the weight
table, the two site-type lists and the farming flags, all on `CivTemplate` and none on `Race`. This
is data plus the rules that give it meaning, not a relocation — the tree had none of it, and
`CivSeats`, `SiteAllocator` and `Site.Farming` each carried a note saying which line was missing.

**The finding that shaped every field: empty and unspecified are opposite.** DF's biome and site
arrays are bool arrays defaulting all-zero and its raws tokens only ever set bits, so an entity that
mentions none of them **may found nowhere and will live nowhere**. That is a real, sayable state —
and it is the exact state a pack author reaches by forgetting a line. So none of the new fields has a
codec default: writing `[]` says "nowhere" on purpose, and omitting it fails the reload.

**The weight table is the one that does not work that way, and its adjacency to the filters is DF's
own trap.** `biome_support` sits immediately beside `start_biome` in the entity struct and is read
for the opposite purpose: it adds to a tile's score, the other two reject a tile outright. A weight
read as a filter founds nothing; a filter read as a weight founds everywhere; both are silent. So
the weights got a class of their own and the filters stayed lists of ids — the two cannot be passed
for each other, which closes the trap in the type system rather than in a comment on a field.

### Added

- **`SiteShaping`** — the block: `biome_support`, `start_biome`, `settlement_biome`, `likes_site`,
  `tolerates_site` and `farming`, flat in the file because DF's raws are flat tokens on the entity,
  and one object in Java because that is our convenience rather than a fact about the data. A
  `MapCodec`, so `CivTemplate`'s own codec inlines it without a wrapper key.
- **`BiomeSupport`** — the weight table, in the `EthicBlock` / `ValueDeclarations` idiom: sorted ids,
  unbounded map codec, absent means zero. A negative weight is refused; nothing in DF's scoring
  subtracts, and a biome a people will not found in is said by leaving it out of the *filter*.
- **`SiteShaping.FarmingGates`** — DF's template flags 18/19 and 51/52 as the indoor and outdoor
  halves of a crop pair and an orchard pair, with `gate(ladder, depth)`. **This closes the half F2.1
  left open**, and it left it open with the reason stated: the flags were not authored, and a gate
  that is always true is an invented rule wearing a transcription's clothes.
- **Site-shaping data on all three shipped templates.** The dwarves are the only people whose
  founding list is narrower than their settling list — mountains to found in, forest and grassland
  and savanna to expand into — which is vanilla DF's single use of the distinction and the whole
  "dwarves come from the mountains but you meet them everywhere" texture.
- **Three guards.** `EverySiteShapingListIsTheTemplatesTest` (the direction, from both ends),
  `AnEmptyListIsNowhereAndAMissingOneIsARefusalTest` (the pair above, per field), and
  `TheFarmingLadderIsTheGroundsOfferAndTheTemplatesAnswerTest` (both gate arms and the negative
  case).

### Changed

- **`CivTemplate` carries `siteShaping` and refuses a template that will not live in what it
  builds.** That is the one cross-field statement here with no reading at all: founding nowhere is a
  people that never starts, wanting nothing is a people that never conquers, but a people whose
  `tolerates_site` omits its own `default_site_type` founds a settlement its own founders walk out
  of, and the symptom would land in migration rather than in the file that caused it.
- **`SiteAllocator` gates the ladder it writes.** The tile arm is what the ground *allows*; the
  template says which rungs its people will work. **Indoors or out is read off the depth the
  allocator has just computed, never off the tile** — a second test against the ground could disagree
  with the depth pair, and the pair is what everything downstream reads.
- **`CivTemplateLoader`** accepts the six new fields and whitelists the farming block's keys. Checked
  by name for the reason a lifespan's ends are: all four are required, so a misspelling is already a
  codec failure — but the codec reports the field that is *missing*, which is the one the author is
  looking straight at.

### Notes

- **Three of the six have no reader and the reader is named, not invented.** `start_biome`,
  `settlement_biome` and `biome_support` are read by the tile selector and by `CivSeats`' biome term,
  and neither exists because **there is no terrain query anywhere in this tree**. This is declared
  data in `CivTemplate.evil`'s pattern: do not add a consumer to justify the fields, because a
  scoring rule invented backwards from a table is terrain nobody generated. `likes_site` and
  `tolerates_site` are conquest's and migration's, held the same way.
- **The values are crude and are meant to be.** §59's open question was a full per-biome table up
  front or a rough mapping refined against a running world; this is the second. What is being fixed
  is the structure — a weight cannot be judged before a world uses it.
- **Nothing was moved off `Race`, because nothing was there.** The done-condition is still asserted
  from both ends: a component scan over the record, and a race file writing `start_biome` failing the
  reload on `RaceLoader`'s whitelist. The reason is T2.4b's, and T2.4b is the reason to keep
  checking — **one template can be founded by several peoples**, so a founding rule held by a people
  is one two founders of a single civilization could disagree about.
- **Biome ids are raw tokens, resolved nowhere.** The biome registry lives on a level and the
  template loader is a reload listener, so a load-time check would be a guess about ordering — the
  ethics-stance argument exactly. What catches a typo is a test over the *shipped* pack against
  vanilla's biome constants, where both tables are in hand at once and a pack may still name a biome
  only it ships.
- **`likes_site` / `tolerates_site` name no cave**, asserted, for the reason no shipped template
  founds one: the adoption arm is held.
- **Every shipped ladder still comes out as it did**, because the dwarves work both grounds. The gate
  is real all the same — the elves close the indoor pair and the goblins close all four — and it is
  the closed cases the tests are written on.
- **No save migration and no persisted state.** A template is datapack content; nothing here reaches
  disk. A site's farming ladder is already persisted and its values are unchanged for the shipped
  pack.

### Measured

`./gradlew build`: 1936 tests, 8 failed, all eight the pre-existing deliberate `fail(...)` markers
(AR14 ×4, C1b ×2, C4c, and `PerSiteCopyingTest`'s spread) this file's numbering rule allows. The 22
new tests pass.

---

## [Unreleased] — A capital is a bit on a link, and moving one is a clear and a set (F1.1)

F1.1, D14. **The seat left the civilization record.** A capital is `SiteLinkFlag.CAPITAL` on the
civ-to-site link and nowhere else: no scalar on the civilization, none on the settlement. Reading it
is `SiteLinks.seatOf`, moving it is `SiteLinks.seat` — one clear across every link the entity holds,
then one set.

**It was blocked and the block cleared without this task doing anything.** Every clause of the
done-condition quantified over a collection that did not exist: there was no link record and nothing
persisted a site, so a seat had nothing to point at and a civilization's seat could only be a region.
F2.5 built the link book and F1.2 put sites on disk, and the founding pass has been stamping the
capital bit since. **What this closes is the redundancy that left behind** — the seat has been on
disk twice for two tasks, once in a field and once in a bit.

**The scalar is the copy that goes stale, which is why it goes rather than the bit.** A civilization
that moves its capital moves a link flag; nothing would have moved the field, and every reader of the
field would then be told where the capital was centuries ago. That is the second-answer shape §S3.4
refuses everywhere else, and this was the last place in the tree it stood. It also could not express
the states that matter: a nomadic group, an outcast band, and a civilization whose seat was sacked
are all seatless, and a `RegionPos` field has to hold a coordinate for each of them.

### Added

- **`SiteLinks.seat(entity, site)`** — the only writer of the capital bit. **The clear sweeps the
  whole link list rather than the link the caller remembers**: a stale memory would leave a second
  capital behind, and a two-seated entity reads as correct from either link alone.
- **`SiteLinks.seatOf(entity)`** — the read, derived over the entity's own links the way `holders` is
  derived over a site's (D12). **Absence is an ordinary answer**, including for a sacked capital
  whose link now carries the bit only in its archive word — two facts on one link, no invented
  coordinate.
- **The at-most-one-seat guard**, in `tie` *before* the stamp lands and over every entity in
  `restored`. At the writer rather than at the callers, because the failure a seat-as-flag design
  invites is a set without a clear, and the wrong answer that produces is stable across saves. A save
  is the other way a two-seated book arrives, so the load door checks too.
- **`Civilization.V1_CODEC`, `WorldHistory.V1_CODEC`** — frozen readers for the layout with the seat
  field. **Decode only, structurally:** the seat getter throws, so §S6.5's one-writer rule is not
  reachable to break rather than merely documented.
- **`TheSeatIsALinkFlagTest`** — the move, the sweep against a forged two-seated book, the writer
  guard leaving the book unchanged when it refuses, absence in all three of its shapes, and one seat
  *per entity* — two civilizations seated at one site is a conquest or a shared hall and is not
  refused.
- **`AVersionOneSeatLoadsAsNoFieldTest`** — a hand-built version 1 file loading, the rewrite coming
  back as version 2 without the field, and the frozen reader refusing to produce bytes.

### Changed

- **`Civilization` is identity, a template pointer and a span.** `founded` no longer takes a seat.
  `CivRecordTest`'s field census carries the argument for why the seat left, so the record cannot
  quietly regrow it — a field joining that list now needs an argument that survives the one the
  seat's did not.
- **`WorldHistoryData.DATA_VERSION` is 2**, reading 1. An old world upgrades by being played.
- **`CivFounder`'s third link call is `seat` rather than a third `tie`.** It clears nothing there — a
  civilization three lines old holds no other link — and that is the point: there is no second way to
  become seated for a later capital move to have to agree with.
- **`/dwarfcraft civs` prints the seat as a named settlement**, resolved through the link book, and
  says *"none — this civilization holds no capital"* in words. A blank line is indistinguishable to
  the reader from a report that failed to look (§S3.6.2).

### Removed

- **`Civilization.seat`**, the `seat` field on the persisted record, and every assertion that read
  it. Where a founding stands is `Founding.site().position()`; where a civilization is seated is the
  bit on its link.

### Notes

- **The migration loses nothing, and that is a fact about those saves rather than an assurance.**
  Every build that ever wrote a civilization to disk founded through the link book, so its capital
  bits and the sites they point at are in `SiteData` beside the history. The region a civilization
  was *founded* in is still answerable — from the site record, which is where that fact belongs. A
  world older than the mint holds no civilizations and reads as the empty history it is under either
  reader.
- **Re-seating where a civilization already sits leaves the bit in both words.** The clear archives
  it and the set puts it back, so the archive says *this was the capital* and the flags say *it is*.
  Both are true, and it is the same shape a seat regained after a sacking gets.
- **`SiteData.links()` hands out the live book and a `seat` call on it does not mark the save
  dirty.** The gap predates this task — `tie` and `clear` were public and reachable the same way, and
  the store's contract is that stamping goes through `record` — and nothing reaches it yet, because
  no runtime capital move exists. **F1.1 is what makes one plausible**, so the door that moves a
  capital in a played world needs a dirty-marking path on `SiteData` before it lands. Named here
  rather than fixed, because the fix is a change to how the settlement store is written and that is
  its own decision.
- **The seat is not dated the way the rest of `/dwarfcraft civs` is.** A link's archive word says the
  bit was once held but not in which year, so the report answers where the capital is *now* even
  under a year argument. Stated in the code rather than hidden; it closes when a link gets a span.

---

## [Unreleased] — A civilization is founded on something, or it is not founded (F1.2)

F1.2, D1. **The year-1 pass secures a site before it mints a civilization.** `CivFounder` now runs
§59.11's whole block in DF's order — region score, site allocation, the depth stamp, the
civilization record, its site government, the two links, the territory pair — and the settlements it
founds are written to the save with the links that say who holds them.

**This was larger than a reordering, which is what the task name is about.** Sites were minted during
region founding, and region founding runs *after* the world tier's years — so no site existed during
history at all, and the civilization was simply the thing that came first because nothing else could.
DF gates its year-1 loop on a per-civ "site secured" flag whose false branch is the function epilogue:
the countdown decrement and the entity factory call sit in one basic block *below* it. The dial does
not count sites founded; it counts **civilizations minted after a site was secured**. Getting that
order needed site creation moved into history, not moved up a few lines.

**Scoped to the pass and not to the type.** `Civilization` has no site field and a test asserts it has
none. A type-level "no entity without a site" reads as the stronger guarantee and blocks nomadic
groups and outcast bands permanently — they are born siteless by design — as well as a civilization
that has lost every site it ever held. The site belongs to the year-1 constructor.

**The seat pool went with it, and took a rejection reason down.** Seats were drawn from an exclusive
pool of civilized regions, one per civilization, and that exclusivity was ours rather than DF's:
nothing anywhere in DF compares a candidate against another civilization's sites, two civilizations
may sit on adjacent world tiles, and what spreads them out is `cap >>= 2` per resident — one resident
quarters a region's attractiveness, two sixteenth it. `CivSeats` is now that score. **A soft penalty
cannot run out**, so `NO_PLACEMENT_LOCATIONS` is deleted rather than preserved: it said *no site this
world could seat a civilization at*, and exclusivity was the only thing that made that state
reachable.

### Added

- **`SiteData` / `SiteStorage`** — the settlement book, hung off the overworld beside world history
  and the territory record. Sites and links in one file because they are one transaction's output:
  there is no legal save holding a settlement whose founding links are missing.
- **`SiteId.ofWorld(seed, ordinal)`** — a world-scale id space, for the reason `FigureId.ofWorld` has
  one. A year-1 site exists before any region is generated, and naming it out of a region's ordinal
  space would hand out an id that region's own generation later hands out again.
- **`SiteLinks.restored(links)`** — the load and merge door. Not a second minting door: it files
  links that already exist into both indexes, and keys on the pair, so committing one founding twice
  leaves one link object per pair.
- **`Site.Depth.holdsLand()`** — DF's `min == 0 && max > 0`, in one place because two doors read it
  and every reading that wrote it out inline got it backwards. `(0,0)` fails it and so does the
  allocator's own `(1,1)`.
- **`Site.stampedDepth(depth)`** — the caller's stamp, and the one fact in the founding path that is
  stored rather than derived. Since the pair is the door's rather than the terrain's, *is this a
  land-holding site* is not recomputable from the site's own ground.
- **`TheYearOnePassSecuresASiteFirstTest`** — D1 at its outputs, the two-link invariant at the real
  door, the per-type depth stamp against the land-holder gate it feeds, and the record scan that
  keeps the constraint on the pass.
- **`AFoundedSiteIsSavedWithItsOwnerTest`** — the settlements and their links through the shipped
  reader, and the owner still *derivable* on the far side of a reload rather than stored.

### Changed

- **`CivSeats`** is a score over every civilized region rather than a pool dealt down. New best
  clears the candidate list, ties are kept, the tie-break is one uniform draw — DF's selection loop.
  **The base term is uniform**, because a region here is one world tile with no area, no savagery, no
  boundary count and no alignment; the biome and savagery terms land as extra terms in the same
  function when the authoring bill delivers them. `take` is total and returns no absence.
- **`CivFounder.Founding`** carries the site and its government. **`CivFounding.Roster`** carries the
  attempt's whole link book, because a link belongs to a pair rather than to a civilization.
- **`SiteLinks.stamp` is now `SiteLinks.tie`.** `stamp` is the artifact ledger's belief writer and
  `OneCensusTest` holds that name to one caller by scanning the source for it — the same reason
  `TerritoryData.claim` is not called `stamp`. A second `stamp` in the tree does not break that guard
  loudly; it makes it fail on a file with nothing to do with censuses.
- **The territory stamp reads the site's position**, not the seat's. F2.7's substitution is spent and
  the stamp did not move: the seat is where that site stands.

### Removed

- **`RejectReason.NO_PLACEMENT_LOCATIONS`**, its lang line, and `CivFounding.refuseWorldTooSmall` —
  the refusal that existed only because a dial larger than the civilized extent used to fall short on
  every derived attempt. A world of one civilized region now founds the whole dial in it.
- **`FoundingRerollTest`**, and the multi-attempt tests in `FoundingAttemptsTest` and
  `FoundingAbortTest`. See the note below.

### Notes

- **The re-roll loop is now unreachable, and nothing about it was deleted.** Every remaining reject
  reason is the loaded packs' rather than the seed's, so a Reject is always refused and the loop runs
  exactly one attempt. T3.1 already recorded that a shipped world did not reach the re-roll; this
  makes it unreachable full stop, including from a test driving the loop with supplied placements.
  The discard, the rejected-nanosecond accounting, the watch's `discarded` call and the derived
  per-attempt stream stay — that machinery is what a seed-decided reason plugs into, and re-deriving
  it from a doc is how the T2.6 arithmetic got written wrong the first time. **What was lost is
  coverage, and it is named** in the class notes on `FoundingAttemptsTest` and `FoundingAbortTest`:
  a discarded world being replaced by the next attempt, the discard/years charge split, one rejected
  reason deciding beside an ignored one, the player stopping a re-roll part-way, and the loop
  inventing no cap of its own. `RejectPolicyTest` asserts that no reason is re-rollable, which is what
  will notice when one arrives to make them buildable again.
- **Every founding tile is handed in as non-mountainous**, so a dwarven hall founded in year 1 stands
  beside a mountain rather than inside one — it farms the surface and reaches nothing below.
  `FoundingTile` asks two questions and the second is terrain; there is no terrain query anywhere in
  this tree, and DF's tile selector reads a heightmap sample and a river-presence query against
  per-template biome arrays the authoring bill owes. Not untranslatable — a heightmap sample is a
  density-function query — so this is a bill, and one argument at one call site when the selector
  lands.
- **Site governments are minted and not persisted, which is the same rule as the seeds and the disc.**
  A year-1 government is recomputable: its id from the site's, its fortress arm from the site's type,
  and its template, people and inherited value block from the civilization `Site.maker` names. What
  goes on disk is its *id*, on the residence link — the half that cannot be recovered. Its value block
  is the sharper half: a civilization stores no values at all (§S3.1.2) and this project asserts that
  no derived block reaches a save, so persisting one would have put the first value block ever written
  to disk into the newest store in the tree. Conquest's government is the one that will have to be
  stored, because its parent is not the site's maker.
- **`CreatedSite` still has no caller, and the reason narrowed to one.** There were two — no site a
  civilization owned, and no ledger. The first is gone; `EventLog` is still a read seam and every
  shipped scope still answers `none()`, so a founding that minted here would build a record and drop
  it. The call site is the line under the links, where DF's is.
- **Region-tier settlements are untouched.** `RegionSites` still founds them from the global race
  table with no reference to who is seated where, so a civilization's seat region ordinarily holds
  settlements of other peoples. What F1.2 adds is the civilization's own site.
- **No save migration.** `SiteData` is a new store at version 1 and an absent file reads as a world
  with no settlements, which is what every world created before this build is.

---

## [Unreleased] — What a founding records is who holds it, asked (F2.8)

F2.8. **The created-site event**, transcribing §59.11's payload: minted inside the founding
transaction, **after the links and before the stamps**, carrying the entity that built the site, the
entity that holds it, and the site. The holder is `SiteLinks.holders(site)` — the ownership predicate
evaluated at the mint — and there is no parameter through which a caller could supply one instead.

**The finding this is built around is that the mint's position in the block is not incidental.** DF
runs it four instructions above the territory stamps and two below the links, and that ordering is
what makes an owner askable at all: the link list it reads was written two steps earlier. An event
minted above the links names a builder and no owner, **and does so permanently** — nothing
re-derives a logged event. So the order is a refusal here rather than a comment: a site that names a
maker and has no holder is the transaction run backwards, and `CreatedSite` throws on it.

**Provenance is stored and ownership is derived, and this is the one record that carries both.**
`Site.maker` is the single entity-facing scalar a site has, stamped once and never rewritten on
conquest; who holds the site is asked of the links every time. Recording the answer in an event is
not storing the field — an event says what was true when it happened, and the site's *present* owner
is still only ever the predicate.

### Added

- **`CreatedSite.of(id, site, links)`** — the mint. Three arguments and none of them is an entity:
  the year and the builder come off the `Site`, because a parameter for either is a second answer to
  a question the record already answers, and the owner comes off the links.
- **`CreatedSite.IMPORTANCE`** — one constant, and every founding scores it. Importance is ours
  rather than DF's (its history events have no such field) and it has one reader: subject-pool
  retention (§S6.2). Nothing this build records distinguishes one founding from another — a site has
  no size and no population at creation — so a scorer here would be inventing a spread from fields
  that do not exist. The scale is set by the second event type that lands.
- **`EventTypes.CREATED_SITE`** — the first event type id a mint writes, in one place because the
  shape file, the noun table and the sentence bank are all keyed on it.
- **`TheCreatedSiteEventDerivesItsOwnerTest`** — the derivation (one `Site`, two link lists, two
  owners), the refusal (the mint above the links), and a signature scan asserting no door here
  accepts an `EntityId` alongside the presence of the `holders(` call. The third because the first
  two stay green on a mint that takes an owner and happens to be handed the right one.

### Notes

- **Nothing calls it yet, for F2.6's reason**: the year-1 pass founds no site a civilization owns, so
  there is no creation to record (D1). This is not the seat standing in the way F2.7's stamp let it —
  a stamp needs a site as a *position* and an event needs it as the *thing that was created*.
- **There is still no event ledger, and this does not build one.** `EventLog` remains a read seam,
  every shipped scope still answers `none()`, and the mint returns the record for whatever lands
  behind the seam to hold. A store is a disk layout, a `dataVersion` and a migration path, and none
  of that is decided by one event type having a mint.
- **`created_site` has no `event_shape` and no sentence bank**, so a narrator asked for an account of
  one declines rather than inventing (§2.3). That is authoring work per type and is the ordinary
  state of a type whose mint lands before its prose — the id existing is not a claim that it can be
  narrated.
- **A site with no maker records neither builder nor owner and is not refused.** Seven of DF's
  creators leave the field unset; the refusal is about a builder *without* an owner, which is an
  ordering failure, not about an owner being absent, which is a prehistoric cave.

---

## [Unreleased] — A claim is where you stand and how far you are felt (F2.7)

F2.7. **The founding stamp pair**, transcribing §59.11's epilogue: `influence_disc(entity, pos,
radius)` and `territory_tile(entity, pos)`, run by the caller immediately after the site exists and
never by the allocator. Both indexes are now stamped from a site position and both are recomputable
from the site list, which is the property D13 asks for by name.

**The finding this is built around is that the two stamps are different shapes.** §S3.4.3 declined
to build the influence index because with one stamp per civilization at one radius the two bitmaps
would hold byte-identical content on every world forever — and it named the condition that would
change that: something writing one without the other. A disc and a tile taken from the same position
are that condition. What shipped as `Territory` was always the **disc**; what was missing was the
**tile**.

### Added

- **`TerritoryStamp.Stamp`** and **`TerritoryStamp.of(site, extent)`** — the pair, in one call, in
  the caller. `around` is now `disc`, because "around" no longer distinguishes the two stamps.
- **`TerritoryStamp.rebuild`** and **`rebuildAround`** — both indexes rebuilt from the site list, and
  the lazy per-region half a generated region will use (D13). Keyed by the civilization that *holds*
  each site, never by `Site.maker`: a maker is provenance and stays true of a site its builders lost
  centuries ago (D12), so the holder stays the caller's answer.
- **`RegionNeighbourhood`** — the neighbourhood-load distance, **defined as `TerritoryStamp.
  RADIUS_REGIONS`** rather than declared beside it. §59.11's defect is the radius appearing in two
  places: two constants that agree today are not one constant, and raising the radius alone leaves
  regions silently missing the claims that reach into them.
- **`Territory.Holding` holds two sets** — `territory` and `influence` — with `claims`/`claimants`
  keeping their DF meaning (the ownership index) and `influences`/`influencers` added for reach.
  A holding that holds ground it does not reach is refused: every disc contains its own tile.
- **`TerritoryIsRecomputableFromTheSiteListTest`** — the bill's test, over a real founded world:
  rebuild both bitmaps and compare against what the founding stamped, run the rebuild off allocated
  `Site` records, and assert the per-region rebuild agrees with the whole-world one.
- **`TheStampRadiusIsOneNumberTest`** — the identity three ways: equal values, a source scan that the
  load distance *reads* the radius rather than repeating it, and a boundary check that a site at
  exactly the distance reaches and one past it does not.
- **`AVersionOneClaimLoadsAsInfluenceTest`** — `TerritoryData` is version 2; version 1's `regions`
  reads as influence, its ownership index reads as empty, and the next save is written as v2.

### Notes

- **The frontier is the edge of the disc, and that is a stated divergence.** DF puts its 3x3 edge
  test beside the territory tile; at our resolution the ownership index is one region per settlement,
  so every member of it is its own edge and the question has no content there. §S3.4.4's measurement
  (91-93% of claimed rows on the normal rungs) was taken over the disc, and it still is.
  `Frontier.of(Set)` exists for a caller that means the other index.
- **Nothing about the radius moved.** §S3.4.2's derivation measured a 33x33-equivalent stamp against
  DF's ladder — an influence disc on both sides — so `TerritoryRadiusTest` and the census are
  unchanged and still pick 6.
- **The seat still stands in for the site, and only for its position.** The live caller is
  `CivFounder`, which has a seat and not yet a site record; the seat is where that civilization's
  year-1 site will stand, so nothing about the stamp moves when D1 lands — the position is read off a
  `Site` instead of off a seat.
- **An empty ownership index is the honest reading of a v1 save**, not a gap: that world founded no
  site a civilization holds. Same argument `incumbencies` and the influence index itself were held
  under.
- **`/dwarfcraft region` prints two lines now** — "held by" and "within reach of" — because a single
  "claimed by" would have to pick an index, and either pick misreports the other.
- **`Founding.claim` keeps its name** though it now carries a `Stamp`. `OneCensusTest` holds
  `.stamp(` to one caller by source scan — the artifact ledger's belief writer — and an accessor
  named `stamp()` trips it. Worth recording as a live instance of that guard doing its job.

---

## [Unreleased] — A derived entity begins as its parent's worldview (F2.6)

F2.6. **The site government and its derivation copy**, transcribing §59.8 and §S3.5.1: a separate
entity derived from a civilization, minted by **one body that every founding door calls**, taking
**one bit from the site** and producing **offices with zero incumbents**. Three files in
`com.dwarfcraft.sim.site` and one new id kind. Nothing calls it yet — the door that will is the
year-1 placement rework (D1), the same reason F2.1 and F2.5 gave. Discharges T3.5 and T3.6, which
were held with a trigger.

**The finding this is built around is that the mint reads no year, no game mode and no stage.** Civ
placement and both stage-8 expansion doors push identical arguments into an identical function, so
the year-1 path takes no shortcut the conquest path does not also get. There is nothing to arm on,
and the way to keep that true is to leave the mint nothing it *could* arm on.

### Added

- **`SiteGovernment`** — id, template, race, values, positions. Five components, and the guard
  asserts the list rather than assuming it.
- **`GovernmentMint`** — the one body. Five arguments: an id, the parent, the template table, the
  value table, and the site's type id.
- **`GovernmentId`** — the second `EntityId`, which is what F2.5 predicted when it typed a link's
  owner on the interface rather than on `CivId`. Named by **the site and an ordinal**: conquest mints
  a *fresh* government rather than transferring one, so governments accumulate and a site that has
  changed hands three times has named three of them. An id derived from the site alone would make the
  second collide with the first.
- **`SiteTypes.FORTRESS`** and `isFortress` — DF's type 8. **`DARK_FORTRESS` is type 1 and is not
  one**, so a goblin site government keeps its warlord, lasher, snatcher and demon; a predicate
  written against the word rather than the type would leave every goblin site in the world headless
  and nothing else in the build would notice.
- **`ValueProfile.codec(tier, values)`** — a factory, for the reason `CivTemplate.codec(id)` is one.
- **`AGovernmentIsItsParentsWorldviewTest`**, **`AFortressGovernmentInheritsNoOfficesTest`**,
  **`OneBodyServesEveryFoundingDoorTest`** — the copy list, the conditional arm and its input, and
  the shared body.

### Notes

- **Most of §S3.5.1's copy list is the template pointer here, and that is our tree agreeing with DF
  rather than skipping work.** Ethics, the roster, the value declarations and the evil flag all live
  on `CivTemplate`, shared by every civilization of that people and dereferenced at use (§S3.1) — so
  copying the pointer copies them, and the assertion is `assertSame` rather than `assertEquals`. A
  second ethics block on the government would be exactly the divergence that record exists to
  prevent. Performed forms, the scholar flag, permitted skills, deities and worship have no
  counterpart in this tree, and a field each would be five fields nothing writes.
- **Values are the one item genuinely stored, and the one that would have gone wrong invisibly.** A
  civilization's block is derived from its *own* id and written down nowhere (§S3.1.2), which is
  right there because nothing overwrites it. A government's block is **inherited**, so it is not a
  function of this record's identity: a government deriving one from its own id would roll a fresh
  character and produce a complete, correctly-typed, plausible profile that was nobody's inheritance.
  So it is copied as a value, and it is a snapshot in the strict sense — it keeps the numbers taken
  at derivation even if `CivValues.SCHEME` is later re-versioned and its parent re-draws.
- **The site arrives as its type and nothing else.** DF's mint reads the site six ways and five of
  them are linkage, which is the caller's work on every founding path (§59.9, §59.11) and is
  `SiteLinks`' here. What is left is `sete(type == 8 Fortress)`. A `Site` parameter would put the
  position, the maker and the depth pair in reach of a function that must not read them, and the
  natural implementation reads what it is handed — so the parameter is an `Identifier` and the guard
  asserts that `SiteTypes` is named in the mint only as `isFortress`.
- **The fortress arm is reproduced, not smoothed.** No shipped template declares the type and the
  type-8 birth is out of scope for entries 59 and 60 — but the *arm* is not: it belongs to the mint
  whatever built the site under it, and a mint written without it is one that has to be reopened
  rather than called. A dropped template lands in the same place by a different route: there is no
  roster to copy, and an invented one would be offices this people never declared.
- **Offices, never incumbents.** The roster is copied and nobody is seated; the universal vacancy
  pass fills every seat immediately afterwards, and it is the same pass that fills a civilization's
  (§59.6). `Incumbency` stays typed on `CivId` and gains nothing here — a vacancy is the absence of a
  record, so "zero incumbents" is the mint being unable to write one rather than a count it reports.
- **No back-reference, and the id carries the rule too.** The parent is a parameter, read and
  discarded; nothing on the record names the civilization it came from, the site it governs, or its
  own name, seat or span. The id is derived from the site rather than from the maker for the same
  reason — a parent encoded in an id is a reference nothing can ever migrate. O3 stays open and is
  answered by not writing the link, per T0.3: DF writes links by hand at call sites after the creator
  returns, so no civ-to-government link is written here.
- **The sealed `EntityId` did its job.** Adding the kind stopped `CivEntityValues` compiling, which
  is where the work of teaching the resolver about it was supposed to surface. Its government arm
  answers empty and says why: there is no ledger to resolve a `GovernmentId` against yet, and nothing
  can reach the arm before there is — a figure's primary-entity slot is written by `CivFounder`
  alone and it writes a civilization. On the day the founding door commits governments to a store,
  that arm is one lookup and a field read rather than a second derivation, which is the whole payoff
  of storing the block.
- **`SimIds.derive` now takes any parent id rather than a `RegionId`.** No bytes move for any
  existing kind — what was hashed was always the parent's uuid, never the fact that it was a
  region's. A government is the first derived record whose parent is not a region.
- **Nothing persists a government yet, and the census still reports zero.** The codec is on the
  record; the ledger and its save version land with the founding door that has somewhere to commit
  them. `CivilizationCountCensusTest`'s "0 minted, all settlements ungoverned" is unchanged and
  correct — the mint exists, and no world calls it.

---

## [Unreleased] — A lapsed claim is an archived link, never an absent one (F2.5)

F2.5. **The entity-site link layer**, transcribing §59.9's shape: one writer, get-or-create, **one
object filed in both indexes**, and every meaning stamped by the caller after the mint returns. Four
files in `com.dwarfcraft.sim.site`; nothing calls it yet, because the door that will is the year-1
placement rework (D1) — the same reason F2.1 gave.

**The finding this is built around is that "which side does a link live on" is not a choice.** DF's
single creator has 123 callers, mints only when the pair has no link, and files what it made into
the entity's vector *and* the site's. A second minting door is not a duplicate function — it is a
link that exists on one side of the world and not the other, and neither side can see that anything
is wrong.

### Added

- **`EntitySiteLink`** — entity, site, type, flags, archive. The entity side is typed on `EntityId`
  rather than on `CivId`, because at year 1 the first of the two links belongs to the site's
  *government* and not to the civilization that minted it.
- **`SiteLinks`** — the one writer. `stamp` is get-or-create then caller-stamp; `clear` archives.
  There is no `unlink` and there will not be one.
- **`SiteLinkType`** — `NONE` and `ALL`. `NONE` is what the creator writes and is what makes
  *filed but unstamped* a distinguishable state; without it the caller-stamped property is not
  assertable at all.
- **`SiteLinkFlag`** — `residence`, `capital`, `land_for_holding`, `central_holding_land`. Bits 9 and
  10 for the last two, per the entry's correction of the earlier 17/18 reading, though we serialize
  by name: the bit numbers are DF's layout, not our format.
- **`ALinkIsOneObjectInTwoIndexesTest`** — the writer guard, including the one-door source scan in
  `AFreshSiteHasNoAffiliationTest`'s idiom: `new EntitySiteLink(` appears in one file, and the mint
  and both stamping methods in exactly one other.
- **`AYear1FoundingWritesTwoLinksTest`** — **exactly two link objects, both arms.** Three means the
  capital stamp appended instead of looking up; one means the government's link is missing. Both are
  silent failures, which is why the count is the assertion.
- **`NoFlagIsDroppedWithoutBeingArchivedTest`** — the round-trip, written that way because "nothing
  deletes links" is trivially green on a tree where nothing clears flags either.

### Notes

- **Ownership ships as the predicate, not as a field.** `SiteLinks.holders(site)` is
  `type == ALL && residence`, evaluated every time it is asked. This is what makes F2.1's
  "a site has no current-owner field" a statement rather than a vacancy — the test bill asks for the
  presence of the derived predicate alongside the absence of any scalar it could shortcut, and the
  predicate now exists.
- **The indexes hold bonds, not links.** DF's link is a struct mutated in place, so one object in two
  vectors is free; ours is a record, so a stamp makes a new value and an index holding link objects
  would hold copies that stopped moving. Resolving through the map at read time makes a half-updated
  link unrepresentable rather than merely avoided.
- **No sorted insert.** DF sorts the entity's vector because a binary search over it *is* its
  get-or-create; ours is the keyed map, so a sort here would be an order maintained for no reader.
- **Four fields are not here, and the omissions are the entry's own rule about `cur_owner_id`
  applied twice.** No copied site position (the site record answers that, and two answers disagree
  the first time anything moves), and no start year, end year, link strength or cache index — DF
  writes none of them on any founding path, and its ownership predicate reads the start only as the
  `−1` it never leaves. The door that ends a link is the door that adds an end year.
- **The two-link guard is written against the writer, not against a founding door, because there is
  no founding door yet** — D1 is unbuilt and the site government is held (§S3.5), so a second entity
  stands where the government will. What the guard pins meanwhile is the property that makes the
  count two: the capital stamp is a *get*.
- **Retyping is refused.** A link's type is what the tie *is*, stamped once; what it means is the
  flags, and those move. Nothing in the founding path retypes one, and a door that quietly did would
  convert a tie into a different kind of tie with no trace — the opposite of what the archive is for.
- **Clearing archives whatever it clears; which flags an ending clears stays the caller's.** DF's
  worldgen destruction takes the capital bit alone and leaves `residence` set, so a ruined site still
  has an owner, while a fortress ending sweeps the lot. Reproducing DF's mask *inside* the writer
  would make one flag droppable without a trace, and the archive word is the whole history layer.
- **Nothing persists links yet.** The book is in-memory with a `Codec` on the record; the ledger and
  its save version land with the founding door that has somewhere to commit them.

---

## [Unreleased] — A settlement is a number, and every name is withdrawn from it (F1.3)

F1.3. **Population becomes a scalar with a race tag**, transcribing §59.5: exactly one
`entity_population` and one `world_site_inhabitant` per founded site, **never one per race or
caste**, and named figures are withdrawals that decrement it. This is a rework of the statistical
layer rather than a new one — D3's point is that the anonymous layer and the population number are
the same object.

**Correction to the entry.** §59.5 says "our figures have no scalar behind them — a site's population
*is* its figure list." That was wrong about this tree: `PopulationPoolData` has been the scalar since
§S3.1, and `RegionSites` has always founded one people per settlement. What was genuinely missing is
everything else in the finding — the **cardinality** (the layer stored a *list* of per-race
headcounts, so a two-race founding was a loop anybody could write) and the **pair** (there was a
capacity but no base, so "how many have been drawn out of this place" was unanswerable).

### Changed

- **`PopulationPoolData` — one headcount, one race tag, one pair.** A pool is now
  `(race, base, current)`. `establish(site, race, population)` is the one door and writes all three
  in one act, because DF writes `infrastructure_pop_level` and `base_infrastructure_pop_level` as a
  **single 8-byte store on every creation arm — always equal at birth, never set independently**. The
  two-step `establish` + `credit`-per-race is gone, and with it the shape that could found a
  settlement of two peoples.
- **`SiteDraft` — `(id, race, population)`.** The list of headcounts was where the figure-list shape
  actually lived; a draft now carries the scalar and its tag. Still three components.
- **`RegionCommitter` installs a site in one call.** The check that a settlement holds no more than
  it was founded to hold is deleted rather than kept: the draft carries one number, so the two
  cannot disagree. What replaces it is the *shared site* check, which now catches two passes
  disagreeing about a site's **people** as well as its size.
- **`capacity` → `base` throughout** — `Settlements.base`, `RegionScratch.base`, the birth quota's
  input, `/dwarfcraft` output. `setCapacity` is deleted; it had no caller in the build.
- **Save format v1 → v2.** v2 stores `{site, race, base, current}`. The frozen v1 reader maps the
  capacity onto the base and reads the one race back out of the list. Two v1 shapes are worth naming:
  a pool with **no** races is a settlement drained to nobody — v1 dropped a race entry at zero, so
  those bytes carry no tag and it migrates raceless, which is the true statement about it. A pool
  with **two** races is refused loudly, because no pass in any build wrote one and folding it would
  delete a village's worth of people.

### Added

- **`APopulationIsAScalarWithARaceTagTest`** — the cardinality guard, written as the type rather than
  as a convention: the stored record's four components, no collection among them, and an
  `establish` whose signature has nowhere to put a second race. Plus the write-once half — the base
  is `final` and nothing in the build re-bounds a settlement.
- **`EveryWithdrawalIsANamedFigureTest`** — the pairing guard. **Asserted as a pair, never as a
  decrement**: "the pool went down by one" is true of the defect as well as of the mechanism, and an
  unpaired decrement is spurious extinction that presents as a dissolution bug and gets debugged in
  the wrong system. Both free doors are asserted alongside — a birth and a beast take nobody — as is
  §S7.6's case, where a pass keeps one of forty lives and the settlement is short exactly one.

### Notes

- **The base is also the bound, and that is a stated divergence.** DF's growth is market promotion
  writing `current = base + 100 × infrastructure[TOWN]`, which lets current exceed base and makes the
  base a term rather than a ceiling. We have no markets, so the two readings are indistinguishable
  today, and shipping a separate capacity would be a third number equal to the other two on every
  founding. When promotion lands it raises the **base** and current follows — same reachable states,
  and §S3.6's "bounded means bounded" stays true meanwhile. **Promotion is then the only thing
  allowed to move a base.**
- **The race tag survives the last resident.** v1 dropped a race when its count hit zero, so a
  drained settlement forgot who had lived there and could not be refilled by a migration that has to
  name its people. The tag is now on the pool and is written once.
- **A site is born full**, which is what makes the pair equal at birth and what `credit` is bounded
  by: the room a settlement has is exactly the people it has lost, so `withdrawn` is one number with
  one name rather than a `headroom` beside it.
- **`SiteAllocator` still writes no population**, and that is unchanged by this entry (F2.1 said so
  and gave the reason: the allocator's own baseline is overwritten by its caller in any case, §59.5).
  The population step is the pool's establishing door, and the year-1 placement rework (D1) is what
  will call both.
- **Nothing here is the founder cohort.** `N = min(10 − |roster|, inhabitant.count / 2)` reads the
  scalar this entry ships, and the roster-size guard is the cohort's to assert.

---

## [Unreleased] — A site is what its founder built and what its ground allows (F2.1)

F2.1. **The site record and its allocator**, transcribing §59.4's split: identity from the founder,
elaboration from the tile. `com.dwarfcraft.sim.site` is new and holds four files; nothing calls it
yet, because the door that would is the year-1 placement rework (D1) and that is not this task.

**F1.4 has no counterpart in the tree, and this was built without it.** There is no tile selector,
no tile scoring, no biome arrays and no site-type table — `CivSeats` says so in its own class note,
and `CivTemplate.defaultSiteType` is still an id nothing resolves. So the allocator's terrain side
arrives as a value it is handed, `FoundingTile`, holding the two things DF's 920 bytes actually read:
a position and whether the tile is a mountain. **That is the right seam regardless of when the
selector lands** — the split only holds if the elaborating half cannot reach past what it was given,
and a record with two fields has no third question it could ask by adding a lookup.

### Added

- **`Site`** — id, type, name, position, maker, founded year, depth pair, farming ladder. Every
  component required and validated, no setter and no builder, so **a `Site` that exists is a `Site`
  that is finished**. That is DF's unreachability property (no store to memory, one `ret`, published
  once at the end) implemented by the language rather than by ordering, which is what the entry
  predicted it would be.
- **`SiteAllocator`** — the one door. Reads `defaultSiteType` and the founder's tongue first, the
  tile second. One draw, and it is the name's.
- **`SiteTypes`** — ids only, in the `NameTypes` idiom. `mountain_hall`, `forest_retreat`,
  `dark_fortress` as the three shipped templates declare them, plus `cave`, which no template
  declares and which exists so that reaching it fails loudly.
- **`FoundingTile`** — the allocator's whole view of terrain.
- **12 tests**, `SiteMintTest` and `AFreshSiteHasNoAffiliationTest`.

### Notes

- **The depth pair is one object because it is read as a pair.** The land-holding gate is
  `min == 0 && max > 0`, so `(0,0)` and `(1,1)` both fail it and only `(0,1)` passes — a single
  depth scalar cannot express the difference, and the allocator's own value fails the gate its
  caller reads. The per-door values are the founding door's to stamp and to assert (§59.9); this
  writes the ground's answer and stops.
- **The terrain arm is inside one type.** `mountain_hall` on a mountain gets `(1,1)` and
  pasture/small-crops at 50; off a mountain it farms the surface at 70/10 and reaches nothing below.
  A retreat or a fortress gets neither, on either ground — a reader tidying this into `if
  mountainous` would erase the branch, so both arms and the negative case are asserted.
- **No size pair, and it is not an omission.** The only size DF's allocator writes is the cave arm's,
  and the cave arm is a named hold this refuses. A field every founding leaves at zero is a field
  nothing reads; it lands with the adoption arm that gives it a value.
- **No seed fields (D17)** and **no population**. The first is derivable from the site key
  per-subject on demand; the second is a scalar with a race tag whose baseline the caller overwrites
  in any case (§59.5), so it belongs to a different transaction.
- **DF's farming ladder is additionally gated behind template flags 18/19 and 51/52, and those flags
  are not authored on our side.** They are the authoring bill's, alongside the biome arrays and the
  symbol selections. Until they exist the terrain arm is the whole rule, and a gate that is always
  true would be an invented one — recorded here so the authoring pass does not have to rediscover
  which half is missing.
- **Site names are composed at `NameTypes.SITE` through the general palette**, which is §59's finding
  that DF names sites from symbol slot 0 rather than slot 2 — slot 2 serves the site-*holding entity*.
  The per-people symbol selection is the authoring bill's.
- **The guard is the entry's, written the way the entry asks for absences to be written.** "The
  allocator writes no entity link and no territory" is trivially green on a tree where nothing writes
  links at all, so both halves assert the presence of what *is* written alongside the absence of what
  is not: a source scan over the allocator, a component scan over the record, and a scan asserting
  the allocator is the only thing in the tree that constructs a `Site`.

### Measured

`./gradlew build`: 1830 tests, 8 failed, all eight the pre-existing deliberate `fail(...)` markers
(AR14 ×4, C1b, C4c, D8, and `PerSiteCopyingTest`'s spread) this file's numbering rule allows. The 12
new tests pass.

---

## [Unreleased] — The trigger is a question asked of the save (T0.2)

T0.2. **Naming the point at which founding runs, and it is a census rather than a decision** — the
wiring already answers it, and the three candidates the task named are not equally available. The
trigger is **the first server start of a level that has no world age**: `SERVER_STARTED`, after the
Skeleton and before the tick loop, asking `WorldAgeStorage.captureOnce` whether this start is the
one. Documentation only — no source, no tests, nothing built or run here.

**Not world creation**: there is no level, so there is nothing for a founding to be written into,
and the loading-bar reservation on `SERVER_STARTING` is not a founding — it derives a throwaway
Skeleton to size a bar whose denominator the initial chunk load is about to fix. **Not the first
tick**: by then the chunks are loaded, the screen is closing and a player is about to be in a world
that has no history, and the years would be spent inside a tick, which is what a dedicated server's
watchdog kills. **The second trigger is not a start at all** — on a dedicated server `heldForOperator`
falls the listener through and `/dwarfcraft pregen` is the trigger (§A13). Two answers, one founding.

**Compatible with the resume model**, checked in four places rather than asserted. The cursor's
completion condition and the trigger's idempotence key are the same fact — the world has an age —
so there is no second flag to keep in step; nothing resumes *across* the trigger, because the sliced
path writes the age **last** and an interrupted founding is therefore a world the trigger fires on
again; the trigger rather than the save decides whether a founding is running, which is what makes
"a resume cursor may never be persisted" a rule with a reason rather than an implementation detail
of `PreGeneration`; and the placement pool is refilled per cycle with a rejected attempt writing
nothing, so restart-from-year-1 is the same draw and not a lossy fallback.

**One asymmetry, recorded because it looks like an inconsistency and is not.** The blocking path does
not restart — `FoundingMarker` refuses a half-founded world on the next start (§S3.2.4, T2.6g) —
because there the age was already captured and the creating client is deleting the level anyway.
Resume is the command path's; refusal is the loading screen's.

**The rule harvested:** a founding trigger must be a predicate over the save, evaluated on every
start, and its predicate must be the same fact the founding's last write establishes. An event that
fires once is a founding a crash can lose; a flag beside the age is a second opinion about whether
the world has a history.

---

## [Unreleased] — The region tier's promotions reach the roster (T0.3)

T0.1's verdict, built. `RegionScope.roster` drains at `freeze()`, travels on `GeneratedRegion`, and
is installed into `ActorRosterData` by the commit stage — so a beast roused out of the wilds and a
hero recruited out of a village are still a beast and a hero after the region that made them is
gone. **Built and run: 1,818 tests, 8 failed — the same eight inherited `fail(...)` markers 0.10.0
was cut on, none of them touched here. The five new tests are the only change to the count.**

*This was live data loss, not a future risk.* `RegionFounding` runs every civilized region's
pre-history at world creation and those passes promote actors; every one of those promotions died
with the worker's scratch buffer. The version is not cut and `mod_version` is unchanged.

### Fixed

**The tenth accumulator drains.** `RegionScratch.freeze()` copies `scope.actors()` out beside the
bonds, matches, bookings, pregnancies and the library, and `RegionCommitter.install` assigns each
standing into the world's roster. Idempotent, like every other install there: assigning a standing
already held is a no-op in the store, so a region committed twice promotes once and the report says
which happened.

**The two mints now agree that a promotion is a thing that happened.** `LedgerActorMint` wrote
`roster.assign(id, category, year)` and `ScratchActorMint` wrote into a buffer nothing read; the
region tier now reaches the same store by the same route the other nine accumulators take, rather
than by a second door of its own.

### Changed

**`RegionCommitter` takes an `ActorRosterData` and has no default for it.** Nineteen call sites
updated by hand. A defaulted store is exactly how a committer that silently drops standings stays
wired into every call site that did not think about it — the same reasoning the notability filter's
constructor already carries, and this is the defect that reasoning was written about.

**`GeneratedRegion` gains an `ActorRoster promotions` component**, and a sibling constructor for a
pass that promoted nobody, so hand-built regions in tests say so rather than being updated to repeat
`ActorRoster.EMPTY`.

**`CommitReport` gains `standingsRecorded` and `standingsAlreadyHeld`.** A drain nothing counts is a
drain whose loss is invisible, which is how this one survived: no number anywhere was short.

### Added

**`ActorRosterCommitTest` — five tests, and every one of them asserts a standing survives
something**: the freeze, the commit, the region being dropped and its work-lists rebuilt from the
world's store, a save and reload, and a second commit of the same region. Verified to catch the
original defect rather than merely to pass beside it — reverting the freeze drain alone fails all
five.

### Notes

**The guard it replaces was a sentence, not a test, and that is why nothing failed.**
`ActorRosterData`'s javadoc said "Nothing writes it yet. No shipped system promotes anyone." An
absence is what a working drain and a missing drain look like from the same distance, so the claim
read as true in exactly the world it was meant to rule out. The paragraph now says what holds and
names the test that holds it — an assertion that a fact *survives* cannot pass in a world where the
fact was never written.

**Standings are filtered against the notability cut and links are not, deliberately.** A bond naming
a dropped figure still makes a lineage legible and resolves to a well-formed absence (§S2.3); a
standing is per-figure state and says nothing at all about somebody the ledger has no record of. The
roster has no prune path — `ActorRoster` has no `without`, by design — so a standing installed for a
dropped figure would sit in an always-resident store forever, describing nobody. The reason is at
the loop and the behaviour is pinned by a test rather than left to be rediscovered as growth.

**T0.1's two watch items are untouched.** `SiteDraft.population` against a changed datapack, and
`References.Subjects.unsaved()`, are where that entry left them; neither is a T0.3 defect and
neither was in scope here.

---

## [Unreleased] — A promotion is something that happened, and one of the two mints forgets it (T0.1)

The seat's rule — *a fact stored on a regenerable object is either persisted separately or lost* —
run over every object the generator rebuilds, field by field, with a verdict on each.
**Design only. No code changed and nothing was built or run — the suite was not executed and no
number here is a measurement of it.** The version is not cut and the entry claims nothing about the
state of implementation.

The sweep is in `civilization-founding.md` §T0.1, which is committed here for the first time — the
whole Entry 59 research document was untracked until now and arrives with this entry rather than
being split out of it.

### Research

**The regenerable set is six types, and that is the whole of it.** Established from the tree rather
than from the design doc: `grep "extends SavedData"` returns **23 stores**, and `RegionCache` is the
only thing in the mod that drops and rebuilds anything. A drop keeps one integer per region
(`RegionStateData.lastSimulatedYear`). So everything at risk is `RegionScratch`, `RegionScope`,
`GeneratedRegion`, `GeneratedRegion.PendingFigure`, `SiteDraft` and `LoadedRegion` — 53 fields
across the six, every one now listed with a verdict.

**The test is not "does it sit on a region."** It is *is this a pure function of (world seed, region
pos, persisted Skeleton, the datapack snapshot handed to the pass)?* That is what separates
`simulatedTo` from `civilized` — both live on `GeneratedRegion`, one is the seed's and one is the
player's — and it is the form of the question the seat needed.

**The civ layer is clean, and the seat was its only instance.** Nothing in the region tier stores a
`CivId`: `grep -rn CivId` over `sim/region` and `sim/skeleton` returns three javadoc mentions and one
`Optional.empty()` stub. Every civ-layer fact runs from a **persisted party to a regenerable
object** and never back — `Civilization.seat`, `Territory.Holding.regions`, `FigureDraft.homeSite`,
`PopulationPoolData`'s keys, `Skeleton.extent`. Nine of `GeneratedRegion`'s fourteen components are
already *persist separately with a reason*, and each of those reasons is written on the record.

**The one live hit is a layer below the civ layer: `RegionScope.roster`.** `ScratchActorMint`
promotes somebody — a beast roused out of the wilds, a hero recruited out of a village — and records
the category and the year into the scope. `RegionScope` holds **six** accumulating stores — bonds,
matches, bookings, expecting, library, roster — and `RegionScratch.freeze()` drains five of them and
not the sixth: `GeneratedRegion` has no roster component, `RegionCommitter` holds no
`ActorRosterData`, and the figures go in through `QuotaMint`, which writes the figure ledger and
nothing else. The world-tier mint does the opposite — `LedgerActorMint` calls
`roster.assign(id, category, year)`. **The two mints disagree about whether a promotion is a thing
that happened.**

**`ActorRosterData`'s javadoc states both halves of the problem and is wrong about the second.** It
says the category "is not recomputable from the figure's other fields," which is the reason the store
exists; then it says "**Nothing writes it yet.** No shipped system promotes anyone." That is false —
`RegionFounding` runs every civilized region's pre-history at world creation and those passes promote
actors — and it is false in exactly the shape this file already has a rule for: *a guard asserting an
absence is green in the broken world it was meant to rule out.* The sentence was written when it was
true and was never re-checked against the pass that made it false.

**What it costs, and why a beast is the misleading case.** A hero recruited out of a village is a
figure whose standing is gone: their race is a people's, their profession is `UNEXPLAINED`, and
nothing else on the record says they were ever an actor. A beast's standing looks recoverable —
their race is off the wild half of the table — and that recovery is precisely the re-derivation
`ActorRosterData` forbids and that this file's own *re-derives which figures are beasts* rule names.
**Checking the cheap case first would have closed this as harmless.**

**Verdict: move to the referenceable party.** The party is the figure and the store is already built,
already global, already resident, and already written by the other mint. The shape is the one the
other five have — drain at `freeze()` into a `GeneratedRegion` component, install
through `RegionCommitter` behind the same idempotence, since assigning a standing already held is a
no-op. Not *derive*: the category is not a function of the draft, and the store says so in writing.
Not *persist separately with a reason*: there is no reason to state, only a drain nobody wrote.

**Not built here.** T0.1 is the sweep and the verdict; the drain, the commit-stage install and
`ActorRosterCommitTest` are T0.3's, and they are not part of this commit. This entry reports what the
sweep found and nothing about whether that work builds or passes — it was neither built nor run
under this task.

### Notes

**Count the writers and count the drains.** The rule that found the roster is sharper than the one
the seat produced: *a fact enters a regenerable object through a writer and leaves it through a
drain, and a claim about where a field belongs is checkable only as an equality between those two
lists.* Five of `RegionScope`'s six accumulating stores drain and one does not. No amount of reading
what each field **means** separates them — all six carry a javadoc paragraph arguing they matter. Reading `freeze()` against the field declarations took one pass and separated them
exactly.

**A negative claim's coverage is part of the claim, so this sweep's is stated with it.** Fields were
taken from record headers and from every `private` declaration in the six types — not from the design
doc and not from a keyword search — and drains were checked by reading `RegionScratch.freeze()`
against `RegionScope`'s accumulator list one by one. What the sweep does **not** cover: vanilla chunk
data (baked loot placement, physical shelves), which is regenerable in a different sense and is
Minecraft's to own.

**Watch item — a regenerable object rebuilt against different inputs is not the object that was
persisted.** `SiteDraft.population` draws its races from `RegionTables.races()`, which is the
*datapack* snapshot resolved per submit, not the seed. A pack that adds or drops a people changes
what a re-derived region founds; `RegionCommitter.install` skips an already-established site outright
and never compares the race mix, so the pool keeps pack A's and the buffer holds pack B's. The fact
**is** persisted, so this is not a T0.1 defect — it is the same rule's other edge, and it is recorded
so the pack-reload pass has it rather than rediscovering it as a crash.

**Watch item, already answered — `References.Subjects.unsaved()`.** The founding pass's subject pools
die with the worker. Accepted with its recovery stated at the site: the world's authors read history
from the top the first time they compose after the pass, which is one scan per author rather than one
per work. **Derive, with a stated cost.** No action.

---

## [Unreleased] — The history has an off-site copy

`git@github.com:NamelessNATM/DwarfCraft.git`. All 39 commits of `main` pushed, tracking set to
`origin/main`. **No code changed and nothing was built or run — this is an infrastructure note, and
it is here because until now the only copy of this tree was one disk.**

*Nothing about the mod is different.* The version is not cut, the suite was not re-run, and the entry
claims nothing about the state of implementation. The next body of work takes the next number as if
this entry were not here.

### Notes

**The repository was empty and the working tree clean**, so the push was a fast-forward from nothing
and no history was rewritten, merged or dropped. `git ls-remote` before the push confirmed the remote
had no refs — a non-empty remote would have been a different decision, not a `--force`.

**SSH refused before git ever ran, and the fix was outside this repo.** `~/.ssh/config` and
`~/.ssh/codespaces` were group-writable at 664; OpenSSH ignores such files rather than trusting them,
so the failure surfaced as `Could not read from remote repository`, which reads like a missing key or
a wrong URL. Both were set to 600. That unblocks SSH generally on this machine, not only this push,
and it is recorded here because the next such failure will look like an access-rights problem and
will not be one.

**What is not set up.** No CI, no tags, no release artifacts, and no second branch — `main` is the
only ref that exists. `mod_version` is unchanged at 0.10.0 and still means what the cut said it
means; a GitHub repository with no tags does not publish anything, and nothing here should be read as
a release.

---

## [Unreleased] — Civilizations are visible from inside a world

`/dwarfcraft civs [year]` — the roster, each civilization's ruler, seat, filled offices and the years
it stood, asked about any year the world has records for. **Built, suite unchanged at 1,813 tests
with the same eight inherited `fail(...)` markers 0.10.0 was cut on, none of them touched here.**

**0.10.0 founded civilizations, seated rulers, stamped territory and buried every one of them, and
none of it could be looked at from inside a world.** `/dwarfcraft region` named a region's claimants
and stopped; nothing printed a roster, a ruler or a reign; every id is a hash nobody can derive by
hand, so there was no path from a cold start to an id the other subcommands accept. The only observer
of the whole layer was the test suite — which is the same defect class as a sizing screen that shows
the wrong number, in the direction that is harder to notice: the tree was correct and the world was
blank.

*This is a legibility entry, not a simulation one.* It adds no state, decides nothing, and reads
through the same dated queries `RulerSeatingTest` and `CivilizationsDissolveTest` already assert
against. T3.2's verification debt was discharged by those tests and is not re-discharged here — they
check more than a command ever could, per civilization and at the cap.

### Scope

In: the roster query, its year argument, and the two renderings that make its output true rather than
merely short — the exclusive-end conversion on every span, and the note on a year the world has not
reached.

Out, named rather than forgotten:

- **Wars.** `WorldHistory.warsIn(year)` is a query with no reader here. A war is between two
  civilizations and belongs on a line of its own, not folded into a per-civ block that would have to
  print each war twice.
- **A `CivId`-targeted subcommand.** `civs` prints a civ id it has nowhere to send you: there is no
  `/dwarfcraft civ <id>` for territory, values or the full position roster. `figure` is the one
  paste-forward this closes.
- **Territory per civilization.** Which regions a civ holds is still readable only one region at a
  time, from the region's end.

### Added

- **`CivsCommand` and `/dwarfcraft civs [year]`** — over `civilizationsIn`, `rulerOf` and
  `officesOf`. Per civilization: name in its own tongue and in English, the `CivId`, people,
  template, seat region, the span it stood, its ruler, and every filled office with holder, span and
  link strength. A vacant seat is the absence of a line, because a vacancy is the absence of a
  record; an interregnum prints as an interregnum rather than as a missing ruler.
- **The year argument, defaulting to now.** Standing, ruling and holding office are dated queries
  (§A8.2, §S3.6.1a), so a report of the present cannot see a civilization that fell — which on a long
  world is nearly all of them. Without the argument the command could not observe dissolution at all,
  which is half of what 0.10.0 built.
- **Every id in the report prints in the display form `FigureIds` parses.** A ruler is a paste into
  `/dwarfcraft figure`, verified end to end on a live server rather than argued from the parser.
- **The subcommand list in `ReadOnlyCommandTest` gains `civs`**, so the report cannot be renamed or
  dropped without a build failure, and the package's read-only scan now covers it — the command
  resolves ruler names through a `RegionStorage` that throws on contact, for the reason
  `FigureCommand` does.

### Notes

**It was checked on a running server, and that is the point of the entry.** A founded world
(small/sparse, 20 years) over the dedicated-server console: three civilizations, one of them fallen,
each with its ruler and its one filled office, and the fallen goblin king's `FIG:` string pasted into
`/dwarfcraft figure` resolving to the same office from the other end. A report about invisible state
that had only ever been read by a test would have been the same mistake one layer up.

**Two things the live run changed, and neither was visible from the suite:**

- **The span wording was off by one.** `Span.until` is exclusive — "the first year it was no longer
  true" — so a civilization that fell in year 21 stood through year 20 and appeared, correctly, in
  the year-20 roster with `→ 21 (fallen)` beside it. Both readings were available in one report. It
  now prints `years 1–20 (fell in year 21)`: the conversion is done once, in one place, and both
  numbers are shown so neither reading survives.
- **A year past the world's own answers, and now says so.** `civs 99999` on a year-20 world reports
  two civilizations standing, which is true of the records and is not a simulation: an open span has
  no end date and therefore reads as true forever. The report says which of the two it is doing,
  because it is otherwise indistinguishable from a year that was actually simulated.

**What is still invisible.** Territory from the civilization's end, wars, the vacant seats on a
roster, and everything §S3.5 defers. The gap this closes is the roster and the throne; it does not
close the class.

---

## [0.10.0] — Civilizations: a world is founded on its civilizations, and buries every one of them

T1.1 through T5.2, the whole civilization layer: the data a civilization dereferences, the record,
the count, the placement pool, the re-roll and its abort, the mint, the seat, the territory stamp,
the frontier, the throne, the dead gate, dissolution, and the two censuses that decided the
constants. **Built, suite red on purpose** — 1,813 tests, eight failures, all of them the standing
`fail(...)` markers listed below and none of them raised by this work.

**What the number means here: no civilization existed outside a test when this body of work
started, and every real world's roster was empty.** It ends with a world that seats its whole dial
at year 1, gives each civilization a template, a name in its people's tongue, a seat, a claim and a
king, and then buries all of them of old age before the pre-history is half spent. The layer's five
waiting consumers are not all served by that, and which ones are is in *Notes* rather than implied.

**The suite's eight deliberate failures, all inherited and each naming what closes it:**

| Marker | Closes with |
| --- | --- |
| `NothingHeldIsForgottenTest.heirloomClaimsAreHeldOnTheRacesRework` | The races rework (AR14) |
| `NothingHeldIsForgottenTest.holyRelicMintingIsHeldOnSiteRealisation` | Site realisation |
| `NothingHeldIsForgottenTest.combatAndIntrigueHaveNoGeneratingEvent` | A founding trigger for combat and intrigue |
| `NothingHeldIsForgottenTest.namingByDeedIsHeldOnLiveFiguresAndPlayerBinding` | Live figures and the player figure |
| `FormCandidatesTest.theFacetPairingIsCensused` | A censused facet→form pairing (C1b) |
| `FormCandidatesTest.everyShippedFormIsAdmittedBySomeAuthor` | The same census |
| `ValueAgendaTest.theKnowledgeToValueDerivationIsCensused` | A censused knowledge→value pairing (C4c) |
| `PerSiteCopyingTest.collectionSizesDiverge` | Cross-site copying (D8) |

### Scope

In: §S3.1's template block and the record that dereferences it; §S3.1.1's one roll per value slot;
§E4's chain re-cut to three tiers over a primary-entity slot; §S3.2's count, pool and quota;
§S3.2.4's reject, re-roll and abort; §S3.3's founding order, its six steps and the two it defers;
§S3.4's territory stamp and derived frontier; §S3.6's dead gate, dissolution predicate and
tombstone posture; the two censuses (`CivilizationCountCensusTest`, `TerritoryRadiusCensusTest`) and
every constant they decide.

Out, and named rather than forgotten — each is a row in §S3's deferral table with a closing
condition, not an oversight:

- **§S3.5 site governments and §S3.6's derivation copy** — out of reach rather than unstarted. A
  site government governs a site, and no civilization owns one at any point in this build. Both
  tasks' specifications are written down in the *Open* table so the later pass does not re-derive
  them.
- **Succession** — same blocker. DF fills a vacancy from the appointing entity's roster, then the
  civilization's, then by converting a population count into a person; all three tiers are empty
  here for the one reason above.
- **Underworld-breach civ minting** — needs a site on the ground and a resolved feature shell. The
  `evil` flag it will read ships as data with no consumer, deliberately.
- **The eight live-clock entity kinds and the bound they all need** — one mechanism for all of them,
  not eight gates, and not this entry's.
- **Cultural identity, and the `EthicShift` divergence** — both decided elsewhere, both still open,
  and neither absorbed here. See *Notes*.
- **Influence index, contest, border pressure** — DF has no contest step at all, and our claims
  cannot grow while one civilization stamps once.

### Added

- **`CivTemplate`, an optional block on a race file** — default site type, `EthicBlock` (stance per
  trigger, raw-authored, dereferenced at use), `ValueDeclaration`s (a base, and a range whose
  absence *is* the racial-constant arm rather than a special case), a position roster, and the
  `evil` flag. Optional because the race table holds beasts as well as peoples; a wild race that
  declares one is refused.
- **`CivTemplates` and `CivTemplateLoader`** — templates are their own registry under
  `dwarfcraft/civ_template/`, naming their races. Shipped: `mountain`, `forest`, `evil`, DF's own
  entity ids, with 22 ethics and all 33 value types each.
- **`Civilization`** — id, template by reference, race, name, seat, span, and nothing else. Values
  are not on it: `CivValues` derives them from the civ id at every read (§S3.1.2), which is DF's
  single mint RNG call written as a derivation.
- **`EntityId`, `Figure.primaryEntity`, `ValueChains`, `EntityValues` / `CivEntityValues`** — §E4's
  chain, three tiers, resolved through the slot at every query and cached nowhere. `SimIdCodecs.ENTITY`
  is kind-dispatched so a religion's id can never decode as a civilization's. Figure ledger
  `dataVersion` 6, v5 frozen as a reader.
- **`CivilizationCount` and the `dwarfcraft:civilizations` game rule** — a fourth component on
  `WorldSizing`, a menu slider, a `-1` sentinel for untouched, and a size-derived default measured
  against our own ladder.
- **`Grounding`** — every term in all three sizing readouts declares what it rests on, printed
  beside it, with a per-readout legend. A line reaches a readout only through a helper that demands
  one, and a suite check fails on any line that could be quoted as a measurement.
- **`PlacementPool` and `CivPlacement`** — §S3.2.3's refillable pool of `(template, people)` pairs
  and the loop that spends it, with §S3.2.2's dormant per-template quota.
- **`RejectReason`, `RejectPolicy`, `FoundingAttempts`** — §S3.2.4's three failure reasons, the
  Reject/Ignore toggles, and the derived re-roll: attempt *N* is the same seed under a different
  derivation, never a different world.
- **`FoundingWatch`, `FoundingAbort`, `FoundingAborted`, `FoundingInProgress`, `FoundingReadout`,
  `AbandonedCreation`, `AbandoningWorld`, `AbandonedSave`** — the bound on an unbounded re-roll is
  DF's, and it is the player: a button on the loading screen, three facts on it, the level directory
  deleted on the way out, and the storages marked clean so vanilla's shutdown save has nothing of
  ours left to write.
- **`FoundingMarker` carries an `Outcome`** — `INTERRUPTED` or `FAILED`, so a crash in the founding
  path does not reach the player as a world they appear to have abandoned.
- **`CivFounder`, `CivSeats`, `CivFounding`** — §S3.3's mint and the wiring. Placement, verdict,
  re-roll and commit are one call taking the caller's years as a parameter, so the loading-screen
  path and `/dwarfcraft pregen` cannot found different worlds, and the commit sits inside the
  accepted attempt where it cannot be skipped.
- **`CivFounded`, a fourth door into `FigureLedger.mint`**, and **`FigureId.ofWorld`** — a founding
  ruler is minted before any region exists, so no region headcount pays for them and no
  region-derived id could name them.
- **`Incumbency` and `CivTemplate.lawMakingOffice()`** — §S3.2's assignment store, and DF's
  backwards scan over the roster. A founding writes exactly one incumbency per civilization, at link
  strength 100.
- **`Territory`, `TerritoryStamp`, `TerritoryData` / `TerritoryStorage`, `Frontier`** — the
  ownership index in region coordinates, append-only with no erase; the stamp, clipped to the
  civilized extent; and the frontier as a **derived query with no store**, because DF's store and
  its yearly sweep exist to service claims that grow, and ours cannot.
- **`FigureLedger.record(Death)`, `LedgerBook`, `Liveness`, `CivPopulations`** — the ledger's fifth
  door and the first that revises rather than creates; the world tier's figure book; and the two
  seams the dissolution predicate reads. The death door hands nothing back, which is what keeps the
  mint the ledger's only producer.
- **`Dissolution` and `DissolutionStage`** — §S3.6.1's predicate as a pure function of a
  civilization's own stored aggregates, and the stage that decides who is asked. Nothing notifies
  it, nothing caches its verdict, and the split is what lets a region catching up at year 40 be
  right about who fell while it was gone.
- **`Race.maturityAge`** — biological maturity, declared data with a named trigger and a
  `SourceScan` asserting nothing reads it, so the day something does, the guard fires on that commit.
- **`/dwarfcraft region` names every claimant and marks whose frontier this region is on;
  `/dwarfcraft figure` prints the office** — a claim and a throne are state a player is affected by,
  so both are inspectable in game (§S3 legibility).
- **`ScreenGeometryTest`, `FixedWidthFont`, `ShippedLanguage`** — the screen check that was missing,
  over the widget tree at every scale down to the 320x240 floor, against English as it really ships.
- **`FoundedWorldSurvivesASaveTest`** (T5.2) — a world founded by the shipped mint, round-tripped
  through the shipped reader. See *Notes*: it exists because the claim it checks used to be a
  comment.

### Changed

- **A template names its races, not the other way round.** `Race.civilization` is gone; the relation
  is flattened into a pool of `(template, people)` pairs, and the eligibility filter is DF's in DF's
  order.
- **`ValueTier.CIV` is `ValueTier.ENTITY`** and the chain is personal → culture → entity. A
  civilization is one occupant of that tier rather than a rung of its own.
- **The three shipped rosters declare their throne last** — `monarch`, `druid`, `demon`. Registry
  order decides who rules, so the order in those files is load-bearing data and a test pins the
  three thrones by name.
- **Every people declares two ages, and the shipped ones moved** — dwarf 36/50, elf 68/94, goblin
  4/6, against 12, 20 and 14. Elf lifespan 300–320. **The goblins became mortal at 20–23**: an
  immortal people is a civilization nothing in this build can ever dissolve, so the last thing
  standing in every world would always have been goblin.
- **The founding-age draw is DF's rule** — `social adulthood + uniform(0, (shortest lifespan -
  social adulthood) / 3)`. The ceiling is strictly below the bottom of the death band, which makes a
  ruler minted already past his own deadline unrepresentable rather than unlikely.
- **The re-roll seam moved to before the years.** `FoundingAttempts` is two stages with the verdict
  between them: `Placing` writes nothing, so a discard costs a placement rather than a founding, and
  the attempt index reaches one derivation instead of every derivation.
- **The civilization count is a dial read back rather than a projection**, marked `AS_SET` in all
  three readouts.
- **The sizing screen's content column scrolls** and is 300 wide against a 310 that lost a
  scrollbar's width.
- **`WorldHistory`'s five dated by-id queries gate on the civilization's span**, and `ValidateStage`
  now checks an office against it as well as a reign — a tenure outliving its civilization is
  exactly the state the gate silently stops reporting.
- **`PreHistory.worldScope` takes a chronicle, a roster, a book and the races**, so the world tier
  can say who has died, and liveness comes off the same book the aging pass writes.
- **`SavedDataStorage.get`, not `computeIfAbsent`**, on the abandoned path — creating a store in
  order to mark it clean is the file the abandonment exists to prevent.
- **The census runs the founding rather than the room for one.** It goes through
  `FoundingAttempts.found` under the shipped policy, unions each attempt's claims, walks each
  claim's frontier, and runs the world tier's three hundred years.

### Fixed

- **A world can be too small for its dial, and every attempt fails identically.** Found by wiring
  the re-roll to a real placement. `NO_PLACEMENT_LOCATIONS` is re-rollable because terrain is the
  seed's, but the civilized extent is a function of the seed *and* the sizing, so a dial of 300 on a
  small/sparse world would have re-rolled until the player killed the game. It is refused once,
  before the first attempt, naming the two dials that can change.
- **Attempt 1 drew attempt 0's numbers.** The re-roll derived a new stream and then placed under the
  old one; by the time a verdict existed the attempt had already written.
- **Four dials, World size among them, sat off the top of the sizing screen at every window size
  tested** — and the two defects reported by eye (a cut-off title, clipped Done/Cancel) were both
  wrong, because both are anchored.
- **The civilization default could be nudged off by one pixel**, and the entry button landed on
  Create New World; the button now sits in vanilla's own grid rather than on top of it.
- **`TombstoneLedgerScaleTest` asserts a probe count instead of a wall clock.** It had failed on
  roughly half of full-suite runs for four versions while passing run alone, so it was measuring the
  machine: 70 ns at 1k against 454 ns at 1M is the memory hierarchy, and a mathematically perfect
  O(1) probe would show it too. What the table promises is a bound on the slots a lookup visits,
  which is a function of the fill factor and not of the size, and the count comes from the probe
  itself rather than from a re-implementation of it.
- **An abandoned founding no longer writes tens of megabytes into the world it is about to delete**,
  and the minute the client spent frozen behind that write now has a screen with a clock on it.

### Removed

- **`SizingConstants.REGIONS_PER_CIVILIZATION = 40`** and the `max(1, round(civilized / 40))` count
  the menu derived from it. Deleted rather than retuned: DF has no civs-per-region ratio anywhere,
  its count comes off `TOTAL_CIV_NUMBER`, and a density means twice the world is always twice the
  civilizations with no dial over it.
- **`Grounding.UNBUILT`** and its two translation keys — it existed for exactly one term, and that
  term now has a system behind it.
- **`ValueTier.BELIEF`** and the belief profile every chain carried. The reservation argument was
  sound about a chain where religion needed a rung of its own, and religion does not: it is an
  entity, and it goes in the slot below.
- **`Race.civilization`** and the wild-race check that lived in `Race`'s constructor.
- **The flat `min_age` / `max_age` pair**, replaced by one optional `lifespan` block whose absence is
  how a pack says age kills nobody — and the goblins' 250–300 stand-in with it.

### Notes

- **The pending-writer checklist, which is what T5.2 is for.** Three structures shipped ahead of
  their producers in this body of work, and none of them reaches the cut empty:

  | Structure | Shipped in | Writer | State |
  | --- | --- | --- | --- |
  | `Figure.primaryEntity` | T1.5 | T3.1 | **Written.** `CivFounder.ruler` seats a founding ruler in the civilization they founded; `CivFoundingTest.theRulerIsBoundToTheCivilizationTheyFounded` asserts it over the whole dial |
  | `ValueChains` assembler | T1.5 | T2, the mint | **Produced.** The entity tier resolves through `CivEntityValues` into a civilization the mint made, and `Civilization.values` derives its block from the id. What still has no production *caller* is the chain itself — that is the literature layer's unreachability, an older row, not this one |
  | Race `evil` flag | T1.1 | Nobody, deliberately | **Consumer-less on purpose**, held for the underworld breach, and `CivTemplateLoader` says so at the field |

- **The founding runs the attempt loop, and that was the condition on closing this.** `WorldFounding`
  ran a single attempt for as long as `CivPlacement` had no founder, because wiring the loop would
  have seated nothing, stalled, raised the re-rollable reason and re-rolled every world ever created
  on the default toggle. `CivFounding.found` now wraps both founding paths — the loading screen and
  `/dwarfcraft pregen` — in `FoundingAttempts.found`, so the re-roll is built, tested and reachable
  rather than built, tested and unreachable.
- **The ledger version was checked against `Civilization.template` rather than trusted.** T2.4b added
  the template id as a required field and correctly did not move `WorldHistoryData.DATA_VERSION`,
  because nothing minted a civilization and every history on disk held an empty list. T2.5 and T3.1
  expired that condition, and the reasoning was living in a comment at `Civilization.founded` — a
  comment asserting a fact about another file's state, which is the shape that goes stale silently.
  `FoundedWorldSurvivesASaveTest` now asserts both halves: a world founded by the shipped mint
  round-trips through the shipped reader with its templates, seats, names, reigns and offices intact,
  and a save from before the mint — no civilization list at all — still opens. **The version does not
  move, and now something fails if that stops being true.**
- **`[not built yet]` has no members left, which is how that marker closes itself.** T2.3 made every
  readout term declare what it rests on and exactly one carried the unbuilt marker: the civilization
  count, a request nothing consumed. T3.1 built the system, the census measured every shape on the
  menu seating its whole dial, and the marker was deleted rather than re-explained. Nothing in the
  three readouts is promised-and-undelivered at this cut.
- **What the design document got wrong**, recorded in the superseded posture this file uses
  elsewhere, because each was believed while work was built on it:
  - ~~Territory is a decoupled claim layer of three concentric tiers, with per-tile ownership tracked
    independently of site locations.~~ **The bitmap is computed purely from where sites are**, the
    three stores are not three radii of one thing, claiming is per-site stamping at a hardcoded
    radius across all 17 call sites, and no contest or border-pressure step exists anywhere.
  - ~~A race declares its civilization.~~ **A template names its races.** The old shape was not wrong
    about the data, it was wrong about the relation, and the relation is what the pool spends.
  - ~~The civilization count derives from a civs-per-region ratio.~~ **It is a dial with a
    size-derived default** (§S3.2.1), and the ratio is deleted rather than retuned.
  - ~~§E4's chain has four tiers, with one reserved for belief.~~ **Three.** Religion is an entity
    and belongs in the slot below, which is DF's shape; the fourth tier was our divergence and had no
    untranslatability argument behind it.
  - ~~§S3.3's fourth step gives a civilization a founding site.~~ **A seat** — a civilized region —
    and that is a divergence with its own row in §S3.8 rather than the same thing said coarsely.
  - ~~§S3.5 is deferred on registry work.~~ **Out of reach**: a site government takes a site as its
    object, and no civilization owns one. A deferral with a reason and one without are different
    records.
  - ~~A seat region's settlements belong to the civilization seated there.~~ **They ignore it
    entirely** — `RegionSites` draws from the global race table, so a dwarven civilization's seat
    ordinarily holds elf and goblin settlements.
  - ~~§S3.2.4's re-roll happens after a rejected world has been generated.~~ **Before the years**,
    which is where DF's is, and the correction retired the "a founding is ~8s, so re-rolls are
    expensive" argument built on top of it.
  - ~~§S3.4's frontier is a store, re-tested yearly.~~ **A derived query with no store.** DF's store
    and its sweep have one cause and it is claims that grow; a yearly pass over a set that cannot
    change is maintenance of nothing.
  - ~~Goblins have no maximum age, on DF fidelity.~~ **Mortal at 20–23.** The fidelity argument's own
    paragraph predicted the failure from the other side, and the world tier stepping its people made
    it real.
  - ~~The cap of 9 could not be chosen against settlements per civilization, because nothing places a
    civilization.~~ It could, once T3.1 placed them, and **it says the same number** — from three
    independent readings, none of which was the one it was originally chosen by.
  - ~~Cultural identity drifts from the civilization's baseline.~~ **Inference from struct shape,
    never verified**, and the source records no reader of it at all. Still open, still not this
    entry's to close.
- **What this closes for the five waiting consumers, and what it does not.** The ethics layer keyed
  by civilization and the CIV work-list stages have a roster to walk. Subject choice, repatriation
  and artifact claims still wait, and they wait on **site realisation** rather than on this layer —
  the distinction this body of work had to make twice, because a civilization to attach a site to is
  not the same thing as a site founded by a civilization.
- **A played world's civilizations all fall, and a played world's rulers cannot be succeeded.** The
  first is measured below and is correct output; the second is §S3.5's, and it is why a five-hundred
  year world is empty at the end rather than dynastic.
- **The re-roll is reachable and, on the shipped dials, never reached.** With no site-type table
  there is no terrain predicate to select seats on, so the only reason a legal world raises
  `NO_PLACEMENT_LOCATIONS` is the capacity case, which is refused rather than re-rolled. Nothing was
  invented to make the loop fire.
- **What is unrun.** Creating a world through the creation screen and aborting from it; the failure
  screen's own path, which needs a founding made to throw. Everything else here has been walked on a
  dev client or a dedicated server at least once — a founded world opens and reopens, three
  civilizations claim 60 of a small world's 64 civilized regions, and `/dwarfcraft region 0 0` names
  all three of them.

### Research

- **DF's dead flag is read at 62 sites across 43 functions**, in two arms — return at the head, or
  skip inside a per-entity loop. Both arms are reproduced, in DF's polarity, at the fourteen sites
  one entity kind buys here.
- **DF never waits for an heir.** A vacancy is filled by promoting from the appointing entity's
  roster, then the civilization's, then by converting a population count into a person.
- **Every access to `historical_entity.ethic` in DF is a read.** There is no indexed write anywhere,
  and at mint the ethic block is a 44-byte raw-verbatim copy — so ethics are template-level rather
  than per-civilization, identical across every civilization of a race from creation. This falsifies
  the drift claim above and is what makes `EthicShift` a standing divergence rather than a detail.
- **DF's territory is a stamp plus one yearly edge sweep**, not a partition: `areas` and `territory`
  are append-only bitmaps in block coordinates with no erase; only `territory_frontier` is
  maintained, re-tested yearly and erased where a tile is no longer on an edge.
- **DF's civilization count comes off `TOTAL_CIV_NUMBER` with no density anywhere**, and its
  per-template density is 40 across five or six templates. Normalised to the ladders each is measured
  against — DF's spanning ~228x in world tiles, ours 26.9x in civilized regions — DF's own rate lands
  at a cap of 10.6 here rather than the 20 to 24 a raw port implies.
- **DF's re-roll is unbounded and watched**: its player sees the reject and can stop it. Ours could
  not, because **in 26.2 the world-creation loading screen cannot receive input at all** — which is
  the finding that shaped the whole abort.
- **Placement is bounded by the pool rather than by DF's number.** §2.2's dormant quota erases a race
  at 100 civilizations of it, and three peoples declare a block, so 300 is the most the loop could
  ever seat; DF stops at 300 too, on five templates where its quota would allow 500. The agreement is
  arithmetic.
- **Open questions O1, O2, O4, O5 and O6 are answered** (§S3.9) — the dead flag's readers, that
  nothing writes entity values after mint, what bit 26 is, the seven non-canonical ethic writers, and
  which site government takes the militant override. **O3 stays open**: at the underworld breach,
  which entity holds the parent link.

### Measured

**The ladder, from `CivilizationCountCensusTest` — nine shapes, four seeds each, ~26,000 regions,
run through the shipped founding.**

| Shape | Civilized regions | Settlements | Civilizations | Settlements per civ |
|---|---|---|---|---|
| small/sparse | 75 | 34 | 3 | **11.3** |
| small/normal | 120 | 120 | 3 | 40.0 |
| small/crowded | 168 | 335 | 4 | 83.8 |
| medium/sparse | **362** | 178 | 9 | 19.8 |
| medium/normal | 619 | 619 | 9 | 68.8 |
| large/sparse | 854 | 432 | 9 | 48.0 |
| medium/crowded | 877 | 1,755 | 9 | 195.0 |
| large/normal | 1,418 | 1,418 | 9 | 157.6 |
| large/crowded | 2,020 | 4,040 | 9 | **448.9** |

- **The count band is `clamp(round(9 x civilizedRegions / 362), 3, 9)`** — 3, 3, 4, 9, 9, 9, 9, 9,
  9 across the ladder. Three distinct values, top two-thirds flat, saturating at medium/sparse, which
  is DF's shape on our ladder. The floor of 3 derives twice independently and agrees: it is how many
  peoples declare a civilization block, and it is what the seating judgement allows at 34 settlements.
- **The cap is 9 and it did not move when the measurement it was owed finally existed.** Chosen at
  T2.2 from an interval of 8 to 10 against the band's shape; re-decided at T5.1 against occupancy,
  and every reading leaves it there. The seating judgement — at most one founding site in ten —
  permits 17 at the rung the cap binds on, so nine sits at 53% of it; a cap above 10 splits the
  bottom of the ladder into a fourth value; and DF's per-template density normalises to 10.6.
- **The judgement binds hard exactly once on the ladder, and it is at the bottom**: small/sparse
  founds 34 settlements and permits 3, which is `FLOOR` to the number.
- **The territory radius is 6 regions**, derived by matching claim-area-per-civilization against DF's
  ladder at its middle: 2.46 against DF's 2.58 for its small world, a 0.95x that no other radius
  comes near. It wins outright, and the test asserts the strict win rather than the number.
- **What a founded world actually claims is about half of the unclipped square** — 47 to 123 regions
  per claim against 169 — because our extent is a thinned blob rather than DF's filled square. Nine
  civilizations claim 68.5% of the world at the rung the cap binds on, and 83–89% on the three small
  rungs.
- **A claim is mostly edge.** 100% of every claim is frontier on every sparse rung, 91–93% on the
  normal ones, 63–67% on the crowded ones — against 28% for an unclipped radius-6 square. That is the
  other half of the argument for deriving the frontier rather than storing it.
- **Claims overlap by roughly as much as they cover**: at medium/sparse, 9 claims hold 451 region
  rows over a union of 248. Overlap is ordinary and nothing resolves it, because there is no contest
  step in DF.
- **Nothing was re-rolled: 0 rejected attempts across 36 founded worlds.** The loop is reachable and
  the shipped dials do not reach it.
- **256 of 256 rulers seated, one per civilization at every rung; 256 of 256 civilizations dissolved
  inside the 300-year dial.**
- **A five-hundred-year world holds nothing at the end.** Eight worlds, nine civilizations each: all
  72 fall, the last by **year 241**, and the world then stands empty for the remaining half of its
  pre-history. Dwarf rulers reign 82–131 years, elves 159–239, goblins 12–19; ages at seating run
  37–74, 76–145 and 4–9 against the rule's declared bands. **This is asserted as correct output** —
  the test fails if a civilization *survives*, so the day succession lands the measurement is
  revisited rather than silently invalidated.
- **Site governments: 0 minted, all 35,724 settlements ungoverned.** Structural rather than sampled —
  `CivFounder.Founding` carries five things and no sixth. Reported rather than omitted, because an
  absent column reads as a column nobody ran.
- **Every author a world scope can offer is royal**, at every seed, by construction: the world tier
  holds rulers and nobody else. A rank check on the scribe list would leave that number unchanged and
  hide it; §2.9's eligibility gate is what should refuse most kings, for the same reason it refuses
  most farmers.
- **A founding is seconds, not minutes, at the default dial** — 180,900 scope-years at medium/300 in
  5.9s, roughly 31,000 scope-years per second, and 26 MB of `data/dwarfcraft` in 22 files. A world
  reopened from it reads back 46,057 figures, 32,272 works, 190,764 copy events and 223,036
  artifacts, all verified by `SaveIntegrity` on the way in.
- **The abort's cost tracks how far into the founding it lands, not the dial** — 87 MB and a 54s
  shutdown save for a medium world abandoned twelve seconds in, against 21 MB and 6s at four
  seconds. The 56s figure that started that work is the price of aborting twelve seconds in, not a
  worst case.
- **The ledger's probe visits 1.98 slots at a thousand rows and 1.26 at a million**, which is the
  load-independent quantity the O(1) claim was always about. The timings that used to be asserted —
  163 ns against 738 ns on the run that fixed it — would have passed the old bound by fourteen
  nanoseconds.

---

## [0.9.0] — Literature: the bound and whereabouts

Entry 2d's implementation pass, D1 through D10. Built, measured, and cut with one deliberate
failure listed below.

**D11 does not close and is not waiting on this work.** It asks whether a founding produces
same-author, same-subject works across different years, and D10 answered it as far as it can be
answered: zero, because the event log has no writers and no work carries a subject reference. The
measurement returns when the log does, and D10's founding test fails on its own premise the day
that happens. Moved to *Open* rather than held here.

*The Knowledge/professions section below stays `[Unreleased]`* — it is design-only and its own body
of work. Folding it in would put built code and an unbuilt design record under one number, which is
the shape 0.7.0 was cut retroactively to undo.

**This entry's suite carries one deliberate failure**, per this file's rule that a red on purpose
must name what closes it:

| Marker | Closes with |
| --- | --- |
| `PerSiteCopyingTest.collectionSizesDiverge` | Cross-site copying — a site network to acquire titles from. **Not** by re-pointing the budget at volumes, which would be arithmetic bent to make a marker green |

### Scope

In: deleting the per-author work cap; the `Whereabouts` location model and its two writers, mint
and death; holdings as a set of work ids; the generation copy budget; the subject-pool cache;
editions as a derived query.

Out, and held rather than forgotten: the scattered/shelved bit (only realisation reads it, and
realisation does not exist — a persisted field with no reader is the failure declined six times
in 0.8.0); live copy orders (occupation layer, blocked on the races rework); baking first
realisation (blocked on realisation, D3 is its precondition); relatedness by narrative payload
(the event row has one flat related-objects list and no writers).

### Added

- `AuthorshipIsNotCappedTest`, three scans on the `SourceScan` harness: no cap-shaped constant in
  `src/main/java`, no comparison of a composed-work tally, no condition left in the scribe
  producer. **Mutation-checked in both forms** — a constant of five and an inlined `< 5` — each
  confirmed to fire, then reverted. The `practice < 0` argument validation is whitelisted rather
  than excluded by pattern, so the one legal comparison is named instead of hidden.
- Failure messages name the reason rather than the rule: **a re-tuned cap is the same misreading
  at a new number.** The guard exists to stop a plausible-looking replacement, not to protect a
  constant.
- **`Whereabouts`** — sealed interface, three records, tagged dispatch on a `Kind` enum following
  the `ReferenceTarget` idiom. Illegal states are **unbuildable rather than forbidden**: no
  optional pair that permits both-set and neither-set, so there is no rule for anyone to break.
  `Nowhere` is a shared instance held on the record so the enum initialiser can name it without an
  init-order dependency on the interface.
- `ArtifactRecord.where`, with **`movedTo` replacing the whole slot** rather than merging — a
  merge is how a work ends up at a site and on a person at once.
- `WhereaboutsTest`: per-state and whole-ledger NBT round-trip with all three states present, the
  disk tags, whole-slot overwrite, mint placement, and a hand-built v1 file parsing to `Nowhere` at
  version 2. Plus `permittedSubclasses().length == Kind.values().length` — **the part
  exhaustiveness the compiler cannot check**, so a fourth state cannot land without its dispatch
  arm.
- **`Editions.of(author, corpus)`** — one author's works folded into chains keyed by `SUBJECT`
  target and ordered by composition year, **tie-broken on work id so a reload does not reshuffle a
  bibliography**. Nothing stored. `revisited()` picks out the chains that are actually editions.
  Absent is not a key: a work with no subject is in no chain rather than in a subjectless group.
- The no-stored-link guard in two halves — a reflective walk of `WrittenContent`'s reachable slots
  and a source scan — **proven to fire against four unshipped field names and proven not to fire on
  `dataVersion` or on prose arguing against the field.** Both directions, which is what stops a
  guard being either decorative or noisy.
- `aFoundingProducesNoChainsAndThatIsTheCorrectAnswer` runs a real three-century founding and
  asserts *why* the answer is empty — works exist, subject references are zero, therefore no chains.
  **The premise assertion fails first when the event log gains writers**, naming what to change. An
  empty result that cannot be mistaken for a working one, which is what every deferred measurement
  in this file has needed.
- **`NarrativeReferences` draws instead of ranking.** Empty pool returns nothing and takes no
  draw; otherwise a uniform pick with retries, **redrawing over the whole pool rather than over the
  survivors**, so the draw stays uniform over membership. That is DF's shape exactly, and drawing
  over survivors would have biased it in a way no count would show.
- `References.Subjects.advance` **reads and advances in one call, deliberately** — an engine that
  only read would compose from a pool somebody else last refreshed, and a stale pool is
  indistinguishable in output from a small one.
- `EventLog.event(EventId)` — one lookup per work is what *no per-work scan* costs. `EventLog.of`
  refuses two rows under one id, and an empty answer is legal, which is what the retries exist for.
- `theSubjectIsDrawnUniformlyAndNotByImportance`: 4,000 draws over a four-event pool where one event
  outranks the rest 10,000-to-1 — **the exact fixture the old scan would have answered identically
  every time** — asserting each entry within 25% of its share. A test that fails against the
  implementation it replaced, rather than merely passing against the new one.
- `anEmptyAnswerSpendsNoRandomness` **re-read rather than re-run**, its javadoc recording that it
  was free against an engine that drew nowhere and is load-bearing against this one. Assert the
  premise, applied to a test whose meaning changed while its text did not.
- **`SubjectPool`** — immutable `(held, cursor)`, resuming at the cursor and **returning `this`
  when there is nothing new**, so identity is what tells the store there is nothing to dirty. Under
  the cap it appends in log order; at the cap an event lands on one slot and takes it only by
  **strictly** outscoring the incumbent, so ties keep what is there — matching DF's comparison
  exactly. Importance is copied in beside the id so the comparison never returns to the log. **No
  dedupe and no retire**, per the design: the same subject staying is what makes editions.
- `SubjectPoolData` / `SubjectPoolStorage` — `dwarfcraft:subject_pools`, one pool per author,
  sorted encoding, duplicate-author files refused, registered in `SaveIntegrity.types()`. **A row
  appears the first time an author reads the log even if they kept nothing**, because the moved
  cursor is the point of the row — the same absent-versus-empty distinction `enroll` made in 0.8.0,
  arrived at independently.
- 18 tests over a synthetic log, including **cursor resume proven by a spy predicate that records
  what it was offered** — second pass nothing, after new events only the new ones. An assertion
  about what a stage *was asked*, rather than about its answer, which is the only way a resume bug
  shows up at all.
- **`wanted` draws and hands back, never refusing** — empty only in a scope that has written
  nothing. `desiredCopies()` is gone from the seam, taking `RegionLibrary`'s seven-argument
  constructor and `Library.none()`'s override with it.
- `CopyIsNotAMintTest.nothingOnTheGenerationClockConsultsTheDesiredCount`: no file outside
  `Library.java` names the count, `Library.java` names it on **exactly one code line** with javadoc
  stripped so prose about the rule does not read as applying it, and nothing on the copying path
  contains the word in code. Structural for the reason the three tests beside it are — **a
  reinstated refusal has no symptom for four centuries.**
- **`copyBudget(site)` = `min(20, held(site).size() / 3 + 1)`**, a `default` so no implementation
  can answer a different number, and **it takes a site and nothing else** — with no source in the
  signature, the inversion that would read the wrong collection is unbuildable rather than
  forbidden. It probes the holdings set rather than folding `volumes` over three centuries of
  events.
- `PerSiteStage` reads the budget **once before the attempts**, so a copy landing this year cannot
  buy another attempt in the same pass. The existing 1-in-6 year roll is left alone as a separate
  dial.
- `CopyBudgetTest` covers shape, cap, and the inversion by name: a 3-work library beside a 300-work
  one gets 2 attempts, not 100.
- **`Holdings`** — place → set of work ids, indexed both ways. `add` returns whether it was new;
  `places(work)` is a probe on the reverse index rather than a walk over every shelf; `size(site)`
  is the distinct-work count D8's budget reads, so it grows with the collection and not with copies.
  Monotone, no removal — an operator-deleted work is settled against the content ledger at read
  time, as everywhere else.
- **`TreeMap`/`TreeSet` over an explicit id comparator, and no `Set.of`/`Set.copyOf` anywhere.**
  Iteration is id order in every JVM, so the copy pass's seeded draw survives a region being dropped
  and re-derived — the salted-factory reproducibility bug, avoided at the point it would have been
  invisible.
- **A second Java trap, adjacent to that one:** empty views are `TreeSet`-backed with the
  comparator rather than `Collections.emptyNavigableSet()`, which orders naturally and would make
  `contains` cast a `WorkId` to `Comparable` and throw. An empty collection that behaves differently
  from a populated one is a defect that only fires on the path nobody tests.
- **`ProvenanceIsAQueryTest`, in four layers.** Whole component lists for every record that carries
  an object — including `Nowhere` staying fieldless and `Whereabouts.Kind.values().length == 3` — so
  **the defect arrives as an addition and a list refuses additions**. A name-shape rule over the
  four content records, allowing a word between qualifier and noun so `lastKnownSite` is caught and
  not only `originSite`. The same shape scanned across `src/main/java`, catching the field arriving
  where no list enumerates it — an index inside a saved-data type, say. And **the fold it replaces
  is exercised**: two displacements reconstructed through `historyOf` while the slot says only where
  the book is now.
- **The `composedAt` allowance is anchored rather than merely written down.** The test asserts
  `WrittenContent` still carries the field it is careful about, so renaming or dropping it makes the
  guard knowingly stale instead of quietly permissive.
- Mutation-checked in both directions: a `Map<ArtifactId, SiteId> originSite` injected into
  `ArtifactLedgerData` made the scan fail, reverted clean; and an unshipped private record carrying
  `originSite`/`previousLocation` is the component rule's positive control.
- `source` was **dropped from the qualifier vocabulary deliberately** — `[a-z_]*source` matches
  `resourceLocation`, and `cameFrom`/`departed` cover the phrasing without it. A guard that cries
  wolf is worse than a slightly narrower one, because the response to a noisy guard is to stop
  reading it.
- **`SiteShelf.volumes` takes a year.** A point-in-time fold over compositions and copy events,
  both of which already carry one — **nothing new is stored**, and the mint asks with the work's own
  composition year. `RegionScratch`'s method reference still binds; only its comment changed, to say
  *when* rather than *as of*.
- **`Displacement(artifact, from, to, year)`** — both ends, because a trail needs both and because
  it is what makes a re-commit recognisable. **No `cause` or `taker` column shipped empty for
  looting**, which is the held-not-stubbed discipline applied where it is most tempting to break.
- `ArtifactLedger.displace` rewrites the slot and stamps the row **in one call, so no caller can do
  one half**. Re-installing a move already made is a no-op recognised by the destination; an object
  at neither named end is refused rather than overwritten. `historyOf(id)` is the provenance query
  D6 exists to protect.
- The log lives in `ArtifactLedgerData` **beside the records rather than in its own saved-data
  type** — two types would let a crash between two writes leave a book somewhere with no account of
  how it got there. `dataVersion` 3, v2 read back with an empty history, with a load test.
- `/dwarfcraft ledger` prints locatable objects and how many times anything has moved.
- **The mint's carried fallback**, and the shelf question it asks: *does this place keep books at
  all*, answered off what the place has actually kept — `volumes(composedAt) > 1`, since composing
  already put the work itself there. **No building identity, no site record, no new stored field**,
  reusing the fold `SiteLibrary.volumes` already takes. `SiteShelf` is the one-question seam;
  `Library.volumes` is a `default` derived from holdings, so no implementation can answer a
  different number than its own contents.
- `aRealPassStampsBothOrigins` runs a real scratch buffer — two sites written at twice, one once —
  and asserts the third work is carried by the figure who wrote it. **It fails if the fallback is
  removed**, which is what separates it from a test that merely exercises the happy path.
- Two `CompositionStageTest` cases replacing the two cap tests — an author writing a fourth work
  across four centuries, and the scribe list equalling the living including authors who have
  already written. **The second runs to year 60 rather than 400**, because the founding cast is
  dead by 400 and an empty list would have passed vacuously. Same class as 0.7.0's drain
  assertions: a test asserting the fixture's luck rather than the code.

### Changed

- `ScribeListProducer` admits `book.living()` unconditionally. No branch, no `Deeds` import.
- `ArtifactLedgerData` at `DATA_VERSION = 2`, `writing(2).alsoReading(1)`. **The v1 reader is
  frozen and kept permanently**, not retired once dev worlds turn over — that is what §S6.5 costs
  and the cost is the point.
- `WorldgenProxyMint` stamps `AtSite(work.composedAt())`, read off the work, so a re-run of the
  pass stamps the same location for the same reason it mints the same id.
- **Holdings folds over the slots — one structure, not two.** Composed-here counts a work only
  while nothing tracks the object; once it has a proxy it is counted from its slot and from nowhere
  else. Anything whose slot names a place counts there, written there or not, so **a book carried
  in and put down is on that shelf**. Copy events are untouched: a copy is a different object and
  stays where it was made.
- `Originals`, a two-question seam (`at(site)`, `isLocatable(work)`) keeping `work` independent of
  `artifact`, both answered by reading `ArtifactRecord.where` and nothing else — so the halves
  cannot disagree with each other either. **`SiteLibrary` has no constructor that omits it**, so a
  shelf ignoring the slots cannot be built, and `SiteBooks` passes the ledger's own view so what a
  chest may roll and what lies in the room read one slot.
- `ShelfFollowsTheSlotTest` asserts unrepresentability **by exhaustion rather than by example**:
  three sealed kinds across two sites is every location a book can occupy, each asserted against
  every shelf, with a `Kind.values().length == 3` guard so a fourth state has to come here and be
  enumerated. It lives in `sim.artifact` because `ArtifactLedgerData.put` is package-private — a
  shelf assembled anywhere else cannot state a location at all.
- **`originalsFrom(SiteId, ContentLedger)` became `originalsAt(SiteId)`**, selecting on the
  location slot rather than resolving each proxy's work to compare `composedAt`. **The
  `ContentLedger` parameter disappeared** — placement no longer needs the content ledger at all,
  which is the clearest possible evidence it had been reading the wrong record. Renamed as well as
  rewritten: *from* is a provenance word, and leaving it would re-seed the confusion.
- `SiteBooks.available` now deducts the shelf copy only for an original actually in the room. **A
  real behaviour change:** a work written here whose original walked off no longer suppresses a
  chest draw of its ordinary copies. The one-locatable-object-one-place invariant holds more
  tightly than before rather than less.
- **No ledger-level mover ships.** A transition that moves a work without minting an event is
  D4/D5's to add *alongside* its event, so the two cannot come apart.
- Doc comments in `WorkListKeys.SCRIBE`, `Library.compose`, `Judge`, `LiveComposition`,
  `AnnualCycle`, `PerSiteStage` and `CompositionStage` corrected in place — each now names the
  eligibility gate as what bounds production. Seven files asserting a rule that had been deleted
  is the stale-comment class again, and the one about *another* file's behaviour goes stale with
  no signal.

### Removed

- **`MAX_WORKS_PER_AUTHOR` and the gate reading it.** Nothing else read the constant.
- `DeedCounts.count` **kept, with reason**: `CompositionStage` reads the same tally as `practice`,
  and `NotabilityFilter`, `FigureCodecs` and `FigureCommand` all call it. A query that survives
  because it has callers is different from one that survives because nobody checked, and the
  difference is recorded rather than assumed.

### Notes

- **The cap was a misreading, not a divergence.** DF's gate counts *artifacts the figure is
  carrying* — a vector of held artifacts of any kind, not a book list. Three carried heirlooms
  block composition as hard as three carried books; a scholar who shelves everything they write is
  never blocked; and the vector drains on deposit or death. It throttles itinerant hoarders and
  nothing else. `MAX_WORKS_PER_AUTHOR = 3` was recorded in 0.8.0 as matching DF exactly. **It
  matched nothing.**
- Deleted rather than re-tuned. **A constant that bounds the wrong quantity is worse than none**,
  because it reads as a solved problem — the same argument as `MANUSCRIPT` surviving two versions
  behind a named constant.
- **Removing it does not change the over-production estimate, it makes it visible.** §2.4 already
  records generation admitting everyone alive against DF's nine professions at one year in ten.
  The cap was never holding that down; C5f is.
- **`Judge.PRACTICE_SHIFT = 8` was sized against a maximum practice of two.** Uncapped, quality
  saturates `MAX_QUALITY` after roughly thirteen works. Documented at the constant rather than
  changed — it is a §2.6 curve question, and **re-tuning it here would be the bound returning by
  another door.** Flagged as out of D1's scope rather than fixed quietly.
- **The v1 migration stamps `Nowhere`, and the alternative was ruled out on design rather than
  cost.** Threading `composedAt` from the ContentLedger into the ArtifactLedger's v1 reader is a
  cross-ledger reconciliation at load time, and §2.1 forbids repair passes categorically — doing it
  once establishes the pattern for every later bump. Extending v1 in place was also declined:
  B1b's outright-replacement precedent does not apply, because generation-time proxy minting works
  and dev saves therefore hold real records rather than an empty header.
- **Two document conflicts were caught by asking rather than picking.** §2.4's sketch showed
  `AtSite(site, structure, scattered)` while the task list held both extra fields as unshippable.
  Site alone ships: nothing can allocate or resolve a `BuildingId`, and minting an `IdKind` now
  would guess at a scheme the realisation work decides. Corrected in both files, with an *Open* row
  recording that structure-level whereabouts is **staged, not dropped** — the migration is one
  component on a sealed record.
- **The carried case is ordinary, which is what makes D5 possible.** It is every first work of
  every quiet place; a site becomes shelf-capable once copying puts a second book there. A fallback
  that never fired would leave displacement with nothing to displace.
- **The shelf rule is keyed on the wrong axis and that is accepted, not unnoticed.** DF asks
  whether the site *has a library building* — structural, decided when the site was built. Ours
  asks whether books have accumulated. A large town's first author carries their work off exactly
  as a hamlet's does, because nothing yet distinguishes them. It produces the right kind of
  variation on the wrong signal, and the real rule arrives with buildings and site types. Recorded
  because a working proxy reads as a settled decision and survives.
- **Two structures now answer "what is at this site", and they disagree.** `volumes` counts the
  work just composed even when that work is then stamped `Carried`, so every site's count is
  already inflated by one. D5 compounds it: a death that moves a work out of a site leaves the
  count untouched. CC caught the same defect in `originalsFrom` selecting by `composedAt` rather
  than `where()` and correctly declined to fold it into D4 — **it is one class with two instances**,
  and both are now tasked (D4b, D4c) ahead of D7, which would otherwise build a persisted holdings
  set on top of the disagreement.
- **D6's first wording was too broad and is corrected.** It forbade storing "where it came from",
  which would have outlawed `composedAt` — authorship metadata that page one displays and §2.6
  weighs proximity by. What the guard forbids is a record of where the *object has been*.
- **The founding carries nothing, and the cause is a time, not a record.** 713 proxied works
  across 14 civilized regions, zero carried. `freeze` hands the mint a shelf folded over the pass's
  *final* holdings, so every settlement that ever wrote anything already keeps books by the time the
  question is asked — **whether a book was carried depends on what its village wrote two centuries
  later.** D4b was the same defect against the wrong record; this is it against the wrong moment.
- **Three DF constants have now been re-picked without argument in two tasks** — `CAPACITY = 32`
  against 100, a splitmix slot function against `id % capacity`, and `ATTEMPTS = 8` against 10.
  None is a defect and each is small; **together they are a pattern**, and the standing rule is
  retroactive, so all three are provisional. The rule to state once rather than three times:
  **where DF has a number, take DF's number unless the divergence carries an argument.** A
  re-picked constant is the cheapest kind of drift to introduce and the hardest to notice, because
  nothing fails.
- **The pool persists into a log that does not, and the cursor makes that worse than it looks.**
  Pooled ids can outlive their rows, which the retries handle — but the *cursor* persists too, so
  after a reload an author's pool holds dangling ids and a cursor asserting those events were
  already read. If the log later gains writers without gaining persistence in the same change,
  every reload leaves authors with unresolvable subjects **and no way to re-acquire them**, which is
  strictly worse than an empty pool. **A cache that outlives its source is a lifetime inversion**,
  and it is the only one in the project. Recorded rather than fixed, because the fix belongs to
  whatever writes the log.
- **§2.4 carried two contradictory pick rules and the older one is in the tree.** Its narrative
  paragraph said the log is *scored by importance, and the winner harvested* — the pre-cache
  reading — while the cache section added later says importance governs retention. DF does the
  second: importance decides what the pool keeps, and the pick is a **uniform draw with retries**.
  The doc is corrected and D9b wires it. **This is a correction toward DF, not a regression** —
  scoring the pick by importance has every scholar of a generation writing about the same war,
  because one event outranks everything for all of them.
- **`CAPACITY = 32` where DF holds 100, with no argument attached.** The standing rule is DF as-is
  unless the mechanic cannot translate, and it applies retroactively, so this is provisional until
  someone states why. There may be a real one — figures are already 43% of the world file (1i) and
  a per-author array is exactly that cost — but **save size is an argument to make, not to assume**,
  and the number materially sets how repetitive an author is.
- **The slot function is a splitmix64 mix where DF takes `id % capacity`.** Same class: a
  divergence without an argument. Modulo over sequential ids distributes perfectly evenly, so the
  mix is not obviously better and is not what DF does.
- **The cache is built and unwired**, which is the fifth mechanism in this series that is correct
  and inert. Deferring the wiring was right — drawing from the pool changes which event wins and
  spends randomness where the engine currently spends none, which is its own change and not part of
  landing a store.
- **`DESIRED_COPIES` survives with no reader, and the guard is what makes that legitimate.** 0.8.0
  named the pattern — *a named constant reads as resolved and will survive if not tracked* — and
  then marked two placeholders rather than tracking them. Here the constant is kept for the live
  census that will read it, and a structural test pins it to one code line, so it cannot be quietly
  re-consulted. **First time in this file that marking has been replaced by tracking**, and the
  right resolution for every remaining placeholder.
- **Replacing the old assertion beat deleting it, and the instruction to delete was wrong.**
  `noPlaceEverHoldsMoreThanTheCopiesItWants` was falsified by the change, and 0.8.0's precedent is
  that such an assertion loses its point rather than being widened. But
  `nothingStopsAPlaceAtACountOfCopies` is not a weakened version of it — it is the **negation**,
  asserting some shelf passes the number the refusal used to stop at, so it fails if the rule comes
  back. A design change that falsifies an assertion sometimes hands you a better one pointing the
  other way.
- The prediction held exactly: all six settlements still 99 of 99, **set saturation unchanged**,
  because removing the refusal grows volumes and not titles. Recorded because a prediction stated
  before a measurement and confirmed by it is worth as much as a surprise.
- The marker labels read C1b and C4c in this report and the `C1g` does not recur. Treating that as
  settled rather than asking again.
- **The budget moved the number D2 flagged and not the one D8 asked for.** Copy events 2,134
  against 1,345 at the same seed and dials, +59% — copies per work from 0.533 to roughly 0.845, so
  the capacity limit D2 identified is genuinely relieved. **Collections did not diverge**: max 40,
  p90 29, median 22, none empty, across 115 places.
- **And the reason is not the budget.** Two things flatten it upstream. `wanted()` still refuses a
  draw once a site holds `DESIRED_COPIES` of a work, so every place saturates on everything its
  region ever wrote — six settlements, four centuries, all ending 99 of 99. And **a founding gives a
  region one site**, so nothing travels and a collection is simply what that region composed.
- **Only the first of those is ours to fix now, and switching the budget to volumes is declined.**
  §2.4 says the generation clock consults no desired count — that census belongs to the live clock —
  so removing the gate is correct on its own terms and is D8b. But it will not produce divergence
  either: places would make more physical copies of works they already hold, growing volumes while
  the set stays saturated. **DF's budget is over the deduped set**, and its divergence comes from
  acquiring titles *from other sites* — a per-civ pass across a site network. Ours has no network.
  Re-pointing the budget at volumes would make the test green by measuring a different quantity,
  which is the widened-guard failure this file names three times.
- **So the red test's closer is cross-site copying, not the desired-count removal**, and its
  message should say so. This is the third mechanism in the D series that is correct and inert —
  displacement, the shelf signal, now the copy budget — **and all three block on the same work**:
  sites that interact, populations that support more than one settlement per region, and figures
  who travel. That is one entry, and it is now the ceiling on this whole section rather than one
  item in it.
- **Per-site copy counts left the shelf and went back to the log.** A tally beside a set is the
  second answer D4c exists to prevent, so `copies(work, site)` folds the composition and copy logs
  directly. It costs O(events) where it was O(1), once per site-year at worldgen over a few hundred
  events — **and D8 removes the call entirely**, so an index would be a cache added for one task's
  duration. Declined on that basis, with the condition stated: if D8 slips, this comes back.
- **The global derived shelf keeps its counts, and that is not an exception to the set rule.** The
  set governs *membership* — does this place hold this work — which is what the ledger, the fame
  query and D8's budget all ask. Multiplicity is a different question, answered from the copy log,
  and `SiteBooks` weights a ruin's chest draw by it deliberately: a work with three copies on a
  shelf is three times as likely to turn up. Both are folds over one source, so there is no second
  structure and nothing can disagree. Converting it would delete designed behaviour to satisfy a
  rule that was never about it.
- **A guard asserting an absence has to assert the presence of what replaced it**, or it passes
  in the world where nothing works. D6 would have been green on a tree that had deleted the trail
  entirely — nothing stores provenance is trivially true when nothing answers provenance either.
  Exercising `historyOf` inside the same test is what makes the absence mean *replaced* rather than
  *missing*. **New working practice**, and the sharpest thing to come out of this task.
- **The guard's boundary, stated rather than left implied.** It catches provenance by record
  membership and by name shape. What it cannot catch is a provenance field with an innocuous name
  in a class no component list enumerates — no scan reads intent. That residual is the price of a
  guard with no false positives, and it is smaller than the alternative.
- **The known-red set is three, but its labels disagree with this file.** 0.8.0's marker table names
  C1b, C1c and C4c; two reports since have written C1b/C1g/C4c for the same three tests. Either the
  markers in the tree drifted from the table or the reports are misreading them, and **a marker
  whose name nobody can resolve is a red test that stops closing anything**. One line of
  confirmation, not a chase. Recorded here because calling it a mislabel after one occurrence was
  premature and it recurred.
- **D4d measured before deciding, and the structural failure did not happen.** Both sides are
  non-zero across 16 regions: the fold bootstraps rather than deadlocking, and
  `aFoundingProducesAWorkSomebodyDiedHolding` went green with no assertion touched.
- **But carried is exactly one book per writing site, always its first, in every region.** The gate
  is monotonic — once a place holds two volumes it never falls back — so *carried* cannot mean
  anything except *the first manuscript this place ever produced*. Three centuries of history give a
  site precisely one book that can travel. **Composition-year timing was necessary and is not
  sufficient**: a signal derived from holdings can only open the carried branch once, before there
  are any holdings.
- **The signal change is held, not deferred vaguely, and the trigger is named.** Not population,
  whose own *Open* row records it measured at 0.067 against a 0.5–19.2 band with a site's founding
  headcount as its permanent ceiling — a threshold on that would be doing all the work against
  numbers the site-population entry is expected to move. Not site type, which is the real answer and
  its own pass. **Held until site realisation and population land**, which is already one piece of
  work unblocking two systems and now three. Tuning against a denominator about to grow is 0.7.0's
  conditional-rate finding.
- **A guard asserts the thin shape rather than tolerating it**: carried works equal the number of
  writing sites, naming what closes it. *Thin* reads as working and survives, which is what
  `MANUSCRIPT` did for two versions — and by this project's own third-occurrence rule, **a guard
  holding only under a premise narrower than its name must assert the premise.** It fails the day
  the signal improves, which is the point.
- **And the obvious fix may invert the failure rather than close it.** The rule is self-referential:
  shelf-capability is derived from holdings, and holdings are what shelving produces. Asked as of
  the composition year, a site's first work carries, so it counts nowhere, so the second work also
  carries — and the site may never accumulate anything to become shelf-capable with. It could go
  from every work shelved to every work carried, which is equally wrong and harder to notice.
  **D4d measures before it builds.**
- **The wrong-axis note from D4 has now produced a concrete failure**, which is what it was recorded
  for. DF asks whether a site *has a library building* — structural, decided at construction, and
  independent of what the site owns. Every inventory-derived proxy has this self-reference; the real
  fix is a signal that is not downstream of the thing it gates.
- **Displacement cannot move a book yet, and will not until NPCs travel.** Home is fixed for life
  and composition draws its authors from where they live, so where a figure dies is where they
  wrote. The layer is complete, tested per case, and **inert** — the same shape as the belief layer
  having no producer, and recorded as such rather than counted as working.
- **The scattered-bit cost is now real and stays unpaid.** A work displaced to the shelf-less
  village that handed it over reads as shelved. Written down, not closed by adding the field.
- **The mint's `volumes(composedAt) > 1` survived D4c unchanged, and the reason is ordering.** At
  mint time the work has no proxy, so it is still counted at its birthplace; the count stops being
  a lie the instant the slot is stamped. The inflation flagged in D4 exists only inside the mint
  call and resolves within it — **the rule was right and the concern was about a window, not a
  state.**
- The region side of the shelf seam has no slots to read, since proxies are minted at buffer
  freeze, so both sides answer the same before a commit and **any divergence after one is exactly
  the books something moved.** An invariant stated rather than assumed, which is what keeps the
  seam's claim honest.
- **A fix that removes a dependency is evidence about the defect, not just about the fix.**
  `originalsAt` needing no content ledger says the old signature was reading a record it had no
  business reading. Worth watching for generally — a parameter that disappears under a correction
  was usually the correction's subject.
- D4b's tests **assert over the carriers, not the count**, with a shelved work alongside the
  carried one so they cannot pass on an empty list. That is the project's own finding applied
  before it bit: a defect that changes pairings without changing counts hides from every counting
  test.
- **Four pre-existing suite failures, none from this work:** two census markers in
  `FormCandidatesTest` and `ValueAgendaTest` that 0.8.0 cut deliberately, and
  `TombstoneLedgerScaleTest`, still the wall-clock benchmark asserting a complexity class. That
  last one has now recurred across three versions and remains worth converting to an operation
  count.

### Research

Sixteen questions against the binary, closing Entry 2d. **Five findings already on file were
wrong**, two of them load-bearing, and Entry 2d itself needs rewriting rather than annotating —
it is wrong about the random library, about where a book's home comes from, and about site entry
creating no items.

- **Every composed work is an artifact.** The mint is straight-line — compose content, mint item,
  mint artifact record, with no test between them. No fame threshold, no quality gate. The
  "famous books only" proxy reading is dead, and the belief layer attaches to every work.
- **Both clocks mint a proxy.** DF's live composition path mints an artifact record exactly as
  generation does. The worldgen/live asymmetry §2.7 called "DF's own, adopted" **does not exist**;
  our restraint on player works is a divergence and now carries its own argument.
- **A book's home is stamped at composition** — site plus structure-local, or the author
  themselves when there is no eligible building. Two exclusive states. Realisation resolves the
  recorded id and only falls back to a random library when it cannot, so Entry 2d's "random
  library" was the fallback arm, not the rule.
- **The home is rewritten, thirteen writers, and the mint is not privileged.** The headline
  writers are the two figure-death handlers — worldgen and live. **Displacement is DF-native**: a
  scholar who dies carrying their work leaves it where they fell, with a dated event recording it.
  No theft system required.
- **There is no stored provenance.** One mutable location slot; once a holder dies the
  commissioning library is unrecoverable from the object. The trail is in events or nowhere.
- **Realisation runs every visit** under a seed drawn once at founding, wiping coordinates
  unconditionally first. Deterministic but disposable — and the earlier "unseeded RNG" claim was
  wrong.
- **Library holdings are a deduplicated set of original work ids**, written in generation, and the
  copy budget is `min(20, size/3 + 1)` on the *destination* — self-reinforcing, so a great library
  becomes great with no special case. `desired_copies` is fortress-only and drives a separate
  order loop with no live drive at all: stateless desire, periodic census, orders released by
  revalidation rather than cancellation.
- **Composition keeps running after worldgen.** What stops is the eligibility rule, not the
  composer. Live paths use entirely different gates — and **no bound was found above the live
  roll**, which is the one place this section has nothing to adopt.
- **The affiliation gate is a self-filter** and cannot rank figures. It never selects the player
  for somebody else's book; the only route is co-participation. The three relatedness tests are
  real and live in separate vtable slots, so §2.4 stands — but the site test count is 1, not 2.
  **Relatedness includes being mentioned**: a narrative payload naming a figure counts as a link.
- **The subject pool is a persistent per-author cache**, not a per-composition scan, and
  **nothing is ever retired from it**. Composing is itself a related event, so an author's back
  catalogue becomes eligible subject matter.
- **No edition, revision or supersedes channel exists**, by three censuses; `refs` is write-once
  across 35 call sites. DF also does not dedupe, so three works on one battle by one figure are
  ordinary. **Editions are the default DF already produces**, unlabelled.
- **No date on the content record at all.** Dates are event-borne, and the two dating events have
  opposite lifetimes — the authorship event is keyed to a person and prunes with them, the
  artifact events are keyed to an object and never do. The rule taken: **timestamp the record
  whose lifetime you control, not the event tied to a mortal.**
- **Carrier and record share a lifetime**, destroyed together by a symmetric destructor pair —
  the one place DF reference-cleans. Everything else dangles and consumers drop the clause on a
  failed lookup. Contents never cascade: burn a book, keep the work.
- **DF cannot represent transmission drift.** Copying reproduces a record and never derives a new
  text; the rumour layer has no distortion either. Wrongness enters at composition, not in transit.

**Three tooling defects produced confident false negatives** and are worth more than any single
finding: a caller census matching only `e8` and missing nine `e9` tail-jumps (second occurrence —
the ponder dispatcher was the first); a world root resting on an inference corrected downstream
and never retracted upward; and a rip-ref tool printing forty hits while reporting the full count.
**A census is only as exhaustive as its tool's output is complete**, and that has to be checked
rather than assumed. Any earlier finding claiming an exhaustive census on a high-ref target
carries the same risk.

---

### Measured

`FoundingLiteratureCensusTest`, the literature counterpart to `FoundingCensusTest`, env-gated the
same way and run over every civilized region at small/normal/200y with the shipped forms and text
sets.

**The recorded 1,295 works / 1,126 copy events were not a usable baseline** — a 130-region server
world at an unstated seed, its 2,600 figures being the count *after* the notability cut. So the
capped `ScribeListProducer` was restored from `81ed2b4` for one run and the tree put back
afterwards, verified by `AuthorshipIsNotCappedTest` passing.

| | With the cap | Without |
| --- | --- | --- |
| Works | 2,332 | 2,525 (+8.3%) |
| Copy events | 1,303 | 1,345 (+3.2%) |
| Authors | 1,511 of 4,770 (31.7%) | 1,508 of 4,771 (31.6%) |
| Works per author | 1.54 | 1.67 |
| Most by one author | 3 | 8 |
| p99 / p90 / median | 3 / 3 / 1 | 6 / 3 / 1 |

- **The tail is a career, not a flood.** The largest back catalogue in the world is eight works
  over two centuries. 110 authors (7.3%) sit above the old ceiling, holding 188 works — 7.4% of
  the corpus. **The cap was suppressing eight per cent of a literature and binding on 245
  authors**, and the prediction that deleting it would move production a lot was wrong.
- **The order of magnitude is at the gate, and the census states it in one number: 31.6% of every
  figure the world ever had wrote a book.** DF admits nine scholarly professions at one year in
  ten. That share, not the total, is what C5f should be judged by — and it is now measured rather
  than estimated.
- **Copies per work *fell*** — 0.559 to 0.533 — so copying is capacity-limited rather than
  demand-limited, and more works did not produce proportionally more copies. That is a live
  signal for D7/D8: the destination-holdings budget is the thing that would change it, and this
  is the number to re-read afterwards.
- **Two foundings, not one founding twice.** Scribe-list membership changes how the composition
  stage draws, so the streams diverge and the populations differ by one figure. A comparison of
  worlds at one seed, not a controlled A/B — recorded rather than glossed, and the same class as
  0.7.0's finding that a defect changing pairings without changing counts hides from every
  counting test.
- **The denominator moved too.** 4,770 figures here against the 1,295-works line's 2,600, which
  was post-cut. Any future citation of that line should say what it measured or it will be read
  as comparable.

---

## [Unreleased] — Races: entity models for dwarf, elf and goblin

Three custom races modelled, textured and rendering in game, summonable by command.
**Built, build green, server boots clean with all three types registered.** The
roster question that gated them is closed against DF's raws. No spawning, no
worldgen hookup, no sim state on the entities.

### Scope

**The entry arrived as "make the models" and the first third of it was finding out
what a model is.** Vanilla's entity renderer is narrower than the tool that makes
entity models, and three separate attempts died on that gap before it was named.
The geometry was never the hard part; eight boxes took an afternoon. What cost the
time was per-face UV, and then the texture, and then a mixin crash that had nothing
to do with either.

*Shipping:* dwarf, elf and goblin — model, texture, entity class, renderer and
registration each. Cutout rendering where a texture window is load-bearing. The
`SmithingMenuMixin` fix that was blocking every client run.

*Held, and not to be re-litigated by a later pass:* human and kobold, the two
unbuilt humanoids. Female textures. The greyscale overlay system. Per-race
geometry as a loadable resource.

**Kobold is held, not demoted.** It came up as "not a civilizational species, more
of a mob." The raws say otherwise — `SKULKING` is one of the six shipped entities
and founds cave sites, same tier as goblins. Held for scope, and the entity table
is what it is.

### Added

- **The race roster, taken from DF rather than invented.** Six entities in
  `entity_default.txt`, resolving to fourteen creature ids: dwarf, human, elf,
  goblin and kobold, plus nine animal peoples under `SUBTERRANEAN_ANIMAL_PEOPLES`.
  The question was posed as "any other sentient fantasy characters you can think
  of" and answered by census instead. There is no untranslatability argument
  available for a fifteenth race, so there isn't one.
- **DwarfModel / DwarfEntity / DwarfRenderer.** Six boxes, 24 units, 1.5 blocks.
  Head 8×8×8, body 10×10×6, arms 4×11×4, legs 4×6×4. Head kept full-size while
  the limbs shrink — that ratio is the dwarf read, and an even scale-down gives a
  child.
- **ElfModel / ElfEntity / ElfRenderer.** Nine cubes, 34.5 units, 2.15 blocks.
  Head 7×8×7 inside a 8×9×8 hair shell with a 0.5 margin on every face, so the
  face is visible only through alpha. Ears half-buried in the hair deliberately.
- **GoblinModel / GoblinEntity / GoblinRenderer.** Eight cubes, 20 units, 1.25
  blocks. Ears are one 20-wide, 1-deep plate passing through the skull, with the
  point shape cut by alpha rather than by geometry.
- **Cutout rendering on the elf and goblin.** `RenderTypes.entityCutout` — the
  alpha-tested no-cull type. Two renames in 26.2 invert the old meaning: what was
  `entityCutoutNoCull` is now plain `entityCutout`, and the culling variant is
  `entityCutoutCull`. Passed explicitly rather than inherited, because the face
  showing through depends on it and a silent default is a bad thing to depend on.

### Fixed

- **`SmithingMenuMixin` crashed every client and server run at bootstrap.**
  `@Shadow` on `inputSlots`, which is declared on `ItemCombinerMenu` and inherited
  by `SmithingMenu`. `@Shadow` resolves fields against the target class alone and
  does not walk the superclass chain the way method resolution does. The old
  comment had the class shape exactly right and assumed the shadow would follow
  inheritance. Replaced with an `@Accessor` on the declaring class, matching the
  existing `SavedDataStorageAccessor` pattern.
  - `SmithingMenu` is class-loaded during registry bootstrap, so this fired before
    anything else and masked whatever was behind it.
  - The other five mixins were audited for the same failure mode. All clean —
    `SmithingMenuMixin` was the only one shadowing a field it didn't own.
  - **`./gradlew build` was green throughout.** Mixins apply at class-load, not at
    compile, so a broken mixin is invisible to the build.

### Notes

- **Goblin height is a provisional divergence.** 20 units makes them the smallest
  of the three, below the dwarf's 24. DF goblins are roughly human-sized and
  Minecraft renders a human-sized goblin perfectly well, so there is no
  untranslatability argument and this does not get to be settled. Held on how the
  race reads standing beside a dwarf.
- **Sex is data, not geometry.** Every civilized race in DF declares `FEMALE` and
  `MALE` castes over one identical `[BODY:]` string. There is no geometric
  dimorphism in the raws, so sex is a texture variant. The three races carry sex
  from the sim and render a single texture each; female variants are held. The
  birth gate already checks opposite sex and does not consult the renderer.
- **Dwarf women have beards**, and under the adopt rule the beard is a dwarf trait
  rather than a male one. Recorded now so the female texture pass doesn't quietly
  drop it.
- **The greyscale overlay system is held until the trait table has content.** Hair
  and beard on flat greyscale layers tinted at runtime is the design, and a tint
  is a multiply, so a hue in the source contaminates every result. But the trait
  table ships empty for every race — nothing produces a hair colour to tint by,
  and a field nothing reads does not get added. The raws hold
  `[BP_APPEARANCE_MODIFIER:]` ranges and tissue colour modifiers; that read is
  what turns the overlay from decoration into gene expression, and it should
  happen before the textures multiply.
- **Model classes are duplicated per race on purpose.** `setupAnim` is currently
  byte-identical across three files and will be across five. Collapsing them into
  one geometry-driven model was costed and declined: entity behaviour is where the
  races actually diverge — professions, flee versus fight — and branches inside a
  shared class are worse than separate classes. The duplication is a known cost,
  not an oversight.
- **The race registry cannot source model geometry.** `RaceLoader` is registered on
  `PackType.SERVER_DATA`; `EntityModelSet` bakes every registered `LayerDefinition`
  at client resource reload, which happens at the title screen with no world and
  therefore no datapack loaded. The data is not present when the bake runs. This
  was proposed on the grounds that the registry already holds per-race data, which
  was true and irrelevant — the reasoning skipped which side of the pipeline it
  lives on.
- **Models are keyed to race, and per-race geometry differs.** Elf lean and tall,
  dwarf squat, goblin small. The earlier note that the five humanoids could share
  one rig came from their DF `[BODY:]` strings being byte-identical, which is true
  and is not a reason to give them the same proportions.

### Research

- **Speech and learning census, DF vanilla creature raws.** 40 creature files, 967
  `[CREATURE:]` blocks, 317 carrying speech or learning tokens. 14 named by an
  entity, 303 not. **285 of the 317 acquire the capability through
  `[APPLY_CREATURE_VARIATION:]` and never write the token literally** — a grep for
  `CAN_SPEAK` returns 15 hits and misses the entire animal-person population,
  including four of the fourteen entity-named creatures.
  - 28 use `ANIMAL_PERSON_LEGLESS` rather than `ANIMAL_PERSON`. A census keyed on
    the `ANIMAL_PERSON` string alone misses all 28.
  - 16 creature ids contain a literal space, and `entity_default.txt` writes the
    same space. `RODENT MAN` is the sharp case: it is entity-named, so a
    normaliser touching one side and not the other would silently unhook a
    founding race.
  - `KOBOLD` is `[CAN_LEARN]` plus `[UTTERANCES]`, with no `[CAN_SPEAK]` — the
    only `[UTTERANCES]` in the vanilla creature raws. Kobolds learn and do not
    speak.
- **`ANT_MAN` has four castes: WORKER, SOLDIER, DRONE, QUEEN**, and one carries
  `2WINGS` in its body string. Every other creature in the entity-named set has
  exactly two castes, and they are FEMALE and MALE. The birth gate's opposite-sex
  condition was written when caste and sex were the same thing everywhere; ant men
  are the shipped counterexample. Not yet a divergence question, recorded so it
  isn't discovered inside the animal-people pass.
- **Vanilla Java cannot express per-face UV or per-cube rotation.** `CubeDefinition`
  holds one `texCoord` pair from which all six faces are unwrapped in a fixed
  cross layout; there is no field for a per-face rectangle. Rotation lives on
  `PartPose`, per `ModelPart`, never on a cuboid. Rotation is workable by
  promoting each rotated cube to its own child part; per-face UV is not workable
  at all.
- **Blockbench mirrors X on export.** A cube the tool names `right_leg` lands at MC
  `+x`, which is the model's left. Because the limb pairs are symmetric about
  `x=0`, the *set* of positions maps onto itself, so the geometry table looks
  unmirrored while the two cubes have traded slots. This was mistaken for a UV
  swap bug and was not one.
- **GeckoLib evaluated and rejected.** It reads Bedrock geometry and animation JSON
  directly, which is exactly the two blockers above, and ships for Fabric and
  NeoForge so the port option survives. Rejected on the hard runtime dependency
  and the version coupling — it breaks on Minecraft updates until its maintainer
  ships, and 26.2 support was never confirmed.

### Measured

- **0 of 38 textured cubes in the imported dwarf were box-UV compatible.** The
  question was whether a per-face-UV model might happen to coincide with a box
  unwrap and be transcribable anyway. It does not: the faces are scatter-packed,
  with one cube's north face at `[29,26]` and its east at `[32,0]`. There is no
  lucky path, and the answer came from checking every face rather than from
  reasoning about the format.
- **Elf hair front-face UV window: 33 of 72 pixels at alpha 0.** Goblin ear plate:
  12 of 80 on each of the front and back faces, tapering at the outer tips. Both
  decoded from the PNG rather than taken from the description of what was painted.
- **Two arm-texture regions differed by 4 pixels of 240, two leg regions by 2 of
  160.** Small enough that a mirrored-UV error would not have been visible by eye,
  which is why the question was settled from the export rather than by looking at
  the model.

---

## [Unreleased] — Names: adjective slots and ordering

Entry 5b, deepening Entry 5 (0.1.0), plus one folded rule from Entry 5d. **Built,
and the naming and lexicon suites are green.** Seven research questions closed against
the binary, one survey against the tree, ten tasks built and merged.

### Scope

**The entry arrived as "add an ordering swap" and is not that.** Adjectives cannot be
added without deciding which name types get them, and the answer is a 55-row
partition; two slots inside one glue group cannot both be filled without a renderer
that understands groups; and the draw cannot be written without deciding which word
table it reads. All three were forced by research, none is scope creep, and the task
list is sized for it.

*Shipping:* the two adjective slots and the 1% gate on the second, the `ADJ_DIST`
ordering key with load-time validation and the swap, slot 4 (same gate constant, same
glue group, and the `-` rule is untestable without it), the English and native render
glue, the per-name-type grammar table reduced to the objects this project has, and
Entry 5d's rule about which table each slot draws from.

*Out, and not to be re-litigated by the implementing pass:* the rest of Entry 5d
(shape constants beyond the pool rule, alignment palettes, merchant and guild cases);
per-render epithet variation, which lands on the rumour work; a general
modifier-ordering utility, which R5 falsified; and the given name.

**The given name is filed, not folded.** The argument for folding got stronger — the
full form needs a head noun from the same word pool, so this entry authors that
eligibility data across the lexicon regardless, and a given name is then one more draw
and one render rule. The argument against held: it changes what **every person in the
game is called**, which is a product decision and should not arrive as a rider on an
entry about adjective ordering. Whichever entry takes it finds its expensive
prerequisite already built.

### Added

- **N1 — the reachability guard, written before the field it guards.**
  `AdjectiveOrderingIsPrivateTest` scans `src/main/java` and fails if the
  adjective-ordering value is named anywhere but two paths: `sim.name`, the one reader,
  and `LexiconEntry`, the one declaration. **Declaring is not reading** — §6.1 puts the
  value on the concept, so the record holds it and §6.2's pairing check, and the rest of
  `sim.lexicon` gets no exemption from sharing a package with it.
  - The pattern matches a **family** of spellings case-insensitively, deliberately wider
    than whichever the field lands with, because the failure being guarded is a second
    reader added in good faith and named after the *idea* rather than after this test.
  - Comments and string literals are stripped through the existing `SourceScan.code`
    harness, so §7.1's own prose about why there is no second reader does not read as
    one.
  - **Mutation-checked twice, and positively controlled.** A synthetic file covering four
    plausible shapes of a second read — field, accessor, DF's raws token, and a sort
    laundering it through a comparator — plus a real mutation dropped into
    `TitleRenderer`, which failed naming the file and was reverted. The same line inside
    `NameComposer` passes, so the allowance is an allowance rather than an empty scan.
  - **Two guards against the scan silently watching nothing:** the walk must find
    `NameComposer` and `record LexiconEntry` through the same matcher, and both allowed
    paths must still exist. A fourth test pins that an ordinary adjective draw does
    **not** fire — the fence is around one ordering scalar, not around the adjective slot
    every name and title uses.

- **N2 — the ordering value on the concept, required and paired.** `LexiconEntry` gains
  `Optional<Integer> adjectiveDistance` under the JSON key `adj_dist`, rejected in the
  compact constructor on all three conditions: adjective form present and value absent,
  value present and adjective form absent, value outside 1–7.
  - **Range is checked in the constructor rather than through the codec**, so a
    hand-built entry and a datapack entry fail identically with one message instead of
    two error shapes for one rule.
  - Messages name the offending word by its noun text, with the widening tail factored
    into a shared helper so the reported name is the same deterministic pick the rest of
    the system would make.
  - Per §6.1 the value sits on the **concept** — one field, no per-language table. Per
    N1's fence, `LexiconEntry` is the only place outside `sim.name` allowed to spell it,
    so the constant, the bounds and the check all live there; the fence still passes.
  - Six tests driving **real datapacks through the real loader**. Both failure directions
    and the range case assert the word's name appears in the message and the rejected
    value is quoted back. Mutation-checked five ways — pairing check removed, range
    widened, range narrowed, loader reverted to skip-and-log, naming removed — each
    reverted after.

- **N3 — the seven slots, as an append.** `NameComposer.SLOTS` holds §2.1's canonical
  order: front compound, rear compound, adjective, adjective, `the_x`, `name_noun`,
  `of_x`. **`PERSON_SLOTS` is now `SLOTS.subList(0, 2)`**, so class A's shape falls out of
  the canonical order rather than being maintained beside it, a figure still draws the
  compound pair, and existing names are unchanged.
  - `person()` delegates to a **package-private** `compose(…, slots, …)`. The only correct
    caller is §3's grammar table, which is not built, so the entry point cannot be called
    wrongly in the meantime. Guard-first applied to visibility.
  - The adjective id appears **twice**, both parts carrying the same slot id and part of
    speech, so outer and inner are list position and §6.4's swap is a reorder of two
    adjacent parts. **No absent-slot representation was introduced** — an omitted part is
    the representation, per §1.1.
  - **Pool 2 is named for the pool, not the role:** `dwarfcraft:name_noun`. The question a
    concept answers is *can this be the noun a name is built around*, which is the same
    question §2.2's given name will ask, so the prerequisite is authored once.
  - Usage data: all 22 concepts declare `name_noun`; the 14 carrying an adjective form
    declare `adjective` and the other 8 do not — so **an adjective slot cannot draw a word
    that would render as a noun and carry no ordering value.**
  - `NameComposerTest` composes the full form 100× and asserts every slot draws a concept
    that declares it, with nothing falling through §S10.4's widening.
    `RendererTest.everySlotRendersInSlotOrder` pins all seven in order in both renderers.

- **N4 — the grammar table.** Rows keyed on the persisted name type, each carrying §3.2's
  two booleans, with a loader that fails on a rejected file rather than dropping it.
  **Its implementation record was not captured at the time and is not reconstructed
  here** — what the table does is documented at `Substrate.md` §S10.7, and it is
  exercised by N5's shape draw, N5b's `person()` rewiring and N8's load-bearing absence
  assertion for `BEAST`.

- **N5 — the draw.** `NameShape` selects a shape from a row with **one weighted draw over
  three outcomes** (§9.4), taking exactly one value from the stream even for the
  degenerate corners, so a class-A name consumes the same stream position as a class-C
  one. `FullForm` holds the gates and table coins; `NameRates` states the two rates once.
  `NameComposer` lost its slot loop — **which slots a name gets is drawn, not passed in.**
  - **`Palette` gains a second reading, and the reason is structural.** §3.4's two tables
    are select and subselect with the cull taken off both — deliberately *not* the
    three-stage narrowing `resolve` already did, because **that makes table 1 a subset of
    table 0, and a subset cannot be a complement.** Both readings are live, one per kind
    of slot.
  - `adjectiveTable()` is computed from the noun's coin, the inner adjective is flat table
    1, and the of-phrase keeps its own coin — §9.4's one surviving independent draw.
  - Shape rates asserted per row; the inner adjective **constructed rather than waited
    for**; the complement asserted twice — record components pinned and stream consumption
    pinned — rather than as output, since unrestricted palettes make both tables the same
    lexicon (§3.4). Mutation-checked four ways, each reverted.

- **N6 — the swap.** When the inner adjective lands, `order(...)` compares the two
  adjacent parts and swaps them so the higher ordering value sits farther from the noun.
  Signed comparison; range is checked at load, so there is no wrap-around reading to
  defend against. A tie leaves draw order.
  - **The guard is on the value, not the slot**, which splits §6.4's brief deliberately.
    An absent *slot* is an omitted part and has nothing to guard (§1.1). An absent
    *value* is a different matter — §S10.4's widening can place a word with no adjective
    form, and therefore no ordering value (§6.2), in the slot. Both are read only once
    both are known present, so an absent value leaves draw order rather than **sorting
    as zero**, which is what a naive `orElse` would do and what the mutation check
    caught.
  - Three tests, and the **negative controls are what make them mean anything.**
    `theHigherValueTakesTheOuterSlot` forces the gates through the package-private entry
    and draws 400 names from one seeded stream over a two-word pool — and draws a
    **tied** lexicon alongside, asserted to produce *both* orders, so "always higher
    first" cannot be something the draw delivered on its own.
    `theReorderChangesNothingButOrder` reads the pre-swap name off a parallel stream of
    the same seed and pins same part count, same slot sequence, same multiset, nothing
    after the adjectives disturbed. Mutation-checked twice, both reverted.

- **N7 — the render restructure.** `PartOfSpeech` gains `group` and `attach`;
  `TupleRenderer` walks **phrases**, latching one glue word per group and asking the
  renderer for each separator. The default separator is the cipher's — fuse inside a
  group, space between — so **grouping is structural**, while the hyphen, the article
  and `of` are English overrides.
  - **The article is declared on all three of `adjective`, `the_x` and `name_noun`, and
    the reason is the whole point of the restructure:** which slot the group *starts* at
    is a draw, so a field on one slot can only be read when that slot happens to land.
    Per-slot glue is not a smaller version of the group latch — it is a different rule
    that agrees with it only while exactly one slot of the group is filled.
  - Output: *Ironoath the Shadowy Iron Gem-Anvil of Mountains*, and three fused groups
    in the native cipher. §4.3 asserted as intended — swapping the tuple's adjectives
    reorders the native fusion, which is the behaviour not to "fix".
  - **The two pre-restructure pins failed and were rewritten to §4's spec rather than
    relaxed**, which is what they were written to do.
  - Mutation-checked three ways. Worth noting that `attach` leaking across group
    boundaries was **caught by the no-head-noun control rather than by the headline
    string** — the controls are carrying weight, not decorating.

- **N8 — the epithet layer, and the first thing in this entry a running world can
  reach.** `Epithets` holds §5.2's rates as **one weighted draw over three disjoint
  arms**. `beast()` mints the compound, draws the arm, and hands both to a
  package-private `layer(…)` that appends slots 2–6. **`layer` has no path to either
  compound slot**, so slots 0/1 cannot be re-drawn; the epithet-only arm wipes them
  outright (§5.4).
  - **`NameTypes.BEAST` carries no grammar row.** The layer *is* §5.1's second grammar,
    so a row would answer the same question twice — and this turns N4's absence
    assertion from bookkeeping into something load-bearing.
  - Real output from one seed: *Kingoath*, *The War of Delvings*, *Deathwater the
    Warlike Hammer of Axes*.
  - **The never-re-drawn assertion builds its compound from concepts the lexicon does
    not contain**, so a re-draw necessarily produces something else. Two well-formed
    compounds are otherwise indistinguishable in output — the same fixture-away-from-
    shipped-data move that the Notes pattern below describes, now its sixth instance.
  - Two judgement calls, both argued in source and both checked against R2c here.
    **Beasts take the Figure rates (40/10), not TrueName's (60/20)** — TrueName's
    numbers belong to a naming ritual we have no analogue for, so adopting them would
    import a distinction from a mechanic that does not exist. **The two columns are
    disjoint arms, not a nested wipe**: 10% epithet-only, 30% layered, 60% none. This
    reproduces R2c exactly, where the 10% arm is taken *before* the base shape rather
    than multiplied against it; the nested reading would give 4%.
  - Mutation-checked five ways, all reverted.

- **N9 — merged, and the standalone deleted.** `Substrate.md` §S10 keeps its five prose
  principles and gains §S10.6–§S10.17, so the slot table was **added rather than
  replacing** anything. The four corrections are struck in place with their reasons: the
  falsified generalisation, the invented *became legendary* trigger, and the first name
  recorded both as shipped and as a made divergence.
  - **The deletion forced something the task did not name: 215 javadoc citations** across
    `sim.name`, `sim.lexicon`, `DwarfCraft`, `RegionTables` and `ScratchActorMint`
    pointed at the entry's own numbering, mostly bare `§3.4`, `§6.2`, `§7.2`. All
    rewritten to §S10's numbering, test-plan items mapped to `§S10.16(n)`, held items
    carried into §S10.17 so `§8.1`/`§8.2` still resolve.

### Changed

- **N5b — `person()` goes through the grammar table.** `RegionTables` carries an
  `Optional<NameGrammar>` beside the lexicon — optional for the same reason the lexicon
  is, since `NameGrammar` refuses to be empty and **absence is therefore the only
  representable "none"**. `person()` is one line into `compose(…, PERSON, grammar,
  random)`: it knows which row to read and nothing about what the row says. The two
  scratch callers pass the post-gate accessor. **One path, not two agreeing.**

- **`NameComposer` no longer takes a slot list.** Callers described the name they wanted;
  now they describe the *kind* and the shape is drawn. N3's package-private `compose`
  existed to hold this shape until there was something to call it.

### Fixed

- **A pack declaring an adjective form without declaring the slot filled names with
  nouns.** `LexiconLoader` now refuses it: both halves are required of the same concept.
  Left open, the composer's adjective pool comes back empty and §S10.4's widening fills
  the slot from whatever remains — **DF's impoverished-selector garbage arriving by a
  completely different route.** §9.2 argued the divergence on a datapack culling a pool
  empty; this is the mechanism that actually reaches it, and the same guard covers both.


- **Every check in `LexiconEntry` was a silent drop, not a load failure — including the
  ones that predate this entry.** Vanilla's `SimpleJsonResourceReloadListener` catches
  both thrown `IllegalArgumentException` and codec errors, logs, and continues. So a
  rejected concept did not fail the load; it **vanished from the index**, and
  composition went on drawing from whatever was left. Confirmed by reading the vanilla
  bytecode rather than inferred from behaviour.

  `LexiconLoader.prepare` now diffs the parsed map against the matching resources and
  throws on anything missing, re-parsing the offender to quote why. **Written
  rule-agnostic on purpose:** it promotes every existing entry check to a load failure
  rather than special-casing the new one, so this is a guard for the defect class and
  not a repair of the instance that surfaced it.

  This is beyond the letter of N2 and §6.2 does not work without it. **A validation
  whose failure mode is the validated thing quietly disappearing is worse than no
  validation** — it reads as enforcement at every call site while enforcing nothing.

### Removed

- **`thePersonShortcutIsWhatTheShippedRowWouldHaveSelected`, deleted rather than kept
  green.** With one path there is nothing left for it to compare, and a passing test
  guarding a path that no longer exists is worse than no test. Replaced by two that the
  single path can actually fail: one **rewrites the table to class C** and asserts a
  person comes out descriptive, and one asserts an undeclared person **throws rather
  than widening**.

  The first is worth noting for its fixture. The shipped table cannot distinguish it —
  its person row is class A and would pass either way — so the test deliberately
  diverges from shipped data because shipped data has no discriminating case. That is
  the *coverage narrower than apparent scope* pattern headed off rather than found
  later.

### Notes

- **The tree matches neither sketch, and is better than both.** `Name` carries a
  variable-length list of slot-tagged parts rather than a fixed-arity indexed tuple, and
  a part is already the `(concept, part of speech)` record the design asked for. So
  **this entry is an addition, not a save migration** — old names render identically —
  the parallel-array defect is unrepresentable, and DF's absent-slot guards have no
  analogue because an omitted part *is* the representation.
- **Two claims in the first draft of the design document were wrong and are struck in
  place.** The first name was filed as shipped, restated only, no work. There is no
  first-name concept anywhere in source or lexicon data: a person's whole name is the
  two compound halves, `Ironoath` with no `Urist`. The divergence recorded as made had
  not been made, because the thing it diverges from does not exist. A divergence
  register that quietly loses rows is worse than one carrying a wrong row visibly.
- **`ADJ_DIST` is required and paired, both directions checked at load.** A word with an
  adjective form must carry one; a word without must not. This is **not a divergence** —
  DF has no behaviour here to adopt, only an uninitialised field. The deciding argument
  is detectability: the rule fires in well under one name per world, and nothing else in
  the entire binary reads the field, so a wrong value has no second symptom anywhere.
  **The same rarity that makes the mechanic feel like a discovery makes a wrong default
  permanently undetectable.** When the load-time check is the only place a mistake can
  surface, that is where it fails.
- **An empty adjective pool fails at load rather than falling back.** DF ships one
  canonical raws set where the condition looks unreachable; we ship an extensible
  datapack registry a third party can cull a pool empty in. The generating condition is
  absent there and present here.
- **The pool rule is folded in from Entry 5d and has no observable effect yet.** The
  head noun and its adjective are forced to opposite tables, so a name is never entirely
  on-theme nor entirely off — the naive same-table draw produces *The Bloody Iron Anvil*.
  But no culture supplies a palette set today, so both tables are the same lexicon.
  **A test asserting the output straddles two pools would be green for the wrong
  reason;** what gets asserted is that the complement is computed from the noun's coin
  rather than rolled.
- **Expected frequency, and what it does to verification.** Adjective present ~50%,
  second adjective ~0.5%, the two values tie ~44%, and of the rest half are already
  ordered — so **the swap visibly changes an output in roughly 0.14% of descriptive
  names**, well under one per founding. This cannot be verified by generating worlds and
  looking; we would generate ten, see nothing unusual, and be unable to distinguish a
  working rule from one that never runs. The entry closes on forced seeded tests.
- **The renderer correction is a restructure, not a phrase fix.** Glue is currently
  emitted per part from the part-of-speech resource, so a latch spanning a *group* of
  slots has nowhere to live. Two adjectives is the first case where two slots in one
  glue group are both filled, and it is what forces the renderer to learn grouping.
- **The reachability guard is written before the field exists.** A source scan naming a
  package that is not there yet means the field lands already fenced, rather than
  someone wiring a second reader in later for good reasons.
- **Another populated structure with no consumer**, in the place that looks most like
  proof of use: the ordering value is exported to the modding API, correctly serialised,
  pushed twice under the same key — and grepping the shipped scripts for it returns
  nothing. Filed beside the other instances of the rule that well-formed data does not
  confirm a reader.
- **N1's blind spot is stated rather than hidden**, which is right — a foreign file could
  read the JSON key off a raw `JsonElement` without ever spelling the identifier, and no
  source scan catches that. **But the justification is a cross-file claim in a comment.**
  *`LexiconLoader` is the only door* is an assertion about another file's behaviour,
  living in a javadoc that will go on reading as reassurance the day a second door opens.
  Either drop the justification and keep the blind spot, or make *only door* a scan of
  its own. Filed under the standing rule that comments asserting facts about another
  file go stale silently.
- **Guard-first paid immediately.** The field does not exist and the fence already
  refuses `sim.title`, which is precisely where §7.1's falsified generalisation would
  have been wired in for good reasons.
- **The silent-drop hole is a class, one instance is fixed, and three are live.**
  Surveyed with N3: of 11 datapack loaders, **four extend the vanilla scanner and only
  `LexiconLoader` overrides `prepare` to fail.** The other three have validation
  currently disappearing — `Language` (empty cipher, blank word), `Phonology` (empty
  pool, blank option, inverted sample range), `PartOfSpeech` (blank glue). The remaining
  seven read files directly and throw naming the file; palettes and name types have no
  loader at all, which lands on N4. **All three live cases are naming-adjacent**, so a
  bad language pack degrades exactly what this entry builds, silently. Reported, not
  fixed — the same override three times or one shared base is a deliberate pass, not a
  rider. Filed to *Not working*.
- **Fourteen concepts in the shipped lexicon carry an adjective form**, thirteen of them
  at the middle value and `deep` at 4. Two consequences. First, the authoring cost that
  §6.3 weighed against requiring the field was moot at this scale — it was fourteen
  numbers. Second, **`deep` is currently the sole source of non-tie ordering in the whole
  lexicon**: flatten it and every pair ties, the comparison never swaps, and the
  mechanism is provably inert on shipped data with only tests exercising it. Kept for
  that reason as much as for being a dimension word among material and quality words.
  Filed to *Open* as a depth item, alongside sentence-bank depth.
- **Pool-2 eligibility is total on 22 concepts, and was left that way rather than
  dressed up.** Inventing exclusions to make the flag look considered would have been
  fake data. The consequence to hold: the `name_noun` half of `NameComposerTest` cannot
  currently fail, because every concept declares it. The adjective half discriminates 14
  of 22 and is real. **Structurally present, behaviourally inert until the lexicon
  grows** — the same posture as §3.4's pool rule.
- **The render assertions pin pre-restructure output on purpose.** §4's latched `"the "`,
  the slot-4/5 hyphen and the native three-group fusion all need a renderer that
  understands groups, which is N7. The two exact strings asserted today are what the
  current renderer emits, and they will fail when N7 lands — which is the correct
  behaviour and the reason they were not written loosely enough to survive it.
- **§9.5 said registry and the code says constant; the code is right and the register is
  amended.** A datapack row for the shape rates would be settable per name type, and
  §3.1 established the rates are keyed on nothing — so the row would author a
  distinction the generator does not make, which is the same rule as not adding fields
  nothing reads. What §9.5 actually objected to was DF's sixteen replicated immediates,
  and stating each rate once in `NameRates` answers that. **The trigger that reverses
  this:** if §8.1's pending confirmation shows the rates differ by name type, the
  distinction becomes real and a row becomes correct.
- **One surviving mutation, and it is only contingently equivalent.** Swapping which arm
  the middle band returns leaves all three rates where they were, and no test
  distinguishes it because no behaviour does — the two arms are interchangeable
  *because the two rates are equal*. They are equal only under §8.1's inferred reading.
  **If the class-C confirmation shows asymmetry, this stops being an equivalent mutant
  and becomes a live defect no current test catches.** Recorded rather than papered
  over. The general form is worth keeping: a surviving mutation proves either a test gap
  or that the mutation is not a defect, and the two need telling apart — here it is the
  second, conditionally.
- **`person()` still bypasses the grammar table**, because the region worker's snapshot
  carries a lexicon and no grammar. A ten-thousand-draw test pins that the shipped
  class-A row selects the shape `person()` hardcodes, so it is not a second answer —
  **but two paths agreeing because a test says so is weaker than one path**, and that
  kind of pin stays green while the thing under it drifts. Plumbing the table into
  `RegionTables` is real work and is now a named task rather than a note.
- **One existing `AdjectiveDistanceTest` fixture needed the adjective slot declared** to
  survive the new load check. Legitimate — the fixture predates the rule — but noted
  because editing a fixture to make a new guard pass is also how a real failure gets
  hidden, and the two look identical in a diff.
- **N5b shifts the stream. Both halves confirmed at N7, and the containment is narrower
  than "naming".** Composing a person takes one extra draw — §3.2's degenerate corner is
  still a draw — so seeded worlds generate different names than before.
  - **Streams are stage-scoped, derived from a path** (`region` → year → stage) rather
    than from draws on the parent, so no other stage, year or region can move. **But
    within one stage-year, everything drawn after naming shifts**, and the composer's
    callers are the actor mint and the midwife. A newly generated person's non-name
    attributes move too. That is a different and sharper claim than *contained to
    naming*.
  - **Nothing regenerates.** Every `Name` goes through the codec onto the figure, the
    tombstone, the civilization and the title binding, so no existing figure renames.
    **This is a fact about today, not an invariant** — R2c's purity is exactly what makes
    on-demand generation attractive later, site realisation being the obvious candidate.
    If *stored, never regenerated* is meant to hold, something has to enforce it; right
    now it holds because nothing has wanted otherwise.
- **The pre-existing failures were checked differentially, not asserted.** The hardcoded
  shape was temporarily restored and the four held-work classes re-run: same 8, same
  messages. That is the difference between *these are unrelated* and *these look
  unrelated*.


### Research

- **The slot map, and the first name is not one of the seven.** Front compound, rear
  compound, outer adjective, inner adjective, hyphenated prefix, head noun, of-phrase
  object — seven slots over six pools. The adjective pool is drawn twice; the head-noun
  pool is drawn twice, once into the tuple and once into a temp DF bakes into a string.
  So DF's given name sits **outside** the tuple entirely, which is why its baking
  destroys nothing else.
- **English glue is a spec, not a set of independent phrases.** Walk slots in order;
  `"the "` appended **once** before the first non-empty of the adjective-through-noun
  group, latched; a single space between consecutive non-empty slots on a shared
  output-non-empty flag; `-` between the prefix and the head noun only; `"of "` before
  the last slot. *Ironfist the Lost Black Gate-Door of Mountainhome.*
- **Native render is three groups and no separators inside them.** The compound pair,
  then the whole adjective-plus-noun group fused into one agglutinated token, then the
  of-phrase. The hyphen, the article and the `of` are English-side syntax only.
- **Adjectives are type-gated, and the gate splits people from places the opposite way
  round to expectation.** Of 55 name types, 7 can never reach an adjective, 5 can take
  either shape, 43 are adjective-only with no compound at all. **A settlement's own name
  is a bare two-word compound** — the descriptive form belongs to the civilization, the
  entity-site and the region that own it. *The Lost Black Door* is not a site name, and
  every place-name example carried in earlier notes needs re-reading against that.
- **The middle class's outcomes overlap.** Compound-only, both, and full-form-only at
  1/3 each — so "compound *or* full form" was wrong, and the shape is **two independent
  booleans** rather than a three-way choice. The two degenerate classes are corners of
  the same table.
- **Two rolls compound, so the headline 1% is conditional.** The second adjective gate
  sits inside the adjective block, so a name only rolls for a second if it already has a
  first. Unconditionally an adjective-capable name carries two about 0.5% of the time,
  and a class that takes the short form a third of the time about 0.34%.
- **`ADJ_DIST` is a raws token with no default and no clamp.** One writer, unvalidated,
  truncated to a signed byte; the constructor never initialises the field, so omitting
  the token reads heap garbage. It never bites because the shipped raws are perfectly
  paired — **849 words with an adjective form, 849 with an ordering value, zero
  mismatches in either direction** — and because eligibility is gated on the adjective
  *form string*, never on the ordering value, which makes a value on a non-adjective
  word unreachable dead data.
- **Histogram: 2 ×536, 4 ×136, 1 ×84, 7 ×34, 5 ×30, 3 ×24, 6 ×5.** Two thirds at the
  middle value and five words in the entire lexicon at 6. A hand-tuned sort key, not a
  category system with balanced tiers — which is the argument for keeping the bare
  scalar instead of named tiers.
- **The value lives on the concept, not the language.** Generated languages create no
  words at all, so every tongue in a world inherits the same ordering. There is no
  per-language ordering table to build, now or ever.
- **The generalisation is falsified.** Exhaustive census: **four read instructions
  binary-wide, in two functions** — the one comparison, and a Lua export with no
  consumer. No item description, no artifact descriptor, no engraving, no announcement.
  DF's item and artifact naming runs through the same generator and never touches it.
- **The part-of-speech half of the swap is a provable no-op.** Both adjective slots draw
  the same pool, and that pool's parts vector has exactly one push site storing a
  constant. The pair moves together because `(word id, part of speech)` is the unit
  every consumer indexes with, not because the two ever disagree.
- **DF's picker has an empty-pool fallback that produces garbage quietly** — a random
  word id from the whole lexicon, a random part of speech, an error to the log, and
  execution continues. The ordering key then reads whatever those random ids carry.
- **There is no "became legendary" trigger.** The descriptive layer is reached by dice
  inside one helper whose only inputs are the name kind and the RNG. No fame test, no
  stored flag, no caller decision. Layering is 40% for one kind and 60% for another, and
  in 10–20% of cases the personal name is wiped outright, leaving *the Blessed Sword of
  Legends* with nothing in front of it.
- **Ordinary civilized figures never reach that helper.** Traced consumers are the beast
  birth stepper, the pantheon generator and the yearly per-entity sweep. **Beasts are
  the only live consumer this project has today** — civilizations do not exist outside
  tests, and deities wait on the divine language.
- **Not confirmed, and not to be stated as fact:** the shape-selector constants were
  measured on the one name type later shown to be a separate quarantined mechanism.
  The immediate census makes generality very likely; one cheap read on an
  adjective-only type closes it. Until then the rates carry the caveat and the constants
  live where changing them is cheap.

---

## [Unreleased] — Artifacts: named objects and claims

Entry 4's research pass is closed — twenty-one questions against the binary.

**This entry's suite is red on purpose.** Four markers call `fail(...)` naming what closes them —
and each **first scans for the work that would close it**, failing with a different message that
names the test to write if it finds it. A marker that only printed a sentence would go on printing
*still held* after its branch landed; these carry their own debt, so **a landed branch stays red
until someone pays it.** All four scans were mutation-checked by re-pointing their patterns at
things the tree does have.

| Marker | Closes with | Scans for |
| --- | --- | --- |
| `heirloomClaimsAreHeldOnTheRacesRework` | The races rework deciding what a family is — **not** an *all figures have families* flag | A writer of an heirloom claim or a family claimant |
| `holyRelicMintingIsHeldOnSiteRealisation` | Site realisation putting worship on the ground; the rejected proxies are named so they are not re-proposed | A writer of a holy-relic claim |
| `combatAndIntrigueHaveNoGeneratingEvent` | Two events — figures fighting, a plot resolving. The naming half already exists | A fourth file declaring a mint occasion |
| `namingByDeedIsHeldOnLiveFiguresAndPlayerBinding` | Live figures with per-item counters; player-figure binding for the prompt | A second caller of the mint |

### Scope

**Deliberately half of the system, split along whether a live creature is required.** The founding
half ships whole; everything that accumulates on an object through use is held. The line is one
sentence: **the world mints artifacts as consequences of events, and that ships — anything that
accrues on an object through use waits.**

*Shipping:* the eight worldgen triggers, the `ArtifactRecord` and its claims, the location writers
and the one-instant belief snapshot. This is a background process, not a player-facing system. It
is verifiable the way the birth pipeline was — found a world, count what exists, assert what moved
— and needs no player to be correct. It is also **the first real producer of belief claims**, which
closes the standing gap where the claim ledger's only main-source writers were the ethic-shift
ledger and an artifact ledger that did not exist.

*Held, with triggers.* Each needs a live creature holding a live item or a player bound to a figure.
**Nothing here gets a stub or a field** — no per-item kill counters, no familiarity vector, no
attachment bit until something accrues them. A field nothing reads is a decision that looks free
and is not.

| Held | Trigger | Note |
|---|---|---|
| Naming-by-deed | Live figures in the world holding items | Needs per-item attack, defence and per-wielder kill counters accruing in play, and an item the wielder has carried for years. Nothing walks anywhere yet |
| The naming prompt | Player figure binding | **Design settled, do not re-litigate:** the game notices the feat and offers the name — the deed is the game's judgement, the name is the player's. Not a menu usable on any item at any time, and not a weapon that names itself. This is a third option, adopted over both of DF's |
| Familiarity and attachment | Live figures | Two consumers of one accumulation: continuous scaling of how good the item is in *that* wielder's hands, and a latched precondition for naming. Both need a loaded substrate; **neither can be backfilled for a figure simulated abstractly**, so a founding figure who fought for two centuries has familiarity with nothing, and that is correct rather than a gap |
| Crafting inheritance | Undecided, not held | Whether artifact-ness passes to a product when an ingredient was one. Decide before the doc closes; it is a crafting-table rule with immediate consequences |

Two further deferrals live in *Open* rather than here, because their triggers are other entries
rather than this split: **heirloom claims** (races rework) and **holy relic minting** (site
realisation).

### Added

- **AR1 — the record carries claims and a census.** `Claimants` (three id-only lists —
  civilizations, families, figures; set semantics, sorted for stable bytes, deduped on read) and
  `Census` (the frozen belief snapshot: a site and a year) join `where` on `ArtifactRecord`.
  `movedTo` carries both across untouched, which is the correct reading of a move — **a move is
  exactly the event nobody wrote down**, so neither the claim nor the world's belief follows the
  object. `censused` throws on a second write.
- **No second registry was built.** `ArtifactLedgerData` — the keyed, persisted table the
  literature system already stands up as its locatable-proxy store — *is* the registry §3.1
  describes, so it was extended rather than paralleled. **A parallel registry would have given
  every named object two records and two places to be**, which is the drift this project keeps
  hitting, arriving by a door nobody would have called a design decision. Recorded because the
  design document read as if new storage were implied and it was not.
- **`DATA_VERSION` 3 → 4**, writing V4 and reading 1–3. `V3_CODEC` frozen beside `V1_CODEC`; v3
  entries load unclaimed and uncensused, which is accurate rather than lossy — a v3 world had no
  way to file a claim and never took a census. Both blocks default away when empty, so an
  unclaimed object costs nothing on disk.
- **AR2 — one minting door, and the record is off the work carrier.** `ArtifactMint.name(...)`
  enters the record, then flags the stack. Flag and reference are **one component holding the
  record id** — presence is the bit, value is the reference — so *flagged with no reference* is
  not expressible rather than merely forbidden. The mint refuses an already-named stack and any
  stack of more than one.
- **`Named` is a sealed `Text` / `Thing`.** A text carries its work and stays findable by it; a
  thing travels as a bare identifier, **so the ledger stays parseable with no world loaded**.
  `proxies()` became `Optional<WorkId>`, which rippled into the by-work index, `originals()` and
  `SiteBooks`. `DATA_VERSION` 4 → 5, `V4_CODEC` frozen beside V1 and V3, with a hand-built v4
  file asserted to come back as the text it was, claims and census intact.
- **The guard was written first and every scan was proved to fire.** Nine assertions: the flag
  declared once, named and written only by the mint, the record entered *before* the stack is
  flagged — position-asserted, so a rejected install cannot leave a flagged stack — and the
  install reached only by the two doors. **Nothing clears the flag is asserted as an empty matched
  set rather than as a single trusted clearer**, because §11.2's latch is broken as much by a
  private path as by a public one. Injecting a second component write failed three scans; adding
  a one-caller private clear and swapping the two writes failed the clear and ordering scans.
  Both reverted. **This is the mutation check the working practices ask for, run per scan rather
  than once for the suite.**
- **AR2b — `/dwarfcraft debug name` exercises the mint end to end**, admin-gated, deliberately
  not wrapped in the founded check: every other subcommand reads the Skeleton or the world's age
  and this reads neither, so an unfounded dev world is where it belongs. Refusals surface as the
  mint's own messages rather than as a stack trace.
- **Live ids are random, generation ids are derived, and the two cannot collide by
  construction.** There is no live-side ordinal space — the region counter counts within a region,
  so borrowing one hands out ids that the next run of that region re-derives and installs a
  different record under. Derivation stamps UUID version 8 and the live path stamps version 4;
  **the version nibble is the guarantee, not a convention**, which is the same posture as making a
  rule unbuildable rather than forbidden.
- **A guard was rewritten rather than renamed past, and this is the case the working practice was
  written for.** `thereIsNoMintSubcommand` would have passed by string alone once the branch was
  called `debug name` — compliance by indirection, the one move that looks like conformance and is
  the opposite. It is now
  `namingAnArtifactGoesThroughTheMintAndStopsThere`: one file names the mint, calls it once, and
  **no command file names the flag component**. That last clause is what keeps the minting-door
  scan's list of permitted namers true, and it is the difference between a caller of the door and
  a second door. The figure-mint prohibition stays separate with the distinction stated — that
  door already has a live caller, so a debug path beside it would be a second one.
- **The read-only scan had an uncovered write.** The mint was absent from its `WRITES` map;
  added, with the debug command exempted for that one key only.
- **AR3 — objects get their own naming register, and it is keyed on the occasion, never on the
  item.** A lookup keyed on the object would smuggle *what is this thing like* back in through a
  side door, and §1.1's rule is that naming is a consequence of an event. **The register is
  therefore a property of why the naming happened, not of what was named.**
- **The decision is a file, not a field.** AR1's call to reuse the stored title holds — a name is
  stored as which set and which line, so "objects read differently" is a second text file with no
  schema change, no second name slot and no migration. The shipped title sets are book registers
  down to the line, so a crown drawing one would not read as a crown with an odd name; it would
  read as a book somebody wrote.
- **Two lookups in the existing noun-table idiom** — per-occasion first, then the general set — so
  giving deity relics their own voice later is adding a file and touching no Java. That is the
  question AR13 needed answered and it is now answered by construction.
- **The generator returns a name rather than an optional, and a missing register throws at the
  mint.** Untitled is a designed outcome for a letter and has no meaning for an object. Making the
  absence unrepresentable at the call site is the right place for it — an object with no name is
  not a state this system has.
- **The guard is on the decision, not the function.** A test that only asserts a name comes back
  and every line renders would pass just as well if objects drew from the book register. Two cases
  therefore assert that no shipped form's title set *is* the object register and that the two
  share no line — which is the difference between guarding the behaviour and guarding the reason
  for it.
- **AR4 — the creation event is a field on the record, and its presence is a property of the type
  rather than of the callers.** Optional maker, optional site, a year. The only factory a mint can
  reach demands one; the factory that builds a record without one is private to the frozen
  readers. **So an absent event is only ever an old save**, never a code path — which is a
  stronger statement than any test asserting every mint stamps one.
- **The founding/play asymmetry is expressed as three factories, and the live door cannot
  attribute at all** — it takes a year and no figure, so there is no argument to pass. §7.4 was a
  rule about what each half records; it is now unbuildable rather than forbidden. `atSite` covers
  an anonymous founding act, so a place and a year is a shape the type has and *an empty event* is
  not.
- **Backfilling old records was available and refused.** Deriving a creation from the current
  location slot would date every pre-existing object to wherever it now lies, and **a wrong event
  reads exactly like a right one.** v5 entries load uncreated instead. This is the same reasoning
  as the tombstone argument in reverse: an unresolvable clause can be dropped, a plausible false
  one cannot.
- **`DATA_VERSION` 5 → 6**, `V5_CODEC` frozen. The worldgen mint reads maker, site and year off
  the work, so it stays a pure function and a re-run stamps the identical event — landing in the
  ledger's no-op rather than writing a second history.
- **The debug mint now requires the world to have an age, keyed on the calendar rather than on
  founding** — a pregenerated world has one without being founded. Zero would have dated an
  operator's naming to the beginning of history, which is the plausible-false-event failure again,
  arriving through a different door on the same day it was refused at the first.
- **AR5 — claims, with the claimant/type pairing refused at construction.** `ClaimKind` is sealed
  over the four types rather than an enum, because Symbol carries an office and the other three
  carry nothing: **an enum with a nullable office would admit a treasure that names an office.**
  Each case declares which claimant kind may hold it, so §4.1's table lives in one place, and a
  figure holding regalia is unrepresentable in memory and on disk rather than merely rejected.
- **Symbol attaches to the office, not to its holder** — the crown belongs to the throne. Offices
  are a datapack noun and nothing resolves one yet, which is correct: the claim names a role that
  outlives whoever fills it.
- **One claim is one span, not a log of changes of mind.** Renouncing dates the claim and drops
  the mirrored id; re-claiming reopens the same claim and keeps the year it was first filed. **The
  gap in the middle is deliberately not recorded**, following the relation ledger's rule for its
  reason.
- **The write order is chosen so that a torn write reads as a benign state.** The claimant row is
  written before the mirrored id, so an interrupted save reads as *an object nobody claims* rather
  than as *a claimant that cannot be resolved* — and the second of those is indistinguishable from
  the unloaded claimant §3.2 requires readers to tolerate. **Choosing which corruption you get is
  a design decision and it was made deliberately here.** `DATA_VERSION` 6 → 7, `V6` frozen.
- **The doors have no caller and that is recorded rather than hidden.** The consumers are
  repatriation and theft plots, which belong to the motivation layer. Deliberately absent, not
  forgotten.
- **Heirloom and holy-relic unreachability is guarded by a source scan, not by a count.** No
  producer yet and somebody quietly added one look identical from a count, which is the class of
  absence-test this project has been caught by before. The partition itself asks the producers —
  permitted subclasses, factories, tags and what the two doors accept must all give one answer.
- **AR6 — the placement flag lives inside the at-site state, not beside it.** A field on the
  record would admit *carried and scattered*, a combination with no meaning that every reader
  would then have had to handle. `Whereabouts.at(site)` is gone; the doors are `kept` and
  `scattered`, **so every existing call site had to say which** rather than inheriting a default.
- **Disjoint writers are what make it a state machine, and a scan asserts neither set grows.**
  The region pass scatters, always — *a man who died carrying a book did not put it away*. The
  worldgen mint keeps, always, since its site branch is reached only where a literature already
  sits.
- **The migration reconstructs the flag from evidence rather than defaulting it.** An entry alone
  cannot say whether a crown at a hold is on its altar or under the man who carried it in — but
  the log can, because in every version being read *a displacement to a site was a death*, that
  being the only writer those saves had. A record still lying where its last row left it loads
  scattered; everything else loads kept. **The rows are rewritten with it**, since a log saying
  *shelved* about a record saying *floor* is a save whose history contradicts its present.
  `DATA_VERSION` 7 → 8.
- **The flag has no reader, and writing it now is correct rather than an exception.** Nothing
  realises a site yet. But it records which of two things happened, and once the moment passes the
  answer is not recoverable — the migration having to reconstruct it from the log is the standing
  proof. **A field nothing reads is a cost; a fact nothing can re-derive is a loss**, and this
  file's six-times-right rule about declining fields does not cover the second.
- **`nowhere` stands, and §5.1 was the thing that was wrong.** The doc read as a claim about how
  many states exist; it was a claim about what a writer may produce. Unlocated carries two real
  situations — a pre-slot save, and a holder who lived at no site — so it is the absence of the
  information rather than a third placement. Amended in the design document; the guard asserts no
  writer produces it.
- **AR7 — three of five movers, as one fold over the years the pass has events for.** The movers
  compose: a book bequeathed is then carried by the heir, and what happens when *they* die is a
  question about the slot as it stands rather than about the mint. Handed over — someone the dying
  holder was linked to, living where he lived and grown, takes what he carried, hand to hand,
  never touching the ground. Found — nobody was there, it lay scattered, and someone who grew up
  in that place afterwards turned it up. Death, unchanged, still the largest producer.
- **Two properties fall out of the fold rather than being enforced**: a producer whose premise has
  stopped being true finds the object elsewhere and writes nothing, and rows emerge in the order
  they happened, which is the order the displacement matching requires. **Nothing rolls a
  number** — a freeze holds no random source and must not, so every choice is a function of what
  the pass already wrote.
- **Adulthood is doing the real work.** An infant is not an heir, and a finder is someone who
  reached that age *after* the loss — which is what makes finding a different event from
  inheriting rather than a second spelling of it.
- **AR6's placement flag has its first reader, and it means what it was built to mean.** Only what
  is scattered is on a floor to be found. **A book in a place's keeping is not lost, and walking
  off with one is theft** — a plot, and the motivation layer's.
- **The disjoint-writers scan drove the file layout.** Two of the three movers write the carried
  side; leaving them on the region buffer would have put both rewrites in one file and turned the
  scan's disjointness into a claim about lines rather than callers.

- **AR8 — the census is a query over the log, not a copy of the slot**, and one uniform rule
  covers all three states: **the most recent event that named a site, and that event's year.** The
  log is walked backwards, destination before origin, since a site-to-site move names both and the
  arrival is the more current. A thing still at a site takes its arrival year; a thing in a hand
  takes the year it left the last place it was seen — one year, because the row's year covers both
  halves of the move and the snapshot has no sub-year resolution to distinguish them.
- **The design note's warning was narrower than the defect.** It named objects *carried at the
  instant of the census*. The real class is wider: a village with no shelf hands a book to its
  author, and **if he outlives the founding no row ever mentions the object at all.** The fallback
  is therefore the creation event — last seen where it was made. Without it that whole class
  records as nowhere and is permanently unfindable, symptomlessly.
- **An object no site was ever named for gets no entry, rather than an entry saying nowhere.**
  *Absence composes; a floor of nowhere does not.* §6.3 makes the census the floor every knower
  composes over, so a stamped nowhere would be a shared prior actively asserting the object is
  unplaced — which rumour would then have to argue against rather than simply supply.
- **One caller, two seams, one writer.** The founding ends in two places and both call the same
  pass; the block is written through a package-private door unreachable outside the package;
  source scans pin the caller, the seams, the writer, and that **nothing else in the build
  constructs a snapshot at all**. A second run stamps nothing and counts it, which covers the
  interrupted console founding rather than licensing a re-take.

- **AR9 — belief composes over the census, and the floor and the escape from it are one
  comparison.** Anything dated before the snapshot is shadowed, claim and withdrawal alike;
  anything at or after it answers, and a withdrawal there answers with nothing. Ties go to the
  knower, matching the ledger's own rule. §6.3's *nobody can be staler than the census* is
  therefore not a separate guard — it is the same test that lets a knower escape it.
- **A new aspect rather than the existing location aspect.** Every writer of an object's location
  names a settlement; a block position inside one is region state re-derived at each realisation,
  **so a belief about it is a belief nothing could ever produce.** Beliefs are held at the
  granularity the producers speak in.
- **The composed answer has no codec, so *never stored* is structural rather than a rule** — with
  a reflective guard that fires if one is added.
- **The general belief door collapses *withdrew* and *never spoke* into one empty, and that is
  wrong for a caller with a floor beneath it.** It is right where nothing sits underneath; here a
  retraction would compose silently back down to the census, and destruction (§7.3) is the only
  way the world can ever learn an object is gone. The composition is now exposed one step earlier
  so a withdrawal comes back as itself.
- **§6.2's third pass is thinner than the design says, and it was recorded rather than invented
  around.** A knower's own statement outranks common knowledge — first-hand over hearsay wherever
  two holders are involved — but **not inside one holder's own slot**, because the ledger holds
  one statement per knower per aspect, and ranking a sighting above a rumour *of the same date*
  needs first-handness stored. The belief layer deliberately stores no acquisition side, which is
  the same rule that makes the reported date the event's date rather than the learning date. So
  the missing rank is a consequence of a decision already made, not an oversight.
- **§6.4's region and holder retraction kinds are not built.** Each needs a positive aspect to
  retract and nothing produces one; each is one aspect with no migration when a producer lands.
  Destroyed is the subject-wide withdrawal the ledger already has. **And a civilization's pool is
  unexercised rather than built** — the holder type has no civilization kind. Both recorded rather
  than left silent.
- **AR10 — destruction is an account added, never a record removed.** A dated event in a second
  slot, `Creation`'s counterpart at the far end of a life, written once and refusing a second
  account. **Every other field rides across untouched: a burned crown is still named, still made
  by somebody, still last seen at the hold, still wanted.** §7.4's asymmetry sits in the factories
  again — the play door has no argument through which it could name a hand or a place.
- **A separate type from `Creation` despite identical components**, because the two sit in two
  slots on one record and **the compiler should be what catches a swap**.
- **§7.5's invariant is declared at the door rather than inherited.** The ledger rewrites and
  never removes. Two readers were corrected to match: displacement refuses a destroyed object
  (after the replay tests, so re-commits stay no-ops), and site listing skips one — **without
  that, a realisation would put the burned book back on its shelf.**
- **Destruction files a subject-wide retraction into the pool of whoever was there** — the site
  that held it or the figure carrying it, read off the slot. Nowhere files nothing. The hold that
  held it now answers unknown while a hermit and the shared prior still answer with the census,
  which is §7.3 being a retraction rather than a broadcast, demonstrated rather than asserted.
- **The mutation check was run, not assumed:** rewriting the door to drop the record alongside the
  item turned eight tests red, including both done-criteria and the removal scan. Reverted and
  re-verified. `DATA_VERSION` 8 → 9, `V8_CODEC` frozen.
- **AR11 — a copy is an object.** One artifact per act of copying: own id, own name from the
  object register under a *copy* occasion, own dated creation. The mint returns through the door
  that already existed, **so the mint count went from one to two rather than the ledger gaining a
  second way in.**
- **The volume ordinal was not the migration.** It is persisted on items, and it means *which part
  of a long work* — not which copy. It stays; no item migration was needed, and old books carry no
  component and remain ordinary unnamed books. The hunch that flagged it was wrong about which
  field carried the risk.
- **The real migration was the one-object-per-work rule, in three places at once** — the save
  codec's duplicate rejection, the by-work index, and the install. **All three were correct while
  a work's only object was its manuscript, and copying is what made them wrong.** Any save holding
  a copy would have failed to load. The index is many-valued and ordered by id; the lookup became
  plural. This is the second time in this entry that a rule true of one-row histories broke on the
  first producer of many.
- **A copy with a record was being shelved twice.** A site's holdings fold its records *and* its
  copy events, so once a copy had a record of its own the event stood in for it a second time. The
  event is now counted only where it made no object — **which also buys something the event alone
  could never express: a copy that has since moved or burned stops being counted where it was
  made.** §8.1's *the relation is held by a third party* turns out to be load-bearing rather than
  decorative.
- **Two identical anonymous copies in one site-year no longer collapse at commit.** They carry
  distinct ids, so both install. Arguably a fix to a lossy dedupe; **it will change generated
  worlds**, and AR15 should compare whole runs rather than totals for exactly this reason.
- **Both clocks mint, and the cost is now committed rather than estimated.** The resident ledger
  and the census grow by the founding's whole copy count. The alternative — making generation
  copies a lesser kind of thing — was refused because *the interesting copy is the old one*: a
  two-hundred-year-old volume in a ruined library with its own name and trail is what the
  literature layer exists to produce, and the live scribe is the decorative case. **If the
  measurement comes back large the lever is the copy rate or a bound per work, not a second class
  of artifact.**
- **AR12 — §8.3 was not already satisfied, and the investigation is the finding.** Smelting is
  safe by construction, as expected. But vanilla assembles a whole class of results by applying
  the input's own component patch to the recipe's template through one shared helper, and **two of
  those recipes do not consume their input** — cloning a named book or duplicating a named banner
  would have left two live items pointing at one record. **The multiplication this section
  declines was reachable in the shipped game with none of our code involved.**
- **The cut is made once, at the shared helper, so it covers the class rather than three
  recipes** — and a jar scan pins the inheriting set at exactly eight, so a ninth arriving in a
  future version is a failing build naming the new class rather than a silent second copy. This is
  the first guard in the project aimed at *the base game changing under us* rather than at our own
  drift.
- **What is narrowed is a patch, not an item** — a description of a thing that does not exist yet
  — so §11.2's latch is untouched and *nothing clears the flag* still asserts an empty set. **No
  guard was rewritten to accommodate the change**, which is worth recording precisely because the
  alternative was available and would have looked reasonable.
- **Transformation is a log, not a field** — a thing can be reforged more than once — naming both
  ends and refusing a row from a form the object is not in. The upgrade path writes the new item's
  reference itself rather than trusting vanilla's copy: **inheriting it would have kept the name
  looking right while the record described a diamond sword forever.** `DATA_VERSION` 9 → 10.
- **The cut costs four transformations, and the direction was chosen rather than defaulted.** A
  named shulker box dyed, a map extended, a firework star faded, a shield decorated all now come
  out ordinary. **Multiplication is permanent and systemic; a lost name on a shulker box is
  neither.** Each closes by being added to the transformation path, and all four are flagged in
  §12 rather than left to be discovered in play.
- **AR13 — two of three founding triggers wired; deity generation is held, and §9.1 said it was
  built.** Nothing in the tree forms a pantheon: the annual cycle's religion step is a declared
  no-op, and the only other mention is the divine tongue naming pantheons as something it will
  need. **AR3 built the naming half, and the naming half is not the trigger** — a thing that can
  be named is not a thing that happens. **This is the second layer this entry has found listed as
  existing and not built**, after civilizations. No producer was invented.
- **Each mint stamps the occasion it minted for, carried from mint to install and never stored.**
  No record field, no migration, and **nothing downstream can start deciding things about an
  object from why it was named** — §1.1 held shut from the other side rather than by convention.
- **The founding counts by act, never by object.** A tally sorted by what the records turned out
  to be would be the forbidden sweep arriving as a statistic — and would answer wrongly here in
  any case, since both live triggers produce texts carrying a work. The report refuses a breakdown
  that does not sum to its total, and the key set is asserted to be exactly the two, **so a
  placeholder producer arrives as a failing test rather than as an unexplained number.**
- **The naming question was settled from output, not from argument.** A founding's names were
  dumped: copying makes 172 of 206 named objects, and the general register gave 48 of them smith
  compounds — *Goldbane*, *Forgebreaker*, *The King That We Left*. Those lines are the register
  working correctly; **a world where a quarter of its libraries hold *Bloodbreaker* has spent them
  on the wrong objects.** The compounds stay where combat will want them and copying took its own
  register, which now reads *The Aged Hammer*, *The Stone It Kept*, *Gem of the Stony Star*. **No
  Java changed** — which is the claim AR3 made when it built the per-occasion lookup, tested here
  for the first time and holding.
- **Composition draws no object register at all** — a manuscript is known by its work — but still
  carries an occasion, since the count is keyed on the act rather than on what was produced.
- **The two corpus guards were widened from the general register to every shipped object
  register**, found by prefix: a trigger's own register is exactly where a book line is easiest to
  paste in by mistake.
- **AR14 — the held markers carry their own debt.** Each scans for what the closing work would
  have to add and fails differently if it finds it, naming the test to write. **A marker that only
  printed a sentence would keep printing *still held* after its branch landed**, which is the
  failure mode this file's `fail(...)` convention was one step short of covering. Mutation-checked
  by re-pointing each pattern at something the tree does have.
- **The combat and intrigue marker checks the build rather than a fixture, deliberately.** The
  founding-trigger test pins the occasion key set of one region across three centuries, so a
  producer wired but never fired *there* would slip past it. **A fixture can only see what it
  runs.**
- **Nothing in the shipped source files a claim of any type — not only the two held ones.** The
  treasure path is exercised by tests alone. That is §12's repatriation block seen from the other
  side, and it means AR5's doors have still never been called by anything that ships. Recorded,
  not fixed.
- **AR15 — an env-gated artifact census, comparing whole runs rather than totals.** One sorted
  line per object to a digest keyed by seed, size, density and year count, with **the id last
  behind a tab, because artifact ordinals shift when an unrelated mint touches a counter** — the
  first field compares worlds, the whole line compares runs. Byte-identical across two runs of the
  shipped world.
- **The census OOM'd the shipped world twice and was restructured rather than given more heap.**
  The figure ledger dominated and none of it is an artifact question, so the commit stage was
  dropped; then a ledger per region with a streamed digest, **which is sound because the artifact
  layer holds no cross-region state during a founding.** Verified by reproducing every number of
  the whole-ledger version exactly on a small world — the check that makes it a restructure rather
  than a different measurement.
- **The self-containment rule is enforced structurally, not behaviourally.** Two source scans
  assert `Claimants` and `Census` import from the id package and nowhere else. A resolved claimant
  cached on the record would pass every behavioural test until a region dropped its claimant side
  — which is precisely the failure the rule exists to prevent, and it is invisible to any test
  that does not drop one.

### Fixed

- **The ledger's re-commit no-op was wrong for every history longer than one row, and the chains
  found it.** It recognised a replay by destination alone — correct while an object's whole
  history *is* the row being replayed, and wrong the moment there is a second, since a book
  bequeathed and then buried sits at the end of its trail and replaying the head matches neither
  end. The second commit threw. It now also asks the log whether the row is already recorded.
  **One real case is lost to that and is stated in the javadoc rather than left to be found**:
  the same hand-off twice in one year writes into a log already holding an indistinguishable row.
  This is a defect in AR1-era code that only a producer of multi-row histories could surface,
  which is the argument for building producers early rather than the reverse.

### Measured

Shipped world — seed `0x5eed0fdec15105`, medium/normal, 300 years, 614 civilized regions, 9s.

- **235,274 named objects.** Composition 35,231 (15.0%), copying 200,043 (85.0%).
- **99.7% end kept at a site.** 601 nowhere, 1 carried, nothing destroyed.
- **603 move rows over 602 objects — 0.3% of the ledger ever moves.**
- **Zero claims of any type**, which is AR14's source finding arriving as a number.
- **The world's map is right about 234,672 of 235,274 objects on day one.** Staleness median 71
  years, maximum 298.

**The copy cost was committed on an estimate and the estimate was low.** The scope question put it
at *tens of thousands*; it is 200,043, and copying is 85% of an always-resident ledger. The
decision stands — *the interesting copy is the old one*, and a second class of artifact was the
wrong lever — but **the cost is a measured number now rather than an accepted risk**, and the
levers named at the time (the copy rate, a bound per work) are the ones to reach for if residency
becomes the pressure. Nothing forces that yet.

**The movers are effectively one branch, and it is the degenerate one.** Of 603 moves, 601 are
*lost — its holder lived at no site*, two are bequests, and **nothing ever scatters**. Since
finding only picks up scattered objects, **that producer cannot fire in this world at all.** AR7
shipped three movers; the measurement shows one firing into the nowhere case, one firing twice in
three centuries across 614 regions, and one structurally unreachable.

The implication points away from the artifact layer: **nearly every author still holding a book
when they died had no home site.** That is a fact about the founding rather than about artifacts,
and it would have stayed invisible without a census — which is the argument for census tasks
stated better than any earlier one stated it.

**The pre-AR11 comparison is reconstructed rather than run**, and the report says so: that build
is not in the tree. Objects then 35,231 against 235,274 now; copy rows 171,914 against 200,043,
the difference being **28,129 acts that shared a work, site and year and would have collapsed at
install.** An id-keyed diff against that world would read as total churn, which the report states
rather than leaving to be discovered.

### Notes

- **Wear immunity is not adopted, and it is a real divergence.** DF's artifacts never accumulate
  wear and take no temperature damage. Ours wear like anything else — enchanting stays the only mod
  source of increased power, and an unbreakable item is a stat. The untranslatability argument is
  available and should be stated rather than assumed: DF's immunity exists so attrition cannot
  delete history at random, and **we get that protection for free** because the record is
  independent of the item and survives it. DF's own split is the same one — attrition can never
  destroy a named object, events always can — and only the mechanism differs.
- **The civilization layer is a shell, and this was found by asking a scoping question rather
  than by building against it.** `Civilization.founded` has six call sites, all tests; a real
  world's civilization list is always empty. Sites are founded from a mask over the map — a set of
  region coordinates, not a roster of polities — and pick a people at random per site, so
  neighbouring villages can differ in race. Figures carry a home site and no affiliation, and the
  region worker could not ask for one anyway, since it holds no chronicle by design.
- **Attaching a civilization is therefore not plumbing.** Nobody has decided who mints them, at
  which tier, how many, or how the site–civilization–race triangle resolves. **The fork that
  decides the rest is whether civilizations are a function of the seed or a function of the years
  run** — a world-tier pre-history civilization cannot be read by a worker that holds no
  chronicle, which is the same constraint that put site founding where it is.
- **Repatriation and sacking are blocked a layer further out than this entry predicted.**
  Repatriation needs somewhere to haul a treasure *home to*, and nothing in the tree attaches a
  civilization to a site or a figure. Sacking needs a conquest to have happened and a destruction
  event to record it with; the worker holds no history for the first and the ledger has no event
  type for the second. **So AR5's claim doors still have no caller** — the task list predicted
  repatriation would be their first, and that prediction was wrong about which layer was missing.
  Both rows carry their prerequisites rather than being stubbed.
- **A behavioural gap stayed open rather than being closed expensively.** No unit test can flag a
  stack — the registry cannot be class-loaded without the mod loader, the same wall AR2 hit. An
  attempt to make stacks constructible by baking components from the vanilla registries worked and
  then exhausted the test worker's heap in a full run; **it was removed rather than raising the
  heap limit.** The jar scan carries the claim more strongly in any case, since it covers every
  recipe in the class rather than the one a test would have exercised. A debug subcommand walks
  the door live, following AR2b's precedent.
- **The live copy clock mints nothing, and nothing calls it.** Copying in play is a ledger
  operation with no world behind it, and the mint needs a stack. Rather than build a speculative
  live mint, the event is logged object-less with the gap stated at the call site. It costs
  nothing today — that path is reached only by tests.
- **Nobody is credited as copyist, and §8.1 was the thing that was wrong.** The design said the
  copy's creation credits the copyist; the founding names places and knows no person at the moment
  of copying, and crediting on the live clock would have required a maker argument on the door
  §7.4 makes unbuildable. The creation now records *that this volume was made, here, then*, and a
  copyist — where one exists — sits on the copy event and is reached by a join. **This is the
  second place the founding has turned out to know places where the design assumed people**, which
  is worth carrying into the civilizations entry rather than rediscovering there.
- **Nothing in play calls the destruction door yet, and §7.2 is satisfied by an absence.** The
  wear and fire entry points are vanilla's and unhooked — two mixin sites, a second concern, and
  with no plain-suite coverage for the same reason the mint had none. *No immunity code exists* is
  now literally true, which is what §7.2 asks for; what does not exist is the wear itself reaching
  a named object. Recorded as its own item rather than folded into AR10 being done.
- **No civilization on the destruction event, though §7.4 names one beside the hand.** It would
  have neither writer nor reader — nothing attaches a civilization to a site or a figure — and its
  only producer, sacking, is blocked on that same layer. A scan asserts it has not landed early.
- **`TombstoneLedgerScaleTest` failed again — sixth version — but was checked alone rather than
  assumed.** That is the first time in six that the flake was verified rather than recognised, and
  it is still the one item in this file fixable in an afternoon.
- **The census and the claim ledger's shared prior are the same idea, and must not become two
  stores.** `HolderId.common()` in the built claim ledger already expresses *what everyone
  believes absent better information*. The census is stored on the record as §3.1 specifies, but
  **when composition lands it must seed that prior rather than sit beside it.** Two structures
  answering one question is the drift pattern this file names repeatedly; recorded now, while it
  is one line in a design document, rather than after both have writers.
- **There is no second name field.** The existing generated title serves — set, line, binding,
  seed, rendered per language. **Open, and it lands on AR3:** whether a title-tuple reads
  correctly for a crown or a sword, or whether the generator needs a second register for objects
  that are not works. This is a question about the corpus, not about storage.
- **Families are keyed by the head figure**, because no family id exists and minting one would be
  deciding what the races rework decides. The list ships empty and is correct while every claim is
  Treasure.
- **The four failures are named markers, not unclassified reds.** ~~Established by import check,
  weaker than a bisect.~~ They are D8's cross-site copying, C1b and C4c — deliberate `fail(...)`
  calls naming what closes them. **This is exactly the property the versioning policy was written
  for**: a suite red on purpose stayed legible to a second reader on a dirty tree where bisecting
  is unavailable, which is the case D4b could not make. 1,356 tests, no other failures.
- **The mint cannot be exercised from the plain suite, and this is a real gap rather than a
  missing test.** Loading the registry class in the `test` task dies during class-init —
  implemented via mixin — so nothing outside a server can touch the component. The mint is
  **structurally guarded and behaviourally unexercised**; its first real run is a server start.
  Probed rather than assumed, which is the right handling. The coverage belongs at a debug command
  that names a held item, and that is now AR2b — recorded rather than left as an intention, since
  a door with no behavioural test is precisely what the literature layer's unreachable half was.
- ~~**AR2b is built and its done-when is unmet.** The mint is still structurally guarded and
  behaviourally unexercised.~~ **Observed live, all three clauses, in the log**: a diamond pickaxe
  named and resolved back by id; a second attempt refused against the existing id; a stack of
  eight refused. The sentence above was the reason AR2b existed and is now false — struck rather
  than deleted, so the sequence stays auditable.
- **But the coverage does not regress-guard anything, and the row narrows rather than closes.**
  It is hand-driven, not in CI, and nothing re-runs it on the commit that breaks the mint. **What
  was proved is that the guarded door opens — a one-time fact, not a standing check.** The source
  scans remain the only thing that fires automatically, and they assert the door's *shape*, never
  its behaviour. Stated because the failure mode here is a changelog that reads as if a gap were
  closed when what closed was a question.
- **The four failures are now established by removal rather than by reading.** Re-run with the
  command removed and its registration reverted: the same four. That is a stronger instrument than
  the import check this entry used earlier, and it is the closest thing to a baseline available
  while the tree carries roughly 210 uncommitted files.
- **`TombstoneLedgerScaleTest` failed again — fifth version.** A wall-clock benchmark asserting a
  complexity class, passing alone and failing under parallel load. It is now being reported as
  known-flaky in successive task outputs without being read, which is precisely the outcome the
  original entry worried about. It remains the one item in this file fixable in an afternoon.
- **Appearance-level misattribution is original, not adopted.** DF declares a three-way identity
  split on incidents (true / observed / named-if-known) and **never writes two different values into
  it** — every writer stamps all three from one source. So it is weaker than a built structure with
  no reader; it is a schema shape that was never populated. What DF actually runs is one level up
  and narrower: a binary name-level awareness test, *do we have a name for this figure or only a
  list of appearances they were seen under*. **That is what we adopt.** Misattribution proper is
  cut — it is a nightmare where it already exists on the book side, and it would need a face system
  we do not have.

---

## [Unreleased] — Knowledge: discovery and professions

**Flag zero is solved.** Nothing built yet; this section is the design record until it ships.

### Research
- **`scholar_knowledgest` is not 14 bitfields — it is 14 bitfields plus an in-progress research
  project.** `knowledge_goal_category` (init −1), `knowledge_goal`, `research_points`,
  `times_pondered`, in `sizeof 0x54`. Every earlier pass read the flag words and stopped, which is
  why the origin looked missing: **the thing that mints knowledge is a field on the figure, not an
  event elsewhere.**
- **The ponder dispatcher is stage 11's scholar pass, already on file under another name.** Each of
  its nine profession arms **tail-jumps** into a per-discipline research function — `e9`, not `e8`,
  which is why a caller scan reported zero. Structural proof: one `ret` and nine `jmp`s, so the
  discussion partner is optional and **research always runs on an eligible path**.
- **The preconditions are tiny, and that is the point.** A 1-in-48 annual roll, a figure with
  skills, and a profession among the nine. An exhaustive call census returns eight distinct callees:
  the path reads **no entity, no site, no book, no second figure, no personality, and no
  pre-existing flag**, and allocates a virgin record itself. Discovery bootstraps from nothing,
  which is exactly what flag zero required.
- **The civ scholar flag is not read here either.** No `historical_entity` is touched at all, so
  discovery is ungated at civ level exactly as authorship is. Added as a negative to the standing
  open question rather than closing it.
- **Flag choice runs a real prerequisite DAG.** Uniform draw, ten tries, over a per-discipline table
  of every declared bit — 312 total, matching df-structures' counts exactly. Each candidate is
  rejected if known, else requires a named predecessor bit already set; root topics always pass.
  **Cross-word edges exist**, so the world's first scholar can only land on a root topic.
- **Rate.** `research_points += skill_points + 100` per ponder; chances `min(10, points/T)` with T
  by tier; 2% each, so ≤18.3% per ponder. **No per-figure cap** — nothing analogous to the
  three-work limit. A 2% abandon roll, a forced abandon past 99999, and `category` resets to −1 on
  success: one discovery per project.

- **Profession is written by exactly one function, and no figure is born with one.**
  `skill_profilest` is lazily allocated like `info` and `known_info` — the same posture the
  enrolment census found — created as `STANDARD` plus the caste's raws-declared natural skills, and
  overwritten later. Verified by a byte-level scan narrowed through provenance, with the scope
  caveat stated rather than glossed: 16-bit stores only, the 32-bit case excluded by reasoning.
- **Assignment is worldgen stage 10: a figure at random, then a profession at random from a flat,
  equal-weight menu of at most fourteen** that the civilization enables — gated on entity raw flags,
  entity flags, a commerce threshold, non-empty deities, and a non-zero scholar flag.
- **`entity_scholar_flag` has a consumer, and the expected third negative reverses.** The SCHOLAR
  arm re-draws uniformly over the civ's nine scholar bits — philosopher through geographer, doctor,
  engineer — bit-exact against df-structures. **So discovery is civ-gated after all, transitively,
  through who may hold the profession.** The ponder-path negative still stands verbatim — nothing
  there reads an entity — but the gate lives one level upstream.
- **Vanilla's species split falls out of that for free.** Dwarves declare all nine disciplines,
  elves four, humans declare none and derive theirs from their values, and **goblins and kobolds
  have a zero scholar flag and produce no scholars at all** — so no discoveries and no books, from
  data rather than a special case.
- **Profession is a career, not a birth property.** Every change mints a job-change event, dated and
  located. `NONE` is never passed — losing a profession means `STANDARD`. And **taking office erases
  it**, so a scholar who becomes a noble stops writing.
- **Rate, honestly split.** Conditional on being drawn, SCHOLAR is roughly one slot in eleven —
  7.7–12.5%, about 0.9% per discipline for dwarves. The absolute population fraction is **not
  inferable** from the code; both the quota shape and the candidate filter are logged as open with
  settle-by steps rather than estimated.
- Two label corrections: PROPHET is 131, not the 132 on file — an old count treated `NONE = -1` as a
  position. And prophets have no special trigger; prophet, pilgrim and monk are pushed together
  whenever the civ has gods, which is why no raws token exists to find.

### Notes
- **The ordering is now fully specified and it is one chain.** Civ scholar flags → stage-10
  profession assignment → the ponder loop → knowledge → the scholarly subject engine, knowledge
  grants, C5f's gate and its domain-matched mask. C5f's blocked precondition is the *first* link,
  not a separate blocker.
- **The number C5f wanted exists now.** Ours admits everyone alive: 2,600 figures, 1,295 works. DF
  admits scholars only, at roughly a tenth of drawn professions, then one ponder per figure per
  ~48 years. **That is the difference between a literate class and a literate world**, and it is the
  measurement the profession gate should be judged by.
- **A prerequisite DAG is not our directory tree — settled, §2.9.** §2.5 makes the directory layout
  *be* the tree so nothing can disagree with it, and DF's edges cross word boundaries, so the graph
  is not derivable from the hierarchy. **The predecessor is named in the flag's own file**, one per
  flag, with a load-time check that it resolves and the graph is acyclic. A separate edge list was
  rejected as a second structure that must agree with the first — the drift this project keeps
  hitting — and a pack removing a flag would leave a dangling edge. **One predecessor, not many**,
  matching DF's single-named-bit tests: prerequisites stay a forest, acyclicity is trivial,
  authoring is one line, and widening later is easy where narrowing after packs exist is not.
- **Research state persists on the figure.** Four new fields, so a `dataVersion` bump — and unlike
  C1e's, this one has a writer from day one.
- Discovery has no cap, and ~~authorship has three~~ **authorship has none either** — the D series
  deleted ours after finding DF's gate counts carried artifacts rather than works. Production is
  bounded by the profession gate and the 1-in-48 roll on both paths, not by a per-figure limit.

### Open
- **C7 — the 150/18 title corpus.** Not blocked by anyone; **held on purpose** until subjects
  resolve, because every title is currently the `[NOUN]` fallback and the frames would be judged
  against noise. Recorded because held-on-purpose and forgotten look identical after six weeks.
- **C1e — the second field.** A composed poem has nowhere to record which specific form it is in.
  Blocked on a form generator, and the profession census reclassified it: repertoires are
  **inherited from the entity**, so this needs an entity-level form registry rather than anything
  per figure.
- **C5f — the profession gate.** `ScribeListProducer` admits everyone alive where DF admits nine
  scholarly professions at one year in ten. Blocked on the **races and professions rework**, which
  Entry 38 is the closest home for — its occupation layer already carries Scholar and Scribe, and
  the building-scoped/civ-scoped distinction the rework must preserve. Note that DF has *three*
  layers where the entries cover two: position (Entry 9), occupation (Entry 38), and a single
  `profession` career field that no entry covers and that is the one gating authorship.
- What fraction of a world's figures end up holding anything is unmeasured — it needs a save-side
  count no parser can currently do.
- Whether knowledge is ever lost — culled, forgotten, or pruned with the figure — was not answered.
  We tombstone rather than delete, so if DF drops knowledge on death that is a divergence to notice
  before building on top of it.

---

## [0.8.0] — Literature: the composer

Entry 2's second half, with Entry 2b as its consumer. **2b was closed as design and closed as
code** and had never run in a world: it describes how a title is built *from a subject and a form*,
while where those come from is Entry 2's material, and Entry 2 shipped that with placeholders. The
second time that entry half-shipped — 0.1.0 landed only the content/carrier split, and 0.5.0's note
says so.

**This version's suite is red on purpose.** Three markers call `fail(...)` naming what closes them,
and two tests sit `@Disabled` behind them. All five wait on one read of DF's form chooser:

| Marker | Closes with |
| --- | --- |
| `theFacetPairingIsCensused` | C1b — which facet admits which of six forms |
| `everyShippedFormIsAdmittedBySomeAuthor` | C1b and C1c — ten forms no author can write |
| `theKnowledgeToValueDerivationIsCensused` | C4c — which knowledge admits which value |
| `eachFacetAdmitsTheFormDfAdmitsItBy` *(disabled)* | C1b |
| `aFoundingProducesAnUntitledLetter` *(disabled)* | C1b |

### Scope

In: form choice from the author; both subject engines; the values agenda; wiring
`TitleGenerator`; `letter` as the sole untitled form; the 150/18 title corpus; full title on page
one.

Out: belief producers (§53 owns rumour propagation, and §2.9's first open row has said so since
0.6.0); claims about things that do not exist; NPCs who knowingly lie; noun table depth, blocked
on site and event type registries.

### Added

- `FormCandidates` — §2.4's rule. Unconditional `guide`/`essay` seed at weights 1 and 10, then
  facets above 60, then knowledge branch (history 6, astronomy 2, geography 1, philosophy 2), then
  the known-forms vector. **Weight is a field on the candidate, not repeated entries**, so an empty
  record yields a two-element list rather than an eleven-element one — the floor is genuinely two.
- `Forms`, a seam beside `Titles` and `Judge`. `Records.knowledge()` returns `Optional` because
  that is the only place *no record* and *empty record* are still distinguishable —
  `KnowledgePoolData.pool()` collapses both to `EMPTY`. `Forms.unlearned()` is what `RegionScope`
  wires: region figures have records and those records are empty.

- `everyShippedFormIsAdmittedBySomeAuthor` — the converse of the existing datapack-direction
  check, which passes happily while a shipped form sits unwritable. Red, naming ten: four with no
  row and the six the empty facet row withholds. Both sets close on **one** read of DF's chooser,
  and the failure message says so.

- `sim.event` — `Event` and `EventLog`, the row and the read seam. **No event log existed**; the
  0.6.0 guard named the package ahead of it, exactly as its javadoc said. Related objects sit in
  one flat list because the gate is three membership tests and a field per kind is three questions
  that can drift apart.
- `NarrativeReferences` and the `References` seam. `refs[0]` SUBJECT, winner's other objects as
  CHARACTER. Reads no year and **consumes no draw** — an engine taking a draw would make the mere
  existence of an event log change what form its author wrote in, a reproducibility bug that moves
  no counts.

- `ScholarlyReferences` — §2.4's second engine. Discipline from held branches, flag uniformly from
  the bits set in it, one `SUBJECT` reference carrying `flag.grant()`. Undeclared bits dropped
  before the draw, so the draw is over facts rather than facts and holes.
- `References.about(author, form, random)`. The discipline→form coupling is honoured **backwards**:
  the form is drawn first, then the engine asks which disciplines could have produced it. A star
  chart is about astronomy. `FormCandidates.under` extracted so the pool-level and category-level
  branch questions cannot disagree.
- **§2.5's knowledge grant is reachable.** Composed through `RegionLibrary`, read through
  `Reading`, the reader's pool afterwards is exactly the granted flag — the first production
  construction of a `ContentReference` since the mechanism shipped in 0.6.0.

- `Agendas`, a fourth seam, with `Profiles` beside it. `arguing(...)` is a `default` so both clocks
  **append** rather than prepend — `refs[0]` is the subject and nothing may displace it.
- `ValueAgenda` — row, even coin, best-of-three on absolute strength. **Three draws always taken**
  once there is anything to draw from, so stream position does not vary with how many values a
  figure holds. Candidates walk sorted `Values.ids()`, never the profile map, which has no ordering
  contract.
- `values_agenda` on `ContentForm`, in data rather than a Java set, so a pack adding a 27th form
  can declare whether works in it argue.
- **Personal tier only.** An inherited strength is one the whole culture holds, so two scribes of
  one town would argue identically — a cultural readout with extra steps.
- **Absolute strength, and the reference records the type rather than the strength.** An author who
  despises tradition writes about tradition; what separates that from arguing for it is the author.

- `GeneratedTitles` and a `Titles.Subjects` seam; `RegionTables` carries `ContentForms` and
  `TextSets` to the worker. `RegionScope` wires `region.tables().titles()`, `LiveComposition` gets
  `inWorld(...)`. **A generated world produces titled books for the first time.** A form with no
  title set returns empty before drawing, so untitled forms spend no randomness.
- **The success is hollow and is recorded as such.** Both clocks wire `Subjects.none()`, so every
  title in a generated world is §2.2's `[NOUN]` fallback — a random noun in a real frame. The
  pipeline is proven end to end and **no title is about anything**. Correct given an empty event log
  and unlearned authors; not to be mistaken for the feature working.
- The founding assertion `title().isEmpty() == form.isUntitled()` holds with its right side always
  false — an unlearned author draws only guide and essay, and `letter` needs a facet. **Third guard
  this pass passing on a premise narrower than its name.** An assertion over generated output only
  covers what generation currently reaches.

- `KnowledgePoolData.record(FigureId)` returning `Optional`, present iff a row exists, and
  `enroll(FigureId)` opening an explicitly empty one. **`enroll` is what makes the distinction
  real** — without it `record()` would be present exactly when the pool is non-empty, reporting a
  state the store could never be put in, and the collapse would have moved rather than closed.
  `pool()` still collapses both deliberately for callers that only ask what somebody knows.
- The codec round-trip test is what stops it being cosmetic: an empty record that does not survive a
  world load is a distinction true in memory and false on disk.

- `anEmptyAnswerSpendsNoRandomness`, on the `References` seam rather than on one implementation.
  Asserts against the **stream position**, not the answer — two streams from one seed, one handed
  over and one never seen. The composer's standing rule is now testable: *no stage spends
  randomness on a path where it produces nothing.* A stage that draws and discards is
  **reproducibly wrong** and passes every determinism test, so only stream position catches it.
- The existing `theScanIsDeterministicAndTakesNoDraw` caught neither injected mutant — it
  exercises the found-a-winner path, leaving the empty branch uncovered. A determinism test that
  never enters the empty path proves nothing about it.

### Changed

- `RegionLibrary.MANUSCRIPT` deleted. Both composers take `Forms` and **draw the form before
  taking an id**, so a refusal leaves no gap in the ordinal space.
- `LiveComposition.compose` returns `Optional`. The refusal reaches a player's figure exactly as it
  reaches a scribe, which is §2.7's property rather than a side effect.

- `BY_FACET` ships **empty**, deliberately. The facet row is live in worldgen —
  `Forms.unlearned()` derives real personality and applies facets in full; only the branch rows
  wait on the knowledge pool. **Form is stored on `WrittenContent` and the title set is selected
  from it**, so a guessed pairing does not merely mislabel the next book, it writes permanently
  wrong forms to disk and censusing afterwards repairs none of them. Same shape as 0.5.0's
  line-index defect: silent, plausible, baked into saves.
- The cost is accepted rather than discovered: with facets admitting nothing and worldgen
  knowledge empty, every worldgen book falls to the two-element seed at 11 essays to 1 guide. Six
  forms unreachable is a gap; six forms wrongly reachable is a save.

- The known-forms vector is **typed at the entry**: `PerformedForm(Kind, Identifier)`, one kind
  per performed type. A dancer is no longer admissible to `poem`. Kind is stated by the producer
  rather than inferred from an id — the only place it can be stated, since DF's three performed
  registries are not ours to enumerate. Admission walks `Kind.values()`, so order is a property of
  what an author knows rather than of the order they learned it.
- `PERFORMED_TYPES` derives from the enum instead of being listed alongside it. The second list
  was the thing that could disagree.

- The agenda asks for the author's knowledge record **before the coin**, where DF asks it. An
  author who has studied nothing never argues. **Absent and empty are one answer here** — nothing
  about values refuses, the work is still written — unlike `Forms`, where absent is a refusal.
  `Forms.Records` reused rather than a second seam, since a scope holding two suppliers could
  disagree with itself about one author.
- **Only the mapping-independent half was taken.** Under any knowledge→value pairing, an author
  holding no knowledge admits no values — so the gate is safe without the census while the
  candidate filter is not. The divergence that remains has a recorded direction: a scholar argues
  too widely, never an author arguing who should not.

- **Reading enrols its reader.** `enroll` fires inside the single `bookkeepsReadership` branch,
  before the readership record and unconditionally on the payload — one condition for both halves,
  so a form with no reading public admits nobody to writing either. This restores DF's relation,
  where `known_written_contents` is a *field of* the knowledge profile and being recorded as a
  reader and having a record are one act; our `ReadershipData` split had lost it. **Reading admits
  you to writing** — an event, not a policy.
- An assertion that a teaching-nothing read leaves no pool was **deleted rather than weakened**,
  since enrolment is exactly what reverses it. Its test kept its own point. A test whose assertion a
  design change deliberately falsifies should lose that assertion rather than have it widened into
  agreement.

- `Titles.title` takes the chosen references, so **subject-before-title is enforced by the
  signature** rather than by call order. Both clocks mint real reference lists; `List.of()` is
  gone from composition.
- **The forward guard was rewritten, not renamed past.** "Every file under `sim/narrate`" and "the
  narration path" had been the same set by coincidence; C2 broke it, since composition must read
  the ledger and lives in `sim.work` alongside `Pages`, which must not. The guard now names a path:
  the renderer in full, plus `Pages` for the event log only — it legitimately reads the figure,
  claim and recall ledgers. A self-test asserts the scan fires on `Pages` for a dependency known to
  be present, so a one-file guard cannot pass on a typo.

### Fixed

- `aPlayersWorkIsIndistinguishableFromAGeneratedOneInTheLedger` compared a player's work to a
  monk's and **was passing on a 10-in-11 coin flip**. With form drawn from the author, two people
  are supposed to write different things. Both clocks now compose for the same author, isolating
  the clock. Same class as the drain assertions in 0.7.0: a test asserting a property of the
  fixture's luck rather than of the code.

- `theFacetPairingIsCensused` fails deliberately and carries its own closing instruction.
  `eachFacetAdmitsTheFormDfAdmitsItBy` sits beside it, `@Disabled`, as the replacement.

- `everyShippedFormIsAdmittedBySomeAuthor` built its union over an author no generated world can
  reach — one holding a known-forms vector nothing produces — so the three performed types cleared
  the guard written to catch exactly their condition. **The union now spans only reachable states,
  and the unwritable set is partitioned by debt**: ten on the census, three on a producer. It reads
  13 where it read 10. A guard that quietly widens its own premise is green about the thing it
  exists to catch.

- The founding guard is renamed to what it holds and **asserts its own premise** — it counts
  untitled works, asserts zero, and names what to do when that stops being true. It fails the day a
  founding first writes a letter rather than letting a comment go stale. The general rule, on its
  third occurrence: **when a guard holds only under a premise narrower than its name, assert the
  premise.**
- Measurement corrected the premise too: the worker wires `Forms.unlearned()`, so the branch rows
  never open either. `dialog` is unreachable for that reason, `letter` for C1b's.

- **One untitled form, not two.** `dialog` declares `book_art`; `letter` is the only shipped form
  with no title set. DF's artistic mask includes Dialog and `letter` is the value its early return
  special-cases — the second untitled form was ours, carried since the first pass, along with the
  *letters and dialogs* phrasing in five comments. `exactlyOneShippedFormIsDeliberatelyUntitled`
  asserts the count, so a pack re-introducing one fails rather than drifts.

- A comment in `Forms` asserting the two were one state was true when written and had become false.
  **A comment asserting a fact about another file's behaviour goes stale with no signal**, unlike a
  stale comment about its own.

- The full-title-on-page-one half was **built and unasserted**: the clamp test ran against a fixed
  page stub and every work in the page suite composed untitled, so a change that truncated page one
  would have passed. Now asserted in the one place both halves meet, through a real text set written
  to the pack dir rather than a stub. **Fourth instance this pass of coverage narrower than its
  apparent scope.**

- The whole-pool fallback is now guarded by a test computing its eligible set from
  `branchesAdmitting`, so it tracks §2.4's table rather than today's membership. Mutation-checked
  in both directions.

### Notes

- **The title pipeline was not merely unwired — it was unfeedable.** Both minting sites stamp
  `dwarfcraft:manuscript`, an identifier matching no shipped set, so wiring `TitleGenerator`
  before C1 and C2 would have produced untitled books and read as a broken pipeline.
- **The 0.6.0 forward guard gets rewritten, not renamed past.** It keeps the event package
  unreachable from narration, which is correct and stays; it must name the narration path rather
  than the package, so composition may read the ledger and the renderer still may not. The working
  practice on guards applies to itself.
- **Clamping is a platform limit, not a choice.** Vanilla's title codec is `string(0, 32)`, so an
  overrun is a save error rather than a display one. The item name clamps with an ellipsis and
  page one carries the title whole. A `custom_name` component would dodge the cap and bake a
  second rendered English string into the save — what `TitleTuple` exists to prevent, and the same
  defect that stops redaction re-covering a bound stack.
- **150 instructional and 18 artistic, matching DF.** Not arbitrary: an instruction line has one
  slot, so its line count *is* its variety, and 17 of 26 forms route there. An art line multiplies
  through its adjective, noun, phrase and pronoun slots. Most of the gain arrives by 60; the rest
  buys the difference between rare and rarer, and "more typing" is not an untranslatability
  argument.
- **What books are for, carried here because this file is cited in place of §2.5 and §2.6.**
  Books point and do not track: no markers, no objectives, no completion state, no coordinates. A
  book can send a player to a lost city, and the game does not manage the goal — the thing you find
  is the acknowledgement. **Truth is the default**, because if books were reliably false players
  would learn to ignore them, and *because they are usually right, a wrong one costs something*.
  Wrongness has three causes: stale, secondhand, and deliberate. Sources are weighed by recency,
  proximity and corroboration, with no truth meter anywhere.
- **Two design gaps found and filed rather than fixed.** A `LocationClaim` needs a real record to
  be about, so a hoard that was never there has nothing to be wrong about — the false lead that
  costs a player a journey is undesigned. And §2.6 routes deliberate falsehood to the player path,
  so every NPC falsehood in the design is honest error; a figure who holds the truth and says
  otherwise has no mechanism and no DF precedent.
- **Two placeholders are live and neither is red.** `BY_FACET`'s pairing is invented, and four
  shipped forms — autobiography, comparative_biography, cultural_comparison, biographic_dictionary
  — sit in no row and compose never. Both are marked. **Marking is not tracking**, and §2.9 already
  names the pattern: *a named constant reads as resolved and will survive if not tracked*. That is
  what `MANUSCRIPT` did for two versions.
- **And both are currently unreachable, which makes them likelier to survive.** Worldgen wires
  `Forms.unlearned()`, so facets never gate anything there, and `LiveComposition` has no production
  caller until a player binds to a figure. So the invented pairing cannot produce a wrong book yet —
  it will begin the day a real pool reaches the worker, silently, with nothing failing.
- **`KnowledgePoolData.pool()` collapsing absent and empty is a latent trap.** `Records.knowledge()`
  preserves the distinction for this one caller. Anything else needing it will find the collapse
  first and the workaround second.

- **The performed types are unwritable in a real world, and the test that should say so does
  not.** `Records.knownForms` is a `default` returning an empty list with no override anywhere, so
  the vector is empty in every call in the build. `everyShippedFormIsAdmittedBySomeAuthor` builds
  its union over a *hypothetical* author — including one holding a vector nothing can produce — so
  Poem, MusicalComposition and Choreography pass the guard built to catch exactly their condition.
  **Thirteen forms are unwritable today; the test names ten.**
- **C1e was declined on its own precondition and that was right.** Adding the second field now
  costs a ledger version bump and a frozen V4 reader kept forever, to migrate saves for a field
  with no writer, no reader, and an invariant test that cannot mean anything until a vector is
  producible.

- **The record-keeping call.** This file cites §2.6 three times and carried none of it, so a thread
  reading only the handoff document concludes the fallibility layer is thin. Same for §7.2, §A7.1
  and §E8. A changelog that says *read the tree, not this file* still has to stand alone for
  intent.

### Research

- **Form choice gates on the author, not the civilization.** The composer refuses if the author
  has no knowledge record. The chooser then builds a candidate list — seeded unconditionally with
  Guide and Essay at weights 1 and 10, extended by personality facets above 60, by the author's
  own scholar knowledge bits, and by known poetic/musical/dance form vectors for those three,
  where the *specific* form is drawn from the vector. A civ-level scholar flag exists in DF and is
  **never consulted on this path**. This corrects §2.1, which had a civ inventing forms — that
  reading came from a design write-up.
- Both live options were wrong in the same direction. A uniform draw over 26 forms is not a
  simplification of DF's rule; **DF's floor is a two-element list**, and the essay weighting means
  most books are essays by construction.
- **Subject is picked first, and the title is generated from it.** A work with no reference cannot
  have a real title — placeholder references and untitled books are one defect, not two.
- **The gate is affiliation, not attendance.** Three relatedness tests — the author's id, an
  entity id, a site id — over a linear scan of the global event log, scored by importance, winner
  harvested for its other objects. A scholar who never left home may write about a war his people
  fought before he was born. **That is §2.6's secondhand book, falling out of the gate rather than
  arranged.**
- **Belief is not read on the composer path.** DF's rumour store is untouched there. "A book
  records what its author believed" is ours and stays — but it is bounded to the *body*. Subject
  choice is DF's and adopted unchanged.
- **One untitled form, and it is Letter.** Special-cased with an early return before text is
  appended and before substitution, so the string stays as passed in. Dialog sits in the artistic
  set and takes an ordinary title. Our second untitled form was our own.
- **No ordinal drift here.** `ReferenceRole` and `ReferenceTarget.Kind` both persist through
  serialized names; nothing reads their ordinals or declaration order. The one ordinal-keyed codec
  is network-only and comments that a disk ordinal would be wrong. Entry 2b's point 8 caveat does
  not bind us.

- **The three performed types are drawn like any other, and the shipped exemption was wrong.**
  `written_content_type` is one flat enum of 26 — Poem, MusicalComposition and Choreography sit
  beside Essay, Guide and Atlas — and `written_content` carries `type` *and* a separate
  `poetic_form` id (`comment='or musical composition or dance'`). A work in tumbling verse is
  `type = Poem` plus an id into another registry; **the specific form never occupies the type
  field.** Two independent places in df-structures, agreeing.
- The mistaken reading — that a work is written in a specific form *instead of* being a poem —
  would have made three forms silently unwritable forever, behind a **permanent named constant
  with a reason attached**. Everything else outstanding in this pass is a red test that returns on
  its own. This was the one shape that does not, and §2.4's own census row had said the right
  thing all along.

- **The eleven arguing forms, censused.** Mask `0x1c4778`, tested against the drawn type, bounded
  by a `cmp` matching its highest set bit; population count exactly 11, so the count is confirmed
  by the read that produced the membership rather than assumed by it. Short story, novel,
  biography, autobiography, play, letter, essay, comparative biography, cultural history, cultural
  comparison, alternate history.
- **Neither available guess was right, and this is the third time.** The knowledge-derived set
  summing to 11 was numerology. *Forms that argue* fails too — `dialog` is out, `letter` is in,
  both biographies are in. **The membership was never inferable from meaning**, which is the
  standing argument for censusing rather than reasoning.
- **A divergence the census surfaced.** DF filters the agenda's candidate values by the author's
  scholarly knowledge — 33 booleans built from `scholar_knowledgest`, one per `value_type`, and the
  tournament runs only over those. So *what* an author argues is constrained by what they studied,
  and an author with no knowledge record **never argues at all**. Ours draws over the whole personal
  profile. Filed rather than changed under a census task, and the knowledge→value mapping is itself
  uncensused.

- **There is no roster of who may write, and the premise that there was one is refuted.**
  `known_info` is lazily allocated by whichever event first has something to put in it — 25 sites,
  mostly discussion, witness and rumour; `hf.info` has 63. One site allocates both from nothing for
  any figure at all, purely to append a rumour. **Nobody was promoted; somebody was told
  something.** Record-presence is the composer's floor, never its filter.
- **The real authorship gate**: a switch on `skills->profession` over nine scholarly professions,
  one year in ten, each requiring a domain-matched non-empty mask — a philosopher who knows no
  philosophy is refused — plus `books.size() < 3`. ~~Our `MAX_WORKS_PER_AUTHOR = 3` matches
  exactly~~ — **wrong, corrected in the D series**: `books` is `inventory_profilest`, and the test
  counts *artifacts the figure is carrying*, not works written. The cap matched nothing and is
  deleted. The profession gate has no analogue and is what makes authorship rare rather than
  universal.
- So `Forms.unlearned()` at region scope is **faithful, not a stopgap**, and the founding was never
  at risk from wiring the real store.
- **`knownForms()`'s producer found.** Stage 12 copies the entity's performed poetic, musical and
  dance forms wholesale into the figure — a repertoire is **inherited from the group, not invented
  per figure**. C1f's empty row is blocked on a form generator, not on a missing decision.

### Open

- **Nothing yet explains flag zero.** Reading needs a book, discussion needs a knower, and the
  entity copy moves no scholar flags — so what mints the *first* scholarly knowledge in a world is
  unaccounted for. Everything downstream of it — the scholarly subject engine, knowledge grants, the
  domain-matched profession gate — waits on a producer nobody has found. Same shape as the belief
  layer having no producer, and logged with a settle-by.

---

## [0.7.0] — Births, marriage, lineage

Entries 3, 3b, 3c, 3d, 18, 19, 49, 51. Built and measured; the birth pipeline
runs end to end with nothing rendered anywhere.

### Scope
Entry 3, Entry 3b, and Entry 51's marriage half. An entry is implemented at the
depth *it* reaches, not at the depth its successors reach — later entries refine
and propagate, and pulling their content forward silently commits to design that
hasn't been read yet. Two exceptions, both because Entry 3 does not stand up
without them: 3b supplies the subject the mixer operates on, and 51 supplies the
couples the birth guard tests.

In: three-condition birth guard (same site, same race, opposite sex); identifier
bulk-copy; culture with a father fallback and the self-seeding root; the gene
mixer and both models; the no-parent uniform roll; the parent/child link with
prose read off it; deed counters; honour thresholds; heritability confined to
appearance and colour; two-phase marriage scheduling and the spouse link; the
death-year rework.

Out: processing-parent copy semantics, the three-roll blend weight, the
worldgen/live split, pregnancy genes (18); counter crediting rules (3c);
battlefields (3d); the honour evaluation algorithm (19); family trees (49);
aging (51).

### Marriage — Entry 51's first half only
- Two-phase scheduling: propose, then **re-validate from scratch** on a day up to
  a year out. A year is long enough for either party's situation to change, and
  the re-validation is the point of the design rather than a safety check.
- Orientation read from flags, not a hardcoded opposite-sex rule.
- Age-gap tolerance widens with age rather than being a flat cutoff.
- The lover relationship stays entirely independent — it neither fast-tracks a
  marriage nor is required for one.
- **The eligibility gate ships only the conditions whose inputs exist.** Race
  match and age gap have them. Orientation and the absence of a spouse link
  arrive with this work. Caste exclusions, prisoner links and deity spheres have
  no substrate here and are recorded against their entries rather than declared
  inert — a gate condition reading a field nothing writes is the same defect as a
  field nothing reads.

Entry 51's other halves are not in scope: aging is appearance-only and belongs
with the appearance work, and death is already shipped — see below.

### Added
- **§A7.2**, amending §A7.1 in §A6.4's manner. The original keeps its text
  verbatim and is marked amended rather than rewritten; the sibling clause permits
  a derived death year, gives a real cause landing first an unconditional and
  immediate win with no write-back and nothing recorded as a prediction, and
  restricts the derived year to figures still alive. It carries the two-jobs
  argument, the false-premise point, and the standing-rule reason it was
  re-openable at all.
- `NaturalDeath` — uniform across the race's declared range, both ends reachable,
  keyed on figure identity. **The world seed is already inside the identity**, so
  nothing has to hand the universal pass a world it deliberately cannot see.
  Package-private, so the compiler enforces what a scan would only report.
- A race now survives what happens to its villager. Two Fabric hooks and no mixin:
  a conversion carries the race onto the new entity and drops the old row, and a
  villager's death forgets it. **Verified in bytecode rather than assumed** —
  conversion builds a fresh entity and never copies the uuid, both zombification
  and curing go through it, and the conversion fires before the death hook, so the
  carry always runs first. That ordering is the one thing whose inversion would be
  silent, so it is a test rather than a comment.
- The carry drops the old row itself instead of leaving it to the death hook,
  because only one of the two conversions is a death: curing discards the zombie
  villager without killing it, so nothing else would ever come for that row.
- Guarded on whether the conversion discards the original, so a creature that
  splits on death does not hand its race to the half that walks away. A second
  creature is not the same person.
- *Still leaks:* a villager removed without dying and without converting — a
  discard from another mod or a command — leaves a row behind. Harmless, since
  uuids are not reissued, but the no-unbounded-growth claim holds for vanilla
  paths rather than all paths.
- Race as villager data — one row of villager uuid to race id, in its own store at
  version 1, sorted so an unchanged table re-encodes to identical bytes,
  duplicates refused at the format. Nothing extends the villager and nothing
  registers an entity beside it, asserted by scan.
- **The race is stored as an id, not a resolved race**, so a row written under a
  race a pack has since removed still reads. And the table hangs off the overworld
  rather than the villager's level: a villager keeps its uuid through a portal but
  is rebuilt as a new entity, so a per-level table would lose its people on a
  nether trip.
- Assigning a conflicting race throws rather than overwriting. A villager whose
  people changed under a player is a bug upstream, and overwriting would surface
  the symptom far from the write.
- Deed counters as a declared table loaded from data, with an empty registry
  rejected — the shipped stages tally unconditionally, so empty would mean every
  write landing on an undeclared name. Three ship: a beast slain, a work composed,
  and the one the v1 save migration writes.
- **A counter's body must be empty and any field fails the load.** Nothing reads
  it, so a threshold written there would look like tuning that had taken effect.
  That is where honour thresholds go once positions exist.
- The guard runs **both ways**: a declared counter with no writer fails, and a
  stage tallying under an undeclared name fails. A second test forbids inline ids
  at write sites, since a producer built that way would be invisible to the scan.
  Verified non-vacuous by adding a counter and watching the build break.
- **Conception and birth, two drains, and a child now exists.** Both are ordinary
  stages of the cycle, now eighteen. The conception hop re-runs the whole
  enrolment plus one condition the enrolment cannot express — that she is still
  married to the man the booking names — snapshots the father's genes and books a
  birth for the following year; the birth hop drains those and calls the
  procedure.
- **The hops deliberately re-validate different things.** The birth hop asks about
  the mother and nobody else. Re-running the enrolment there would ask whether she
  is still married to a living, co-located husband, and would refuse a child to
  every woman widowed inside her own pregnancy — which is exactly the case the
  gene snapshot exists to serve. A father who dies after conception still has a
  child, with his genes, to the byte.
- Both drains require both ends in scope even though the birth asks only about the
  mother, because a child is minted holding a father link and the commit stage
  refuses a lineage whose parent is neither committed alongside nor already
  recorded. Same precedent as the marriage drain, and it is what makes eviction
  between hops safe rather than fatal.
- **A newborn needed a third provenance.** *Lives at a site, debits nobody* was
  unexpressible — a settler and a child both name a site, and only the settler's
  is a headcount. Settlement, wilds and birth are now three named provenances, and
  born figures are counted apart from minted ones in the commit report, because
  nothing paid for them.
- Descent as a link and nothing else. One place knows how it is stored — writing
  the pair, reading it from either end, indexing a region's whole web, and
  rendering the three sentences from the link kind and the speaking end alone.
  `Figure.Parentage` is gone from the record, the draft, the notability filter's
  upward closure, the commit-stage ancestry check and the marriage gate's own
  parent walker.
- **The birth procedure now writes the links itself**, which costs it its purity
  and buys something better: there is no shape of the call that mints a child with
  no parents. It still serves both tiers, because the relation surface exists on
  both.
- Descent renders **outside the figure-or-tombstone branch**, so a stripped figure
  keeps its lineage. The same reasoning as the ledger installing a link that names
  somebody the cut dropped: little is remembered of her is a fact about the
  record, and she was never anybody's mother is a lie.
- Figure ledger v5, with v1 through v4 frozen and all four salvaging the old field
  into dated links, held until both ledgers are resident and then installed once.
  A self-parent in an old file is a decode error rather than a thrown constructor.
- The birth procedure — two parents in and one finished draft out, nothing
  resolved and nothing loaded, so the same code serves a birth in a worker's
  scratch buffer and one at global scope. *E3 gave it the relation surface, so it
  writes the parent links too and is no longer pure — see above for why that trade
  is worth making.*
- **The two parent inputs are asymmetric on purpose.** The mother carries race,
  home and genome; the father carries figure and genome. Copying a race, a home or
  any capability from the wrong parent is not refused, it is unbuildable — which
  is the shape §5.1's no-inheritable-capability rule deserves, rather than a rule
  somebody could break.
- **The third minting door takes no site argument at all**, so *a birth touches no
  pool* is unexpressible otherwise rather than merely undone. Both structural mint
  tests enumerate three doors and still fail on a fourth, and the birth package
  joins profession and quota as one whose membership is minting rights.
- **Civilisation id does not exist and culture has nothing to read at either
  end.** Nothing maps a person or a site to a civilisation — civilizations are
  dated spans nobody is a member of. Cultures are keyed by civilisation and no
  figure names one, so the maternal preference and paternal fallback are as
  unwired as the self-seeding link. §5 gains a section saying so, because someone
  reading it later should not have to infer that three of its four nouns are
  absent. Population id is real but spelled differently: a pool is keyed by site
  and race, so the mother's home plus the race is what names it.
- A newborn reuses the unexplained profession rather than taking a child id.
  Childhood is already answered by age against the race's adulthood threshold, and
  two answers can disagree.
- The birth sweep — stage 6e, after both marriage phases, so a marriage made this
  year can conceive this year. Per site: a wanted count, a pool rebuilt from
  scratch, uniform draws without replacement, a booking each. Cost is one grouping
  walk per year plus each site's quota in draws, never population per site.
- The quota floors at zero because nothing credits a birth back into the pool, so
  the subtraction goes negative in ordinary play. DF's cap ships present and
  inert, equal to the workstation count — a dial rather than an invented number.
- A capacity seam, because the site list holds bare ids: a region answers from its
  own site drafts, and **a scope without settlements answers zero**, which floors
  every quota there. Global scope therefore births nobody, matching where
  marriages already happen.
- A conception store in the betrothal queue's shape but keyed by the mother, wired
  through freeze, commit, save integrity and startup residency — without which a
  booking made the year before a region was evicted would vanish in silence.
- **The stated enrolment condition was half a condition, and this corrects it.**
  *The spouse is male* refuses two women and passes two men, since each is the
  other's male spouse — and one of them would have enrolled as a mother. The check
  now asks one fact of both ends: she is female, he is male. Still not an
  opposite-sex rule; nothing reads an orientation and nothing branches on a
  same-sex couple. Whether DF closes the same hole somewhere unread or simply has
  it is unsettled.
- Genome storage — trait id to gene pair, encoded as a list **sorted by trait
  id** so an unchanged figure always re-encodes to identical bytes, with
  out-of-band values failing as a decode error rather than throwing out of the
  decoder. Figure ledger v4, with v1 through v3 still read.
- Whole-genome producers take **genomes, never ids**, which is what makes *no
  query walks an ancestor* structural rather than a promise.
- **Genes live on the draft, not on the mint.** A birth during a region catch-up
  mixes two drafts in a worker's scratch buffer, and six in seven of those are
  dropped by the notability cut — deriving at mint would look parents up in a
  ledger they have not reached and may never reach. The mix happens where the
  birth happens.
- **The frozen v3 reader upgrades to an empty genome rather than rolling one.**
  Rolling would be the derivation D3 removed, and it would disagree with
  descendants whose genes are already on disk — a parent acquiring a face after
  their children inherited one.
- The mixer — both models, two overloads for the two entry conditions, and which
  one a caller is in is not a policy call: a figure has recorded parents or it does
  not. A gene is a pair of slots, which is DF's own shape; a blending trait fills
  both alike, an allele trait keeps a recessive in the second, and that is the only
  thing the second slot is for.
- **Allele needed a third draw.** Taking one slot from each parent and writing the
  pair in argument order would put the maternal value on show every time — the
  paternal line permanently recessive, and the trait rendering as single-parent
  inheritance while looking like heredity. A coin flip decides which inherited
  value is expressed, and a parentless allele figure draws twice so a founding line
  does not begin homozygous.
- A parent's value outside the child's band folds to the nearest end. Unreachable
  within one people, so it fires only across peoples with different bands, and a
  birth is not a thing to fail over an appearance.
- Trait declaration — one row of minimum, maximum and mixing model, per race,
  keyed by an arbitrary trait id and **sorted**, because a child's genes are
  derived by walking that table and a hash-ordered walk gives the same parents a
  different child on a different machine. The same defect class as the salted
  copies, caught before it could ship this time.
- Values bounded to a byte, since both mixing models store a gene as one and a
  wider band would wrap in silence rather than fail. A zero-width band is legal —
  a people whose beards are all one colour — which is the opposite of the age band
  beside it, and the reason the two differ is written down.
- Mixing is an enum rather than a registry: a trait is content a pack invents, a
  mixing model is vocabulary the mixer speaks.
- The loader checks the keys *inside* each trait row, not just the top-level
  field. A misspelled mixing key is the one typo that would otherwise take the
  default and inherit the wrong way in silence.
- No shipped data. Every race declares an empty table, and a test proves a pack
  can add two traits with no Java changes.
- Widowhood — fifteenth stage, universal, immediately after the aging pass. **A
  sweep rather than a hook on death:** two places bury people today and a third
  would have to remember to widow. It branches on the death year being set and
  never on the cause, which is §A7.2 read literally.
- **The spouse row is rewritten in place, not superseded.** A bond is a pair and a
  kind, so a deceased-spouse row appended beside a spouse row would coexist with
  it forever — and three things break at once: the spouse kind stops meaning
  *married, both alive*, so every reader has to remember to subtract pairs holding
  the other kind; a widow who remarries holds two spouse links, which the store
  already treats as a defect; and the two rows can disagree about when the
  marriage began. One row per marriage, its kind saying whether it is still one.
- The rewrite is lossless — only the kind changes, and the year stays the year
  they married. The death year is already on the figure record, and stamping it
  here would spend the only record of the wedding to store a fact written
  elsewhere. No tombstone, because nothing is gone: same two figures, same year,
  a marriage still where a marriage was.
- A test that counted live spouse links to prove marriages had happened was
  measuring *a marriage survived*. It counts both kinds now. A three-century run
  ends holding no live marriages at all, because everyone in it is dead.
- Finalisation — the cycle's fourteenth stage, draining what the scope owes in
  **the scope's own year**, re-validating, and only then writing the link. It
  reads only rows both of whose figures are in scope; a row it cannot see both
  ends of stays where it is, and no throw is caught anywhere.
- **The re-validation re-reads the pool rather than re-checking a list.** The
  single list's membership rule *is* the caller-side half of the gate — alive,
  resident in scope, unmarried — so a pair absent from this year's list is a pair
  one of those has stopped being true of. A condition checked at proposal cannot
  be forgotten at finalisation because it is the same rule rather than a copy of
  it.
- **Stage order is load-bearing and the readable order was wrong.** Finalisation
  after proposal, not before. Both read a list built in the build phase, and the
  drain is the only thing in the cycle that writes a spouse link — so a drain
  running first hands the proposal a pool of people it has just married. Caught by
  an existing test, and now stated in the cycle rather than left to be
  rediscovered.
- Two rows naming one person in one year would both have finalised, because the
  list predates the drain's own writes. The stage tracks who it has married —
  which is *a pending match reserves nobody* actually happening rather than merely
  being intended.
- **C3b** — both draws come from the proposing site. Distinctness is by
  construction rather than by rejection: the second draw indexes a pool with the
  first removed, so the gate is never handed a figure against itself and the
  skip-on-self branch is gone. A site of two produces the only pair it has.
- **§A8.4's exemption was reverted, not left standing.** With both spouses
  resident in one settlement no pass can write a marriage it cannot see both ends
  of, so scope validation is back to both-parties-in-scope for every kind and the
  per-kind permission is deleted. A licence nothing exercises is a hole the next
  caller finds. The scope test now sweeps every stored kind rather than naming
  four.
- Orientation is tested in exactly one place. DF's pre-bucketing by sex and
  marriageable sex is what lets *its* scheduler be orientation-blind; nothing here
  buckets, so the gate carries it alone — neither doubled nor dropped.
- The proposal stage — thirteenth in the cycle, one year in three per site, draw
  then gate, writing no link. The promise is the product and the gap before
  finalisation is the design. Matches are stamped with the pass year and due the
  next, so a run over years 40–60 stamps 40–60.
- A `single` work-list of living residents holding no spouse link, and a
  two-tier pending store — scratch buffer during a pass, saved file at version 1,
  carried by the freeze and installed by the commit. World state rather than
  figure state, because finalisation is a later pass and the region may be evicted
  in between.
- **A pending match reserves nobody.** The pool is not filtered on who is already
  promised, so two proposals can name the same person in one year and one loses at
  re-validation. That is the case the two-phase shape exists for; filtering would
  have hidden it.
- **§A8.4** — scope validation narrowed rather than dropped. At least one party
  always in scope; the second may be absent only for the marriage kinds, and the
  exemption lives on the link kind, so it belongs to what the link *means* rather
  than to who wrote it. A parentage or friendship crossing scope still throws, as
  does a bond naming two figures the pass cannot see. Both halves asserted in one
  method, since a test for the permission alone would also pass in a build where
  the check had been deleted.
- The marriage gate — five checks returning a *reason* rather than a boolean, so
  each condition is separately observable, with nothing branching on the reason.
  Reads a figure's id, race and birth year plus the relation store, so it reads
  identically on the region scratch tier and on the persisted ledger, and writes
  nothing. Sexes select the axis, both figures must say marry on it, and romance
  never opens a marriage.
- **A figure offered to itself throws rather than being refused.** A quiet *too
  closely related* would hide a scheduler drawing the same person from both pools.
  An unknown race throws too, matching how the death sweep already treats one —
  the gate reads that people's adulthood threshold and both distributions, and
  guessing any of them marries off children.
- The no-unwritten-field guard ships as **set equality** over what the gate names
  and reads, so it fails on an addition as readily as on a removal. Ghosts,
  captives, slavery, lovers, caste, site and deeds are absent by assertion rather
  than by intention.
- Sex derived from figure identity against a per-race distribution, defaulting to
  an even split, weights rather than percentages. **Two values, closed** — DF
  carries a *sex is neither recognised value, reject* branch because its units can
  hold one; a closed pair makes that state unrepresentable, so the branch has no
  analogue to write. Asserted the same way as orientation: a scan proving there is
  no path onto disk, and independence from orientation, since the two share no
  stream.
- Orientation derived from figure identity against a per-race distribution —
  nothing written at mint, nothing written on first query, the world seed already
  inside the id. Three states per axis, and **only the marry bucket opens a
  marriage**, since DF's romance-inclusive branch is dead code. Weights rather
  than percentages; a race declaring none takes DF's own default.
- **The axes are same-sex and other-sex, relative to the figure, not male and
  female.** DF needs four numbers per caste because its answer depends on which
  caste is asking; stated relative to the figure it is two, and the figure's own
  sex is not a derivation input. The cost is that a race can no longer declare
  odds that differ *by* sex, which DF permits — worth revisiting only if a race
  ever wants it, and cheap to change, being a codec change and nothing else.
- The same-answer-across-saves property is asserted by a scan proving **nothing
  serialises an orientation**. There is no way to write one down, so there is
  nothing that could disagree with the derivation.
- `LinkKind` and a persisted relation ledger — mother, father, child, spouse,
  deceased spouse, friend, rival — over a new always-resident store at
  `dwarfcraft:relations` version 1, keyed by from/to/kind so a region committed
  twice recognises its own bonds. The by-figure index covers both ends, is
  rebuilt on load and never written.
- **Kinds carry their own symmetry.** The existing store sorted every pair by id
  because friendship is mutual by construction; parentage is not. Symmetric kinds
  still canonicalise by id order, parentage canonicalises by direction and is
  always stored as the child naming the parent.
- **`CHILD` is never stored.** It is what a mother row reads as from the parent's
  end. One row, both directions, nothing to keep in step — and a stored child row
  could not say which parent it inverted, so it was never coherent to begin with.
  Refused at the canonical constructor, so every write door is refused with it.
  §5.2's *store the relationship, render the sentence*, made structural.
- An enum rather than a datapack registry, against the standing preference: the
  marriage gate branches on mother, widowhood on spouse. A kind nothing could
  branch on would be a string nothing reads.
- **The ledger resolves no figure and holds no figure ledger.** A link naming
  somebody the notability cut dropped installs anyway. Refusing would turn *little
  is remembered of her* into *she was never anybody's mother*, and would make a
  figure's descent depend on which region committed first. Consistent with §S2.3:
  references are never repaired, and an absence is well-formed.
- Beast-tier exemption as a **skip above the race lookup**, so a beast never
  reaches the derived year and never reads the declared band — there is no number
  anyone can accidentally tune down. Standing is read as of the year being run,
  the same dated read the beast work-list is built from, so a figure promoted in
  year 300 still ages normally through a year-40 catch-up. The partition is
  asserted **against the producer itself** rather than by restating its rule.
- A beast that leaves the category is asked again from the year it leaves.
  Nothing was suspended and nothing is owed: a derived year that passed during
  the exemption kills on re-entry. Nothing demotes a beast today, but the roster
  permits it, so the behaviour is stated rather than left to be found.
- Race declares `minAge`, `maxAge` and `adultAge`, all mandatory, validated in
  the compact constructor with the loader rethrowing so the failure names the
  file. `isAdult(age)` lives on the record, so the marriage gate and anything else
  asking cannot disagree about the boundary year. Dwarf ships DF's own numbers.
- `adultAge >= maxAge` rejected alongside the inverted range. A people whose
  adulthood arrives at or after certain death can never marry, and the symptom —
  a civilization that quietly stops reproducing — surfaces several systems away
  from the file that caused it. Same failure class, same treatment.

### Changed
- **Death is a deadline, not an annual roll.** The aging-and-death stage compares
  years and **`Mortality` is deleted** — the shipped 0.4.0 roll is gone rather
  than bypassed. Knock-ons: `FigureBook.Life` carries a race id, `WorkListScope`
  gained a race snapshot, and **a figure whose race the scope cannot resolve
  throws instead of quietly becoming immortal**, which is what five test harnesses
  had to be told their peoples for. A missing race was previously an eternal life.
- `nothingRollsALifespan` replaced rather than renamed past. Two guards with
  teeth: the derived years are searched for as *values* in the bytes the codec
  writes, with the birth year as a positive control so the absence is a real
  absence; and a source scan whose pattern is built from the class's own simple
  name, so a rename carries the guard with it, failing on zero readers as loudly
  as on two. Both verified by breaking them.
- **Death is a deadline, not an annual roll.** 0.4.0's universal pass rolled
  death during the sweep. DF draws one value from the species age range when a
  figure is created and keeps it as that figure's death year; the sweep only asks
  whether that year has arrived. Reworked to match. These were different systems
  rather than different tunings — a rising annual roll has no answer to "when
  will this person die," and births make that question load-bearing, since a
  lifespan settled in advance is what lets a lineage be laid out at all. The
  death year is **derived** from figure identity and seed rather than stored,
  matching 0.2.0's derive-then-overwrite; a violent death writes on top. Aging
  itself stays out — it is appearance-only in DF, and belongs with the appearance
  work the genes feed.

- **Beasts come out of the wilds, not out of a village.** Recorded as §A6.5 with
  the argument for a region-scoped source, and as an amendment to §S3.4: the
  debit is what a person *leaving a settlement* costs, not what existing costs.
  The old phrasing only looked universal because everything that existed happened
  to come from a settlement. One branch on category, no pool drawn, no debit, no
  home site on the draft. A beast's absent origin **is** the record that it is
  one — a civilized draft that loses its origin is still refused.
- Beasts commit through the quota door rather than profession-taking, which
  removes an untruth nobody had noticed: **the commit stage was recording a
  workstation claim for every monster.** Still two doors.
- The race table splits on a wild flag. Dragon, roc, hydra and minotaur ship,
  from DF's own roster. A site is never founded out of a wild race and a beast is
  never a dwarf.

### Fixed
- **The sizing menu was multiplying per-figure costs by the wrong population.**
  The costs are measured over recorded figures; the estimate multiplied them by
  simulated ones — 22,759 against 48,078 on the census world, so the menu was 1.8×
  the truth. Fixed with two shares rather than one, because they differ
  enormously: every civilized figure is recorded, while under a third of beasts
  are, and blending them would be wrong by most of the file at sparse density.
- **The stale byte constant is now read from a census record a run rewrites**, and
  the record carries the counter registry it was taken under and refuses to load
  against a different one — so F2 would have failed the build here rather than
  quietly invalidating the number. The old constant was a literal with a javadoc
  quoting its own census; it went stale twice, stayed plausible through both, and
  its own note had predicted the first break. Nobody went back. A number that can
  go stale silently will.
- **The world was forgetting every dead author, and had been from the start.**
  The notability filter named five traces; four had no writer, and one of those,
  `authored_work`, was a stale spelling of the counter composition actually
  writes. The census settles what that cost to the digit: before, 12,370 living
  plus 1,595 beast-slayers plus zero recovered by ancestry came to exactly the
  13,965 kept — **the filter was selecting on beast-slaying and nothing else**,
  and the other four names were decoration. After, composition alone keeps 10,323
  figures, six times what the only working trace ever contributed. A mod whose
  premise is recorded history was discarding everyone who wrote anything, the
  moment they died.
- The filter now takes the counter registry rather than its own list, as a
  supplier rather than a snapshot, because the driver is built at server start and
  the registry loads with the packs. The commit stage's filter-less constructor is
  deleted too — **that default is how four dead names stayed wired into eight call
  sites nobody re-examined.**
- **The byte-cost test built a store and then left it out of the sum.** The
  relation ledger was constructed by the fixture and never added to the total, so
  every per-region number that test has ever reported excluded it. Green the whole
  time, and wrong in the direction that matters — a save-size guard that under-
  counts is a guard that passes when it should fail.
- **No bond had ever been saved.** The relationship store was memory-only. Its
  record type even carried a codec and nothing called it — the region freeze
  copied out works, copies and proxies and left relations behind, so every bond
  three centuries of pre-history produced died with the scratch buffer. The
  census could read them only because it ran before the freeze, which was the one
  moment they existed. Every bond figure this project has quoted was measured on
  data that was then discarded. The numbers were real; nothing kept them.
- **A seed gave two worlds.** Java's immutable collection factories iterate in an
  order salted from the clock, once per JVM — three of them sat in a row on the
  list-building path, so registration order was scrambled before the annual
  shuffle ever ran. The shuffle then walked the lists in that order, drawing every
  list from one stream, so a different order meant the actor list was shuffled
  from a different offset: a different permutation, different neighbours when
  actors relate, and a different number of pair collisions the dedup removed.
  **Draw counts never changed**, which is exactly why every other census figure
  was byte-identical and only bonds moved — the defect was invisible to anything
  that counted rather than paired.
- Fixed with ordered implementations wrapped unmodifiable at the accessor rather
  than a sort at the end, which would have destroyed §A5. One declaration became a
  list, because a declaration *is* an order. The guard reflectively walks the live
  registry, a rebuilt snapshot and the installed lists, failing on any reachable
  set or map that is not an ordered implementation — so the next salted copy fails
  the build where it is written instead of being hidden by a sort downstream.
  Verified by re-introducing the bug.
- Prior measurements stand except bond counts, which carried roughly half a
  percent of noise. Three runs now agree line for line.

### Removed
- **Slab allocation.** DF grabs memory in blocks so figures sit adjacent and
  2,000 births cost one allocation. Java cannot express either half: a pool of
  pre-made objects is still N allocations behind a pointer array, and holding
  them alive promotes them out of the young generation, which is the one cheap
  place to die. The JVM's bump-pointer allocator already costs what a slab costs.
  Recorded as untranslatable — the platform cannot express it — rather than
  approximated. If figure allocation ever measures as a cost, the answer is
  columnar primitive storage, not a pool.

### Notes
- **91% of every figure who has ever existed was a beast.** 11,220 of 12,280,
  and all but one was hunted down. The civilized population of a 614-site,
  300-year world is the remaining 1,060 — under two people per site across three
  centuries. The beast floor is what drains the population pool, and it drains it
  through the *site headcount*: a region's three monsters are made out of a
  town's residents. DF does not do this — its boss-tier creatures live in lairs
  and are never drawn from a settlement's population. A divergence nobody chose,
  found by counting.
- **An unhunted beast is permanent, and that is the decision rather than a side
  effect.** A hero's blade is the only exit. It stays bounded because the beast
  quota is a floor and top-up fills only a shortfall, so beasts do not accumulate
  — a region's three become long-lived individuals with histories, and the mint
  fires only after a hunt.
- ~~Fewer beast deaths should mean less pool drain.~~ **False, measured.** Beast
  deaths did not fall, they *moved*: slayings rose 7,425 → 11,219 while old-age
  deaths fell 4,855 → 1,060. Total recruitment is identical because the pool
  ceiling is reached either way. The hypothesis was mine and the measurement
  killed it.
- **Two death mechanisms already coexist and do not collide.** §A7.1 predicted a
  pre-decided year would be a ceiling real causes override. The tree has been
  running both for some time: the actor step records a slaying when a hero puts
  down a beast, the sweep records a natural death, and every liveness decision in
  the project branches on the death year being set rather than on what set it.
  The cause is a plain identifier no branch reads, so a new cause of death needs a
  name and no code. Ordering holds without arrangement — the actor step runs
  before the universal sweep, so a same-year slaying is already recorded when the
  sweep reads the living, and next year's lists filter the dead out. The
  amendment's own "nothing here kills by war, murder or beasts" was written by me
  and is false; the replacement is the stronger claim, since a prediction of
  collision has been answered by two mechanisms running side by side without one.
- **No prior art for the layer underneath.** A survey of the most-cited custom
  race mod found NPCs with no per-NPC memory at all — what looks like an NPC
  remembering you is a set of read dialogue ids stored on the *player*, and
  standing is per-faction, so killing one orc moves your account with every orc.
  No NPC-to-NPC acquaintance, no individual identity, no relationship graph, and
  every NPC in the world is an instance of a template an operator authored.
  Presentation is solved many times over; the simulation beneath it is not built
  anywhere. Useful as a boundary marker rather than as a component.
- **The standing divergence moves, and gets harder.** 0.1.0 recorded
  contact-minting as the divergence and profession-taking as our answer. The real
  divergence is larger: we mint during generation *at all*, where DF's worldgen
  mints only by birth. Both our doors — profession-taking and quota top-up —
  exist because nothing is born. Quota top-up in particular is a headcount patch
  over a missing birth system, and once births land it needs its own
  untranslatability argument or it goes.
- **Two bodies, two origins.** A figure the engine already had keeps its body; a
  figure it did not have rolls one from the pool. This is the split to mirror —
  it decides that a birth mixes parental genes, a promotion inherits whatever the
  villager already looked like, and a mint-from-nothing rolls from the civ range.

### Research
- **Promotion is live-play only. Worldgen has exactly one door onto figure
  creation, and it is birth.** Entry 3's "downward only" and Entry 1g's "43 call
  sites" were never in conflict: the census classifies all 43 sites across 30
  enclosing functions as live play, and four independent negatives establish the
  worldgen absence — no `+0x20` indirect call anywhere in the annual-pass span,
  none of the 30 functions reached by a forward walk from the 17 stage entries or
  the world-creation machine, the unit factory itself unreachable from either
  root set (so no receiver can exist), and a binary-wide backstop over slot-4
  indirect calls in case Ghidra left code undefined.
- Six of the 43 are classified live **by exclusion rather than positive
  evidence**, and are flagged rather than counted. The claim is four-negatives
  strong, not forty-three-positives strong.
- **Promotion and the no-parent fallback are two functions, not one.** Promotion
  calls neither the mixer nor the facet roller — it copies the existing body
  verbatim. The gene-pool roll exists for a body the engine did not already have.
  A promoted figure keeps the one it had.
- `just_born` is 0 at all 43 sites: nothing in DF promotes a newborn. The
  important flag is set at exactly 2.

### Measured
- **Costs re-taken on the corrected population**, one named run: 65 B per
  recorded figure, up from 55, and births are the whole of the rise — the figure
  record did not grow. Stable across load, 63 to 70 B between 15 and 450 figures a
  region. Region entry 3 B, unchanged.
- **Bonds per recorded figure 2.000 → 1.272**, and now split by door: 0.602
  social, 0.670 parentage. **Parentage is 52.7% of every link in the world.** The
  old fixture wrote a 50/50 friend and rival split where reality has six kinds and
  most of them are descent.
- **The 2 GB conclusion checked out and improved.** Large, crowded, a thousand
  years is 147 MB of heap, not E6's 250 — 7% of the machine rather than 12%. Two
  errors cancelling unevenly: the recorded-share discount was the larger, and it
  ran the opposite way to the one F2 exposed. The menu now predicts 37.1 recorded
  figures per region against 37.1 measured. Feasibility's warning thresholds were
  re-derived downward rather than loosened.
- **Every civilized figure is now recorded — the cut discards only beasts.**
  12,245 of 12,245 civilized kept, against 29% of beasts. *Six of every seven
  figures are not remembered* is no longer true and its replacement is stronger:
  nobody civilized is ever forgotten. Worth watching rather than celebrating —
  the cut is what bounds the cost of a population, and it is currently bounding
  the one that is not about to grow. When §7.2 lifts and births compound, nothing
  will be trimming the side that grows.
- **Who the world remembers went from 29.0% to 47.3%** — 13,965 to 22,759 of
  48,078, a 63% rise, and the added population is entirely dead authors. The
  recorded cast shifts from warriors and the living to roughly half writers, which
  is a different world rather than a bigger one. Ancestry recovers nobody in
  either run, because births begin around year 150 and those parents are still
  alive or traced on their own account.
- *Every byte measurement in this project was taken on the population that typo
  selected.* Recorded bonds per figure has already moved 2.07 → 1.27, and the
  per-figure and per-region costs, along with the storage side of the sizing
  estimate, all rest on how many figures a region keeps. The rates are probably
  fine; the totals built on them are not.
- **The second generation is not waiting, it is being refused, and by one filter.**
  Of 23,910 pairs reaching the gate, 9,641 are pairs where both have parents — 40%
  of everything offered — and 55 of them schedule. 0.6%. Of the 6,633 that reach
  the kin condition, **6,366 are refused there: 96.0%**. And 97.0% of those
  refusals are **full siblings** — 6,363 of 6,559, against 193 parent-and-child
  and three half-siblings in the entire world.
- **Because 84.1% of settlements descend from exactly one couple.** 390 of the 464
  sites that have any children at all; only 74 have two or more, and those are the
  only places whose children have cousins. Put the other way: of 37,748 site-years
  holding two or more parented singles, 34,116 held them all from a single pair.
  Every match the site can offer, the gate refuses.
- **The timing explanation is ruled out.** Parented singles are 63.7% of all
  singles across all site-years, and by year 300, 461 of 614 sites hold two or more
  of them. They have the years and the numbers. A longer run buys nothing.
- **So §7.2's ceiling has a precise statement: a settlement founded by one couple
  cannot have a third generation, at any run length and any proposal rate.** The
  kin filter is DF's own and its ban is one generation deep — cousins marry. What
  a one-couple site lacks is cousins. DF's sites hold hundreds across many
  households with migration between them; ours hold seventeen living residents,
  descend from one pair, and nothing moves. More founding couples per site, or
  migration between them, would lift it. Neither is this entry's to decide.
- *Not a lever:* minors sit in the singles pool by design, so the child condition
  takes 31% of both-parented attempts before kin is even asked. Filtering them
  would recover draws and change almost nothing — 96% of what survives fails on
  kin regardless. The same lesson C7 taught, arriving a second time.
- **Births work. The loop closes and does not compound.** Four whole-world
  foundings, 300 years, four seeds: **0.2615 figures per site-year** total, 0.0665
  civilized, **0.0414 of it born**. 7,623 children, counted by parentage links and
  by provenance independently, agreeing to the figure. 95.1% reached their
  people's adult age and entered a singles pool — the first endogenous source that
  pool has ever had. And then **the second generation is 230, three per cent of
  the first.**
- The shape per fifty years is 0, 0, 10, 1358, 4019, 2236: a first generation that
  waits about seventy-five years for the founding stock to marry, and a falling
  last span. Not a flood, and not a compounding curve either.
- 9.6% of civilized figures marry nobody on either axis, exactly as the default
  odds predict.
- **Still an order below the old band's floor**, but the old 0.067 was measuring
  something narrower. Most of the gap to 0.2615 is beast churn — 35,833 beasts
  ever, 34,111 slain, 1,722 alive at year 300 — which the earlier figure evidently
  did not carry.
- **Two measured constants, not one.** Settlements accumulate people and regions
  accumulate beasts, so a single composite per-site rate is only true at one site
  per region — the assumption the old high anchor folded in and flagged. The
  0.5–19.2 band and the turnover constant are deleted rather than corrected.
- **The storage ceiling was far too high.** Large, crowded, a thousand years is
  662k figures and about 250 MB of heap — comfortable on a 2 GB machine, against
  the ~2 GB save quoted since 0.3.0. Feasibility now needs a 256 MB heap to warn
  at all, and the sizing menu lands within 0.7% of the census at medium/normal.
- §S7.1b lost half a claim: cost follows sites *and* civilized regions, so small
  and crowded is no longer the same file as large and sparse — 0.9 MB against 3
  MB. Rewritten to assert what survives, that cost per figure is constant and
  nowhere near proportional to area, rather than deleted.
- **A trait costs 4.82 B per figure compressed, and four traits roughly double a
  figure record** — 17.82 B per figure with none, 37.12 with four, over 2,000
  figures gzipped as the store writes. The floor is exactly zero: an empty genome
  writes no field, and a v4 ledger is byte-identical to a v3 one with the field
  stripped. Worth knowing before a palette is designed — hair, beard and eyes is
  three traits and about 14 B a head, which is affordable; a trait per body part
  is not.
- *Caveat on that per-figure number.* 17.82 B is measured over 2,000 synthetic
  figures, which compress far better than a real population does. It sits against
  the ~55 B per figure recorded in 0.1.0, and the gap is most likely the fixture
  rather than a shrinking record. The **per-trait** delta is the trustworthy half,
  since both halves of it share the same fixture.
- **Bucketing closed the waste channel and bought 9.6%.** Orientation refusals
  went 21,318 → 0 and the per-attempt schedule rate rose 2.4% → 6.2%, exactly the
  2.6× the distribution predicts. Marriages ever went 645 → **673**. The
  prediction in the task was several-fold and it was wrong: the per-attempt gain
  is real, but **the number of attempts does not scale**. 18,030 rolls now skip on
  the buckets — largely the same rolls that used to be refused on orientation —
  because at 1.59 singles per site-year a site whose two residents are not a match
  has no third person to offer. Closing a waste channel converts a refusal into a
  skip rather than into a marriage. The age gap moved the wrong way, 92.8% →
  93.8%.
- **C7 is worth keeping anyway, for a reason that has not arrived yet.** It is
  what DF does, and its benefit is latent: when a settlement holds twenty singles
  rather than two, an unwasted roll is worth what the arithmetic says. Judged on
  the 9.6% it looks marginal; judged on what it does once §7.2 lifts, it is the
  difference between a draw that finds a partner and one that finds a stranger.
- **Population sets the ceiling; the distributions spend what is under it.** At
  614 regions: **645 marriages ever, 1.05 per region across three centuries** —
  the twenty-region number exactly. 390 alive at year 300, and **all 390
  co-resident**, so the local pool works and §4.2's co-residence gate costs births
  nothing. Phase E's sweep will find 390 couples in the whole world.
- Of 47,824 site-year rolls: 33.4% skipped for holding fewer than two singles,
  44.6% refused on orientation, 20.5% on age gap, **1.6% scheduled**. Race, child
  and kin refused nothing in 31,874 attempts — one people per region, adulthood at
  12 against a 150-year life, and a kin filter reading links births have yet to
  write.
- The pool averages **1.61 singles per site-year**, and 48.3% of site-years hold
  fewer than two. **No settlement in the world can offer the gate a pair before
  about year 120** — two fifths of the founding is structurally marriage-free —
  and the pool never rises past a mean of three. With twenty singles a site finds
  the near-age one; with 2.65 it cannot. The age gap is not a distribution
  problem, it is a question only a population can answer.
- **So tuning the gate would move 645 to a larger small number and leave the cause
  in place.** §7.2 is the ceiling on this entry rather than a footnote to it.
- **The betrothal backlog closes.** Twenty civilized regions founded through year
  300: 26 pending rows and no spouse links before the drain existed, 0 pending and
  20 links after. Steady-state depth is bounded by a year's proposals rather than
  by how long the world ran.
- **But twenty marriages across twenty regions and three centuries is one couple
  per region, ever.** Small sample and one settlement per region, so not yet a
  verdict — but it is the number Phase E's whole output rests on, and a site sweep
  that finds one married couple per region will produce a trickle of children no
  matter how correct it is. The likely cause is not the marriage code: a proposal
  needs two living unmarried adults at one site in one year, and a settlement's
  population only ever falls. Measure at full scale before building births on it.
- **A link costs 79 B uncompressed, 19 B on disk.** A birth's two parentage rows
  are 38 B on disk per child — the baseline taken deliberately before Phase E
  flips this store from scaling with actor encounters to scaling with population.
  Witnessed region 14,192 B marginal, 94 B per figure, still under the 200 B
  guard. The new assertion guards the store's premise rather than a number: a link
  must stay cheaper than a figure, or the always-resident tier is carrying
  something that does not belong there.
- **12,682 bonds over 3,940 figures** — 2.00 per recorded figure, 6.4 links per
  bonded figure, split evenly between friend and rival. 40,452 figures simulated,
  6,342 kept by the commit cut: **six of every seven people the world produces are
  not remembered**, which is the notability cut doing its job and the first time
  the ratio has been visible.
- **The stated population model is roughly 15× the measured one.** The byte
  fixture models 150 figures per region, per §S3.6; the census records about 10.
  The measured costs are per-figure and per-link and stand on their own, but every
  save-size projection built on the model — including *bounded is not small*'s ~2
  GB ceiling — is multiplied by a population nothing has confirmed. Worth
  re-deriving before it is quoted again.
- **Moving beasts to the wilds populated the second tier.** Exhausted sites 614
  of 614 → **0 of 614**; the median site keeps 13 of its 20; civilized figures
  ever 1,060 → **4,620**, a 4.4× rise. The beast floor is met in every region at
  the top of every year — the 113 regions sitting below three at year 300 each
  lost a beast during that year, and their replacement belongs to year 301.
- ~~Beast share should fall well below 91%.~~ **The criterion was
  mis-specified.** It moved 91.4% → 88.6% and was never going to move much: that
  ratio measures how fast heroes kill beasts, not how many people a village
  loses. 34,110 of 35,832 beasts were slain, each replaced from a source that
  cannot run out, so the count rose while the thing it was proxying for rose
  4.4×. The levers on the ratio itself are kill chance and the beast floor, both
  §A10.1 tuning and both unrelated to where a beast's body comes from.
- **Phase A re-baseline**, both runs at one seed and dials, 614 regions, 300
  years. The 0.2 numbers were not on record anywhere, so the baseline was
  *measured* rather than quoted — the old tree rebuilt with the Phase A diff
  stashed. Unchanged: 12,280 figures, 0.0667 per site-year, every one of 614
  sites exhausted, 0 of 12,280 left in the pool. **Zero is still terminal.**
- **Zero bonds in 300 years was falsified twice.** The baseline was never zero —
  50 bonds across 47 regions; the zero came from a narrower measurement than the
  item claimed. After Phase A it is **446 bonds across 445 of 614 regions**, an
  8.9× rise with no floor touched. The cause is lifespan overlap: the living
  curve now peaks at year 100 with 6,211 where it used to peak at year 50, and
  still holds 504 alive at year 200 where the old curve was empty by then. Bonds
  needed two civilized actors alive at once, and derived death years gave them
  that.
- **A founded world ends with one living figure.** Zero before Phase A, one
  after. A different kind of zero, not a better one.
- `FoundingCensusTest` — report-only, asserts no numbers, skipped unless an
  environment flag is set, ~2s for a 614-region founding. **Keep it.** This
  project has twice reasoned from numbers nobody could reproduce; a re-baseline
  costing two seconds is the cheapest guard against a third.
- **A founding produces exactly its founding headcount and not one person more.**
  2,600 figures across 130 sites is 20 per site, uniform, one site per region — a
  number with no history in it. Against a menu estimate of 12,100–465,124 that is
  two orders below the floor. The 0.6.0 falsification now has a second,
  independent confirmation on the current tree, and the shape of the number says
  why: nothing has ever put a person into the world after founding.
- **The population pool is credited at founding and spent to zero.** Traced to
  call sites, not inferred from the numbers agreeing. Sites are founded full — a
  site's capacity *is* its workstation count, twenty, and exactly that many people
  are credited in. Quota top-up then draws from that pool every year to keep its
  actor floors filled, and a centuries-long pre-history takes all twenty. There is
  one credit call site, unreachable after founding, so **zero is terminal**: an
  exhausted site is the permanent steady state rather than an edge case. Every
  figure in the world is a quota actor carrying an unexplained profession, because
  nothing produces ordinary people.
- **A settlement's population is twenty because a village has twenty
  workstations.** A Minecraft number standing in for a population model. It means
  a town's whole population is its named cast, with no ordinary residents to be
  named from — the two-tier model has one tier and the promotion machinery has
  nothing to promote. Births fix the supply of people and do not fix this;
  capacity and what a settlement's population means is a substrate question with
  its own entry work behind it.
- Region count overshoots its own estimate by ~7% (130 against 121), and the mod
  reports the divergence itself. Cosmetic, but the sizing menu is a player-facing
  promise.

---

## [0.6.0] — Literature: belief, the journal, prose

Entries 2, 2b, 2c, 2d, 17, plus original binary research. Phases D–F of §S2.

### Added
- Knowledge flag tree — directories *are* the tree, so nothing declares a category
  and nothing can disagree with it. 113 flags, 25 categories.
- `KnowledgePool` (global and resident — a region-scoped pool would lose what a
  reader learned the moment they walked away), readership as a **set**, and
  `Reading` as the one door.
- Location belief: a global prior held by a fixed `common` holder in the ordinary
  claim ledger, per-knower deltas composed at ask time, **never written back**.
- `Retraction` as a sibling of `Claim` under a sealed `Statement` — a withdrawal
  is dated and stored, not a claim with an empty value.
- Misattribution on `AUTHORSHIP`, filed only through the artifact ledger and
  **refused for a work with no locatable proxy**.
- Journal: derived entries from an acquisition ledger, plus stored free-text notes
  keyed to the figure. Both halves unlosable.
- `/dwarfcraft claims` and `/dwarfcraft journal`, read-only.
- Live composition, propagation game rule (**on by default**), and
  `/dwarfcraft content remove` at permission 3.
- `EventNarrator` over authored sentence banks; `Recollection` assembling accounts
  from the claim ledger; `Pages` narrating a book's body on demand.

### Changed
- **Length is derived, never stored.** `Judgement` is quality alone; page count
  follows narration, so a thick book is thick because its author knew a lot.
  Carriers hold a volume ordinal and a damage state, not a page range.
- **A live composition does not shelve.** A shelf folds worldgen composition plus
  copy events. Unconditional composition would have let a player's own work reach
  loot through its composition site and defeat the scribe gate without touching it.
- Desired copies is **per library, not per work**. The world-wide count is
  therefore *the number of places that wanted it* — fame as a fact about the
  world. Under a global reading every work saturates where it was written and
  copying stops within decades.
- Reference roles: ten, adopted whole. `MORAL_LESSON` and `VALUE_AGENDA` mean a
  reference target is not always an entity.
- 26 content forms, not 27. The 27th is most likely the enum's sentinel; asserted,
  so it fails loudly if wrong.

### Removed
- **Copy depth.** DF's writing improvement writes a deliberate null for the maker,
  so a scribe leaves no mark. Dropped from the title page and from the
  source-weighing signals.
- **`WrittenWork`**, 0.1.0's partial record, deleted outright rather than migrated
  — no production call site ever minted one and every dev world's `works.dat` was
  an empty 48-byte header. New ledger id (`dwarfcraft:content`) rather than
  reusing `works`, so the version table holds no false entry.
- Vanilla's copy-generation limit, disabled rather than adopted: a player copying
  a found work is the same act as a scribe copying it.

### Notes
- **A book records what its author believed when they wrote it.** The renderer
  reads the author's knowledge pool, never an event log — asserted by a source
  scan with a *forward* guard on the not-yet-existing event package, so §S6.2's
  ledger lands already unreachable from narration.
- **A teller may only use lines every slot of which they can fill.** A knower
  without the lineage flag gets a different sentence, not a redacted one — which
  is how someone who cannot name a king actually talks.
- **Books point, they do not track.** No markers, no objectives, no completion
  state, no coordinates. The journal records claims with their source and date,
  never closes an entry, and writes a second entry rather than correcting the
  first — an auto-correcting journal is an oracle and voids every signal in §2.6.
- **Two kinds of named thing**, adopted from DF: knowledge objects (a membership
  set) and locatable objects (a global prior plus per-knower deltas). A text is
  the former. A famous book is findable because composition mints an **artifact
  proxy** carrying a title snapshot — not because texts have coordinates.
- Authorship falls back to the record where location falls to silence. Nobody
  always knows where a thing is; the world always knows who wrote a text.
- The journal writes an entry even when the claim ledger *declines* the belief.
  Recording only what won composition would be the journal doing §2.6's comparison
  for the player.
- **Nothing persisted may take its identity from its position in a file.** Hit
  three times: title lines, noun bindings, knowledge flag bits. Keys derived from
  text, bits authored by hand.
- DF builds a complete believed-location structure for written content — five
  producers, serialized, linked into witness reports, **read by nothing**. The
  cautionary half of the same research, and the origin of the no-unread-field
  scan.

### Measured
- Sizing's `FIGURES_PER_SITE_YEAR` band (0.5–19.2) is falsified: a real pass gives
  **0.067**, an order below the floor. The band was not merely wrong, it modelled
  a world with births.

---

## [0.5.0] — Literature: the record

Entries 2, 2b, 2d, 17. Phases A–C of §S2 — text, records, simulation.

### Added
- Generic text-set loader, book-unaware by construction and guarded by a scan.
- Token substituter that **repeats until no token remains**; unknown tokens render
  bracketed, runaway ones fail loudly.
- `TitleSubject` per nameable type, with noun tables as **directories, not a
  registry** — a type with no file has no noun, which is what makes "certain to
  delegate" fall out for free.
- Composite delegation: an event derives its own noun, then discards it and asks a
  participant instead. Even odds, certain where it has no noun of its own.
- `TitleTuple` — set, line key, binding, and a **seed**, because a title with
  drawn tokens and no stored stream re-rolls every render.
- `WrittenContent`, the content-form registry, ten reference roles, the carrier as
  a vanilla `written_book` with an authoritative component.
- Composition stage on the annual pass, capped at three per author **by work-list
  construction** rather than by a check.
- Copying in both clocks, libraries holding ids, site-seeded loot.
- Region content: sites founded before the years run, a region-scope actor mint,
  and the first name composer in production. Race became a datapack registry.

### Changed
- Casing lives in the renderer, not the substituter, which must stay unaware of
  what kind of text it produces.
- `[PHRASE]` is an authored set rather than a table draw, which puts recursion
  into shipped data instead of only into tests.

### Fixed
- Titles and noun bindings stored a **line index**. Inserting one line into a
  shipped set would have silently retitled every book below it in every existing
  save — no error, nothing a player could report. Now keyed by the line's own
  text.
- `TextSet.byKey` was a linear scan, and every stored title and noun binding goes
  through it on display — a shelf of books was O(books × lines). The map that
  fixed it *is* the duplicate-key check.
- `ClaimTypes.all()` returned `Map.copyOf`, whose iteration order is unspecified,
  against a javadoc promising declaration order.

### Notes
- **Names are meaning, not text** applies to titles: a save written in one
  language reads in another, and a pack rewriting `book_art.txt` retitles every
  existing book.
- **Most books about Kragspire are titled about "the Fortress."** A named site
  goes generic two-thirds of the time, deliberately, so a library varies in
  register instead of being a wall of proper nouns.
- Vanilla caps item titles at 32 characters, and generated titles will exceed it.
- Unnamed sites take **no roll at all**, so naming one site cannot shift another's
  title under the same seed.
- A dedicated server loads only vanilla's language file, so every translatable
  string needs a fallback or a headless world stamps the raw key onto every book.

---

## [0.4.0] — Annual Cycle

Entry 13. The ordered pass that advances one simulated year.

### Added
- Eleven-stage machine in five phases: build → maintain → step → universal →
  close. Deferred stages are declared no-ops, not omissions.
- `runYear(scope, year)` — one machine, two scopes. Scope affects work-list
  construction only.
- Work-list registry (`civ`, `site`, `religion`, `beast`, `civ_actor`, `plotter`).
  Stages consume named lists, never the figure ledger. Lists rebuild every year;
  actor category is mutable state.
- Fisher–Yates shuffle of every list, every year, inside a seeded scope.
- Quota top-up with per-region floors. Heroes ramp via `min(year, RAMP)`;
  predators at full floor from year one.
- Universal aging-and-death pass. Aging derives from birth year; death is rolled
  during the sweep.
- Dated spans for world-scale state — reigns, wars, civilizations. "Who ruled in
  year 40" is a lookup.
- Annual invariant validation, hard-failing on contradictory state.
- World-creation sizing: size (Small/Medium/Large → radius 8/20/31), density
  (Sparse/Normal/Crowded), pre-history length (0–1000, default 300).
- Monotonic progress bar across chunk load and founding, weight reserved at
  `SERVER_STARTING`.
- `/dwarfcraft pregen` — dedicated-server founding with all three dials, held
  until an operator runs it, sliced 2s per tick to avoid the watchdog.
- `/dwarfcraft sizing` — captured sizing vs current rules, with disagreement
  flagged.

### Changed
- **§S3.2 amended: minting now has two doors** — profession-taking and quota
  top-up. The structural test asserts two named doors and still fails on a third.
- Year increments **last**, so every stage in a pass stamps the same year. DF
  increments mid-cycle; that split is an artifact and a source of off-by-one
  stamping.
- Sweep order is shuffled, not `FigureId`-ordered. Stable order is systematically
  biased toward early entries and compounds over centuries.
- Progress unit is the **scope-year** — one year over one scope — so a 300-year
  world of 100 regions is 30,300, not 300.

### Removed
- **Event pruning.** It exists in DF because culling creates dangling references.
  No culling here, so nothing dangles. Recorded explicitly so it isn't
  reintroduced as an optimisation.
- Seed-derived skeleton radius. Sizing is player-set; the randomness is gone, not
  overridden.

### Notes
- **The year is a parameter, never a global.** A source scan asserts no stage
  references `SimCalendar`. This is the most important guard in the system — a
  region at year 40 reading the global would silently see 300 and produce
  plausible, wrong history. DF can read a global because it has one world at one
  year; we have many clocks.
- **Two granularities.** Actor step (expensive, work-lists only) vs universal pass
  (trivial, every figure). Cost is `actors × years + figures × years`, not
  population × years for everything.
- Estimates are **bands, not numbers**. Figures-per-site-year is uncertain by 38×
  between the byte-census model and observed rates. Feasibility warns, never
  blocks.

---

## [0.3.0] — Founding reversal

The session's largest change. A withdrawal, not an addition.

### Changed
- **Every civilized region now runs full pre-history at world creation.**
  Previously, unwitnessed centuries recorded at lower resolution — a region
  entered cold at year 300 got a thin spine of names, one lived beside got dense
  history.
- The commit filter is **retained but not applied at founding**. It now serves
  only eviction-gap catch-up.
- Region-scope founding wired into `WorldFounding`; bounded window of 8 in flight,
  founded regions not made resident.

### Removed
- **"Presence generates historical density."** Withdrawn. Its premise was an
  unbounded world; the civilized area is bounded, with vanilla wilderness beyond
  it. At ~123 to ~2,019 civilized regions, founding all of them is affordable.

### Fixed
- `WorkListScope.history()` returned a read-only value while every sibling
  accessor returned a write-capable handle. Now returns `Chronicle`. The
  captured-snapshot bug — 500 years of pre-history seeing one founding-time
  snapshot — is now unrepresentable in the signature.
- `SubstrateMilestoneTest` asserted a property that no longer exists while staying
  green, because it called the generator directly rather than going through
  founding. Retargeted to the eviction-gap path, with the span asserted *before*
  generating.
- `ThreeCenturiesTest` — same defect. Root cause was the harness:
  `World.catchUp(int years)` always looped from 1, so the stale comparison was the
  only thing it could express.
- ~32 stale §S7.x citations across 22 files. Fifteen were numerically plausible
  and pointed at the wrong claim.
- `WorldAge`'s ceiling was reworded mid-session to claim it bounds worst-case
  founding cost. False by a factor of the extent. Reverted to "one pass," with the
  eager-founding formula recorded.
- `pause-when-empty-seconds` stalled dedicated-server founding at zero — a paused
  server skips `tickChildren`, and a founding runs with nobody connected by
  construction.

### Notes
- **The boundary is a feature.** Books describe a bounded map; a figure said to
  have travelled beyond the known lands actually did.
- **Bounded is not small.** A modest world stores a megabyte; large/crowded/500y
  stores up to ~2 GB. Both are fine because both are what the player chose and
  neither grows afterwards.
- The Skeleton is never generated client-side: clients are untrusted and could
  fabricate history; shipping it leaks every site and artifact; founding happens
  when nobody is connected.

---

## [0.2.0] — Ethics & Values

Entry 7. Background machinery feeding conversation, history generation and the
deferred crime system.

### Added
- Ethic trigger / stance / value-type registries, data-driven, hard-failing on
  malformed tokens.
- Ethic chain: civ → culture → personal, sparse.
- Value chain: civ → culture → belief system → personal, with the **belief tier
  built, traversed and empty** until religion is designed.
- Derived initial overrides from `(id, race, worldSeed)`, never stored.
- `EthicShift` write path — events move a stance, recorded as dated claims.
- Value prose: seven bands tiling −50..50 exactly once, 33 value types × 6 spoken
  bands.
- `/dwarfcraft figure | region | ledger | calendar`, read-only, targeting by ID.

### Notes
- **One stance enum, two resolution roots.** Crime resolves rooted at the
  jurisdiction; reaction at the figure. A figure whose personal stance is
  ACCEPTABLE inside a civ prescribing PUNISH_SERIOUS is someone breaking a law
  they don't believe in.
- **Ethics and values never derive from one another.** Different shape
  (categorical vs scalar), key space (acts vs abstractions), owner (civic vs
  personal). Religion contributes values but not ethics. They may contradict and
  nothing reconciles it.
- **Derive then overwrite.** DF stores personal overrides; storing per-figure
  psychological state is forbidden here. Initial overrides derive; events write on
  top. `Figure` stays immutable after mint.
- Values are descriptive only. A source scan asserts nothing but prose reads value
  strength — no labour priority, no dialogue gating, not behind a config.
- Silence is the band containing NEUTRAL, not a flag, so a pack cannot declare two
  silent bands or make indifference speak.

---

## [0.1.0] — The Substrate

Entries 1, 1b, 1c, 1d, 1e, 1g, 2, 5, 5c. The layer beneath history.

### Added
- Packed, decodable ID types — an ID resolves back to its origin region and
  ordinal without a lookup.
- Derived region seeds with a pin override; no stored seed array.
- `RandomScope` with provenance tags and depth, throwing on global-stream access
  inside a scope.
- Sealed `FigureView` hierarchy; resolution that always succeeds and never
  triggers a load.
- Always-resident tombstone ledger, append-only, ≤128 B per entry.
- Save-format versioning: every reader kept, one writer.
- Three generation tiers — Skeleton (once, global), Region (512×512, evictable),
  Chunk (vanilla, untouched).
- Region eviction with dirty-flag write-back.
- Population pools and the mint chokepoint — mint and debit in one operation.
- Lexicon, culture palettes with widening fallback, `NameTuple`, native and
  English renderers, generated languages.
- Content/carrier split for written works.
- `Claim<T>` — truth and belief as one primitive.
- Profession-taking mixin, region approach trigger, async generation with
  main-thread commit, save-integrity verification.

### Notes
- **Nothing is a thing.** Everything is a reference to a record that may or may not
  currently be expanded. Four verbs: mint, realise, evict, tombstone.
- **Role makes the figure.** Minting triggers on profession-taking, not player
  contact — a deliberate divergence from DF, which promotes on contact at 43 call
  sites. Contact-triggered minting makes figure count a function of player traffic
  rather than world history.
- **No culling.** DF culls for memory because it never evicts. Age-based expiry was
  rejected on shape grounds — it empties the deep past and preserves the recent,
  backwards for a mod about recorded history. The tombstone shape survives because
  resolution depends on it; nothing triggers it. Any future stripper triggers on
  incoming references, not age.
- **Personality derived, never stored.** 43% of DF's world file, deterministic
  from figure identity, no behavioural cost.
- **Names are meaning, not text.** No slot ever holds a string, including the first
  name — whose baking in DF destroys translatability permanently.
- **Generated content enters the authored door.** Procedural resources are emitted
  as datapack JSON and loaded by the ordinary loader.
- Content/carrier generalises: tombstone/figure, work/carrier,
  tuple/rendered-text, artifact-record/item.

### Measured
- ~55 B per figure on disk (~415 uncompressed); tombstone stub 64 B uncompressed,
  18 on disk; region write-back entry 3 B.
- **Region size does not move bytes.** Everything a region persists is content;
  only the 3-byte write-back entry scales with region count. 512 stands on
  generation granularity and eviction churn, not storage.

---

## Not working

**The repository has one copy.** ~~No commits at all.~~ ~~Committed at `81ed2b4`, 805 files,
working tree clean.~~ ~~**Worse than when that was written.** One commit exists; roughly 210 files of
work sit uncommitted on top of it, some untracked.~~ **Half fixed.** Commit-at-every-task-boundary
was adopted through the civilization layer and the history is now 36 commits, one per task, so
bisecting and baselining work again. **No remote is configured**, so the position is still a single
disk holding everything, and this is still the only item in this file that can lose all the others.

*It has already started costing.* D4b could not baseline its three red tests
against a clean tree: `git stash` reverts the ~210 files to the initial commit,
which does not compile, and untracked files cannot be isolated by pathspec. So
"pre-existing and unrelated" was established by reading assertions rather than by
running them. That worked because the markers are unconditional `fail(...)` calls
and self-evidently prior — **it will not work for a failure that is neither.**
Bisecting is unavailable for the same reason.

Two fixes, both cheap, neither optional: ~~**commit at every task boundary**, which
this task list already provides for free~~ — **done** — and **configure a remote**, private if
that matters. The second alone is now the whole of this item, it is not a design decision, and it
has been deferred across seven versions.

**Three datapack loaders swallow their own validation.** `Language`, `Phonology` and
`PartOfSpeech` extend the vanilla reload scanner, which catches thrown validation and
codec errors, logs, and continues. So an empty cipher, a blank word, an empty phoneme
pool, an inverted sample range or blank glue does not fail the load — **the resource
vanishes from the index and everything downstream draws from what is left.** Found by
surveying outward from the same defect in `LexiconLoader`, which is fixed; these three
are not.

All three are naming-adjacent, so the visible symptom is names quietly degrading with
no error anywhere, which is the failure this project treats as worse than a crash. The
fix is known and small — the same `prepare` override three times, or one shared base —
and it should land before names are player-visible. The remaining seven loaders read
files directly and throw naming the file, so they are unaffected; palettes and name
types have no loader at all yet.

**Literature is complete and unreachable.** Every mechanism is built and tested;
none of it can be touched in a running game. The causes are wider than this
section claimed — a tree walk found four more doors with no production caller.

*No player figure.* Nothing binds a player to a `FigureId`, so `Reading.read`,
`LiveComposition`, `ScribeCopy` and the journal's write door are all reachable only
from tests and admin commands. This is an unwritten entry, not a task in any list,
and it is the single largest blocker in the project.

*No production titles.* ~~`Titles` has one implementation anywhere — the
`untitled()` lambda — and `RegionScope` wires it. `TitleGenerator` is referenced
only by tests. Every work a real world generates is untitled.~~ **Wired (C5).**
`RegionTables` now carries the loaded `ContentForms` and `TextSets` to the worker
beside the lexicon, `Titles.generated` runs §2.2's pipeline over them, and
`LiveComposition.inWorld` is the live clock's half. A founding titles every work
whose form declares a set — `RegionContentTest` asserts the untitled count is the
forms that declare none.

What has still never run in production is *subject* resolution. `Titles.Subjects`
is the seam and `none()` is what both clocks wire, because neither produces a
reference to resolve: the narrative engine reads `EventLog.none()` and the live
clock has no caller. So every generated title takes §2.2's `[NOUN]` fallback and
is titled by register rather than about anything. The noun-table directories are
still only reached from the suite.

*No references on composed works.* Both `RegionLibrary` and `LiveComposition`
mint with an empty reference list and a placeholder form. `new ContentReference`
has no production call site, so knowledge grants, the role gate, page-one topics,
`MORAL_LESSON`/`VALUE_AGENDA` targets and misattribution subjects are all built
and unreachable from anything a world actually produces.

*No production cultures.* Both shipped scopes return `Cultures.none()`, so the
history generation and cultural drift that §E8 lists as live do not run.

*No site positions.* `SiteBookFunction` is on the ruin table and cannot fire —
vanilla's container-open path gives an origin and no site. `BookProjection.book()`
has therefore never run outside a test. Both wait on realisation.

*No producers of belief.* Nothing files a location claim and nothing makes a work
contested. The only main-source writers into the claim ledger are the ethic-shift
and artifact ledgers. Entry 53 covers the first; the second is undesigned.

**The one recorded founding produced nothing.** ~~0 figures and 0 sites across
126 regions.~~ **Does not reproduce.** A fresh founding on the current tree at
small/normal/200y gives 130 regions, 130 sites, ~~3 civilizations,~~ **2,600
figures**, 1,295 written works and 1,126 copy events — persisted and queryable
rather than logged — in 7.9s total, 1.0s of it in the history pass over 26,200
scope-years. The zero was stale. What the 2,600 turns out to be is under
*Measured* in Unreleased.

~~**The civilization count in that line was never measured.**~~ **Closed at 0.10.0, and the
constant it came off is deleted.** The count is a dial now (T2.2), the readout marks it `AS_SET`,
and what a founding seats has been measured over the whole menu — 3 / 3 / 4 / 9 / 9 / 9 / 9 / 9 / 9
across the ladder, 256 of 256 rulers seated. The record of what was wrong is kept below because the
trap it names is general and the fix for the general form is the `Grounding` marker rather than the
deletion of one term — so it is struck rather than removed. ~~It is `SizingEstimate`,
the sizing readout, not a founding result: `max(1, round(civilized / REGIONS_PER_CIVILIZATION))`
over the constant 40, which counts nothing and has no elements — `round(130/40)` = 3. The
200-year dial does not enter the term. A real founding produces **zero** civilizations,
which is what the Open row below says, and the two only appeared to disagree because an
estimate was quoted inside a measurement. **The regions and sites in this line cannot be
told apart from the readout either** — `SizingEstimate` gives civilized ≈ 130 and, at a
`NORMAL` sites-per-region of 1.0, sites = 130, the same two numbers. Agreement under
current data is not identity, the same trap this file has recorded before; whether those
two were read from the run is unestablished, so the only number here confirmed measured is
the 2,600.~~

**The line stays unreadable; the next one will not be.** Nothing recovers what was read
from that run — the numbers are gone and re-founding would produce a different world, not
an answer. What T2.3 changes is the source: every term in every sizing readout now prints
what it rests on, so a paste of `/dwarfcraft sizing` into this file carries `[measured]`
on the founded extent and its own marker on every other term, and cannot be quoted flat months
later by someone who was not here. ~~`[not built yet]` on the civilization count~~ — **that marker
had one member and has none: T3.1 built the system it was waiting for, and the marker was deleted
rather than re-explained (0.10.0).**

Also open from earlier versions:

- `ClaimantResolver` returns UNRESOLVED, so live minting is dead. Generation-time
  minting works.
- Region-scope history writes fail loudly and are unimplemented. `Chronicle.none()`
  throws on write, so a region catching up at year 40 resolves no rulers and no
  wars — §A8's "who ruled in year 40 is a lookup" holds at global scope only,
  which the shipped javadoc still contradicts.
- Redaction does not re-cover a stack already in the world. The record genuinely
  goes — resolution, shelving and loot all stop — but the vanilla title and author
  strings written at binding time persist, which is the case griefing reports are
  usually about.
- ~~`TombstoneLedgerScaleTest` fails on roughly half of full-suite runs.~~ ~~**Not
  reproducible.**~~ **Recurred.** ~~It failed once during E5 on a resolve-time
  comparison and passed on every subsequent run. It is a **wall-clock benchmark
  asserting a complexity class**, which is a test whose failure mode is the
  machine being busy — the original entry's worry was that a test failing half the
  time gets ignored, and then ignored when it means something. Worth converting to
  a count of operations rather than a duration, or moving out of the default
  suite. Either is better than a red that everyone learns to re-run.
  **Recurred again in D3, passing and failing on consecutive runs of one unchanged tree.** That is
  four versions of the same flake, and the original worry has now happened: it is being reported as
  known-unrelated without being read. It is the one item here fixable in an afternoon, and every
  pass that defers it spends the attention it would have cost.~~
  **Fixed at T5.1 (0.10.0).** The assertion is a probe count rather than a wall clock — the slots a
  lookup visits, read off the probe's own counter, which is load-independent where a duration is
  not. The timings are still measured and still logged; nothing fails on one.

**Documents that disagree with the tree.** `CLAUDE.md` points at
`@docs/architecture.md` and `@TASKS.md`; neither exists, so its instruction to
check items off a task list is unfollowable. ~~`mod_version` is 0.1.0 while this
file is at 0.6.0.~~ **Closed:** it tracks this file and is 0.10.0 with this cut. `AnnualCycle`'s javadoc says twelve stages, then eleven, then
two of the eleven deferred — twelve ship, two deferred, and the 0.4.0 entry below
still says eleven. ~~`SizingConstants` still carries the 0.5–19.2 band as best
available knowledge with nothing in source recording the measured 0.067, and the
sizing menu still shows the band.~~ **Both fixed.** The constant is 0.0665 marked
MEASURED with the four foundings on it, and the last text still calling the
figures a provisional range — a paragraph in `/dwarfcraft sizing`, not the menu —
is deleted at T2.3. S2 §2.1's code block still shows `int pages`
and `int quality` against a record that carries `Judgement`.

---

## Open

| Item | Note |
|---|---|
| Region-pass promotions are dropped (T0.1) | **A fact stored on a regenerable object, not persisted, and by its own store's admission not derivable.** `ScratchActorMint` records an actor's category and year into `RegionScope.roster`; `RegionScratch.freeze()` drains five of the scope's six accumulating stores and not that one, so `RegionFounding` promotes actors in every civilized region at world creation and `ActorRosterData` is empty afterwards. The world-tier `LedgerActorMint` writes the store, so the two mints disagree about whether a promotion happened. Verdict taken at T0.1: drain at `freeze()` into a `GeneratedRegion` component and install through `RegionCommitter` behind the same idempotence the other five get, and correct `ActorRosterData`'s "Nothing writes it yet", which is false and is why this survived. **Implementation is T0.3's and is not reported on here** |
| Figures per site-year | **Measured and falsified.** 0.067 against a 0.5–19.2 band. Not a number to correct — nothing puts people back, so a site's founding headcount is its ceiling forever. Births are the fix; the constant is meaningless until then |
| Zero bonds in 300 years | The actor step needs two civilized actors alive at once, and ramped hero floors plus beasts drain the pool. Floors were marked as tuning awaiting a running pass — there is one now |
| The sizing menu shows a falsified estimate | Feasibility warns rather than blocks, which assumed the warning was roughly right. Decide whether to suppress it or re-derive — **this half stands**, and the heap cost under it is still the one `PROVISIONAL` constant left. ~~**Second instance, and it is the general form.**~~ ~~The menu also prints a civilization count from `REGIONS_PER_CIVILIZATION`, a system nothing has built, and that number reached this file as a founding measurement.~~ ~~That term is deleted at T2.1 rather than marked, which removes the instance and not the general form. The readout mixes promises about unbuilt systems with numbers read back from a run and marks neither, so any of its terms can be quoted as measured by someone reading in good faith. The fix is a marker separating the two, not a correction to any one term.~~ **The general form is closed at T2.3.** Every term in all three readouts carries a `Grounding` marker with a legend under it, lines reach a readout only through a helper that demands one, and a suite check fails on any line that could be quoted as a measurement. The feasibility line included: it now says on its face that it is modelled, which is why what is left of this row is a decision about the model and not about how it is read |
| Adjective pool depth | **Fourteen adjective-capable concepts, thirteen of them at the same ordering value.** §7.2's frequency estimates use DF's 849-word histogram and do not hold here: at this depth almost every adjective pair ties, so the ordering swap is close to inert on shipped data even by its own rare standards. Not a defect — the mechanism is correct and tested — but the layer it garnishes is thin, and the mitigation is authoring volume rather than code. Also the reason `deep` should not be flattened to 2 |
| Sentence bank depth | 7–10 lines per event type is seed depth. Two books about one battle reading alike is the failure that kills the layer, and the mitigation is authoring volume |
| Which works get a proxy | **Closed.** Every composed work is proxied in DF too — the mint is straight-line, with no fame or quality gate — and *both* clocks mint one, so the worldgen/live asymmetry we recorded was ours. Findability is no longer the question; **where a work ended up** is, and that is the `Whereabouts` slot with death as its second writer |
| Quality and writing skill | Quality is a draw shifted by the works-composed tally. A tally is not a skill. Stored, so changing it later is a migration. **Sharper since D1:** `PRACTICE_SHIFT = 8` was sized against a maximum practice of two, so uncapped authorship saturates `MAX_QUALITY` after ~13 works. Documented at the constant, not changed — re-tuning it would be the deleted bound returning by another door |
| Site of composition on page one | Absent: sites live in regions and a book render may not load one. Proximity is one of three weighing signals, so page one is a third short |
| Form classification | Composition stamps one placeholder form. Inert, but it gates real titles |
| No stage produces a legends record | Closed by composition |
| Player exposure to ethics | Reaction is not grading, but decide explicitly |
| What counts as dirty | Instrument write paths; do not guess |
| Stranded saves | `world_age` present with no region state — detectable, unhandled |
| 126 vs 121 regions | Estimate vs actual; the Skeleton is a pure function and could be asked |
| Region-scope history writes | Fails loudly; unimplemented |
| ~~Menu layout unverified~~ | **Closed at T2.3b — it has been seen rendered.** Ten lines and a three-entry legend fit, all five `Grounding` markers appear, no raw keys, the Advanced toggle sits clear of the footer, and the entry button no longer lands on Create New World. Two defects came out of the looking and both are fixed in that entry; what is left is the overflow row below, which is a different claim |
| ~~The sizing screen overflows a short window~~ | **Closed at T2.3c.** Measured rather than eyeballed, and the by-eye report was wrong twice: the title was never cut off and Done/Cancel were never clipped — both are anchored — while **four dials including World size** were off the top, at every window size tested at its own auto GUI scale. The column now scrolls, and `ScreenGeometryTest` asserts the invariant over the widget tree at every scale down to the 320x240 floor. It fails on the pre-fix tree with 31 failures |
| Standing divergences re-audit | Under the stricter DF rule, each divergence needs an untranslatability argument or gets reworked. Shuffled sweep order is one. The other was filed as contact-minting and is **restated**: DF's worldgen has no promotion at all, so both our minting doors diverge, and quota top-up is the one that has to justify itself once births exist. **`EthicShift` is a third, and it is larger than it looks.** 0.2.0 shipped a write path where events move a stance, recorded as dated claims. DF has no such path at any tier: an exhaustive .text census finds every access to `historical_entity.ethic` is a read, with no indexed write anywhere, and at mint the ethic block is a 44-byte raw-verbatim copy — so ethics are not merely immutable, they are **template-level rather than per-civ**, identical across every civ of a race from creation. Two claims in this file fall with it: the drift of cultural identity from the civ baseline was inference from struct shape, never verified, and the source records no reader of it at all. `EthicShift` is also one of only two main-source writers into the claim ledger, so removing it leaves the ledger nearly writerless and pulls the belief layer with it — **decide this deliberately rather than letting the civilization entry absorb it**, and note that a world running indefinitely is a reason a stance might want to move, not an untranslatability argument for DF's mechanism |
| What decides whether a site keeps books | Held with a trigger. The rule is holdings-derived and therefore self-referential: it opens the carried branch exactly once per site, so a region's whole mobile literature is one volume. Measured, not assumed. DF asks whether the site has a library *building* — structural, independent of contents. Closes with site realisation and population, and **must not be closed by a population threshold before then**, since population is itself measured broken and about to move |
| D11 — do editions occur | Blocked on event-log writers, not on literature. D10 measured the current answer as zero and asserts its own premise, so the day the log gains a writer the founding test fails and names this row. No work is held waiting for it |
| The subject pool outlives the event log | Pools and cursors persist; the log does not. Today both are empty so nothing shows. **Whatever gives the event log writers must give it persistence in the same change** — otherwise a reload leaves every author holding dangling ids behind an advanced cursor that says those events were already read, and the pool cannot refill. Worse than empty, and silent |
| The live composition gate | The cap is deleted and generation is bounded by the profession gate — but **live composition has no bound at all.** DF's eligibility rule sits on its generation wrappers only, and no test was found above its live per-tick roll. DF can afford that because its histories end; a save does not. ~~The one bound in this section with nothing to adopt.~~ **Not the only one, and not a literature problem — the general case.** Eight of the eleven entity types (Religion, MerchantCompany, Guild, NomadicGroup, Outcast, MigratingGroup, PerformanceTroupe, MilitaryUnit) mint on a byte-identical live-clock idiom: a 1-in-48 roll per eligible living figure per simulated year, gated only on profession. Nothing is ever removed — `dead` has six set sites and zero clear sites, and `~historical_entity`'s only caller itself has no callers. So entity population grows as living figures x years without bound, and DF affords it for the same reason it affords the unbounded live composition roll: **its histories end and a save does not**. Same argument, same shape, three places now. Whatever bound we adopt should be one mechanism applied to all of them rather than three separately-invented gates |
| Displacement producers | **Three of five, as of AR7.** Death, hand-over and finding all write the slot with their own dated event, composing as one fold over the years. Repatriation and sacking do not exist: ~~repatriation is blocked on the civilization layer below~~ **repatriation is blocked on site realisation** — the civilization layer is built (0.10.0) and an object goes home to a *place*, which no civilization owns — and sacking on a conquest outcome in the history plus a destruction event type (the latter is AR10's). Nothing is stubbed for either |
| ~~The civilization layer~~ | **Built and cut at 0.10.0.** A world seats its whole dial at year 1 — template, name, seat, claim, throne and king each — writes them to disk, and dissolves every one of them of old age inside the pre-history. **Two of the five consumers are served**: the ethics layer keyed by civilization has entities to key on, and the CIV work-list stages have a roster to walk. **Three are not, and they were never waiting on this row** — subject choice, repatriation and artifact claims wait on **site realisation**, which is the distinction T3.1b had to make twice: a civilization to attach a site to is not a site founded by a civilization. What else stays open and is not closed here: the `EthicShift` divergence and the cultural identity tier (rows above), the bound on live-clock minting, site governments and the derivation copy (row below), and the underworld breach. ~~No civilization is created outside a test; every real world's roster is empty, and the stages that walk it iterate nothing. Five consumers wait on it: subject choice, repatriation, artifact claims, the ethics layer keyed by civilization, and the CIV work-list stages.~~ ~~**The fork is which tier mints them** — a worker holds no chronicle, so anything a worker must read cannot be a function of years run.~~ **The fork is closed, and it dissolves rather than resolving.** DF places every founding civilization at year 1, behind the stage driver's first branch and ahead of the dispatch, so the whole placement path is unreachable from year 2 onward. A roster fixed before one stage of history steps is seed-time data, which any worker can read without holding a chronicle — the constraint that made this a fork never applies to it. **One exception, and it is held with a trigger, not a counter-example:** stage 12 mints a live type-0 civilization when a site breaches the underworld, drawn from races flagged EVIL (GOBLIN alone in vanilla raws). It needs a site on the ground and a resolved feature shell, so it blocks on site realisation exactly as holy relic minting does, and lands in the same held-with-a-trigger row shape rather than being stubbed. **Research is on file — Entry 7 (Category 2), confirmed by Entry 24 — but its territory finding is now falsified and must not be built from.** ~~Territory is a decoupled claim layer of three concentric tiers with per-tile ownership tracked independently of site locations.~~ The bitmap is computed **purely from where sites are**, and the tiers are not three radii of one thing: `areas` and `territory` hold block coords (world tile >> 4) and are indexes into two full-map bitmaps on `world_data`, while only `territory_frontier` holds world-tile coords and is derived as claimed tiles having an unclaimed neighbour. All three exist at year 0. Claiming is **per-site stamping at a hardcoded radius of 16 world tiles** across all 17 call sites, never diffusion, and **no contest or border-pressure step exists anywhere**. `areas` and `territory` are append-only with no erase; the frontier alone is maintained, re-tested yearly in stage 8 and erased where a tile is no longer on an edge. So territory is not a partition question and never was — it is a stamp per site plus one yearly edge sweep |
| Vanilla villager breeding | Villagers become the custom races, so their bed-and-food breeding gate is on the path. DF gates on marriage, shared location and a cooldown. Decide whether vanilla's gate is replaced or left running alongside — two breeding systems on one creature is the failure mode |
| Heirloom claims | **Held with a trigger — the races rework.** A claim is a family heirloom if the claimant's kind breeds in mated pairs and can learn, and a personal treasure otherwise. The rule is derived at claim time from race and caste, never stored, so it is not a migration when it lands. Held rather than hard-coded because "our figures have families" is exactly the answer the races rework exists to give, and hard-coding it now would make the branch look settled. Until then every claim is Treasure — which loses nothing mechanically, since Heirloom and Treasure both generate theft plots and only Heirloom routes to the family registry. **Do not close this with a blanket "all figures have families" flag before races land.** Note the DF branch may itself be dead in vanilla: `MATES_TO_BREED` appears in no shipped raws and sits in an engine-derived block, so whether the heirloom arm ever fires there is unproven |
| Site governments and the derivation copy (T3.5, T3.6) | **Held with a trigger — a pass that founds sites *owned by* civilizations.** One blocker for both tasks, and it is record-level ownership, **not** site realisation on the ground (§S3.10, T3.1b): the entity kind, the mint and the snapshot are all specified and none of them can be built against a world where no civilization founds a site. **Do not substitute** a seat, or the nearest settlement in a seat's region — the proxy drops the part that makes the mechanic worth having, the same refusal as holy relic minting below. What the two tasks are owed, so the later pass does not re-derive it: **T3.5** mints site, government and event in one atomic block (§5), and only for civ-founded sites on the default-site-type path — the five hardcoded types (camp, monument, lair, shrine, cave) get none, and the guard asserting that is written before the thing it guards; conquest mints a **fresh** government rather than transferring, so governments accumulate and their count is not derivable from site count; the fortress arm inherits no offices and is reproduced as its own arm rather than smoothed. **T3.6** is the one-shot snapshot with no back-reference (§5.1) — template by reference, race, exactly three flag bits, performed forms, ethics, values, scholar flag, permitted skills; deities and worship unless the child is a religion; positions deep-copied only for non-fortress governments; and flag propagation built as **two** steps, a narrow masked copy then explicit per-bit re-add, because one wider mask agrees with DF on today's bits and diverges the moment a bit is added. Not copied, and the list is load-bearing: belief systems, resources, position assignments, law, diplomacy, honors, artifact claims, site links, **entity links**, id, name — DF writes links by hand at call sites after the creator returns (T0.3), so no civ-to-government link is written here and the derived entity holds no reference to its parent at all. **T0.6 reports this unblocked of its own question:** the ethic-overriding government inside civ placement is a guardian takeover on a path no vanilla world reaches, not the founding-site government — build neither it nor the entity-level override. Done-when: a derived government has offices and zero incumbents (§3.2), the other half of Entry 9d's claim work-list |
| Holy relic minting | **Held with a trigger — site realisation.** DF's condition is physical: at least twenty-five points of religious infrastructure at a site, devoted to the claiming entity, checked in the yearly worldgen sweep. Nothing on the ground means nothing to count. The other seven worldgen artifact triggers are unaffected and can ship without it. **A substitute condition was considered and rejected** — any proxy available today (civ has deities, site has a temple in its abstract layer) drops the part that makes the mechanic worth having, which is that a relic appears where worship physically accumulated rather than where a civ is nominally religious. Holy relics are also the one claim type that generates no motivation, so their absence costs no downstream behaviour |

---

## Working practices

- **A rule is only as live as its evidence, and both have to be checked.** T4.1's
  dissolution predicate was correct on the day it was written and would have reported
  nothing forever, for two reasons stacked behind it: the world scope declared no way
  to say who had died, and nothing in the tree can kill the one figure it asks about.
  One was wiring and was fixed; one is a missing writer and is named. A pass that
  fires on no input looks identical to a pass that has nothing to do — so when a
  mechanism lands, walk from the rule to the source of every input it reads and say
  which of them a played world can actually produce.
- **Concise tasks beat long briefs.** Goal, depends-on, done-when, plus a note only
  where the obvious implementation is subtly wrong. Long-form briefs cost several
  times the words and produced worse results.
- **Structural tests over documented rules.** Source scans and reflection asserting
  the *absence* of an escape hatch: no `SimCalendar` in stages, no String in
  `NameTuple`, no second reader of value strength, no third minting door. They look
  paranoid and are what keeps design decisions enforceable.
- **A test naming a known defect keeps passing after it's fixed** — and after it's
  reintroduced.
- **Green-and-meaningless is worse than red.** Red gets fixed; green gets trusted.
  Assert the span before generating so a test can't drift into guarding a path
  production never walks.
- **Mutation-check tests whose failure mode is passing.** Revert the fix, confirm
  the test fails.
- **When a stale assertion appears, check whether the helper could have expressed
  the correct thing.** If not, the helper is the defect.
- **A spec renumbering needs a citation sweep *after* the implementing work**, and
  the sweep must check claims, not just numbers.
- **Read the storage, not the design doc.** Two decisions this session were
  reversed by looking at where a value actually lived — the copy ledger that turned
  out to be unnecessary, and a page range that was persisted on unbounded item
  stacks rather than in a ledger. A design document says what a thing means; only
  the tree says what it costs to change.
- **A conditional rate cannot beat its denominator.** Bucketing tripled the
  chance that an attempt succeeds and moved the total by a tenth, because the
  attempts themselves were capped by the same scarcity the fix was meant to
  relieve. Before predicting what a rate improvement is worth, check whether the
  thing being divided into is free to grow.
- **A test that asserts an absence may be asserting the fixture's luck.** Four
  drain assertions claimed the queue was empty; what they actually claimed was
  that a random draw elsewhere had not scheduled anything. They passed for two
  tasks and broke the moment the draw changed. Assert about the row the test
  itself created, never about what else happens to be there.
- **A guard asserting an absence must assert the presence of what replaced
  it.** *Nothing stores provenance* is trivially true on a tree where nothing
  answers provenance either, so the guard is green in exactly the broken world it
  was meant to rule out. Exercise the replacement inside the same test. The same
  reading applies to any *no field does X* scan this project has shipped.
- **A defect found once needs a guard for its class, not a fix for its
  instance.** 0.5.0 fixed a single salted `Map.copyOf` against a javadoc
  promising declaration order. The same defect was sitting in three more places
  on a hotter path, and it stayed there for two versions because what shipped was
  a repair rather than a rule. The second time a defect appears is the signal to
  stop fixing it and start making it unrepresentable.
- **Java's immutable collection factories are unordered.** `Set.copyOf`,
  `Map.copyOf`, `Set.of` and `Map.of` salt their iteration order from the clock
  once per JVM. Anywhere order is load-bearing — a registry, a declaration, an
  input to a seeded shuffle — they are a reproducibility bug that no test written
  in one JVM run can see.
- **A defect that changes pairings without changing counts hides from every
  counting test.** The bond drift was invisible across a census where every other
  figure was byte-identical, because draw counts never moved — only which
  neighbour met which. Reproducibility has to be checked by comparing whole runs,
  not by asserting totals.
- **Assert a partition against its producer, not against a restatement of its
  rule.** A test that re-derives "which figures are beasts" agrees with the code
  until one of them changes. A test that asks the producer and asserts the two
  branches tile it exactly cannot drift, because there is only one rule in the
  room.
- **A guard that greps for a word is guarding the concept.** Shipping the same
  thing under a different identifier leaves the test green over exactly what it
  was built to catch. When a design change makes a guard wrong, rewrite the
  guard and say so; renaming past it is the one move that looks like compliance
  and is the opposite.
- **Classify by reachability, not by address range.** Attributing calls to
  "worldgen" by raw address span with nearest-preceding-symbol produced two
  apparent hits, both sitting in a region no stage entry reaches. It looks like
  evidence and survives a grep. Walk the call graph from named entry points
  instead, and record the trap so the next pass doesn't rediscover it as a
  finding.
- **An absence needs a positive census, not an obvious missing field.** The claim
  that DF has no second author field rests on parsing every store to that offset
  binary-wide, not on reading the struct. Negative claims are the expensive kind.
- **Make it unbuildable rather than forbidden.** A package-private constructor, a
  sealed hierarchy with no composite shape, a record component that cannot be
  omitted, a whitelist of a store's public surface. Each replaced a rule someone
  could have broken with one nobody can.
- **Write the guard before the thing it guards.** A source scan naming a package
  that does not exist yet means the package lands already unreachable, instead of
  someone wiring it in later for good reasons.
- **Declining to add a field was right every time it came up.** Six times across
  one system — a knowledge payload with no pool, a copy count, a scribe mark, an
  excerpt kind, a source flag on works, a stored page count. Shipping a field
  nothing reads is a decision that looks free and is not.
- **DF as-is; diverge only where it cannot translate.** DF's mechanic is adopted
  unchanged wherever it works. An original design decision requires showing that
  the DF mechanic cannot be carried into Minecraft — because its generating
  condition is absent here, or because the platform cannot express it. A decision
  already shipped is *not* grounds for divergence: where a shipped system collides
  with DF, the system is reworked. Every standing divergence carries its
  untranslatability argument, or it is provisional and re-opened.