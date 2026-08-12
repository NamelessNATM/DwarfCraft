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

**Literature is complete and unreachable.** Every mechanism is built and tested;
none of it can be touched in a running game. Seven doors have no caller, and they
share three causes.

*No player figure.* Nothing binds a player to a `FigureId`, so `Reading.read`,
`LiveComposition`, `ScribeCopy` and the journal's write door are all reachable only
from tests and admin commands. This is an unwritten entry, not a task in any list,
and it is the single largest blocker in the project.

*No site positions.* `SiteBookFunction` is on the ruin table and cannot fire —
vanilla's container-open path gives an origin and no site. `BookProjection.book()`
has therefore never run outside a test. Both wait on realisation.

*No producers of belief.* Nothing files a location claim and nothing makes a work
contested. The composition machinery is correct and untravelled. Entry 53 covers
the first; the second is undesigned, not merely unbuilt.

Also open from earlier versions:

- `ClaimantResolver` returns UNRESOLVED, so live minting is dead. Generation-time
  minting works.
- Region-scope history writes fail loudly and are unimplemented.
- Redaction does not re-cover a stack already in the world. The record genuinely
  goes — resolution, shelving and loot all stop — but the vanilla title and author
  strings written at binding time persist, which is the case griefing reports are
  usually about.
- `TombstoneLedgerScaleTest` fails on roughly half of full-suite runs and passes in
  isolation. Wall-clock, pre-existing. A test that fails half the time is one that
  gets ignored, and then ignored when it means something.

---

## Open

| Item | Note |
|---|---|
| Figures per site-year | **Measured and falsified.** 0.067 against a 0.5–19.2 band. Not a number to correct — nothing puts people back, so a site's founding headcount is its ceiling forever. Births are the fix; the constant is meaningless until then |
| Zero bonds in 300 years | The actor step needs two civilized actors alive at once, and ramped hero floors plus beasts drain the pool. Floors were marked as tuning awaiting a running pass — there is one now |
| The sizing menu shows a falsified estimate | Feasibility warns rather than blocks, which assumed the warning was roughly right. Decide whether to suppress it or re-derive |
| Sentence bank depth | 7–10 lines per event type is seed depth. Two books about one battle reading alike is the failure that kills the layer, and the mitigation is authoring volume |
| Which works get a proxy | Every worldgen work is proxied, so findability means "written before the player arrived" — a technical fact, not a fictional one. Copy count is the natural gate |
| Quality and writing skill | Quality is a draw shifted by the works-composed tally. A tally is not a skill. Stored, so changing it later is a migration |
| Site of composition on page one | Absent: sites live in regions and a book render may not load one. Proximity is one of three weighing signals, so page one is a third short |
| Form classification | Composition stamps one placeholder form. Inert, but it gates real titles |
| No stage produces a legends record | Closed by composition |
| Player exposure to ethics | Reaction is not grading, but decide explicitly |
| What counts as dirty | Instrument write paths; do not guess |
| Stranded saves | `world_age` present with no region state — detectable, unhandled |
| 126 vs 121 regions | Estimate vs actual; the Skeleton is a pure function and could be asked |
| Region-scope history writes | Fails loudly; unimplemented |
| Menu layout unverified | 6–8 lines, 13 with Advanced. Never seen rendered |
| Standing divergences re-audit | Under the stricter DF rule, each divergence needs an untranslatability argument or gets reworked. Contact-minting and shuffled sweep order are the two live ones |

---

## Working practices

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