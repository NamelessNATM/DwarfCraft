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

`mod_version` in `gradle.properties` is the counterpart and is currently 0.1.0
against this file's 0.9.0. Either it tracks this number or the numbers here are
labels pretending to be releases. **Eight versions of drift is past the point where
catching up is a decision** — set it to 0.9.0 with this cut, or delete the claim
that these numbers are releases.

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
and wars as dated spans. ~~Civilizations~~ — **struck 2026-08: no civilization is
ever created outside a test.** The type, the work-list producer and the stages
that walk it all exist, and in every real world they iterate an empty list. Five
consumers are already waiting on it, and three files document the gap in place
rather than stubbing around it. What is missing is its connection to
the ground, and that is **site realisation**, already the largest item in *Not
working* and the same blocker that keeps books unfindable. It is one piece of
work that unblocks two systems.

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

## [Unreleased] — Literature: the scribe list names rulers, and that is the answer rather than an accident

T4.1e. One decision, its measurement, and a note about when to look again. **Built, suite green for
what it touches** — 1,813 tests, the eight standing `fail(...)` markers unchanged and none of them
new here; `TombstoneLedgerScaleTest`'s million-stub timing test fails in a full run on this machine
and passes run alone, which is memory and not this work.

**Giving the world tier a book (T4.1b) woke every producer that reads one.** Aging was the only one
that ran, but the `scribe` list is ungated — everyone alive — and the world tier's living people are
its civilizations' founding rulers. So the list has named kings since T4.1b, and the only thing
keeping them from writing is that composition returns early at a scope with no sites and no library.
**That gate is site-shaped, not author-shaped**, so the day world scope owns a settlement (§S3.5),
kings begin writing books and it reads as a decision somebody made. This entry makes it one.

### Scope

In: whether office bears on authorship, said at the list; the measurement of what a composing world
scope would produce; the standing instruction to re-audit the book's readers when world scope gains
sites.

Out, and named rather than forgotten: §2.9's profession-and-knowledge gate, which is what actually
bounds authorship and is still blocked on the races-and-professions rework; any change to who the
world tier holds, which is §S3.5's.

### Changed

- **Rulers are authors, and the scribe list says so.** §2.4 bounds authorship by a scholarly
  profession and a domain-matched knowledge test, never by rank; DF's own rulers write. A "not a
  king" check on this list would be a hardcoded exception standing in for the gate §2.9 owes, **and
  it would be wrong in the other direction the moment a region's own people hold office** — it would
  strike a resident scholar off the list for having been crowned. `ScribeListProducer` and
  `WorkListKeys.SCRIBE` carry the decision; nothing in the code path changed.
- **`PreHistory.worldScope(chronicle, actors, book, races)` carries the re-audit instruction.** The
  check of what reads the world tier's book has been run once and found only the aging pass awake.
  The early returns doing the gating today are all site-shaped, so the check is owed again the day
  this scope declares sites, a library, or any other source — a new source is a new reader.

### Added

- **`RulersWriteBooksTest`** — three tests. The world tier's scribe list is exactly its living
  rulers, built through the shipped registry over a real founding. The same scope with one site and a
  library in it, nothing else touched, run forty years through the shipped machine, **hands the
  composer kings** — so the decision above is load-bearing rather than theoretical, and anyone who
  wants rulers kept out has to write a gate rather than rely on this staying quiet. And the census
  below. It sits in `sim.history` because `Founding.minting()` is package-private, which is the same
  reason `RulersDieOfAgeTest` does.

### Measured

- **Every author a world scope can offer is royal — one hundred percent, at every seed, by
  construction.** The world tier holds rulers and nobody else, so a composing world scope would
  produce a literature written entirely by kings. **That is a fact about the tier's membership and
  not about the list's rule**, and the fix is §2.9's eligibility gate refusing most kings for the
  same reason it refuses most farmers. A rank check would leave the number unchanged and hide it.
  Asserted as a count, so the day §S3.5 gives the world tier ordinary people the test fails and says
  which half moved.

### Notes

- **T4.1b left one unreachable refusal and this entry narrows why it is unreachable.** That entry
  recorded the world tier's book refusing `recordDeed` loudly, unreachable "because composition
  returns before touching a book at a scope with no sites". The reachability therefore depends on a
  scope's sources rather than on anything about deeds, and it arrives with the same settlement §S3.5
  is holding — which is now written down at the scope rather than in one entry's *Out* section.

---

## [Unreleased] — Civilizations: a king dies of old age, and nothing was there to write it down

T4.1b. The writer T4.1 named, the two ages a people declares, and the corrected mint. **Built, suite
green** — 1,802 tests, the eight standing `fail(...)` markers unchanged and none of them new here.

**Succession was not a prerequisite, and checking that is what unblocked this.** DF never waits for
an heir: a vacancy is filled by promoting from the appointing entity's roster, then from the
civilization's own, and failing both it converts a population count into a person. All three tiers
are empty for us for one reason — **no civilization owns a site with people in it**, which is §S3.5's
blocker and already the next entry, not a family of unbuilt systems.

**One symptom, three missing pieces.** T4.1 reported a single missing writer. Scoping it found that
the writer was missing because nothing above it existed either: the ledger had no way to revise a
record, the world tier had no book to step, and the mint was seating rulers who were already past
their own deadline. Each is small; the entry is the three together.

### Scope

In: the two ages per people and the shipped values; DF's founding-age rule; the ledger's fifth door
and its idempotence ruling; the world tier's figure book and the two scope accessors it needs; the
measurement of what a five-hundred-year world holds.

Out, and named rather than forgotten: succession of any kind (§S3.5 is its blocker, not this entry);
a deed door on the ledger — the world tier's book refuses `recordDeed` loudly rather than dropping
it, and the refusal is unreachable because composition returns before touching a book at a scope with
no sites; any consumer for biological maturity.

### Added

- **`FigureLedger.record(Death)`** — the fifth door, and the first that revises rather than creates.
  A region's people die as drafts and are installed already dead, so every death the ledger had ever
  seen arrived through a mint; a world figure never passes through a draft, which is exactly why
  nothing could kill a king. `Death` is a capability in the pattern of the four mint tokens — a final
  class with a private constructor, buildable only by a figure book — so `FigureBook.recordDeath`
  remains the only writer of a death anywhere rather than merely the usual one.
- **It hands nothing back, and that is the chokepoint holding.** A revision returning the revised
  record would have been a fifth way to obtain a `Figure`, and `MintChokepointTest`'s "the ledger's
  only producer is the mint" would have had to be relaxed to allow it. `theDeathDoorRevisesAndProducesNothing`
  asserts the void return and the private constructor, so the next door in this pattern inherits the
  argument instead of rediscovering it.
- **`LedgerBook`** — a `FigureBook` over named membership resolved against the always-resident
  ledger. `DraftBook` is the region's shape; this is the world's; the universal pass cannot tell them
  apart, which is what keeps one aging stage serving both tiers.
- **`WorldHistory.everyRosterFigure`** — the membership, as `rosterOf` unioned. Joined to the
  no-year exemption list with `lineOf` and `rosterOf`, for the same reason and stated at the test that
  enforces it: the set the pass ages and the set the predicate asks about must be one set.
- **`PreHistory.worldScope(chronicle, actors, book, races)`** — the two accessors the world tier was
  missing. Liveness comes off the book rather than beside it, so there is no arrangement in which a
  king is dead to the pass that buried him and alive to the pass that would dissolve his civilization.
- **`Race.maturityAge`** — biological maturity, shipped as declared data with a named trigger in the
  pattern of the race evil flag. **No consumer, and one must not be added to justify it**: its
  plausible readers are personality settledness and value drift, both unbuilt.
- **`RaceLoaderTest.nothingReadsBiologicalMaturity`** — a `SourceScan` over `src/main/java` asserting
  the field has no caller anywhere, so the day one appears the guard fires on that commit rather than
  the field quietly acquiring a reader that wanted an adulthood and took the wrong age.
- **`RulersDieOfAgeTest`** — nine tests: the age bands per people, the structural impossibility of an
  over-age ruler, a king who dies of old age in a year the pass decided, the door's three refusals,
  the book stepping rosters rather than the ledger, and the census below.

### Changed

- **The founding age draw is DF's rule.** `social adulthood + uniform(0, (shortest lifespan - social
  adulthood) / 3)`, replacing a uniform draw across the whole adult range up to the *longest*
  lifespan. The old shape could seat a dwarf at 168 against a deadline drawn from 150–170 — **minted
  already past the year age alone would have killed him**, so wiring the death writer without this
  would have killed a share of every world's rulers in the first year the pass ran. The new ceiling
  is strictly below the bottom of the band, which makes an over-age ruler unrepresentable rather than
  unlikely, and needs no guard to say so.
- **Every people declares two ages.** `adult_age` is social adulthood — the legal threshold, and what
  every existing reader already meant — and `maturity_age` is biological maturity. Both required in
  data, ordered, and the order is checked: a file declaring maturity below adulthood is refused,
  because the one mistake this shape invites is writing `36` and `50` the wrong way round, and nothing
  reads the field yet to notice. Java's convenience constructors collapse the two for fixtures; a
  *file* can never acquire the collapse by omission.
- **The shipped ages moved.** Dwarf 36/50, elf 68/94, goblin 4/6 — against 12, 20 and 14 before, which
  were social adulthood standing alone and set low. Elf lifespan 300–320 against 160–180.
- **The goblins are mortal: 20–23.** They carried §A7.3's absent lifespan on the DF-fidelity argument
  that DF writes them no `MAXAGE`. That argument's own paragraph predicted the problem from the other
  side, and the world tier stepping its people is what made it real: **an immortal people is a
  civilization nothing in this build can ever dissolve**, so the last thing standing in every world
  would always have been goblin. **The mechanism is not deprecated** — the absence is still how a pack
  says age kills nobody, the pass still skips before deriving, the derivation still throws if asked —
  and the two tests that held it moved off the shipped goblins onto a fixture people, which is where
  a test of a shape belongs anyway.

### Measured

- **A five-hundred-year world holds nothing at the end.** Eight worlds, nine civilizations each: all
  72 fall, and the last one is gone by **year 241**. Dwarf rulers reign 82–131 years, elves 159–239,
  goblins 12–19. The world then stands empty for the remaining half of its pre-history.
- **That is the correct output, and it is asserted rather than tolerated.** Every founding ruler dies
  of age inside the pre-history and no tier can fill the vacancy he leaves, for the §S3.5 reason at
  the top of this entry. `whatAFiveHundredYearWorldHoldsAtTheEnd` fails if a civilization *survives* —
  which would mean something filled a vacancy — so the day succession lands, the measurement is
  revisited rather than silently invalidated.
- **Recorded because an empty world looks broken and is not.** Left unwritten, the next person to open
  one spends a day deciding the simulation is defective. It closes when §S3.5 does.
- **Ages at seating, observed:** dwarves 37–74, elves 76–145, goblins 4–9, against the rule's declared
  36–74, 68–145 and 4–9 — the low ends are sampling, not a different band.

### Notes

- **Only the aging stage woke at the world tier**, and that was checked rather than assumed. Giving
  the world scope a book turns on every producer that reads one: the scribe list is ungated and now
  names the rulers, but composition returns before touching a book when the scope has no sites; the
  single and resident lists gate on sites and stay empty; widowhood walks a relation store that is
  empty. So marriage, births, deeds and composition remain as absent at the world tier as they were,
  and the entry changes one behaviour rather than eight.
- **The mint's idempotence answer did not carry over to the death door**, and it needed its own:
  the same death is free, a different one throws. Agreement is safe because the year is derived from
  the figure's identity and never rolled, so a re-run cannot produce a different one — two answers
  that agree are one computation run twice, which is what an interrupted founding replaying its years
  actually is.
- **Not verified on a dev server.** The path is the same one a founding takes and the suite drives it
  end to end from `CivFounding.place` through the shipped machine; what a server would add is the two
  storage-backed accessors, which are one line each.
- `TombstoneLedgerScaleTest.aMillionStubsLoadQuicklyAndResolveInConstantTime` failed once under full
  suite load and passes alone. Timing-sensitive and pre-existing; not caused by this work and not
  counted as one of the eight standing markers.

---

## [Unreleased] — Civilizations: a civilization is not beaten, it runs out of people

T4.1. §S3.6.1's dissolution predicate, and the first civilization this simulation dissolved on its
own. **Built, suite green** — 1,789 tests, the eight standing `fail(...)` markers unchanged and none
of them new here.

**The rule is two conjuncts and it is a pure function.** `Dissolution.dissolves` reads a
civilization's own stored aggregates — the roster its record names, the pools it owns — and nothing
else. No defeat term, no timer, no roll, and **nothing notifies it**: no death handler decrements a
counter, no site subscribes a civ to its population, and there is no cached verdict anywhere. That is
the property §S3.6.1 asks to be preserved rather than optimised into an event-driven update, and it
is the reason a region founded at year 40 and evicted for three centuries can still be right about
who fell while it was gone. The test for it asks the same question of a history round-tripped through
its codec, which is the strongest available statement that there is no hidden state — a codec carries
records, not notifications.

**Split from the pass on purpose.** `DissolutionStage` walks the year's civ list at the close and
decides who is asked; it holds none of the rule. Keeping the two apart is what lets the predicate be
recomputed at any time by anybody, which is the whole of what transfers to region-on-demand.

**T3.7's debt is discharged.** §S3.6.1a built the gate before the thing it guarded and said the first
real dissolved civilization was owed here. It is now a real founding through `CivFounding.place`, a
real death record in a real `FigureLedger`, the shipped nineteen-stage machine run year by year, and
a fall nobody wrote: the civ stands in every year up to the one the pass could first see its king was
dead, and falls in the year after.

**One prerequisite is not discharged, and it is named rather than worked around: nothing in the
shipped tree can kill a founding ruler.** He is minted at the world tier (§S3.3.1) and the world tier
steps no people — the universal pass runs over a region's own drafts and he is in none of them. So
every test here supplies the death record, and **a played world's civilizations still stand forever**
— because their rosters cannot die, not because the predicate declines to fire. That is one missing
writer in one named place, and it is the whole distance between this entry and a world that buries
its own. It is stated here rather than left to be discovered as "dissolution does not work".

Not verified on a dev server. A server can walk the whole path and would find nothing to dissolve,
for the reason in the paragraph above.

### Added

- **`Dissolution`** — the predicate, as two conjuncts each readable on its own. Asserted over every
  combination of the two, including the populated arms that nothing in this build can reach, so the
  second conjunct arrives carrying its own evidence rather than being switched on later by whoever
  wires the pools up.
- **`DissolutionStage`**, first in the close: after the universal pass has recorded the year's deaths
  and before the validator, so the record checked is the one it wrote. It draws no numbers and
  consumes a list the validator already builds, so no list moves in the build order and no stream
  moves (§S7.7).
- **`WorldHistory.rosterOf`** — every figure a civilization's record names, rulers then office-holders.
  **It takes no year**, which is `lineOf`'s exemption and for the same reason: membership is
  cumulative and keeps its dead, so a roster filtered to the year asked about would drop exactly the
  people the predicate wants to know whether anybody outlived. Derived from the always-resident
  history rather than swept out of the ledger, because *its own stored aggregates* is the property
  that has to survive and a sweep of every figure in the world is the shape §A7 rules out.
- **`Liveness`** — the by-id probe the first conjunct is asked through, because the two tiers hold
  their dead in different places: a region has drafts and a book, the world has the always-resident
  ledger and no book at all. A scope's default answer is its own book's, so nothing that already
  works needed wiring. **Unknown is alive**, exactly as `FigureBook.isDead` has it, and that polarity
  is load-bearing: a scope holding half a world can never bury a civilization on the strength of not
  having heard of its people.
- **`CivPopulations`** — the second term's seam. Every scope answers zero, and that is a fact about
  the world rather than a stub: pools are keyed by site and nothing maps a site to a civilization
  (§S3.5). A sum rather than a per-pool test, and the two provably cannot disagree because a pool
  cannot hold a negative headcount.
- **`CivilizationsDissolveTest`** — twelve cases, including the ledger read (a death year *and* a
  tombstone both count as dead, read through `FigureView` so a stripped record is not reported alive)
  and the one-way latch, which is checked by running thirty-five years past a fall: a second
  dissolution would throw on `Span.ending`, so the cheap assertion is also the loud one.

### Changed

- **The world scope can say who has died.** `PreHistory.worldScope` gained a ledger-backed overload
  and `WorldFounding` passes it, through a region storage that refuses to be touched — resolving an
  id is a read and a read that reached region storage would be the §S2.3 bug rather than a slow path.
  Without it the pass would have evaluated the predicate against an empty book and reported nothing,
  correctly, for a second reason nobody could see.
- **`FoundingRerollTest` now seats a ruler.** Its founding stubs the mint down to "is there a site
  here", so its civilizations named nobody — an empty roster, which this entry reads as a
  civilization that has run out of people, in year 1. The fixture was recording half a founding; the
  half it dropped is the one §S3.6.1 says prevents a same-year founding and death.
- **`DeadGatesTheSimulationTest`'s standing civilization gained a king**, for the same reason and with
  more at stake: without one it dissolves in the first year it is stepped, and every absence that
  class asserts stops meaning anything while still passing.
- **`StageMachineTest`** counts nineteen stages, and the census names the new one in place.

### Notes

- **An empty roster dissolves, and that closes a settle-by.** §S3.9 asked whether a same-year founding
  and death is reachable and guessed the seated ruler prevents it. Both halves are now answered:
  reachable exactly when a civilization is recorded with no ruler, and prevented on the real path by
  the ruler the founding seats in the same block. No guard was added — a special case in the predicate
  would have made a caller writing half a founding look correct.
- **The fall closes the reign and every open tenure, and does not close wars.** A tenure outliving its
  civilization is precisely the state T3.7's gate stops reporting and the validator refuses, so
  closing it is a consequence of the fall rather than a second mechanic. A war is not: nothing
  declares one yet, and what happens to a war whose belligerent has dissolved — victory, collapse, or
  a war that simply stops — is an answer the war system owes. The validator will demand it on the
  commit that first declares a war, which is the right place to be asked.
- **DF's idempotency check is the one flag test that is not free here.** The civ list holds who stood
  *in the year being run*, so a pass replaying year 21 of a world that already records a fall in 120
  is handed that civilization, correctly. It is skipped in the pass and not in the predicate: "nobody
  is alive and nothing is owned" stays true of a fallen civilization, and what changes is that there
  is nothing left to record.
- **A region dissolves nothing, structurally rather than by a test.** A region's scope declares no
  chronicle, so its civ list is empty and the stage iterates nothing — a worker holds no world and
  cannot end one. Had the list somehow been non-empty, `Chronicle.none()` refuses the write rather
  than dropping it.
- **`TombstoneLedgerScaleTest` flaked a second time** under full-suite load and passes alone, on a
  run that touches no ledger code. Twice is the signal: it is a wall-clock ratio assertion measuring
  the machine, and it should be converted to something load-independent before it fails on a day when
  something really did regress.

---

## [Unreleased] — Civilizations: fourteen sites, and the tombstone already handles four of them

T3.7. §S3.6.1a's liveness gate, audited and closed. **Built, suite green** — 1,777 tests, the eight
standing `fail(...)` markers unchanged and none of them new here.

**The count is the result, so it goes first: fourteen sites.** DF gates on its dead flag in 62
places across 43 functions; a cross-cutting audit of this tree that reported two sites would not
have been done, and one that reported sixty would have been auditing DF. Fourteen is what one entity
kind buys you — §5 is out of reach at T3.1b so no site government exists, DF's eight live clocks are
out of scope, and a civilization is the only thing in the tree that can be dead.

**Four of them iterate, and the tombstone means they were already correct** — the build
(`CivListProducer`, which is the year filter every pass below it inherits), the step
(`ActorStepStage.drift`), the close (`ValidateStage.checkCivilizations`), and the declared-empty
`per_civ` economy slot, which steps nothing. That is the free case §S3.6.1a predicted, and it is now
asserted rather than assumed: the shipped cycle runs 181 years over a fixture holding a fallen
civilization, and the drift stage is never handed it while the standing one drifts.

**Five resolve by id, and those are where DF's flag test had to survive**, because an id still
resolves — to a tombstone. `rulerOf`, `holderOf`, `officesOf` and `atWar` return at the head;
`officesHeldBy` continues the loop. Both of DF's arms, in DF's polarity, and neither invented: the
loop arm is there because that query is keyed by the holder and reaches the civilization one record
at a time, which is the shape DF's per-entity sweeps have.

**The flag itself does not survive, and the substitution is §A8.1's.** `stoodIn(civ, year)` is the
gate. DF's flag answers about now; a span answers about the year it is asked, so a region catching
up at year 40 and global history at 300 disagree about exactly the civilizations that fell in
between — which is the whole reason this build has no `isDead()` to test.

**One hole, found by the audit and closed in it.** Reigns were held to containment inside their
civilization's span; offices, which arrived at T3.2, never were. That was harmless until this entry
and stopped being harmless the moment the gate landed: a tenure running past the fall is state the
gate silently stops reporting, and from outside, an absence of work and a loss of state look
identical. `ValidateStage` now refuses the year, which is what makes the gate's silence provably the
first one.

**Nothing can be dead yet, and that is the right order.** Phase 4 builds dissolution; this is the
guard written before the thing it guards. Every assertion here therefore runs against a
hand-built fixture — a civilization given a fall date by hand — and none of it is evidence about a
civilization the simulation dissolved on its own. **T4.1 owes that check** and this entry does not
discharge it.

Not verified on a dev server. Nothing here has a path a server can walk: no world can dissolve a
civilization, which is the same sentence as the paragraph above.

### Added

- **`DeadGatesTheSimulationTest`** — seven cases, and the audit itself lives in its class doc rather
  than in this file, so the count is next to the code that would change it. The structural one finds
  the head-returning by-id queries **by reflection**, for the reason `DatedWorldStateTest`'s
  year-taking check does: a fifth one added later with the gate forgotten fails on the commit that
  adds it. It also pins the audited set by name — the count is part of the result, so a query
  arriving or leaving is a fact the suite states rather than absorbs.
- **The fixture leaves the fallen civ's reign, office and war open, running past the fall**, and
  that is the only shape that can tell a gate from an accident. A dissolution that also closed every
  span would answer "nothing" to every dated query on a tree with no gate in it, and the test would
  pass having proved nothing.

### Changed

- **`WorldHistory`'s five dated by-id queries gate on the span.** `officesOf` returns an empty list
  rather than a filtered one, `rulerOf`/`holderOf` an absence, `atWar` false; `officesHeldBy` skips
  per record. For `rulerOf` and `atWar` the gate cannot change an answer today, because reign and war
  spans are already validated inside their civilizations' — it is the invariant made executable at
  the point of use, which is where a future writer will meet it.
- **`ValidateStage` checks an office against its civilization's span**, symmetric with the reign
  check beside it and stated in the doc as the check that makes the gate's silence legible.

### Notes

- **Two queries take no year and are deliberately not gated, and both would be defects if they
  were.** `civilization(id)` is the tombstone read itself — §S3.6.3 is explicit that a tombstone
  reading as a missing entity converts 62 uniform skip sites into 62 error paths, which is a worse
  trade than the memory saved. `lineOf` is a line of succession rather than a point in time, so
  there is no year for a gate to test.
- **Three more resolve by id and stay open on stated grounds.** `ValidateStage`'s span checks must
  see fallen civilizations or they stop checking the spans that ended; `CivEntityValues` derives a
  block that is a function of the id alone (§S3.1.2), so gating it on "stands now" would be the
  current-value path §A8.1 removes; and `/dwarfcraft region` names a claimant out of its record,
  which is the readability the tombstone exists to keep.
- **The stores keyed by `CivId` were audited and are not sites.** `Territory`, `Frontier`,
  `CultureBook` and `ArtifactLedger`'s claims hold no dated question, so there is nothing in them for
  a gate to test — a fallen civilization's claim is the same historical fact after the fall as
  before it, which is the append-only posture §S3.4 already commits to. Named here so the next audit
  does not re-derive that they were considered.
- **`TombstoneLedgerScaleTest` flaked once under full-suite load** (`resolve is not O(1): 70ns at 1k
  vs 454ns at 1M`) and passes alone. It reads `FigureLedger`, which this entry does not touch. A
  wall-clock ratio assertion running beside the rest of the suite on a RAM-constrained machine is
  measuring the machine; worth converting to something load-independent before it fails on a day
  when something really did regress.

---

## [Unreleased] — Civilizations: a frontier is maintained by growth, and nothing here grows

T3.4. §S3.4's frontier, derived. **Built, suite green** — 1,770 tests, the eight standing
`fail(...)` markers unchanged and none of them new here.

**The task arrived expecting to be emptied, and it very nearly was.** T3.3 left it holding two
things: the frontier's unit, and whether it is a store at all. The second one answers the first
task's shape entirely. **DF's frontier store and its yearly sweep are one thing with one cause, and
the cause is claims that grow** — seventeen stamp sites, a new one every time a civilization founds
a site, so the set changes underneath and re-deriving it means sweeping a full-map bitmap. Neither
half of that is here. One stamp per civilization, at founding, into an append-only record whose
union has no counterpart: **a yearly pass over a set that cannot change is maintenance of nothing**,
and the store it would maintain is the one thing DF needed that we do not.

**So the store and the pass are both absent for one reason and not two, and the shipped thing is the
question** — a claimed region with a neighbouring region the same civilization does not claim,
computed when asked, over a few hundred coordinates rather than a bitmap. §S1.2's own rule is derive
rather than store, and this is the case it was written for.

**What would build it was named, because that was the task's condition for building it at all.**
The pass that founds civ-owned sites: it is what puts a second stamp on a living civilization, which
is what makes a claim grow, which is what the sweep exists to service. **That is the same absence
that keeps the influence index a copy of the ownership index rather than a store** (§S3.4.3) — one
stamp per civilization means the two bitmaps hold identical content, and it stops meaning that the
moment something stamps twice. The two absences have one cause and it is worth stating once: they
are the single stamp, said twice.

Not verified on a dev server this time. The claim path it reads was walked on one in T3.3 and is
unchanged here; what is new is a derivation over that record and one line of a readout, and both are
covered by tests against real stamps.

### Added

- **`Frontier`** — the derived query, and where the argument for having no store lives. Two entry
  points, `of` for a claim's whole edge in reading order and `bounds` for one region, and no state
  of any kind: nothing is written, nothing is cached, and there is no annual hook.
- **`FrontierTest`** — nine cases, including the one the task asked for: a region that stops being
  on an edge leaves the frontier while the store it derives from only grows. It passes with no erase
  step existing anywhere in the tree, which is the finding rather than an implementation detail.

### Changed

- **`/dwarfcraft region` marks a claimant whose edge this region is on.** Per claim rather than for
  the region, because claims overlap and a neighbour claimed by somebody else is still ground you do
  not hold — one region is interior to one claim and frontier to another, and both readings are
  correct.
- **§S3.4.4 stops being a question and becomes the section.** It carried "whether it is a store at
  all" as T3.4's to decide; it now carries the decision, the definition, and what would reverse it.
  The Scope table's row follows: the frontier store and the yearly re-test are one deferred item with
  one closing condition, not two.

### Notes

- **The edge is a claim's own, not the world's.** A world-level frontier — claimed by anybody,
  bordering on claimed by nobody — is a different question and would need a rule for whose edge it
  is. Nothing asks it yet, and inventing an answer would be the contest step §S3.4 keeps saying does
  not exist.
- **Uncivilized is unclaimed**, so a claim clipped by the edge of the civilized world is on the
  frontier along the whole clip. Out there is ordinary Minecraft, and it is as unclaimed as ground
  gets. This is the same honesty as the clip itself: a seat near the edge claims less because there
  is less world there.
- **Neighbouring is all eight around, at distance 1 under the metric the radius is measured in.**
  For DF's filled square the four-neighbour and eight-neighbour readings agree, so the choice is
  invisible there and only shows up here, where the extent thins a claim into a blob: a region
  attached to the rest only cornerwise is on the edge, and it is on the edge under the same metric
  that decided it was in the claim.
- **Nothing was added to the annual cycle, and that is the deliverable.** The cheapest way to get
  this wrong would have been a stage that runs once a year over every civilized region of every
  world, forever, re-deriving a set that has not changed since founding — the cost of the mechanism
  without the mechanism.

---

## [Unreleased] — Civilizations: a claim is centred on a place, and a seat is one

T3.3. §S3.4's territory stamp, built around the seat. **Built, suite green** — 1,761 tests, the
eight standing `fail(...)` markers unchanged and none of them new here. (`TombstoneLedgerScaleTest`
also failed on the final run at 345 ns against its 300 ns ceiling and passed on the run before it;
it is a timing assertion on a loaded machine, not a finding.)

**The question this task opened with was whether territory was blocked on the same absence as §S3.5,
and it is not.** T3.1b established that no civilization holds a site — at year 1 there is none, and
the settlements the region tier founds afterwards belong to nobody. §S3.5 is out of reach on that,
because a site government takes a site as its **object**: it governs one, its mint is atomic with
founding one, its offices are conditional on that one's type. **A stamp takes a site as a
position** — somewhere to be centred, and nothing else about it. A civilization has a position from
year 1, exclusively and for keeps, and it is its seat. §S3.5's refusal of a substitute site does not
carry over, because that refusal turned on a proxy dropping the part that makes the mechanic worth
having, and a coarser coordinate for a centre drops resolution instead.

**So this is a substitution, recorded as one, and it changes the unit.** Not a site position but a
civilized region; not DF's 16 world tiles but a count of regions; and the frontier (T3.4) inherits
the change, since it derives from whatever the claim is stamped in. What is lost is resolution and
multiplicity — one stamp per civilization for as long as a civilization has one place. Neither is a
step of the mechanism, and the other sixteen call sites arrive with the civ-owned site pass as more
calls to the same stamp.

**Entry 7 stays falsified.** The claim is computed purely from where the civilization is, exactly as
DF's is. It is also not a statement about the settlements standing inside it: those are drawn from
the global race table and descend from nobody (§S3.3.0a), and a claimed region is a region a
civilization claims.

Verified on a real founding, not only in tests: `/dwarfcraft pregen small sparse 20 confirm` on a
dev server founds three civilizations claiming **60 of that world's 64 civilized regions**, writes
`territory.dat` beside `world_history.dat`, and `/dwarfcraft region 0 0` afterwards names all three
of them as claimants of the origin region — which is the overlap case, from a world rather than a
fixture.

### Added

- **`Territory`** — the ownership index, per civilization, in region coordinates. Append-only with
  no erase, and structurally so: the one mutator unions and there is no counterpart to it. A claim
  that could be dropped would be a border that could move, which is the growth-and-pressure system
  §S3.4 says does not exist in DF and must not be invented here.
- **`TerritoryStamp`** — the stamp, and where the substitution's argument lives. Square of the
  radius around the seat under the metric `RegionPos.distanceTo` already uses, clipped to the
  civilized extent. Drawless and deterministic: a claim is a function of a seat, a radius and the
  extent, so it costs the founding no random numbers and cannot move what any civilization founded
  after it gets.
- **`TerritoryData` / `TerritoryStorage`** — the save, hung off the overworld beside world history
  and created implicitly, because an empty record is the correct reading of a world whose
  civilizations claim nothing.
- **`TerritoryRadiusCensusTest`** and **`TerritoryRadiusDerivation`** — AR15, for the radius. See
  *Measured*.
- **`TerritoryRadiusTest`** — the radius, re-derived from the checked-in civilization census on
  every build. The number is not written down anywhere it could go stale: a re-census that moves our
  ladder moves the radius, and a build that keeps the old one fails here.
- **`/dwarfcraft region` prints who claims it**, by name, beside whether the region is civilized —
  a claim is state a player is affected by, so it is inspectable in-game (§S3 legibility). It lists
  every claimant rather than picking one, because printing a single owner would be inventing the
  contest step the simulation does not have.

### Changed

- **`CivFounder.Founding` carries five values, not four**, and step 5 of §S3.3's order is no longer
  a comment saying it is deferred. `CivFounding.commit` writes the claim beside the reign and the
  office, and the founding log line now says how much of the world its civilizations claim.
- **`CivFounder.over` takes the civilized extent**, which is what the stamp is clipped against. It
  is passed rather than recovered from `CivSeats`, because the seat pool deals itself down and a
  claim has to be clipped against the whole civilized world rather than against what is left
  unseated.
- **§S3.4 gains 4.1 to 4.4**: the substitution argument, the measurement, the three things not built
  and their separate reasons, and what T3.4 is left holding. §S3.3's step 5, §S3.3.0a's deferral
  paragraph, the Scope deferral table and §S3.8's divergence table all follow it.

### Notes

- **The store's write method is `claim` and not `stamp`, and that is not a preference.**
  `OneCensusTest` holds the artifact ledger's belief writer to one caller by scanning the tree for
  `.stamp(`, and a second unrelated `.stamp(` in `CivFounding` tripped it. Renaming this one was the
  fix; widening that scan to admit a new call is exactly the tidy-looking diff the test exists to
  catch.
- **The two guards that failed on the new store both failed correctly.** `SaveIntegrityTest` caught
  a saved-data type before its integrity check knew about it and `DerivedOverrideStorageTest` caught
  a store written into a save without the derived-override scan looking inside it. Both were updated
  by adding the store, which is what they ask for.
- **The claim is stamped where the mint is, not where the commit is.** It is a pure function of the
  seat and could have been recomputed at commit; carrying it keeps `CivFounder` the one place that
  says what a founding civilization gets, and keeps a rejected attempt's claim as discardable as its
  ruler.
- **Overlap is ordinary and nothing resolves it.** Two civilizations seated within twice the radius
  both claim what lies between them, and neither wins it. There is no diffusion step, no contest and
  no border pressure, because there is none in DF.

### Measured

**The radius: 6 regions.** DF's 16 is in world tiles and does not port — 16 regions would be a claim
eight kilometres from its seat in every direction. What ports is *how much of its world a founding
civilization's claim covers*: the claim over the map area per civilization, which is above 1.00
exactly when a world's claims overlap.

DF's ladder is 18.84 / 5.00 / **2.58** / 2.62 / 0.66 across its five map sizes. Ours spans 27x in
civilized regions against a count band of 3 to 9, where DF spans 228x against 8x, so **one radius
cannot match both ends of the menu** and fitting a curve to that would be fitting a coincidence.
*The judgement, stated because it is not a measurement:* the ladders are matched at their middles —
DF's small world, and our medium/normal rung at 619 civilized regions and 9 civilizations. Both are
medians of their own ladder rather than rungs picked for the answer they give.

| Radius | Regions claimed | Ratio | Of DF's |
|---|---|---|---|
| 4 | 81 | 1.18 | 0.46x |
| 5 | 121 | 1.76 | 0.68x |
| **6** | **169** | **2.46** | **0.95x** |
| 7 | 225 | 3.27 | 1.27x |
| 8 | 289 | 4.20 | 1.63x |

**6 wins outright**, so unlike §S3.2.1a's cap there is no interval to choose the middle of — and the
test asserts the strict win rather than the number, because a tie would mean the ladders match at a
point the derivation cannot resolve.

**What a founded world actually claims is about half of that**, and the gap is worth carrying
forward. Nine shapes at four seeds, stamping around the seats the real placement dealt:

| Shape | Civilized | Civs | Covered | Stamped |
|---|---|---|---|---|
| small/sparse | 75 | 3 | 90% | 1.94 |
| small/normal | 120 | 3 | 84% | 1.78 |
| small/crowded | 168 | 4 | 88% | 1.97 |
| medium/sparse | 362 | 9 | 68% | 1.24 |
| medium/normal | 619 | 9 | 69% | 1.29 |
| large/sparse | 854 | 9 | 41% | 0.51 |
| medium/crowded | 877 | 9 | 68% | 1.26 |
| large/normal | 1,418 | 9 | 45% | 0.53 |
| large/crowded | 2,020 | 9 | 42% | 0.53 |

The middle rung stamps 1.29 against the 2.46 it was chosen by, because **our extent is a thinned,
irregular blob rather than DF's filled square**: a seat anywhere near the frontier loses half its
claim to regions that are not civilized. The derivation reads the unclipped number deliberately —
DF's side of the comparison is unclipped too, and a radius read off the clipped one would move when
a seat did. Both numbers are reported so that neither can be quoted as the other.

---

## [Unreleased] — Civilizations: the throne is the last line of the file

T3.2. §S3.1's ruler, seated in an office. **Built, suite green** — 1,746 tests, the eight standing
`fail(...)` markers unchanged and none of them new here.

T3.1 minted the ruler and left one clause of §S3.1 unbuilt: *holding the law-making office at link
strength 100*. It held the backwards scan back on purpose, because there was nowhere to write the
answer and a scan whose result is discarded reads as a mechanism that is present. **The fix was to
build the missing half rather than the scan** — §S3.2's assignment store — after which the scan is
one line.

**Registry order decides who rules, and the shipped data said the wrong thing.** DF scans an
entity's positions from the end and takes the first carrying the law-making responsibility. We have
no position definitions at all — an office is an id a roster names — so nothing can be asked whether
it makes laws, every entry is a candidate, and the scan stops on the first one it reads. *The
law-making office is therefore defined as the last one declared*, and all three shipped rosters
declared their throne **first**: a backwards scan over them would have crowned the hammerer, the
diplomat and the snatcher. The rosters were reordered, and a test pins the three thrones by name so
that moving `monarch` up a line fails loudly instead of shipping a world its hammerer rules.

A predicate returning true for every office was rejected: it would have been a filtered scan wearing
a table's clothes, and would have read as though the responsibility data were present.

### Added

- **`Incumbency`** — §S3.2's position assignment. One office of one civilization, its holder, the
  link strength and a span. A founding writes exactly one per civ, at strength 100.
- **`CivTemplate.lawMakingOffice()`** — the backwards scan, with what it cannot say written at it
  rather than around it. Total, never optional: an empty roster is already refused at construction,
  because a civilization is never headless.
- **`WorldHistory.holderOf` / `officesOf` / `officesHeldBy`** — all three take the year, like every
  other query on the type (§A8.2). `DatedWorldStateTest`'s reflection guard caught the new record accessor on the
  commit that added it, which is what it is for.
- **`/dwarfcraft figure` prints the office** — which seat of which civilization, since when, at what
  link strength, asked by year. The ruler is state a player is affected by, so it is inspectable
  (§S3 legibility). Printed outside the full-record/tombstone branch for the reason descent is:
  stripping a record does not vacate a seat.

### Changed

- **The three shipped rosters declare their throne last** — `monarch`, `druid`, `demon`. The order
  in those files is now load-bearing data, and `CivTemplate` says so at the list.
- **`CivFounder.Founding` carries four values, not three.** The office lands in a fourth store, and
  `CivFounding.commit` writes it beside the reign.

### Notes

- **`Reign` is untouched, and the overlap with it is deliberate.** A reign answers *who led this
  civilization*; an incumbency answers *who holds this office*. They coincide for one seat in year 1
  and diverge as soon as the claim work-list fills a seat that is not the throne — those incumbencies
  have no reign at all, because holding the brokership is not ruling. Deriving the general case from
  the special one is the shape that was refused. Where they do coincide, `CivFounder` writes both
  from one scan and one figure, so the founding pair cannot be written inconsistent.
- **No save version.** A vacancy is the absence of a record (§S3.2), so a history written before the
  store existed reads as a world whose offices are all vacant — which is what it was. There is no old
  value to salvage and therefore no sentinel to invent; the field is an absent list. Tested both
  ways: a seated world round-trips, and a pre-offices history still reads.
- **Nothing reads the link strength**, and nothing should be given to read it to justify the field.
  Its consumer is §D3.3's prestige score, whose other two inputs — office precedence and hero
  reputation — do not exist here. It is stored rather than assumed because the succession and the
  claim work-list will write links at other strengths against the same positions, and a constant
  would have to become a field then.
- **The Entry 9b/9c latch is not consulted, and the test says why rather than only that.** At year 1
  a civilization's population is nobody, so *every* civ in the suite is one below any requirement a
  position could state, and every one is still seated. The stronger statement is structural:
  `CivFounding.place` takes tables, an extent and a stream, so no population source is in reach and
  no requirement *can* be read — the same argument that makes the seam unable to write.

---

## [Unreleased] — Civilizations: a seat is not a site, and §S3.5 is out of reach

T3.1b. **Design only — no code changed, nothing built, no suite run.** T3.1 gave a civilization a
seat and recorded the site government and the territory stamp as deferred. Both records were wrong
about *why*, in the same direction: they named work nobody had done, when the thing in the way is
that **no site is founded by a civilization at any point in this build**.

**The correction is to §S3, and it costs the entry two sections.**

| Read as | Actually | Where it now says so |
|---|---|---|
| The seat is how we do a founding site | A divergence, and it had no untranslatability argument | §S3.8's new row |
| §S3.5 is deferred on registry work | Out of reach — a site government governs a site | §S3.5's header, and the Scope table |
| The seat's region is the civilization's | Its settlements ignore who is seated there | §S3.3.0a |

**The argument the seat needed is not the obvious one, and the obvious one is false.** The tier
split does not exist so a region can be founded on demand: §S7.1 founds *every* civilized region
eagerly at world creation and §S7.2 withdrew presence-driven density outright, as a fix to a problem
that only existed while the civilized area was unbounded. `WorldFounding` runs in that order — place,
years, `RegionFounding.foundAll` — and nothing about it is lazy. What is actually in the way is that
a region is the unit of **realisation and eviction** (§S1, §S4.2) and its generation runs on lockless
parallel workers that may read only what was fixed before they started (§S4.1, §S4.5). Site-scale
content is therefore region-owned and the civ roster is seed-time data above it, so year 1 has
nothing at site granularity to hand out. DF has neither property: bounded, single-pass, fully
resident, never evicted.

**The argument is bounded on purpose.** It says a civilization holds no site *at year 1* — not that
it never holds one. Left unbounded it would be quotable, later and by someone else, as licence for a
civilization that never owns a site, which is a design decision this entry has no business making in
a divergence row.

### Changed

- **§S3's Scope moves `SiteGovernment` out of scope**, and the deferral table gains it as a first row
  with a reason and a closing condition. T3.1 left T3.5 and T3.6 looking merely unstarted; a
  deferral with a reason and one without are different records, and this file distinguishes them
  everywhere else.
- **§S3.3's fourth step says "a seat"**, not "a founding site". §S3.3.0a is retitled and its
  site-government paragraph names the blocker that binds rather than the registry work that does not.
- **§S3.5 opens by saying it is out of this entry's reach** and that nothing should be built against
  a substitute site — a seat standing in for one, or the nearest settlement in the seat's region.
  Same refusal, and the same reason, as the rejected substitute sanctification condition: the proxy
  drops the part that makes the mechanic worth having.
- **§S3.8 gains the seat**, with the argument above.
- **§S3.10 gains what this entry does *not* unblock.** It read as though a civ to attach a site to
  were the same as a site founded by a civ.

### Notes

- **The dependency is finer than "site realisation", and this file is where the conflation started.**
  §S3.5 needs ownership at the record level; the underworld breach and holy relic minting need
  something on the ground. Those are not the same trigger, and the second is the one "site
  realisation" names. Whether the owning pass rides with realisation or lands before it is an open
  choice — recorded in §S3.10 as one rather than settled here. The T3.1 entry below and the *Open*
  table both say "site realisation" for the per-civilization site-founding pass; they are left as
  written, because they are a record of what was believed when the work shipped.
- **A seat region's settlements are drawn from the global race table** — `RegionSites` reads
  `region.tables().races().randomPeople(random)` and consults nothing about who is seated — so a
  dwarf civilization's seat ordinarily holds elf and goblin settlements and may hold no dwarf one.
  Stated in §S3.3.0a because it is what a reader assumes is already true. It is the same gap §S3.5 is
  blocked on, seen from the region tier, and it is what §S3.2.1b means by a ratio rather than an
  occupancy.
- **The code was already right; the design document lagged.** `Civilization` and `CivSeats` both say
  in their own text that a seat is not a site link. This is the drift direction this file's opening
  warns about, arriving from the side it does not warn about — docs behind code, rather than ahead of
  it.

---

## [Unreleased] — Civilizations: a world is founded on its civilizations

T3.1. §S3.3's founding order, built, and wired into both founding paths. **Built, suite green** —
the eight standing `fail(...)` markers are unchanged and none of them is new here.

**Three built-and-unreachable things close, and two of §S3.3's six steps are deferred with reasons.**

| Owed | Shipped in | State |
|---|---|---|
| `CivPlacement` has no founder | T2.5 | **Closed.** `CivFounder` is the mint. |
| `WorldFounding` runs one attempt | T2.6c | **Closed.** `CivFounding` wraps both founding paths in the attempt loop. |
| `Figure.primaryEntity` has no writer | T1.5 | **Closed.** The founding ruler's slot holds their civilization. |

Deferred, each with its reason in §S3.3.0a: the **site government** (needs an entity kind, a
registry and the eight-field snapshot, and is conditional on a site type no table resolves), the
**territory stamp** (three stores nothing has, stamped per founded site, at a radius §S3.4 says is a
measurement nobody has taken), and **which office the ruler holds** (no position-assignment store to
write the backwards scan's answer into — so the scan is deliberately not written, because a scan
whose result is discarded looks like the mechanism is present).

Verified on a real founding, not only in tests: `/dwarfcraft pregen small sparse 20 confirm` on a
dev server writes three civilizations — one dwarf, one elf, one goblin — three seats, three reigns,
three `civ_actor` standings and three figures carrying `primaryEntity`, all in `data/dwarfcraft`.

### Added

- **`CivFounder`** — §S3.3's mint. A template by reference, a name at the `civilization` name type
  in the founding people's tongue, a seat, and a ruler. Values are step 2 and have no code, which is
  the step being done right: the block is a function of the id and is derived at every read
  (§S3.1.2).
- **`CivSeats`** — the founding site, at the granularity the world tier has. A seat is a civilized
  region and one civilization takes it; settlements are region-tier and are founded after the world
  tier's years, so no `SiteId` exists at year 1 to give a civilization.
- **`CivFounding`** — the wiring. Placement, verdict, re-roll and commit in one call that takes the
  caller's years as a parameter, so the loading-screen path and `/dwarfcraft pregen` cannot found
  different worlds. The commit runs inside the accepted attempt and before the caller's years, so it
  cannot be forgotten and a rejected attempt reaches neither.
- **`CivFounded`, a fourth door into `FigureLedger.mint`** (§S3.3.1). A founding ruler took no
  workstation, filled no regional floor and was born to nobody the world records. Nobody pays for
  them and nobody could: they are minted before any region exists, so there is no headcount to
  debit. `MintCallSiteTest` and `MintChokepointTest` now guard four doors — that failure is the
  review a new way of producing people is supposed to get.
- **`FigureId.ofWorld`** — a world-scale figure id. A founding ruler exists before any region has
  been generated, so a region-derived id would collide with one that region later hands out.
- **`Civilization.seat`** — the one per-civ field beside its identity, and the one fact about a
  civilization that is neither shared with its template nor derivable from its id.

### Changed

- **The civilization count is a dial read back, not a projection.** `Grounding.UNBUILT` is gone and
  the readouts mark the count `AS_SET`. It existed for exactly one term — the count no system
  honoured — and its legend read "nothing places a civilization", which is now false on a menu
  describing a world that will have them.
- **`CivFounding.found` takes the dial as a parameter** rather than reading the game rules. The
  command path writes the rules before starting the founding, so a read would have worked — by call
  order, which is this project's most repeated defect class.

### Removed

- **`Grounding.UNBUILT`** and its two translation keys. See above.

### Notes

- **`CivDensity.sitesPerCivilizedRegion` keeps its job, and here is the argument.** T2.1 deleted a
  civs-per-region ratio; the question was whether this is that ratio renamed, since DF's site count
  is emergent from civilizations and years rather than shaped by a density. It is not, on two
  counts. A settlement *is* a thing that sits in a region, so a density over regions is the right
  unit; and unlike the deleted ratio it has a consumer that honours it — `RegionSites` draws against
  it, which is why the menu can promise a settlement count and be held to it. **T3.1 does not make
  sites descend from civilizations**: it gives a civilization a seat, and the per-civilization
  site-founding pass that would make settlements descend from civs is site realisation's and is not
  built. The day that pass lands, a region's settlements come from two sources and this number
  describes one of them — that is when to ask again. `dwarfcraft.sizing.derived.settlements`, the
  line T2.1 renamed, stays.
- **The roster is fixed at founding and is not closed.** `CivFounder` numbers from a supplied base
  rather than from zero, and the wiring reads how many civilizations the world already has. Nothing
  in this entry adds a civilization later; the held underworld-breach path will, and it will not
  have to unpick a founder that assumed a world's civilizations were `0..n`.
- **The one thing that is now unreachable in a shipped world is the re-roll**, and that is stated
  rather than fixed. With no site-type table there is no terrain predicate to select seats on, so
  the only way a legal world raises `NO_PLACEMENT_LOCATIONS` is the capacity case below — which is
  refused rather than re-rolled. The loop is wired, correct and tested; nothing was invented to make
  it fire.

### Fixed

- **A world can be too small for its dial, and every attempt fails identically.** Found by wiring
  T2.6c's re-roll to a real placement, which is what that seam was owed.
  `RejectReason.NO_PLACEMENT_LOCATIONS` is marked re-rollable because terrain is the seed's — but
  the civilized extent is a function of the seed *and the sizing*, and every derived attempt of one
  world gets the same extent. A dial of 300 on a small/sparse world (~75 civilized regions) would
  have re-rolled on the default toggle until the player killed the game. `RejectReason.rerollable`
  has nowhere to say "this instance of a re-rollable reason is not re-rollable", so `CivFounding`
  refuses it once, before the first attempt, naming the dials that can change. It cannot become a
  menu-level cap: the extent needs a seed, and the seed box may be empty until creation.

### Measured

**Settlements per civilization** — the number §S3.2.1a listed as unmeasurable because nothing placed
a civilization. The census now runs the real placement at each shape's default dial, nine shapes at
four seeds, and writes it to `civilizations.properties`.

| Shape | Settlements | Civilizations | Settlements per civ |
|---|---|---|---|
| small/sparse | 34 | 3 | 11.3 |
| small/normal | 120 | 3 | 40.0 |
| small/crowded | 335 | 4 | 83.8 |
| medium/sparse | 178 | 9 | 19.8 |
| medium/normal | 619 | 9 | 68.8 |
| large/sparse | 432 | 9 | 48.0 |
| medium/crowded | 1,755 | 9 | 195.0 |
| large/normal | 1,418 | 9 | 157.6 |
| large/crowded | 4,040 | 9 | 448.9 |

- **Every rung seats the whole dial.** The census's new `seated` column is the placement's own count
  and equals the `expected` column on all nine shapes, so the band's arithmetic and the world's
  behaviour are one number rather than two that agree by inspection. That is the half T2.2 could not
  check at all.
- **The spread is 40x and it is density-driven, not size-driven.** Sparse runs 11 / 20 / 48 and
  crowded 84 / 195 / 449, because the band saturates at 9 while settlements keep growing with the
  world.
- **This is T5.1's input and nothing here argues about it.** Whether the cap moves is that entry's
  decision; what is owed to it is the measurement, which is above.
- **It is a ratio, not an occupancy.** A civilization holds a seat, not a share of the settlements
  around it. It becomes an occupancy when site realisation attaches sites to civilizations, and this
  is the number to re-read then.

---

## [Unreleased] — Civilizations: an abandoned founding writes nothing on the way down

T2.6j. T2.6f's measurement, acted on. The minute between an abort being accepted and the world
disappearing is DwarfCraft's ledgers being encoded, gzipped and written into a directory that is
deleted a second later — 87 MB of `data/dwarfcraft` after twelve seconds of a medium founding. **An
abandoned founding now marks its storages clean, so vanilla's level save has nothing of ours left to
write**, and the minute goes with it.

It also closes the limit T2.6e recorded and could not reach. That test pinned "an abandoned founding
adds nothing of DwarfCraft's" over the writes the mod makes itself, and had to exempt vanilla's own
shutdown save because the mod did not control it. It does now, and the husk a failed delete leaves
behind holds no simulation data at all rather than merely no generated datapack.

**The risk is T2.6g's shape, and it is worse than what either task prevents.** Marking storages clean
on a founding that was *not* abandoned discards a founded world's history, silently, at the moment it
would otherwise have been written down. So the gate is the verdict `WorldFounding` raises where the
abort is caught — never an inference from "nothing is founding", which is also what a world that
founded perfectly well looks like by the time a save runs.

### Added

- **`AbandonedSave`, on `BEFORE_SAVE`.** Fabric's own event at the head of every `saveAllChunks`,
  including the one `stopServer` runs on the way down, which is the only save an abandoned world ever
  reaches. It walks `SaveIntegrity.types()` in every dimension and clears the dirty flag on each
  store that carries one. Clearing there also covers the `saveAndJoin` each `SavedDataStorage` runs
  when its level closes: nothing of ours re-dirties in between.
- **A no-op on every save of every world nobody abandoned**, which is all of them but one. The verdict
  belongs to one server start and is dropped at the top of the next, so the window in which this does
  anything is the interval between the abort and the shutdown of the server that raised it.

### Changed

- **`SavedDataStorage.get`, not `computeIfAbsent`.** `get` returns the resident instance or reads an
  existing file; it never constructs an empty store for a type this world has never had. On this path
  `computeIfAbsent` would create a store in order to mark it clean, which is a file the abandonment
  exists to prevent.
- **`SaveIntegrity.types()` is reused rather than restated.** That list is assembled from the storage
  classes precisely so a store cannot be added without appearing in it; a second list here would
  drift, and the store that arrived late would be the one file an abandoned world still wrote.
- **`AbandonedFoundingWritesNothingTest` is the guard for this change**, as T2.6e's caveat implied it
  should be, rather than a test of its own. Its byte-identity assertion now runs a second time over a
  real `SavedDataStorage` — vanilla's encode, gzip and write, not a stand-in, because "the save found
  nothing to do" is exactly the claim a stand-in would assume. Its structural net picks the new file
  up on its own: `AbandonedSave` is the second place in the mod to ask
  `FoundingInProgress.abandoned()`, and the net failed until it was named.

### Notes

- **Four tests, and both mutations of the change are caught.** Marking clean without the fix leaves
  the abandoned directory changed; removing the verdict gate fails the two tests that assert a
  founded world and an outrun abort still save. The fixture makes every store the mod persists
  resident and dirty — a founding twelve seconds in, as far as the save can tell — except `skeleton`
  and `world_age`, which refuse to be default-constructed on purpose and which nothing in a unit test
  can build. They are named in a test of their own so the fixture's blind spot cannot widen quietly;
  the loop that carries them is the same loop, over the same list.
- **What is unrun: the abort itself, again.** T2.6f's A–D table cannot be re-run to show the minute
  gone, and deliberately so — it used a dedicated server's `stop` as a stand-in for the abort, and
  `stop` does not raise the verdict this change is gated on. Confirming the saving is the number that
  drops needs a founding abandoned by a click on the creation screen, which is the same GUI T2.6h
  left open. The size of what is now skipped is in the table below.

### Measured

Real client, `--quickPlaySingleplayer`, on a world made foundable the way T2.6h made one — started
once on a dedicated server, which holds it for the operator and so writes no age, then copied into
`run/saves`. Default dials: medium/normal, 300 years.

| | |
| --- | --- |
| Founding | 610 civilized regions, 183,300 scope-years, 4.1s |
| Written | 26 MB of `data/dwarfcraft`, 22 files |
| Reopened | 46,057 figures, 24,853 relationships over 10,014 figures, 32,272 works, 190,764 copy events, 223,036 artifacts |

- **A founded world still saves and still loads.** The counts on the second open are the founding's
  own report read back: 223,036 named objects and a 32,272 / 190,764 composition-to-copying split,
  the same numbers `RegionFounding` logged on the first. No second founding, no marker left standing,
  and `SaveIntegrity` verified all 22 files on the way in.
- **26 MB is what an abandoned founding of the same shape now does not write.** Smaller than T2.6f's
  87 MB because that was a thousand-year world aborted twelve seconds in, and this one is the default
  three hundred run to completion; the point is the size of the thing, not the figure.

---

## [Unreleased] — Civilizations: the minute after the abort has something on the screen, and the minute is ours

T2.6f. The abort is accepted in about two seconds and the world is gone about a minute later, and for
that minute the client drew nothing and answered nothing: one `Saving chunks` line in the log, a
window the compositor marks not responding, and a player whose only evidence is that the game froze
right after they clicked. **Killing it there is the one action that leaves the husk the delete
exists to prevent.** The screen now stays up for the whole stop, with a clock on it.

**And the wait is not vanilla's.** Measured on a dedicated server, the shutdown save that appears
under vanilla's one `Saving chunks` line is almost entirely DwarfCraft's own ledgers —
`data/dwarfcraft/*.dat`, 87 MB of them after twelve seconds of a medium founding — written into a
level directory that is deleted one second later.

### Changed

- **`AbandonedCreation.stop` replaces `server.halt(true)` with vanilla's own shape.** `halt(false)`,
  then frames drawn in a loop until `isShutdown()` — which is the server thread having ended, the
  same thing the join waited for, so nothing downstream is less safe. This is what
  `Minecraft.disconnect` does for its own saving screen, for the same reason, plus a
  `RenderSystem.pollEvents()` per turn: vanilla's saves are short enough that nobody notices a
  window that has stopped answering the window manager, and this one is not.
- **`AbandoningWorld`, a screen with a clock on it.** Three lines: the click landed, *Minecraft* is
  saving the world before deleting it, and the settings come back when it is done. The clock is the
  part that does the work — a static message and a hung game look identical, and this player has
  just been given a reason to suspect a hang.
- **`announce` uses `setScreenAndShow`, not `gui.setScreen`.** Setting the screen and trusting a
  frame to be drawn before the queued unwind is a race against task ordering that this side loses;
  `setScreenAndShow` sets it and renders one frame on the calling thread, which is vanilla's
  set-and-draw and the only way the message is guaranteed to be seen at all.
- **The stop logs its own duration**, so the figure below is recorded by every abort from here on
  rather than reconstructed from two vanilla timestamps.

### Measured

Dedicated server, this machine, `stop` sent a fixed time into a founding started from
`/dwarfcraft pregen`. The save is the span from `Saving chunks … overworld` to
`All dimensions are saved`; the bytes are `dimensions/minecraft/overworld/data/dwarfcraft`.

| Run | Dials | Stopped | Ours on disk | Shutdown save |
| --- | --- | --- | --- | --- |
| A | no founding at all | at `Done` | 0 | under 1s |
| B | medium/normal 1000y | 4s in | 21 MB | 6s |
| C | large/normal 1000y | 11s in | 80 MB | 39s |
| D | medium/normal 1000y | 12s in | 87 MB | 54s |

- **It tracks how far into the founding the abort lands, not the dial.** D reproduces the reported
  56s at the reported dials to within two seconds, and C — a world more than twice as wide, stopped
  a second earlier — is *faster*. The founding writes ledger state at roughly the same rate whatever
  the extent; what the size and year dials change is how long it runs before somebody gives up on
  it, and the vanilla spawn area is 2.5 MB of the directory either way.
- **So 56s is not a worst case.** It is the price of aborting twelve seconds in, and it is roughly
  linear in the wait that preceded it: a player who watches a large founding for two minutes before
  abandoning it pays proportionally more. The screen is what makes that survivable; it is not a
  ceiling anyone should plan against.

### Notes

- **Nothing here makes the abort faster, deliberately.** The claim that "the delay is not ours" is
  what the measurement overturned, and the fix that follows from it — an abandoned founding marking
  its storages clean, so that vanilla's level save writes nothing for a directory on its way out —
  is a change to persistence and to T2.6e's guarantee, not a screen. It is the next task, not this
  one. T2.6e's caveat already named the gap: DwarfCraft adds no writes of its own, and vanilla saves
  the level on the way down regardless.
- **What is unrun.** The screen has not been walked on a real client: reaching it needs a world
  created through the creation screen and a button clicked, which no `--quickPlay` flag reaches. The
  three lines are covered by `AbandoningWorldTest` against the shipped language file, and the wait
  loop is vanilla's own, transcribed from `Minecraft.disconnect` in 26.2. The client-side numbers
  above are from the dedicated server, where `stop` stands in for the abort — the shutdown save is
  the same vanilla call on both paths, and it reproduces the client's figure.

---

## [Unreleased] — Civilizations: an interrupted founding and a failed one are not the same sentence

T2.6i. T2.6h's residual risk, closed. Anything other than the abort thrown between the marker's
raise and its drop leaves the marker standing, and refusing is correct — the founding genuinely did
not complete. What was wrong is what the player was told: *interrupted* names a choice they made, so
**a defect in the founding path reached them as a world they appeared to have abandoned**, with no
crash and the cause only in a log they had no reason to open. The marker now records which of the
two it was, and the failure branch logs the throwable where it is caught.

### Changed

- **`FoundingMarker` carries an `Outcome`** — `INTERRUPTED` or `FAILED` — and the format goes to
  v2 with v1 frozen and read as `INTERRUPTED`. `raise` writes `INTERRUPTED` because that is the
  state covering every ending nothing of ours can write from: the abort, a killed process, a power
  cut. The abort path is unchanged and deliberately so — it already leaves the right verdict by
  leaving the marker alone.
- **`FoundingMarker.failed` writes over the raised marker and logs the throwable at ERROR.** The
  log line is half the point of the method: the refusal it leaves behind is silent by design, so
  without it a defect in the founding has no trace at all.
- **`WorldFounding.foundOnce` gains a second catch beside the abort's**, on
  `RuntimeException | Error`, which records the failure and rethrows unchanged so it still reaches
  a crash log. It does **not** set the abandonment verdict: nothing is deleting this world
  underneath the rest of the start, and T2.6e's write suppression is for a directory on its way out.
- **Two wordings on the refusal screen.** The failure one names the years, says the failure is a bug
  in DwarfCraft and not anything the player did, and points at `logs/latest.log`. The unreadable-
  marker wording dropped "was interrupted" with them — a marker too damaged to say how it ended
  should not make that accusation either.

### Notes

- **Recording the failure is not what makes the world safe, so failing to record it does not make
  the world unsafe.** If the rewrite cannot be written, the marker raised before the years is still
  standing and the world is still refused; what is lost is only the wording, which falls back to the
  interruption. Same treatment `raise` already gets, and for the same reason — this runs on the
  server thread with a client spinning on `isReady()`.
- **The distinction is asserted through the shipped language file, not through the key.** The new
  client test renders the real sentence for each outcome and asserts the failure one never says
  "interrupted" and that no key renders as its own name. A source scan pins `FoundingMarker.failed(`
  to the founding's own non-abort exit, so nothing else can describe a player's decision as a defect.
- **The suite is still red at HEAD for T2.6h's eight**: `NothingHeldIsForgottenTest` (four),
  `PerSiteCopyingTest`, `FormCandidatesTest` (two), `ValueAgendaTest`. Verified against a clean tree
  before and after this change — none of them are this entry's, and none of them moved. The twenty
  tests in the two touched classes pass.
- **What is unrun.** The failure path has not been walked on a real client: it needs a founding made
  to throw, which no `--quickPlay` flag reaches. The wording is covered by test, the file by test,
  and the screen that renders it was walked in T2.6h.

---

## [Unreleased] — Civilizations: a founded world still opens, walked on a real client

T2.6h. T2.6g shipped its mixin and its screen unrun, and the risk it took was not that a husk
opens: it is that a founded world does not. A marker raised before the first year and dropped after
the census turns every world unopenable if the drop is ever missed, and the drop sits behind a call
T2.6g's own commit message believed was conditional. **All three checks pass, the drop is reached,
and T2.6g stands.** No code changed.

Two of the premises the pass was set up against were wrong, and both are worth recording because
each would have cost the next session the same discovery.

- **The census is not gated on anything.** There is no `getenv` or `getProperty` anywhere in
  `src/main` or `src/client`; every `DWARFCRAFT_*_CENSUS_*` variable belongs to a test harness that
  dumps census data, and `WorldFounding.foundOnce` calls `censusOnce` unconditionally. There was no
  branch to run check 1 both ways against, so it was run once.
- **The build machine has a working graphics driver, and has had one for every entry that said
  otherwise.** OpenGL genuinely is unavailable — `Driver does not support OpenGL` — which is what
  every previous attempt will have hit. But 26.2 falls back, and the fallback works:
  `Using graphics backend Vulkan, using drivers: 1.4.312 NVIDIA 580.173.02`, a GTX 1650. T2.6d's
  "the build machine has no working graphics driver" and T2.6g's "both are unrun" are both false as
  stated, and the client half of this project has been testable all along.

The run: `--quickPlaySingleplayer`, which reaches `WorldOpenFlows.openWorld(String, Runnable)`
through `Minecraft.createWorldOpenFlows()` — the mixin's exact injection target, confirmed against
the 26.2 client jar — so the whole pass is driven from the command line without a GUI to click.
A foundable world was made by starting the dedicated server on a fresh level name: it holds for the
operator (§A13) and so writes no age, and the same directory copied into `run/saves` founds for
real on an integrated server. Medium/normal, 300 pre-history years, the default dial.

### Notes

- **A founded world opens, and opens again (check 1, passes).** The marker is raised at 19:25:27,
  the census runs, and `The founding completed; … is dropped and this world is open to be played`
  lands at 19:25:33, followed by the player joining. Reopened from cold: no refusal, no second
  founding, `Save integrity: 22 simulation files verified` and every ledger resident — 45,319
  figures, 214,974 artifacts — straight into `joined the game`. A second world reproduced the
  identical cycle. **This is the check T2.6g would have had to be reverted for, and it holds.**
- **The marker is on disk only for the founding (check 2, passes).** A file watcher saw
  `dwarfcraft_founding.dat` appear at 69 bytes while the years ran and vanish before the world
  opened, on both worlds. Absent from the founded directory afterwards.
- **A husk is refused, on both marker variants (check 3, passes).** A corrupt marker — the case the
  ordering exists for, a process killed mid-write — refuses with the unreadable wording and logs
  `could not be read; the world it belongs to is refused either way`. A valid marker refuses with
  the wording that names the years. In both, **zero server-start lines and no crash**: the refusal
  is on the Render thread before any server exists, which is the property the client half was
  written for rather than a detail of it. The screen renders its title, names the world and the 300
  years it was asked for, and returns to the world list.
- **What is still unrun.** Creating a world through the creation screen, and the abort reached by a
  player rather than by a planted file. Both need a GUI this pass could not click; neither is
  reachable through `--quickPlay`, which requires a world that already exists.

### Open

- **The server-side complaint names the file with a `.` in the middle of it.**
  `server.getWorldPath(LevelResource.ROOT)` leaves a trailing `.`, so the operator reads
  `…/saves/T26H/./dwarfcraft_founding.dat` in `WorldFounding.refuseUnfoundedHusk`'s exception and in
  both marker log lines. The same file either way, and the client screen is clean because it goes
  through `getLevelPath` — but it is the text a dedicated-server operator is given to act on, and a
  `.normalize()` closes it.
- **`./gradlew build` is red at HEAD for reasons that are not T2.6g.** Eight failures with a clean
  working tree: `NothingHeldIsForgottenTest` (four), `PerSiteCopyingTest`, `FormCandidatesTest`
  (two), `ValueAgendaTest`. They are on `main` already and predate this pass. Recorded here rather
  than fixed because a red suite nobody has named is the thing the numbering rule at the top of this
  file exists to prevent.

### Measured

180,900 scope-years at medium/300 — 300 years over the world and each of 602 civilized regions —
founded in 5.9s, with a census of 214,974 named objects, all of them last known at a site and none
unlocated.

- **Roughly 31,000 scope-years per second.** T2.6d's figure is roughly 20,000 at medium/1000, and
  **the two are not a controlled comparison**: different year count, different machine load, and
  this run had the region pipeline starting alongside it. The number is recorded as this run's, not
  as a speedup.
- **The founding is seconds, not minutes, at the default dial.** T2.6g's prose describes "a
  five-hundred-year founding is minutes long"; at 300 years it is under six seconds, which changes
  what the abort in T2.6b is protecting against for a player who never moves the dial off default.

---

## [Unreleased] — Civilizations: the abort's two uncovered paths, walked by hand

T2.6d. Two halves of T2.6b's abort have no automated cover and cannot be given any: deleting the
level directory and reopening the creation screen both need a real founding driven from a real
client, and the build machine has no working graphics driver. So they were walked by hand. **Both
pass.** No code changed. Two defects were found alongside and are left open below, named here
because a hand pass whose findings are not written down is a hand pass the next session will feel
obliged to repeat.

The run: dev client, medium world, 1000 pre-history years, world named `abort-a`, with vanilla's
`fireSpreadRadius` set to 0 as a witness that the game-rule restore is exercised separately from the
level-settings one.

### Notes

- **The level directory is deleted (path 1, passes).** `run/saves` held `DwarfCraft` and
  `mixincheck` before and after; `abort-a` never persisted past the abort.
  `The abandoned world 'abort-a' is deleted; it was never founded (§S3.2.4)` is in the log, from the
  Render thread, which is the thread `AbandonedCreation.unwind` is queued onto and therefore the
  right one.
- **The creation screen reopens with its state intact (path 2, passes).** Seed, world name, world
  type and all four sizing dials returned as set, and so did `fireSpreadRadius` — so
  `createFromExisting` and `setGameRules` are both working, rather than one of them carrying the
  other's evidence. **The civilizations dial came back as `Civilizations: 9 (from world size)`**,
  not as an explicit 9: the untouched state survived the round trip, which is the half of that
  restore that a screenshot of the number alone would not have distinguished.
- **The free observations behaved.** The elapsed clock ticked, and the first attempt read without an
  attempt number. The attempt line did not climb, which is correct in this build and not evidence
  about the re-roll: nothing in `src/main` or `src/client` calls `FoundingAttempts`, so
  `WorldFounding.FIRST_ATTEMPT` is the only attempt there is until §S3.3's mint exists.
- **Not run: the second abort under the same name.** The `abort-a (1)` suffix is caused by a husk
  taking the name, and no husk occurred, so what is untested is repeatability rather than a distinct
  risk. It is the first thing to do on whatever run touches this next.

### Defects, open

- **An aborted founding still writes into the world it abandoned.** One line after
  `The founding was abandoned by the player after 14323ms`, the log shows
  `Minted 1 generated languages into run/saves/abort-a/datapacks/dwarfcraft_generated`. The cause is
  ordering, not the founding: `WorldLanguages::mintOnce` is a separate `SERVER_STARTED` listener
  registered *after* `WorldFounding.foundOnce`, and `foundOnce` catches `FoundingAborted` and
  returns normally, so **the rest of the start-up chain runs as though nothing had been abandoned**.
  Every listener behind that seam is in the same position; the mint is the one that happens to
  write. §S3.2.4's "nothing has been written when the verdict is reached" remains true of the
  attempt seam it describes and is false of the world directory, and the section now says which.
  Harmless in this run only because the delete succeeded — and the delete is the one step
  `AbandonedCreation` deliberately allows to fail. The failure mode is a husk directory holding a
  generated datapack for a world that was never founded.
- **The window is dead for the length of vanilla's shutdown, and the delay is not ours.** The abort
  fired within ~2s of the preceding progress line, so the per-year check is as responsive as
  `checkedEachYear` claims. What follows is 56 seconds inside vanilla chunk saving —
  `Saving chunks for the overworld` at 17:33:42, the next line at 17:34:38, then the delete
  immediately — with the client thread blocked in `server.halt(true)` and `announce`'s message the
  last frame drawn. The OS marks the window not responding. **A player reads that as a crash and
  kills the game, which is the one action that guarantees the husk the defect above describes**, so
  the two compound rather than sitting side by side.

### Measured

631,000 scope-years at medium/1000, which is the founding this abort was measured against rather
than an estimate of one.

- **Roughly 20,000 scope-years per second**, from the progress lines.
- **The founding's own remaining-time estimate converged** — 64.1s down to 15.6s remaining by 48%
  — so it is a settling estimate rather than a wrong one, which is what the readout needed it to be.

---

## [Unreleased] — Civilizations: the re-roll seam moves to where DF's is, which is before the years

T2.6c. Wiring T2.6b's abort exposed two defects in T2.6's re-roll, and one move fixes both: the
verdict goes ahead of the years, where DF has it. Suite: the same eight standing `fail(...)`
markers, eight new tests, nothing else moved.

### The two defects, which turned out to be one

**Attempt 1 drew attempt 0's numbers.** `FoundingAttempts` re-rolls by running attempt *N* under
`founding/attempt:N` — and at T2.6's seam that scope reached nothing. The world tier's stream is
rooted at the world seed (`RandomScope.root(overworld().getSeed(), "global")`) and every region
derives its own from that same seed, neither of them passed down from the attempt. A second attempt
would have redone the first, been rejected for the same reason, and re-rolled until the player
stopped it.

**And there was nothing to discard it with.** By the time a verdict existed the attempt had already
committed its years to saved data — the age captured, the chronicle written, every region's span
run. A Reject at that seam needs an undo, and no undo exists or should.

Both are the same defect: **the verdict was in the wrong place.** T2.6 read DF's Reject as "discard
the world and generate another" and put the decision after a whole founding. DF makes it before
one. Civ placement sits at year 1, ahead of the stage dispatch; it returns a failure and the driver
throws the world away there. **The three hundred years never happen on a rejected attempt.**

### Changed

- **`FoundingAttempts` is two stages with the verdict between them** — `Placing` seats the
  civilizations, `RejectReason.raisedBy` reads what that raised, and **`Years` runs only on the
  attempt the policy kept**. Every one of §S3.2.4's three reasons is knowable the moment §S3.2.3's
  placement loop ends, so the verdict is a function of placement alone and needs nothing the years
  would produce. `Attempt` is now `Placed`, because it is a placement and not a founding.
- **Nothing is written before the verdict, so a discard costs nothing and needs no undo.** That is
  the whole of the fix for the second defect, and it is an absence rather than a mechanism:
  `Placing` is documented as the stage nothing may outlive, and a placement that commits to saved
  data has moved the seam back to where T2.6 had it.
- **The attempt index reaches one derivation instead of every derivation.** Only the placement runs
  under `founding/attempt:N`; the attempt's scope is closed before the years begin, and the world
  tier and the regions keep the seed-rooted streams they have always had. They need no re-rooting,
  because the attempt that reaches them is the only one whose years run.
- **A rejected attempt costs a placement, not a founding**, which retires §2.4's "founding is ~8s,
  so a handful of attempts is seconds". A discard is a pool of pairs dealt. `FoundingWatchLog` says
  so — "discarded before its years" — and what the number is now *for* has changed with it: not
  whether a re-roll is affordable, but whether it is making progress, which is the question a player
  watching an unbounded one actually has.
- **This changes what T2.6b's abort is for.** It guards the years, which are minutes; it does not
  guard the re-rolls, which are cheap. The abort is unchanged in code — asked once per attempt and
  at every year boundary through `checkedEachYear` — and the second of those is now the load-bearing
  one.
- **§S3.2.4 corrected rather than extended.** The Reject bullet described the re-roll at a seam that
  does not work; the section now says where the verdict goes and lists the three things that follow
  from it.
- **`WorldFounding.FIRST_ATTEMPT`'s justification is rewritten**, because both reasons it gave are
  gone. What is missing now is the *placement*: §S3.3's mint does not exist, so `CivPlacement` has
  no founder to call and the loop has no first stage. Wiring it half-built would be worse than not
  wiring it — a placement with no mint seats nothing, stalls, raises `NO_PLACEMENT_LOCATIONS`, and
  that is the re-rollable reason, so every world ever created would re-roll on the default toggle.
  **The loop is correct and has nothing to run.**

### Added

- **`FoundingRerollTest`** — the claim §S3.2.4 rests on, run against a real founding for the first
  time. T2.6 asserted "one seed yields one accepted world" over supplied attempts, which could only
  ever prove that the loop hands out different streams; what it could not reach is whether a real
  placement *uses* them, and that is exactly where the defect was. This drives the whole chain —
  `PlacementPool` over the shipped packs, `CivPlacement`'s countdown and stall detector,
  `RejectReason.raisedBy`'s verdict, `PreHistory` over global scope — and asks one seed for two
  worlds. The mint is the one thing still supplied, standing in for the half of a placement the seed
  decides: whether there is a site to seat this pair at.

### Notes

- **A trace, not a count, is what tells two attempts apart.** The obvious assertion — that two
  attempts placed different civilizations — passes by accident when both place none. Each attempt
  records every pair the loop dealt and whether it seated, which two attempts share only if they
  share a stream. Under the old derivation all four traces would have been identical, and the
  founding would not have terminated at all.

### Measured

- **The test seed accepts on attempt 3**: four placements, three discarded, at the shipped dial of
  nine over the three shipped templates with a mint that seats half of what it is dealt. Four
  distinct traces, and the same four on a re-created world.
- **The whole class runs in well under a tenth of a second** — six accepted foundings of twenty
  world-tier years each, and the twenty-four placements of the attempts around them. Which is the
  point of the entry stated as a number: what a re-roll costs is the small half.

---

## [Unreleased] — Civilizations: the unbounded re-roll gets DF's bound, which is the abort

T2.6b. The half of §S3.2.4's re-roll that T2.6 left out: the attempts on the screen the player is
waiting on, and a way off it. Suite: the same eight standing `fail(...)` markers, twenty-four new
tests, nothing else moved.

T2.6 was right to refuse a guessed attempt cap and wrong to conclude nothing else went there.
**DF's re-roll is not merely unbounded, it is unbounded and watched** — its player sees the reject
count climb and stops it. That bound is a person rather than a number, and copying the mechanic
means copying that half rather than inventing the number DF does not have. No cap is added here;
`nothingIsCappedWhenNobodyIsWatching` pins that fifty discarded worlds is still not something the
loop has an opinion about.

### The finding that shaped the rest

**In 26.2 the world-creation loading screen cannot receive input at all.**
`Minecraft.doWorldLoad` sets the loading screen and then spins the client thread
`while (!singleplayerServer.isReady() || gui.overlay() != null)`, calling `screen.tick()`,
`renderFrame(false)`, `runAllTasks()` and `managedBlock` — and **none of those polls window
events**. `RenderSystem.pollEvents()` is called from `Minecraft.run()` and from nowhere else in the
game; the only other class that even mentions it is `PackSelectionScreen$Watcher`. For the whole of
a world creation the window renders and hears nothing: no click, no key.

That is invisible when a world load is a second and a half. It is the entire problem when it is a
five-hundred-year founding across every civilized region, which §S3.2.4 may then re-roll from the
top. So "DF's player has an abort button where ours has a loading screen" was understated: ours has
a screen that is architecturally deaf, and the abort is three mechanisms rather than a button —
pump the input, leave a loop whose only exit is a server that will never become ready, and undo
what that loop had already set up.

### Added

- **`FoundingWatch`** (`sim.history`) — the observation seam, shaped like `PreHistoryProgress` for
  the same reason: **reporting is a parameter, not a dependency.** `FoundingAttempts` calls it and
  does not know what a log or a loading screen is. T2.6's log lines moved out unchanged into
  **`FoundingWatchLog`**, which is now one sink among several rather than the only one there could
  be.
- **`FoundingAbort`** (`sim.history`) — whether the player has stopped waiting, and **the bound on
  the re-roll**. Asked between attempts and never inside one: an attempt is a whole founding, half
  of one is not a world, and stopping part-way leaves the state §A8.1's per-year commit exists to
  prevent. `checkedEachYear` makes the same signal a `PreHistoryProgress`, so it is also asked at
  every year of every tier — **the abort rides the progress channel because those calls already
  are exactly the set of points at which the founding is between two whole years**, and threading a
  second parameter through `PreHistory` and `RegionFounding` would reach the same call sites while
  letting the two lists drift.
- **`FoundingAborted`** — its own type, and deliberately not the `IllegalStateException` beside it.
  The refusal is a defect in the toggles or the packs and belongs in a crash log; this is a player
  deciding, nothing is wrong, and what it deserves is the creation screen back.
- **`FoundingInProgress`** (`sim.history`) — the noticeboard between the founding and whoever is
  waiting on it. **Static, which nothing else in the project is**, and justified in full at the
  class: the founding is a call stack on the server thread and the reader is the client thread
  blocked inside `doWorldLoad`, and at that moment neither holds a handle on the other's work.
  It holds no world state and nothing in it is ever persisted.
- **`FoundingReadout`** (client) — the three facts, as ordinary code rather than lines inside a
  mixin. **The first attempt is not called "attempt 1"**: almost every world is founded on it, and
  naming it would tell a player who will never see a second one that a count exists and theirs
  might climb. It becomes a count when there is a count.
- **`AbandonedCreation`** (client) — the unwind. Halts the server, **deletes the level directory**,
  and reopens the creation screen through vanilla's own Re-Create path with the pending game rules
  pushed back in. Sending the player to the title screen would make abandoning cost them the seed,
  the name and all four sizing dials — so the choice would be between waiting out a hang and losing
  the settings that caused it, and **nobody would abort**.
- **`LevelLoadingScreenMixin`** and **`MinecraftWorldLoadMixin`** (client) — the button on the
  screen the player is already looking at, and the two lines that make it clickable and the loop
  leavable. Both `require = 1`; each names what breaks if it silently stops applying.

### Changed

- **`WorldFounding` composes a third progress channel**, last, so the year the player is looking at
  has already been drawn when the abort is asked. The board is opened before the first year and
  closed however the founding ends.

### Notes

- **The attempt loop is deliberately still not wired around the startup founding**, and the option
  taken here was to make the *abort* reachable rather than to fake a re-roll. `FoundingAttempts`
  re-rolls by running attempt *N* under a derived stream and throwing the previous world away, and
  neither half exists yet: the world tier's stream is rooted at the world seed and every region
  derives its own from the same seed, so a second attempt would draw the same numbers as the first
  — and the first has already committed its years to saved data, which nothing at that seam can
  discard. `WorldFounding.FIRST_ATTEMPT` says so where somebody would otherwise wire it. **What is
  live today is the part that needed none of that**: a five-hundred-year founding is minutes long
  and there has been no way out of it since the day it was written.
- **The world is deleted on abort, and that is the point rather than a side effect.** What is on
  disk is a directory the creation screen made seconds earlier, holding a `level.dat` of exactly
  the settings the player is on their way back to change and an age captured over years that did
  not all run. It is not a world; it is the wreck of the act being cancelled. A delete that fails
  is logged and survived — the player gets their screen either way.
- **The dial's own maximum is a fact about the packs and not about the world**, and stays that way.
  `CivilizationCount.MAX` is quota × shipped templates. Whether it should also be advised by world
  size is §T5.1's re-measurement, where settlements-per-civilization becomes measurable, and it is
  not guessed here.
- **No save is affected** and `WorldHistoryData.DATA_VERSION` does not move. A world that is
  abandoned is deleted rather than migrated.
- **What was verified in a running client, and what was not.** Both mixins were applied and
  exercised on a real world load — dev client, quick-play into a throwaway copy of the dev world,
  loaded to the point of a player joining, zero injection errors — which proves the injection
  points and that an ordinary load is untouched. **The abort itself was not driven end to end**,
  because reaching it needs a founding, and a founding needs a world that has never been created
  before; that is a hands-on check on a machine with a working driver. The delete and the
  reopened creation screen are the two paths with no automated cover at all.

---

## [Unreleased] — Civilizations: a rejected world is re-rolled, not regenerated

T2.6. §S3.2.4's failure handling — the three reasons a founding can fail at world scale, the
Reject/Ignore toggle on each, and the derived re-roll a Reject means. Suite: the same eight
standing `fail(...)` markers, nineteen new tests, nothing else moved.

The half that is *not* built is the demand behind the third reason, and that is the section's
own instruction rather than an omission: player figure binding is deferred, so nothing yet
asks for a civilization a player could be bound to. The reason, its toggle, its default and
its handling all exist; what it has no source of is a demand. **Retrofitting a third reason
into a policy that had shipped with two means changing a persisted setting's shape rather
than turning a constant**, which is why the slot is built inert now.

### Added

- **`RejectReason`** (`sim.history`) — §S3.2.4's three failure reasons, and the bridge from
  §S3.2.3's report to them.
  - `raisedBy(pool, report)` is written once so the mint's caller does not invent a second
    reading of the same report. A founding that seated its dial raises nothing, and that
    includes a dial of zero.
  - **The two reachable reasons are told apart by the pool, not by the loop.** From inside
    the placement loop they are one observation — a cycle that placed nothing. The difference
    is whether there was anything to place: no candidate pairs is `NO_ENTITY_DEFINITIONS`,
    pairs that could not be seated is `NO_PLACEMENT_LOCATIONS`.
  - **`rerollable` is the load-bearing field**, because Reject means *regenerate*. Terrain is
    the seed's, so another attempt is another answer; which templates and peoples ship is the
    loaded packs' and is identical on every derived attempt.
  - Quota exhaustion is not a third case: it also ends in a barren cycle and reads as
    `NO_PLACEMENT_LOCATIONS`, which is unreachable rather than wrong — `CivilizationCount.MAX`
    is *derived* from `PlacementPool.QUOTA` × the shipped templates, so no dial can outrun the
    quotas.
- **`RejectPolicy`** (`sim.history`) — the toggles, defaulting to Reject.
  - **A policy is total, and the default is a property of the record.** A reason left out of
    the map is filled in as Reject at construction rather than answered at lookup, so
    `new RejectPolicy(Map.of())` *is* the shipped default and a policy saved before a fourth
    reason existed still answers for it. There is no path on which a reason has no answer.
- **`FoundingAttempts`** (`sim.history`) — the re-roll loop. `found(worldSeed, policy,
  founding)` returns the world that was kept and what the discarded ones cost.
  - **The re-roll is derived, which is what makes Reject portable at all.** DF regenerates
    from a fresh seed; a Minecraft seed is a promise. Attempt *N* runs under the named scope
    `founding/attempt:N` of the world seed's stream tree, so one seed always yields one
    accepted world, and yields it again on a world re-created from the same seed and packs.
  - **The attempt index is not stored, and must not be.** It is a position in a derivation,
    re-walked from zero; a saved "accepted on attempt 3" would be a second answer able to
    disagree with the derivation that produced it (§1e).
  - **The cost of a rejected attempt is measured rather than assumed**, which is §S3.2.4's own
    instruction. Each attempt is timed; each rejection logs what that attempt cost and what
    the rejections have cost in total, and `Founded` carries both out of the loop. "Founding
    is ~8s, so a handful of attempts is seconds" is now checkable against a log line.
  - **Ignore keeps the world and says so.** The reasons the policy chose to live with come out
    on `Founded.ignored` and each is logged at the point the world is accepted.

### Notes

- **A Reject on a reason no attempt could satisfy is refused, loudly.** Two of the three
  reasons are the packs' answer, so re-rolling against one is not a regeneration but a
  loading screen that never ends — at a whole founding per turn. The loop throws instead,
  naming the reason, the toggle that would accept the world, and the fact that the data is
  what has to change. The seed is never the thing to act on.
- **What is not bounded is the re-rollable reason.** A world whose terrain seats nothing
  re-rolls without limit, exactly as DF's does — and DF's player has an abort button where
  ours has a loading screen. No attempt cap is invented for it: a guessed bound is what
  §S3.2.3 refused for the stall detector, and the caller that could know whether more attempts
  help is §S3.3's, which does not exist yet. **This is an open gap, not a resolved one**; what
  keeps it visible rather than silent is that every discarded attempt announces its cost.
- **Logging the Ignore short-fall is not a divergence** (§S3.8). DF's Ignore branch is silent
  and does not even bump its own counter; copying the mechanic means falling short when the
  toggle says fall short, and saying so changes no simulation outcome. It is observability. It
  is stated at the call site so that a later reader does not record a divergence that is not
  one.
- **The third reason is inert by one constant.** `raisedBy` reaches its arm only when a
  founding demands a controllable civilization, and
  `PLAYER_BINDING_DEMANDS_A_CONTROLLABLE_CIV` is `false` because nothing can yet satisfy such
  a demand — a reason raised against a demand nobody makes would reject every world ever
  generated, on the default toggle. `theControllableReasonHasNoSourceYet` pins that nothing
  raises it; the Ignore and the refusal tests drive it directly, so the handling around it is
  tested rather than merely present.
- **Nothing calls this yet.** The founding that would be rejected is §S3.3's mint, so no save
  is affected and `WorldHistoryData`'s version does not move. `WorldFounding` is untouched:
  wiring the attempt loop around it is the mint's arrival, not this entry's.

---

## [Unreleased] — Civilizations: the countdown is spent on a civilization that exists

T2.5. §S3.2.3's placement loop — the dial's countdown, the refillable pool, and the stall
detector that ends a founding the terrain cannot support. Suite: the same eight standing
`fail(...)` markers, eleven new tests, nothing else moved.

The loop is transcribed from §S3.2.3 with one step added, and the added step is the
divergence T2.4 left open (Notes). What it does *not* do is mint: what a founding
civilization gets — values, a name, a site, territory, a ruler — is §S3.3's, and the loop is
built and tested against a supplied founder because the countdown, the stall and the quota
are all decidable without knowing what a civilization is made of. **The mint failing is a
case this loop has to handle rather than one it could wait for**, and it is half the suite.

### Added

- **`CivPlacement`** (`sim.history`) — the loop half of §S3.2.3, against `PlacementPool`'s
  pool half. `place(asked, pool, random, founder)` returns a `Report`.
  - **The decrement is in the same block as the mint.** A slot is spent on a *completed*
    civilization; every upstream failure loops back with the countdown, the quota and the
    ordinal all untouched, having consumed only the pair it drew. **No partial or aborted
    civilization is representable**, and that is a property of the `Founder` signature
    rather than of a check — it returns a finished `Civilization` or nothing, so there is no
    half-built record to discard and no path on which one is written, counted or seen.
  - **The stall detector is copied exactly, and it is not an attempt limit.** The countdown
    is snapshotted at each refill and compared at the next; one complete cycle that placed
    nothing ends the founding. It scales with the world rather than with a guessed bound — a
    dial of 300 against a founder that never succeeds tries *three* pairs and stops, which
    is the test that says so. The snapshot opens at `-1` because no cycle has been dealt
    when the first refill happens.
  - **The refill path is tested as an ordinary case**, because at three templates it is: a
    cycle is three pairs, so any dial above three crosses a refill and the shipped default
    of nine crosses three of them. A dial of four already needs two.
  - **The randomness stays in one place.** The cycle is shuffled once at `refill` and a draw
    is a take from the front, so the only call in the loop that touches the world's stream
    is the refill; the founder is handed no source at all. One seed founds one world, and
    the suite pins it in both directions.
  - `Report` carries what was placed, what was asked, and how many cycles were dealt.
    `shortfall` and `stalled` are derived from the first two rather than stored — a
    founding ends at zero or at a barren cycle, so a shortfall *is* a stall and a second
    field recording it would be a second answer able to disagree (§S3.6.4).
  - The `ordinal` handed to the founder is the count of completed civilizations, so a
    world's civs are numbered densely however many mints failed on the way. A gap in it
    would be a `CivId` nothing holds.

### Notes

- **Two mechanisms bound the quota, and they are not one rule.** DF erases *one pair at a
  time*: the draw tests the front pair, an over-quota one is deleted, and the new front is
  tested — so the several pairs of a spent template come out across successive iterations
  and the template-level effect is emergent from pairwise deletion. T2.4 reaches the same
  end state from the other side: a refill rebuilds the pool *without* the spent templates,
  so those pairs are never dealt. **The second does not subsume the first**, and that is why
  this is written down rather than left to read as one rule — refill-time exclusion cannot
  reach a cycle already dealt, so a template that spends its quota halfway through a cycle
  still has its remaining pairs in the pool, and drawing one is exactly the over-quota
  placement `PlacementPool.placed` refuses. `CivPlacement` therefore carries DF's
  erase-and-retest as a discard-and-re-enter, and the exclusion keeps it off the common
  path. `aPairWhoseTemplateSpentItsQuotaMidCycleIsDiscardedRatherThanPlaced` is the test
  that makes it load-bearing; without the discard it throws. A reader who assumed the
  exclusion was the whole rule would read that step as dead code and delete it.
- **§S3.2.4's second failure reason arrives with no branch written for it.** A pool with no
  candidates at all — no people declares a template, or the pack ships none — refills empty,
  and the second look at that emptiness is a stall like any other. "Every template is spent"
  and "the terrain cannot support it" are the same observation from inside the loop, which
  is why there is one test for it and not two.
- **Giving up is reported, not decided.** §S3.2.4's Reject/Ignore toggle is not built; the
  loop returns the shortfall and logs it. That log line is the section's own requirement
  rather than debugging noise — a founding that quietly seats fewer civilizations than the
  readout promised is the failure this project has recorded twice.
- **A dial of zero is not a stall.** It founds nothing, touches neither the pool nor the
  stream, and returns a report with no shortfall. A world the player asked to have no
  civilizations is a world that succeeded at having none.
- **Nothing calls this yet**, so no save can hold a civilization and `WorldHistoryData`'s
  version still does not move. `Civilization.founded`'s javadoc names T2.5 as the moment
  that reasoning expires; it expires at the founder, not here.

---

## [Unreleased] — Civilizations: a template names its races, not the other way round

T2.4b. `Race -> Optional<CivTemplate>` is deleted and replaced by `CivTemplate -> [Race]`,
which is the relation DF's raws actually describe: an entity template names a list of
creature tokens, and one creature can appear under more than one template. The three shipped
blocks move out of the race files into a table of their own. Suite: the same eight standing
`fail(...)` markers, sixteen new tests, nothing else moved.

**The old shape was not wrong about the data — it was wrong about the relation, and the data
agreed with it anyway.** Every people we ship has exactly one template, so a field on `Race`
answered every question correctly and would have kept doing so right up until a template
named two peoples. That is agreement-under-current-data, which this project has now recorded
as a defect three times, and it was cheaper to fix before T2.5's loop existed than after.

### Added

- **`CivTemplate.races`** — the peoples a civilization of this template can be founded by, as
  ids resolved at use. Non-empty and distinct, both refused at the codec: a template naming
  nobody contributes no entry to the pool and is a block no path can read, and a people named
  twice is two entries against one quota.
- **`CivTemplates` + `CivTemplateLoader`** (`sim.race`) — `data/<ns>/dwarfcraft/civ_template/`,
  the id from the filename as everywhere else. A table beside `Races` rather than a field
  inside one, because neither derives from the other.
  - **An empty table is legal here and refused in `RaceLoader`**, which is the one place the
    two loaders differ. A pack with no races is a world nobody can live in; a pack with no
    templates is a world whose peoples found nothing, and §S3.2.4 already owns that outcome
    with a stall detector and a player-facing toggle. Refusing it at load would take the
    decision away from the loop that has it. Logged, because a shortfall with no cause
    attached is the failure this project has recorded twice.
- **`Race.breeds()`** — derived, not declared: `SexOdds` is weights and a zero on one side
  removes that sex outright, so a people with no males is already a people whose line ends.
  A `breeds` flag beside the distribution would be two records of one fact, with a set-flag/
  zero-weight pair nobody chose the meaning of.

### Changed

- **`PlacementPool` is a pool of `(template, people)` pairs.** The relation flattened: a
  template naming fourteen creature tokens contributes fourteen entries, every one of them
  holding the *same* template instance — so T2.4's `IdentityHashMap` and T1.2's `assertSame`
  are already correct for this and did not change. `draw` returns a `Placement`.
  - **The deal moved from `draw` to `refill`.** A cycle is shuffled once when it is built
    (Fisher-Yates against the world's `RandomSource`, never `Collections.shuffle`), and
    `draw()` takes the front and consumes nothing from the stream. `refill` takes the source;
    `draw` no longer takes one.
  - `templates()` is the distinct templates behind the pairs, and it is what
    `CivilizationCount.MAX` is now read off — one quota each. `candidates()` is the pairs,
    which is what `FLOOR` is read off. At three shipped templates naming one people apiece
    the two counts agree; they are not the same question, and the suite asks each of its own.
- **The eligibility filter is DF's, in DF's order, and the order is the whole entry.** A race
  is admitted if it breeds, and only a race that does not falls through to a lifespan test
  that rejects a band of one age or less. Written the other way round — "the band is wider
  than one" — it reads as the same filter and is not: our goblins declare no `MAXAGE` at all
  (T1.1b), so a lifespan-first filter drops the evil people outright, the world quietly stops
  being able to found one of its three templates, and the census reports the shortfall with
  no cause attached to it. The second arm is unreachable for everything shipped and is built
  anyway, because it is the arm that says what the first one means.
- **`Civilization` carries a template id beside its race id.** Forced, not incidental: the
  template stopped being derivable from the people the moment one people could sit under two
  templates, so a civ minted from a `Placement` has to store both halves of the pair.
  `template(CivTemplates)` replaces `template(Races)`; the race field stays and is still what
  the tongue of its members' names is resolved through.
- The value and range field whitelists moved from `RaceLoader` to `CivTemplateLoader` with
  the block they guard.

### Removed

- **`Race.civilization`**, and with it the wild-race check that lived in `Race`'s constructor.
  A beast founding nothing is now checked where both tables are in hand — `PlacementPool.of`
  throws on a template naming a wild race — because the two loaders are separate listeners
  with no ordering between them and neither can see the other at load. A template naming a
  race no pack ships is logged and skipped instead: a dangling id is a legal degrading state
  (§S3.6.3), a live contradiction is not.

### Notes

- **`WorldHistoryData.DATA_VERSION` does not move, and the reasoning has an expiry date.**
  `Civilization`'s new `template` field is required by the codec with no migration path,
  which is only defensible because nothing in main mints a civilization yet — the placement
  loop is T2.5 — so every history on disk holds an empty civilization list and parses under
  the new codec exactly as it did under the old one. That condition is written into
  `Civilization.founded`'s javadoc rather than left in this file. **The first build that can
  write a civ is the last moment it holds.**
- **The shipped templates are `mountain`, `forest` and `evil`** — DF's own entity ids, not the
  race names, so that a template naming two peoples later does not read as one of them
  wearing the other's name. Each names one race for now, and the `evil` flag stays a field
  with no consumer.
- **A template may not declare a `language`, and the whitelist refuses one by name.** The
  tongue is `Race.language` and always was; now that one template can be founded by several
  peoples, a token here would be one answer to a question with several correct ones, quietly
  overriding all of them.
- **`DwarfCraft-S3-Civilizations.md` §2.2 and §3 still describe the old shape** — "a cycle
  deals each people that declares a block once", "a template, drawn from the pool, stored by
  reference". The code and the design document disagree on this point until those two are
  amended, which is the drift the top of this file names as the expected failure mode.

---

## [Unreleased] — Civilizations: a template spends its quota and leaves the pool

T2.4. A per-template placement quota (§S3.2.2), at DF's raws value of 100, against a dial
that stops at 300 over three templates — **it is inert as shipped and it is built anyway**.
Suite: the same eight standing `fail(...)` markers, nine new tests, nothing else moved.

The reason to build a dormant number is that the mechanism it implies is the placement
architecture. A quota that erases a race from the pool only means anything if the pool is a
thing that gets refilled, and a pool that is refilled without the spent templates is
§S3.2.3's loop rather than a shuffle that happens to work at three peoples. It is also what
makes an all-goblin world a data configuration — one people declaring a block, or the quota
turned down — instead of a special case somebody writes into the loop later.

### Added

- **`PlacementPool`** (`sim.history`) — what a founding civilization is drawn out of. Each
  people that declares a civilization block enters the pool once per cycle, a draw takes it
  out, and an empty pool is refilled from the race registry **without the peoples whose
  quota is spent**. `PlacementPool.QUOTA` is the 100.
  - **`draw` and `placed` are two calls, and that is §S3.2.3's decrement rule.** A slot is
    spent on a *completed* civ, so a placement that fails downstream has drawn without
    having tallied and neither the countdown nor the quota moves. Nothing here assumes a
    draw succeeded.
  - **This is the pool half only.** The countdown, the stall detector and the mint are the
    loop's, and the loop is not built. What the pool exposes to it is `isEmpty` after a
    refill: "every template is spent" and "the terrain cannot support it" are the same
    observation from in here, and deciding what that means is §S3.2.4's, not the pool's.
  - A refill of a pool that still holds peoples throws, as does a draw from an empty one.
    Both are the loop's own emptiness test having been skipped, and both would deal a
    people twice in one cycle.
  - Registry order, which is sorted — a hash-ordered pool would give one seed a different
    world on a different JVM, which is the same reason `Races` sorts.

### Notes

- **The tally is an `IdentityHashMap`, and not for speed.** It is keyed on the
  `CivTemplate` instance, so this is the other end of the reference rule T1.2 built: DF
  never clones a template because *this counter* compares pointers, and a count by pointer
  is a count of a people only if every civ of that people holds the one pointer. Under a
  plain `HashMap` — `CivTemplate` is a record, so equality is by value — two peoples that
  happened to declare byte-identical blocks would silently share one quota, which is a data
  coincidence deciding a placement outcome. `PlacementPoolTest` pins both directions: two
  peoples holding the *same* template instance share one quota and leave the pool together;
  a people holding an equal-but-cloned one gets a quota of its own and stays. A race
  resolved from another table is refused outright rather than counted twice.
- **`CivilizationCount.MAX` now names the constant it was derived from.** 300 was already
  documented as the quota over the three peoples that declare a block; it links to
  `PlacementPool.QUOTA` instead of restating the number, so the two cannot drift apart
  silently. The suite asserts the arithmetic directly, and asserts the inertness the design
  claims: placing a full dial of 300 gives each people exactly 100 and exhausts all three
  at once, so the ceiling is precisely where the pool runs out for good.
- **The exhaustion path is only reachable at a lowered quota**, which is why
  `PlacementPool.of(races, quota)` is public rather than test-only. The number is data
  about a world, not a law of the loop; a quota below 1 is refused, because a world that
  founds no civilizations is the dial at zero and that is a count, not a quota.

---

## [Unreleased] — Civilizations: the menu, measured

T2.3d. The civilizations control is one slider again. The cycle button T2.3b added is
deleted, and the thing it was protecting is kept: the default is no longer a position on
the track, it is the state of not having touched the dial.

The screen opens with the handle on the count the world size implies and the label reading
`Civilizations: 9 (from world size)`. Any move commits that position — the label becomes
`Civilizations: 12` and stays a choice. Untouched, the count keeps following the World size
dial, so a player who picks Large afterwards gets Large's number and a player who asked for
12 keeps 12. That is the whole content of the distinction, and it is why `OptionalInt` is
still the model: `CivilizationCount.read` answers which state it is in, `OptionalInt.empty`
is still the untouched one, and nothing under the widget changed.

**The stated trade-off:** committing is one-way within a visit. There is no gesture back to
derived short of leaving and re-entering the screen. Vanilla's game rules offer no revert
either, so that is acceptable — but if one is ever wanted it must be a modifier-click or a
reset affordance. A detent at the end of the travel is the T2.3b defect again, which is the
one thing this control is not allowed to grow back.

`ScreenGeometryTest` covers the replacement at every scale for free, and now covers it in
the untouched state, where the old tree had no slider to place at all. `CivilizationDialTest`
is unchanged: both of its assertions about the two states are about the model, not the
widget, so they move to the slider as they stand. The eight standing `fail(...)` markers are
still the same eight.

T2.3c. The sizing screen's content column overflowed the window. It is fixed, and so
is a second overflow found while fixing it — but the substance of this entry is the
test, because a suite with a thousand assertions in it could not say where a single
widget was. Suite unchanged otherwise: the same eight standing `fail(...)` markers.

### What the measurement established, and where the T2.3b note was wrong

The screen is now laid out headlessly — vanilla's own `HeaderAndFooterLayout` and
`LinearLayout`, the shipped English strings, no client — and every widget's bounds
read off. At an effective 427x240, which is what an 854x480 window gives at its own
auto GUI scale:

```
y=  12..21    DwarfCraft World Sizing          header, on screen
y= -99..-90   "Sizing for" (label)
y= -86..-66   Sizing for: Single-player        OFF THE TOP
y= -58..-38   World size: Medium               OFF THE TOP
y= -58..-38   Civilization density: Normal     OFF THE TOP
y= -30..-10   Pre-history: 250 years           OFF THE TOP
y=  -2..18    Civilizations: from world size   top two pixels clipped
y=  26..179   (readout block)
y= 187..207   Advanced: Hidden
y= 214..234   Done / Cancel                    on screen
```

**Two claims in the T2.3b note were wrong and one was understated.** The title is not
cut off — it is in the header frame, which is anchored at `y=0`. Done and Cancel are
not clipped — the footer is anchored at `height - footerHeight`. What is actually
lost is **four interactive controls**, one of them **World size**, which makes this a
different bug report than "the title is cut off": a player at default settings could
not choose a world size at all, and got Medium without learning a size dial existed.

The cause is one line of vanilla's, and it has no clamp in it:

```java
contentsFrame.setPosition(0, Math.min(headerHeight + 30, height - footerHeight - contentHeight));
```

The column is 306 tall. Below an effective height of 326 that second term goes
negative and the top of the column is positioned above the top of the window.
`HeaderAndFooterLayout` has no viewport; content taller than the window is not
clipped or scrolled, it is gone.

| Window | Scale | Effective | Off the top |
|---|---|---|---|
| 854x480 | 1 | 854x480 | nothing |
| 854x480 | **2 (auto)** | 427x240 | mode, **World size**, density, pre-history, civilizations (part) |
| 1280x720 | 2 | 640x360 | nothing |
| 1280x720 | **3 (auto)** | 427x240 | mode, **World size**, density, pre-history, civilizations (part) |
| 1366x768 | 2 | 683x384 | nothing |
| 1366x768 | **3 (auto)** | 456x256 | mode, **World size**, density, pre-history (part) |
| 1600x900 | 2 | 800x450 | nothing |
| 1600x900 | **3 (auto)** | 534x300 | mode |
| 1920x1080 | 3 | 640x360 | nothing |
| 1920x1080 | **4 (auto)** | 480x270 | mode, **World size**, density |
| 2560x1440 | 5 | 512x288 | mode, World size (part), density (part) |
| 2560x1440 | **6 (auto)** | 427x240 | mode, **World size**, density, pre-history, civilizations (part) |

**This is the common case.** Every window size tested loses the World size dial at
its own auto GUI scale, and Auto is the default. The configurations that worked were
the ones where a player had manually lowered the scale below what the game picked.

### Fixed

- **The content column scrolls.** It is wrapped in vanilla's `ScrollableLayout`, sized
  to `layout.getContentHeight()` and re-sized on every reposition, which is exactly how
  `DialogScreen` does it. Nothing is off the top at any window size or scale down to
  the 320x240 floor; what does not fit is below the fold and reachable by the bar.
  This is the second time letting vanilla's layout do the work removed a whole class
  of defect rather than an instance, after the entry button moved into the More tab's
  grid.
- **The column is 300 wide, not 310.** `ScrollableLayout` reserves a scrollbar's width
  on *both* sides so content stays centred whether or not the bar is showing — 10 a
  side. At the 320-wide floor a 310 column came to 330 and hung off both edges. This
  is a second defect, introduced by the fix for the first and caught by the test in
  the same run, at the one size no real resolution-and-scale pair produces. The dials
  are 146 wide so that two and a gap come to exactly 300.

### Added

- **`ScreenGeometryTest`** — the test that was missing, and the point of the entry.
  The invariant: *at the minimum supported window size and at every standard GUI scale,
  every interactive widget lies entirely inside the thing that can show it, and no two
  of them overlap*. A headless assertion over the widget tree — no rendering, no
  pixels, no timing, nothing to be flaky about.
  - "The thing that can show it" is the screen, **unless the widget is inside a
    scrolling container**, in which case it is the band that container's scrollbar can
    actually travel over. Content below the fold is reached, not lost, and a check
    that could not tell those apart would have forbidden the fix above.
  - Overlap is only checked between widgets sharing a clip frame, because a scroll
    container scissors its children: a dial below the fold is behind the viewport, not
    on top of the footer.
  - **It fails on the tree before the fix, with 31 failures naming the exact dials** —
    which is the check that the test is worth having.
  - `SizingButton.appendOnce` is now reachable over a bare `GridLayout`, so the same
    class calls it five times and counts the rows. That is the accumulation defect
    from T2.3b, retroactively: it fails if the guard is removed. Vanilla's create-world
    screen cannot be built without a running game, so the grid is built here with two
    stand-ins for Game Rules and Data Packs — enough for both halves of what went
    wrong, the stale absolute position and the pile-up.
- **`FixedWidthFont`** — a `Font` whose glyphs are all 6 wide. Real advances need a
  loaded resource pack; everything above the glyph, including how tall a wrapped block
  is, is vanilla's own arithmetic over those advances, and that is what a geometry test
  checks. The stand-in is an over-estimate for narrow glyphs rather than an under-, so
  a block measures at least as tall in the test as it draws.
- **`ShippedLanguage`** — English as it really ships, vanilla's out of the client jar
  and ours off disk. A geometry test running on raw translation keys measures the
  wrong strings.

### Changed

- **`SizingScreen` gains a constructor taking its opening sizing and its `Hardware`.**
  Both were read off the running game, and both are inputs rather than decisions this
  screen makes: `ModRegistries` throws outside a game (noted at T2.3b), and
  `Hardware.detect` answers differently on every machine — which would have made the
  readout's height, and so the whole column's geometry, a property of the test runner.
- **The test source set now sees the client one.** Four lines in `build.gradle`.
  `SizingLangTest` reads the client sources as text because no such link existed; that
  still works and is left alone, but the reason for it is gone.

### Notes

- **The suite could not have caught any of the three.** A footer collision, an
  accumulating button and a vertical overflow all reached a screenshot, past a lang
  scan, a marker check, a census and six sizing tests. None is reachable from the
  model and all three are one assertion, which is the argument for writing the
  assertion rather than for looking more often.
- **Adding a screen to the check is one line** — an entry in `screens()`. There is one
  screen today.
- **The floor is tested directly as well as swept.** 320x240 is the smallest effective
  size `Window.calculateScale` will produce, and it is the size that found the width
  defect; no window-and-scale pair in the sweep lands on it exactly, and a player
  dragging a window edge does.

---

## [Unreleased] — Civilizations: the menu, rendered

T2.3b. The sizing menu and the create-world screen were opened in a running client
and looked at, which is the one thing no test in this section could do. Two defects
came out of it, unrelated to each other, and **both are fixed**. Suite unchanged:
the same eight standing `fail(...)` markers, none of them new here.

### What the trace established, before anything was changed

**Neither of the two suspected causes was the cause.** The screen was instrumented
in a dev client and the create-world screen opened programmatically. On a clean
profile at `HEAD`, the moment the menu opens:

```
rule civilizations=-1  field=OptionalInt.empty  count=9  defaultFor=9  regions=617
slider initial=-1  message="Civilizations: from world size (9)"
```

So the sentinel is not coerced to a position, and the size-derived default is
consulted. The reported `Civilizations: 1` is a **reachable state, not an opening
one**, and the dial's own arithmetic says how it is reached:

```
click at x=4  -> asked=OptionalInt.empty  "Civilizations: from world size (9)"
click at x=5  -> asked=OptionalInt[0]     "Civilizations: 0"
click at x=6  -> asked=OptionalInt[1]     "Civilizations: 1"
two right-arrows -> asked=OptionalInt[1]  "Civilizations: 1"
```

The dial ran `-1..300` over a 310-pixel track, and vanilla maps the mouse across
`width - 8` of it: **302 pixels for 302 values, so the absence of a choice was one
pixel wide**, indistinguishable on screen from 0 and from 1 with the handle hard
against the end. A stray click on the track, or two presses of an arrow key, turned
"from world size (9)" into a world founded with one civilization. That is the silent
wrong world the report was worried about; it arrived by a different door than either
candidate.

**The button collision is arithmetic, and it is ours.** `run/mods` is empty — a dev
run with this mod and Fabric API alone — so no other mod's footer is involved. The
button was placed at a fixed `x = 6..126` against the screen's bottom edge, and
vanilla centres a 308-wide footer there, so its left edge is `(width - 308) / 2`.
Measured on the running screen:

| Effective width | Create New World | World Sizing… | Overlap |
|---|---|---|---|
| 854 (scale 1) | `x=273..423` | `x=6..126` | none |
| 427 (scale 2) | `x=59..209` | `x=6..126` | **67 px, clipping the C** |
| 480 (scale 4) | `x=86..236` | `x=6..126` | **40 px** |

It is therefore **scale-dependent in the general case**: the collision appears at
every effective width under about 560 scaled pixels and at none above it. A big
window at scale 1 never shows it, which is why it survived to be found by eye.

### Fixed

- **The civilization default cannot be nudged off by one pixel.** The single dial
  with an absent position at the bottom is replaced by two controls: a cycle button
  holding the state — `Civilizations: from world size (9)` against
  `Civilizations: choose a number` — and a `0..300` slider that **only exists once
  somebody has left the derived state deliberately**. A cycle button cannot be
  crossed by a click that lands two pixels off. Choosing starts from the derived
  count rather than from nought, so the first move of the dial is an adjustment of
  the default instead of a jump away from it.
- **The entry button is in vanilla's own grid, not on top of it.** `World Sizing…`
  is now a row in the More tab's `GridLayout`, directly under Data Packs, at
  vanilla's own 210-wide button size — `x=135..345, y=123..143` against a footer at
  `y=230..250`. It cannot collide at any scale, because it is laid out by the same
  code that lays out the buttons beside it rather than positioned against a screen
  edge.

### Changed

- **`CivilizationCount.read`** is new and is where the menu's decision moved. It
  answers which of the two states a dial is in and what number is in it, over an
  `OptionalInt` and a `WorldShape`. The screen renders that answer instead of
  working one out — a decision only the client could make was a decision nothing
  could test, which is exactly the gap the report named.
- **`SizingButton`** no longer adds a widget to the create-world screen's own list.
  It finds the More tab through the public tab bar and appends to that tab's layout,
  once per layout: the old version added on every screen init and **the buttons
  accumulated** — a scale sweep left six of them at three stale positions, all still
  clickable. No mixin, and none was needed: `TabNavigationBar.getTabs` and
  `GridLayoutTab.getLayout` are both public. A fourth tab would have needed one, and
  Game Rules is not a tab in 26.2 — it is a button on More, which is precisely the
  precedent for a settings page visited before creation.
- **Lang** gains `civilizations.chosen` and `civilizations.count`;
  `dwarfcraft.sizing.civilizations` becomes the control's name rather than a
  formatted line.

### Added

- **`CivilizationDialTest`** — the test that was missing. An untouched dial reads
  the size-derived default on every shape; the shape the menu opens on reads 9 at
  617 regions, which is the line that was showing 1; the readout, the dial and the
  world that would be founded agree on every rung; and **a chosen count is a
  different state from the default that happens to equal it**. It would not have
  caught the pixel — nothing but a running client would — but it catches the two
  failures the pixel was mistaken for, and those are the ones that found a world
  with a number nobody chose.

### Notes

- **This entry is the argument for rendering the thing.** Six sizing tests, a
  census, a lang scan and a marker check were all green across a menu whose default
  could be destroyed by a stray click and a button that sat on top of Create New
  World at most window sizes. Neither defect is reachable from the model, and both
  were obvious within seconds of looking.
- **`ModRegistries` cannot be loaded from the test source set.** Its static
  initialiser registers game rules and attachments, and Fabric's attachment registry
  fails outside a running game (`UnsupportedOperationException: Implemented via
  mixin`). Compile-time constants off it are fine — the JVM inlines them — but any
  method call is not, so the rule-value half of the round trip is verified in a
  client or server run rather than in the suite. Worth knowing before writing the
  next test that wants a game rule.
- **A new layout defect was seen, and it is not the one that was open.** At an
  effective 427x240 the sizing screen's content column overflows: the title and the
  top two dials are cut off above the viewport, and Done and Cancel are clipped
  below. At scale 1 on a full-screen window everything fits with room to spare. The
  *Menu layout unverified* row closes on its own terms — the menu has now been seen
  rendered, ten lines and a three-entry legend, all five markers, no raw keys — and
  the overflow opens as its own row, with a measurement under it rather than a
  suspicion.

---

## [Unreleased] — Civilizations: a readout term says what it rests on

T2.3. Every term in every sizing readout now carries a marker naming what kind of
number it is, and a legend under the block saying what each marker means. **Built,
suite green** — the same eight standing `fail(...)` markers, none of them new here.

### Why a marker and not a correction

The Open row this closes is *"the sizing menu shows a falsified estimate"*, and its
second half is the general form: the readouts mixed promises about unbuilt systems
with numbers projected from measured rates and marked neither, so any term could be
quoted as a measurement by someone reading in good faith. That is not hypothetical
and it is not one term — it is how a civilization count off a since-deleted ratio
reached the *Not working* section of this file as a founding result, with the region
and site counts beside it indistinguishable from the readout after the fact.

T2.1 deleted that term. **Deleting an instance does not close the class**, which is
this file's own standing practice: *a defect found once needs a guard for its class,
not a fix for its instance*. T2.2 then added a caveat sentence under the civilization
line, which is a fix for the instance again — it marks the terms whoever wrote it
thought to mark, and says nothing about the next term to outrun its evidence.

### The five kinds

`Grounding` is the enum, and there are five because there are five, not two. Every
term is stamped with one:

| Marker | What it means | Terms today |
|---|---|---|
| `[as set]` | what was asked for, read back — not a claim about the world | the dials, the game rules, a `SizingCap`'s refusal |
| `[measured]` | read off this machine or off this world, not projected | detected hardware; the founded extent in `/dwarfcraft sizing` |
| `[estimate, measured rates]` | projected from rates measured over whole foundings | figures, world data |
| `[estimate, modelled]` | projected from a model standing in for a measurement nobody has taken | dimensions, settlements, founding time, feasibility, the recommendation |
| `[not built yet]` | what the founding will be asked for; no system produces it | the civilization count, alone |

**A line is marked by the weakest thing on it.** *Known world* prints blocks that
are exact arithmetic on the size dial beside a civilized-region count that is the
thinning curve summed, so it is modelled; splitting it to save the exact half would
buy a marker on a number nobody misreads.

**The extent model is common to every projection and is deliberately not what the
marker distinguishes.** Which regions a seed civilizes is a draw the estimate sums
rather than samples, so every projected term inherits a few percent of slack from it
— saying so per line would say nothing about any line. What the marker separates is
the term's own rate: measured over whole foundings (§E6), or a model.

### The fix is structural, not editorial

Lines reach all three readouts through an `add(lines, used, grounding, line)` helper
and nowhere else. **A term that has not been classified cannot be printed**, which is
the difference between a rule and a set of caveat sentences somebody has to remember
to write; the same shape as this file's *make it unbuildable rather than forbidden*.
`SizingReadoutTest.everyReadoutLineSaysWhatItRestsOn` walks the whole ladder on two
machines and fails on any line that could be quoted as a measurement, and it asserts
all five kinds actually appear — a readout that stamped one marker on everything
would otherwise pass and mean nothing.

The legend is per readout: only the markers a readout used are explained under it.

### Changed

- **`SizingReadout`** — every line marked, the two hand-written caveat sentences
  gone into `Grounding`'s legends, which is where they can no longer be the only two.
- **`SizingScreen`** — both blocks marked, markers greyed and legends dark grey so
  they read as annotation. The advanced block is marked too: it was carrying the
  figure count and the scope-years with no caveat anywhere near them.
- **`/dwarfcraft sizing`** — the third readout, and **the one that actually mixed a
  measurement with an estimate inside a single sentence**: the founded world's own
  extent and the menu's prediction of it were one line. They are two lines with two
  markers now. **A stale paragraph is deleted with it** — it still told operators
  that figures and world data were ranges "because the population model is
  provisional", which stopped being true when §E6 measured the rate.
- **`SizingLangTest`** gains the marker keys. They are derived in `Grounding` rather
  than written on the screen, so the existing literal-key scan could not see them,
  and it also pins the menu's marker strings equal to the console's — two strings
  by necessity, and two strings drift.

### Notes

- **`[not built yet]` has exactly one member, and that is the point of having it.**
  It is not a synonym for uncertain: nothing places a civilization, so the number is
  a request rather than a prediction with error bars. When §2.3's placement loop
  lands, that term moves to a measured kind and the marker moves with it — which is
  a one-line change at the call site rather than a caveat sentence to find and edit.
- **The menu grew lines.** Nine or ten with the legend, more with Advanced, against
  the *Menu layout unverified* row's 6–8. That row is unchanged and still open: it
  has never been seen rendered, and this makes seeing it more overdue, not less.
- **What this does not close.** The row's first half — feasibility warning from a
  heap model that is still `PROVISIONAL` — stands. The marker now says so on the
  line rather than leaving it to be inferred, which is the honest state and not the
  fix.

---

## [Unreleased] — Civilizations: the count is a dial, and its default is censused

T2.2. A worldgen dial, player-facing, range `{0, 300}`, with a size-derived
default whose band was measured against our own world sizes rather than ported
from DF's (§S3.2.1, §S3.2.1a). **Built, suite green** — the eight standing
`fail(...)` markers are unchanged and none of them is new here.

### The measurement, first, because the constant is one

`CivilizationCountCensusTest` founds every settlement of the sizing menu's whole
ladder — nine shapes, four seeds each, about 26,000 regions — in 676 ms, and
writes what it counted to `civilizations.properties`. Ordered by civilized
regions:

| Shape | Civilized regions | Settlements |
|---|---|---|
| small/sparse | 75 (60..91) | 34 (25..42) |
| small/normal | 120 (110..136) | 120 |
| small/crowded | 168 (160..175) | 335 |
| medium/sparse | **362 (346..380)** | 178 |
| medium/normal | 619 (611..635) | 619 |
| large/sparse | 854 (830..916) | 432 |
| medium/crowded | 877 (870..885) | 1,755 |
| large/normal | 1,418 (1393..1454) | 1,418 |
| large/crowded | 2,020 (1993..2064) | 4,040 |

**Our ladder spans 26.9x. DF's five sizes span ~228x in tiles.** That single
number is why the shipped band is narrower than DF's 5 / 10 / 40, and it is a
fact about our worlds rather than a softening of the shape.

What ships is `clamp(round(9 x civilizedRegions / 362), 3, 9)` — **3, 3, 4, 9,
9, 9, 9, 9, 9** across the ladder. Three distinct values, top two-thirds flat,
saturating at medium/sparse, which is DF's shape on our ladder.

Where each number came from:

- **362** — the measured medium/sparse rung, the smallest shape that saturates,
  which is where "the top two-thirds are flat" puts the cap. The menu's curve
  predicts 371 there; `CivilizationCountTest` asserts that both land on the same
  band step at every rung, so the count a player is shown before creation is the
  count their world would get.
- **3** — the floor, derived twice independently and agreeing to the number: it
  is how many peoples declare a civilization block, so the smallest world shows
  each of them, and it is what the seating judgement allows, since 34 settlements
  admit a fourth capital only at one in nine.
- **9** — the cap, from an interval the census pins to **8 to 10**. Below 8 the
  third rung falls onto the floor and the band loses a value; above 10 the second
  rung lifts off the floor and the bottom stops being flat. Nine is the middle of
  three. **It is the one number here chosen rather than derived**, and the
  interval it was chosen from is the measurement.
- **300** — the dial's ceiling, and it is the placement pool's rather than DF's.
  §2.2's dormant quota erases a race at 100 civs of it and three peoples declare
  a block, so 300 is the most the loop could ever seat. DF stops at 300 too, on
  five templates where its quota would allow 500 — the agreement is arithmetic,
  and there is a test that will say so when a fourth people lands.

**One judgement is in there and it is not a measurement: a founding site is at
most one settlement in ten.** A civ is placed at a site (§S3.3) and drawn from a
pool of them, so settlements are the ceiling; where inside it to sit is a
decision about what a world feels like. Stated rather than buried in a rounding,
and asserted per rung. The shipped band runs from one capital in 11 at the
smallest world to one in 449 at the largest.

**What the census could not pin:** settlements per civilization. Nothing places a
civilization, so there is no occupancy to measure — only the ceiling and the
band's shape. The number to re-read this against is the first founding that
seats a roster.

### Scope

*Shipping:* `CivilizationCount`, the `dwarfcraft:civilizations` game rule, the
fourth component on `WorldSizing`, `SizingEstimate.civilizations` returning, the
menu slider and the three readouts, `CivilizationCountCensusTest`,
`CivCensusRecord` and `CivilizationCountTest`.

*Not shipping, and not a gap:* anything that places a civilization. The dial is
what the founding will be handed; §2.3's refillable pool, §2.2's quota and
§2.4's failure toggles are their own entries. The count is therefore the one
number in the readout with no system behind it, which is why it is marked as
such rather than printed beside the measured ones in the same voice.

### The dial

- **`dwarfcraft:civilizations`, range `-1..300`, defaulting to `-1`.** The dial
  a player sees is `{0, 300}`; the rule is one wider because **every count in
  that range is a world somebody could ask for** — nought civilizations is a
  legal and legible answer — so there is no value left over to mean "untouched".
  `-1` is not a position on the dial, it is the absence of one.
- **A sentinel and not the derived number, deliberately.** A game rule default
  has to be a constant, and a size-derived default is not. Writing the *medium*
  world's count into the rule would mean a `level.dat` that sets the size and
  nothing else gets the wrong default silently — the exact class of failure this
  project keeps recording. `WorldSizing.civilizations` is therefore an
  `OptionalInt`, and an untouched dial is empty rather than nine.
- **The two are different answers and stay different.** Asking for the default
  and asking for nothing are not the same sizing: the second follows the band if
  the band ever moves, the first does not.
- Out-of-range counts clamp and report a `SizingCap`, like the pre-history dial.
- The menu's slider labels its lowest position *"Civilizations: from world size
  (9)"* — the derived value shown rather than hidden behind the word, because a
  default position that says only "Derived" tells a player nothing about what
  moving it would change.

### Notes

- **The count is not persisted, and that is on purpose.** The Skeleton stores the
  shape; once civilizations are placed the roster is the record of how many there
  are, and a stored request beside it would be a second answer that can disagree.
  `/dwarfcraft sizing` says the count it reports is derived from the size rather
  than recalled from the world. Nothing migrates: no save carries the field.
- **The readout now carries a marker, and it is one instance of the Open row
  rather than its fix.** The civilization line is followed by *"civilizations are
  what the founding will be asked for; nothing places them yet"*. The general
  form — the readout mixing promises about unbuilt systems with numbers read back
  from a run and marking neither — is still open for the terms that remain.
  **Closed at T2.3, and the sentence is gone with it:** the marker is per term
  now, every term carries one, and the sentence survives as the legend for
  `[not built yet]` rather than as the one caveat somebody remembered to write.
- **`/dwarfcraft pregen` keeps its three arguments and carries the fourth dial
  through.** The subcommand names size, density and years; a fourth positional
  argument would be a command-shape change for a dial an operator can already
  set with `/gamerule`. What it must not do is reset it — `found` writes every
  dial it holds into the rules, so the priced sizing now reads the civilization
  count out of the rules rather than building an empty one over the top of it.
- **`SizingEstimate.expectedCivilizedRegions` is public now.** The default
  derives from it and the estimate is what holds the count, so an estimate that
  had to exist first would be circular.
- **The linear term divides by regions, and that is not the deleted shape
  returning.** T2.1's objection to `REGIONS_PER_CIVILIZATION` was that it was a
  density: twice the world was always twice the civilizations, forever, with no
  dial over it. This is bounded at both ends, saturates a third of the way up the
  ladder, and is a default for a value the player owns.

---

## [Unreleased] — Civilizations: the civs-per-region ratio is deleted

T2.1. `REGIONS_PER_CIVILIZATION` is gone, and with it the civilization count the
sizing menu derived from it (§S3.2.1). **Built, suite green** — the eight standing
`fail(...)` markers are unchanged and none of them is new here.

### Scope

*Shipping:* the constant and its javadoc, the `SizingEstimate.civilizations`
component, and the three readouts that printed it — the menu line, `/dwarfcraft
sizing`, and `SizingReadout`.

*Not shipping, and not a gap:* the replacement. §2.1's dial — player-facing, range
`{0, 300}`, defaulted from world size with a floor and a cap — is its own entry,
and the number under it has to be censused against our world sizes rather than
ported from DF's. Until then the menu shows no civilization count, which is the
honest reading of a world where nothing founds civilizations.

**It is deleted rather than retuned because the shape is what is wrong.** DF has
no civs-per-region ratio anywhere. Its count comes off `TOTAL_CIV_NUMBER`, a
worldgen dial defaulted from world *tiles* and exposed to the player; ours was a
density over *regions*, hidden in a constant, and the two are not the same unit.
A new value for 40 would keep the question DF never asks and answer it more
precisely.

**Deleting the readout is the point, not a side effect.** The count reached the
Open table as a founding measurement — a number about a system nothing has built,
printed beside numbers read back from a real run, with nothing marking which was
which. Removing the unbuilt term is the narrow half of that fix; the marker
separating promise from measurement is still open for the terms that remain.

### Removed

- **`SizingConstants.REGIONS_PER_CIVILIZATION = 40`** and its javadoc, which said
  in its own text that nothing founds civilizations and the founding system would
  honour it anyway.
- **`SizingEstimate.civilizations`**, and the `max(1, round(civilized / 40))` that
  produced it. The record's javadoc now says why the count is absent, so the next
  reader asks for the dial rather than reinstating the ratio.
- **`dwarfcraft.sizing.derived.civilizations`**, replaced by
  `dwarfcraft.sizing.derived.settlements` — the site count was the half of that
  line with a system behind it.

### Notes

- **The site count is unaffected.** It derives from `CivDensity.sitesPerCivilizedRegion`,
  which is a density over regions on purpose: a site is a thing that sits in a
  region, and DF's own placement is per-region. The objection to the civ ratio is
  that civilizations are not.
- **Nothing persisted this.** `SizingEstimate` is derived per query and never
  written, so no save carries the field and there is no migration.

---

## [Unreleased] — Civilizations: the primary-entity slot

T1.5. A figure holds one primary entity id, §E4's chain resolves its bottom tier
through that slot at every query, and the reserved belief tier is gone (§E4, §E6).
**Built, suite green** — the eight standing `fail(...)` markers are unchanged and
none of them is new here.

### Scope

*Shipping:* `EntityId`, the slot on the figure record and its save version,
`ValueChains`, `EntityValues`, `CivEntityValues`, the three-tier chain, and
`PrimaryEntityValuesTest`.

*Not shipping, and not a gap:* anything that reassigns. No code path in this build
founds a religion or a military unit, so the slot is written once and points at a
civilization. `FigureDraft.withPrimaryEntity` is the mechanism and has no caller;
the trigger that exercises it is the first live-clock entity kind.

**Collapsing four tiers to three is adopting DF's shape, not diverging from it.**
DF's figures hold an entity id and its resolver walks personal → cultural → that
entity → zero. Our fourth layer was the divergence and had no untranslatability
argument behind it — see the note below on why the reservation looked right.

**It had to be now.** The entity tier was unreachable until this entry, because
figures carried a home site and no affiliation; the civilization layer is what
first gives it a referent. And a belief tier retired before religion populates it
costs a rename, while one retired afterwards costs a migration.

### Added

- **`EntityId`, a sealed marker over the ids a figure can belong to**, permitting
  `CivId` today. The slot is typed on it rather than on `CivId` for the reason the
  field is not named `civId`: a religion occupies it on identical terms, and a
  civ-typed field is wrong on the first reassignment without failing. `CivId` is
  otherwise untouched — same tag, same derivation, same bytes.
- **`SimIdCodecs.ENTITY`**, kind-dispatched rather than a bare uuid. Every save
  this build writes holds a civ in that slot, so a uuid would round-trip today and
  decode a religion's id as a civ's the day one exists. The kind is written now so
  it never has to be added.
- **`Figure.primaryEntity`**, empty for the unaffiliated — which is everybody, and
  is a state rather than a hole. Ledger `dataVersion` 6; the v5 layout is frozen as
  a reader and every figure it produces comes back unaffiliated, which is what a
  world with nothing to belong to actually recorded.
- **`ValueChains`**, the only supported way to obtain a chain, and it rebuilds one
  every time. `EntityValues` is the one-method lookup it resolves the slot through,
  implemented by `CivEntityValues` over `WorldHistory`. The interface exists so
  `sim.value` stays a leaf — civilizations live in `sim.history`, which reads the
  value package already — and so a religion registry can implement it without the
  resolver learning about religions.
- **`PrimaryEntityValuesTest`**, in five parts: a minted figure inherits what their
  civilization holds and the tier says so; reassigning the slot moves the resolved
  values with no refresh, re-mint or invalidation, and moves nothing above the
  entity tier; after reassignment nothing answers with the civ they left, and a slot
  naming a civ the world does not have answers with nothing rather than failing; the
  unaffiliated resolve through an empty tier; and the slot survives a save while a
  v5 world loads unaffiliated.

### Changed

- **`ValueTier.CIV` is `ValueTier.ENTITY`**, and `ValueResolution.ORDER` is
  personal → culture → entity. A civilization is one occupant of that tier, so
  `CivValues.derive` produces an `ENTITY` profile; nothing about the draw changed.
- **`CivEntityValues` switches exhaustively over the sealed `EntityId`**, so the
  day a religion can be belonged to, that class stops compiling. A default arm
  returning empty would instead give every follower the values of nobody.
- **§E4 and §E6 rewritten** to the three tiers, the slot, and the no-cache rule.
  §A4.1's "same reasoning as the reserved belief tier" cross-reference is rewritten
  rather than deleted: the reasoning is not what failed, the premise was, and a
  stage slot is not in the same position because the ordering it holds is known.

### Removed

- **`ValueTier.BELIEF`**, and the belief profile every chain carried. It was built,
  traversed and populated by nothing, in every chain the game ever assembled. The
  reservation argument — that inserting a tier later moves every path above it —
  was sound about a chain where religion needed a rung of its own, and religion
  does not: it is an entity, and it goes in the slot below. `ValueResolutionTest`
  now asserts over `ValueTier.values()`, so a fourth tier reintroduced anywhere
  fails there.
- **`ValueChain.of(values, civ, culture, personal)`**, the four-argument
  convenience, which the canonical constructor now is.

### Notes

- **Resolution does not cache, and the test is what makes that mean something.** A
  chain assembled per query and one flattened at mint agree on every assertion
  anybody writes about a figure who never moves. Only a figure who moves separates
  them, which is why the reassignment case exists in an entry that reassigns
  nobody. DF caches this and its cache is stale-capable by construction.
- **The two civilizations the test moves between are of one people**, so their value
  blocks differ because their ids do and for no other reason. A resolver reading the
  race, the template or the pack instead of the slot would see two identical
  entities and pass everything.
- **The culture tier is now the only built-and-empty tier**, and it is not the belief
  tier's case: culture is a rung in DF and in §E4, and what it lacks is a producer.
  Recorded as §E9.6 rather than acted on here — but "built, traversed and empty" is
  now a live description of exactly one thing, and it should be answered rather than
  inherited.

---

## [Unreleased] — Civilizations: the tongue is resolved at use

T1.4. A people's translation token is looked up in the language pool afresh at
every composition and every render, and nothing between the race table and the
renderer holds a `Language` (§S3.1, §S3.1.2). **Built, suite green** — the eight
standing `fail(...)` markers are unchanged and none of them is new here.

### Scope

*Shipping:* the elvish and goblin ciphers, `LateBoundLanguageTest`, and the note
§1.2 asked for at the resolver.

*Not shipping, and not a gap:* a language field or accessor on `Civilization`, and
`primeval` — see the notes. There was no resolution code to write: composition
already read `Race.language` per name and rendering already resolved it per slot,
so this entry ships the tongues that make the property observable and the test
that pins it.

**Elvish and goblin were the reason it could not be observed.** Every people but
the dwarves named itself in a tongue no pack defined, so a name composed through a
stale cache and a name composed correctly rendered to the same English string.
The fallback was hiding the mechanism, not just the vocabulary.

### Added

- **`language/elvish.json` and `language/goblin.json`**, each ciphering all 22
  lexicon concepts. Elf and goblin names now render natively — *Nerathlethien
  Oreleth*, *Krakskurn Gorak* — which closes T1.1's note that their names fall
  through to English.
- **`LateBoundLanguageTest`**, in four parts: every people's tongue ships and
  ciphers the whole lexicon; a race file that renames a people's tongue renames
  what the next figure of that people is called, with the already-composed name
  untouched and the same seed drawing the same concepts; one stored tuple renders
  through the shipped pool, an empty pool and the shipped pool again, in that
  order, so a cipher held anywhere would win the middle call; and `RegionTables`
  is read off its own components to say a generation worker is handed no language
  pool at all.
- **The note §1.2 asked for, on `Languages.get`** — the one method the resolution
  goes through. Resolving once at mint and keeping the index is the cache that
  outlives its source: a reload swaps the table underneath it and every name from
  before the reload renders in a tongue no pack ships.

### Changed

- **`RendererTest`'s unknown-language case no longer uses elvish**, which now
  ships. A test that goes green because the thing it declared missing arrived is a
  test that quietly stopped running; the token is now one no race declares.
- **`LanguageMintTest` no longer hardcodes the authored roster.** It asserts every
  loaded tongue but the minted one, so it fails the day the generated-language
  branch breaks rather than the day a people gets a language.

### Notes

- **There is still no language field or accessor on the civilization**, and none
  was added to give this entry something to call. `CivRecordTest` already reads the
  record's components to say so; a `language(Races)` helper with no caller is the
  stub T1.3 refused, and the mint that would want one is T2.
- **`primeval` deliberately still does not ship.** The beasts declare it and no
  pack defines it, which keeps §S10.4's widening a live path with a real consumer
  rather than a branch only fixtures reach — the new test finds that race by
  searching for an unshipped tongue and says so if one day there is none.
- **Word forms and glue are not the language's business.** A name in an unknown
  tongue widens per *slot*, so it comes out with English words in the native shape
  — *Ironoath Mountains*, not *Ironoath of Mountains*. That is §S10.2's split
  showing through, and the test asserts the string rather than "it equals the
  English rendering", which it does not.

---

## [Unreleased] — Civilizations: one roll per value slot

T1.3. §1.1's two arms — absent range is the template's flat base, present range is
a uniform draw inside it — are pinned by a test that can tell them apart. **Built,
suite green** — the eight standing `fail(...)` markers are unchanged and none of
them is new here.

### Scope

*Shipping:* `ValueRollAtMintTest`, on fixture peoples written for the purpose.

*Not shipping, and not a gap:* the roll itself, which landed with T1.2's
`CivValues` and needed no change to satisfy §1.1. The 33 value types have shipped
since Entry 7; DF's other 31 slots are the ones its parser never reaches and are
still not built.

**The existing coverage was true and could not discriminate.** `CivRecordTest`
asserts the rule over dwarves, and it has to — the mechanism must be live in the
pack we ship. But every dwarven band is authored around its base, every base sits
in the middle stretch of the scale, and no two values share a band, so several
wrong mints agree with the right one on every number a dwarf can produce. The
fixtures here are pushed off shipped data in the specific directions that separate
them.

### Added

- **`ValueRollAtMintTest`**, over two fixture peoples in a temp pack: constants at
  ±50 outside every band declared, bands with the base at an edge, two values
  sharing one band, a band of zero width, and one value type declared bandless by
  one people and across the whole scale by the other.

### Measured

Each wrong mint written into `CivValues` in turn, and what caught it:

| Mutation | `CivRecordTest` | `ValueRollAtMintTest` |
|---|---|---|
| One roll per civ, reused across every slot | **passes** | fails |
| Always the base | fails | fails (4 cases) |
| The bandless arm draws too, base ±10 | fails | fails |
| Centred on the base, not across the band | fails | fails |

The first row is the entry. §1.1 says *per value slot*, and until now nothing in
the tree could tell one roll per civilization from thirty-three.

### Notes

- **A zero-width band is flat for a different reason than a bandless value**, and
  the test says which path it took rather than only that the numbers agreed. The
  two are indistinguishable from outside, which is what makes them worth
  separating: they are the arms the whole §S3.1.1 mechanism consists of.
- **The race is not a term in the digest**, and the test now asserts it: two
  peoples declaring one band give one civ id one strength. A people's contribution
  is the declaration the draw reads, not the hash it is drawn from — §S3.1.2's
  claim, previously stated only in prose.

---

## [Unreleased] — Civilizations: the record

T1.2. The civilization record gains the one thing it is allowed to hold about its
people — a reference to their template — and a civ's values become a derivation
rather than a field (§S3.1, §S3.1.2). **Built, suite green** — the eight standing
`fail(...)` markers are unchanged and none of them is new here. Nothing mints a
civilization yet; this entry ships the record a mint will fill.

### Scope

*Shipping:* `Civilization.race`, the template dereference through the race
registry, `CivValues` as the derived civ tier of §E4's chain, and the record test
that says what the record is not allowed to hold.

*Not shipping, and not a gap:* the mint, the placement loop and the pool (T2),
site governments, territory. A ruler field and site or territory links — see the
notes.

**O2 is answered and the derive branch is the one built.** T0.2 reports no writer
targeting a Civilization and no runtime writer at all, so a civ's value block is
write-once at mint from inputs that never change, which is the definition of a
fact that should be recomputed. §S3.1.2 and §9's O2 row are updated in the design
doc rather than left for a later pass to re-open.

### Added

- **`Civilization.race`**, the id of the people whose `CivTemplate` the civ
  dereferences, with `template(Races)` resolving it. A reference, never a copy:
  §S3.2.2's per-template quota tallies civilizations by template identity, and a
  cloned block would count every civ against a template of its own and erase
  nothing from the placement pool. Two civs of one race get back the one object.
- **`CivValues`**, DF's single mint RNG call written as a derivation from the
  civ id. A value the template bands is drawn inside the band; one it does not is
  the template's base, flat across every civilization of that people (§S3.1.1).
  Sibling to `PersonalValues`, `Orientations` and the derived natural-death year,
  and nothing it produces is written down.
- **`Civilization.values(Values, Races)`**, so the input tuple lives in one place
  and no caller can invent a different one.

### Notes

- **The derivation takes the id and not the seed.** §S3.1.2 names `(civId,
  worldSeed)` and a `CivId` is derived from `(worldSeed, ordinal)`, so the seed is
  already inside it — the fifth civ of two worlds is two ids and gets two draws.
  A second parameter would make every caller fetch a value the id carries, for a
  distinction it cannot make. `Orientations` made the same call for the same
  reason.
- **There is no ruler field, and this is the pre-existing design rather than a
  deferral.** A ruler is a `Reign` whose span contains the year asked about, and
  §A8.2 enforces the absence of the alternative: there is no `currentRuler()`
  anywhere on `WorldHistory`. A ruler on the civ record would be a second record
  of one fact — §S3.6.4's defect, the one this entry's own doc refuses to copy —
  and it would answer the year-300 question to a region catching up at year 40.
  T3.2 seats the first ruler; it writes a reign.
- **There are no site or territory links yet.** Both are append-only stores
  stamped per founded site (§S3.4) and no civilization founds one. Empty lists
  nothing appends to are what T1.1 already refused once: a field nothing writes is
  indistinguishable from a field someone forgot.
- **No migration arm, because no save can hold a civilization.** Nothing in main
  constructs one — the record is written only by tests — so every existing world
  encodes an empty list and reads back under the new codec unchanged.
  `WorldHistoryData.DATA_VERSION` stays at 1. The first mint is what makes this
  record's shape a compatibility surface.
- **A civ whose people the pack has dropped is a legal state.** Its template
  resolves to empty, its ethics fall through to the baseline and its values to
  neutral, and its record, name and history stay readable — the posture §S3.6.3
  requires of every dangling reference, and what `Races.get` already promised.

---

## [Unreleased] — Civilizations: the absent max age

T1.1b. The lifespan a race declares becomes one optional field, and its absence
means age never kills that people (§A7.3). Goblins declare none, which is DF.
**Built, suite green** — the eight standing `fail(...)` markers are unchanged and
none of them is new here.

### Scope

*Shipping:* `Race.Lifespan` as an optional block replacing the flat `min_age` /
`max_age` pair, the skip in the universal pass, a refusal in the derivation, the
loader's guard on both the new field and the old spelling, and the seven shipped
race files rewritten.

*Not shipping, and not a gap:* nothing about rulers. T3.2 is what seats one, and
this entry only removes the thing that would have unseated them.

**This is a divergence reworked, not a data gap filled.** T1.1 recorded 250–300
for goblins as provisional because the schema had no way to say "no maximum". A
divergence created by a schema limitation is exactly the kind the standing rule
says to rework rather than record, so the schema changed. It also bit hardest
here of anywhere: a civilization seats its ruler at founding and the only vacate
mechanism is replacement (§S3.1), so a lifespan on an immortal people quietly
converts a permanent founder-ruler into a dynasty. Different polity, arrived at by
a tuning number, and no test in the tree would have flagged it.

### Changed

- **`min_age` / `max_age` become one optional `lifespan` block.** Absent means the
  natural-death draw is not made at all — not made large, not made and discarded.
  The same shape `ValueDeclaration`'s optional range has, and the same argument:
  never a sentinel band nobody reaches, never an `immortal` boolean beside a band,
  because two fields can disagree and the pair where the flag is set and the band
  is present means nothing anybody chose.
- **The pass skips a bandless people where it skips a beast**, above the
  derivation rather than at a comparison. A band ending in four digits is the
  shape §A7.2 already rejected for beasts: a number somebody can tune down by
  accident, and a figure still standing in a branch that will eventually kill them.
- **`NaturalDeath` throws when asked for a people that declares no lifespan.** The
  question has no answer, and returning a large one is the sentinel this entry
  exists to delete. A pass that reaches it is broken and now says so.
- **Goblins lose their band; dwarves (150–170) and elves (160–180) keep DF's.**
  The beasts keep theirs, which the beast skip makes unread twice over.

### Notes

- **The flat pair is refused by name rather than ignored.** An unknown field
  dropped on the floor would now load an old file as a people age never kills —
  the one state this field was added to make sayable on purpose. Any pack still
  writing `min_age` fails the reload naming the file.
- **Adulthood is checked against the band only where there is one.** A people with
  no band has every age reachable, so there is nothing for adulthood to arrive
  after.
- **The test is the founding, not a long number.** Twenty figures with no band run
  the longest pre-history the world supports (`WorldAge.MAX_PRE_HISTORY_YEARS`)
  and none dies of age; the control is the 250–300 band T1.1 shipped, over the
  same years, which kills all twenty. Without the control the first half would
  pass on any race whose band outran the span.

---

## [Unreleased] — Civilizations: the race template's civ-founding fields

T1.1. The race registry gains the block a civilization dereferences rather than
stores (§S3.1), populated for dwarf, elf and goblin. **Built, suite green** — the
eight standing `fail(...)` markers from earlier entries are unchanged and none of
them is new here. No civilization is minted yet; this entry ships the data a mint
will read and nothing that reads it.

### Scope

*Shipping:* `CivTemplate` on `Race` as an optional block, `EthicBlock`,
`ValueDeclaration` / `ValueDeclarations`, the loader's typo guards for all three,
and elf and goblin race files — which did not exist, so the two entity models
shipped in the races entry had no people behind them until now.

*Held, and not to be re-litigated:* the mint itself, the placement loop, site
governments, territory. A human and a kobold template, having no race. The
utterance-naming arm, which no shipped race carries (§S3.7).

**The entity-level ethic override added one entry earlier is reverted, and the
reversal is the point.** O5 found seven non-canonical ethic writers and one looked
like a governed path, so a sparse per-entity override was added. O6 then showed
that writer is a guardian-government takeover on a path no vanilla world reaches.
Every surviving writer is out of scope here — five are warbands, which mint on a
live clock, and two are live-play per-tick toggles. No entity this registry mints
can carry an override, so the field would be held work with a stub. **It reopens
with the first live-clock entity kind or the live-play ethic toggle, whichever
lands first.** It was not kept "to save a migration later": a field nothing writes
is indistinguishable from a field someone forgot.

### Added

- **`CivTemplate`, an optional block on a race file.** Default site type, ethics,
  value declarations, position roster, evil flag. Optional because the race table
  holds beasts as well as peoples — a dragon has no offices, and a wild race that
  declares the block is refused rather than carrying data no path reaches.
- **`EthicBlock` — stance per trigger, raw-authored, template-only.** Unresolved
  at load and dereferenced at use: `EthicsLoader` and `RaceLoader` are separate
  reload listeners with no ordering between them, so resolving at load would be a
  guess about which ran first. The token fails at the loader; the *reference* fails
  at `EthicBlock.layer(Ethics)`, which is where §E3's completeness over every
  registered trigger is already enforced and where the file is still attributable.
- **`ValueDeclaration` — a base and an optional range, per value type.** The
  absent range is the mechanism and not a special case (§S3.1.1): no range is a
  racial constant, a range is per-civ character. **One field with an absent state,
  never a base plus an `is_rolled` boolean** — two fields can disagree, and the
  pair where the flag is set and the band is missing means nothing anybody chose.
  A base outside its own range is refused; it is a number that can never be
  produced and never read.
- **Nothing rolls yet.** No `roll(RandomSource)` on the declaration. The single
  RNG call §S3.1.1 describes belongs to the mint, and a draw method with no caller
  is the stub this entry spent its scope note refusing.
- **Dwarf, elf and goblin templates: 22 ethics and all 33 value types each.**
  Goblins differ in every one of them — `dark_fortress` against `mountain_hall`
  and `forest_retreat`, a roster of demon / warlord / lasher / snatcher, a block
  that is `acceptable` almost everywhere and `required` for torture-as-example,
  and the evil flag. **There is no tier field and none should be added** (§S3.7):
  a file declaring `tier` fails the reload, as does one declaring `ethics_override`.
- **The evil flag ships as data with no consumer**, which is what the held
  underworld-breach mechanic will read. Nothing was added to justify it.

### Changed

- **Roster order is load-bearing and the list is not sorted.** A civilization's
  first ruler is found by scanning the roster backwards, so declaration order
  decides who rules; sorting it would be the cosmetic-looking change that seats a
  different figure. Noted on the record and guarded by a test that writes a roster
  in non-alphabetical order and asserts it comes back that way.
- **`RaceLoader`'s typo whitelist extends to the new nested blocks** — the civ
  block's own fields, a value declaration's `base` / `range`, a range's `min` /
  `max`. The value rows get the same treatment a trait row already had, for the
  same reason: a misspelled `range` is not a codec failure, it is a value that
  quietly stops being per-civ character, which reads as a world where every civ of
  a people happens to agree.

### Notes

- **The translation token is `Race.language`, not a second field.** §S3.1 lists it
  on the template and it is already there, already resolved by name at every
  generation rather than cached. Two fields for one tongue is the shape that lets a
  civ's name and its members' names come out of different languages.
- **Elf and goblin are now peoples the world can found sites out of**, where
  before the shipped table held dwarves and four beasts. Their tongues do not ship,
  so their names render through the English fallback (§S10.4) until T1.4 — a
  degrading state the race loader already documents as legal, not a gap.
- **Goblin ages are a provisional divergence.** DF goblins have no `MAXAGE` and do
  not die of old age; our schema has no immortal case, and the age band is what the
  natural-death draw reads. 250–300 stands in. Elf ages are DF's. **Closed by
  T1.1b**, which gave the lifespan an absent state and took the stand-in out.
- **Site type and office ids are unregistered references.** There is no site-type
  table and no position table yet, so nothing checks them — the same posture
  `language` already has. They are what site realisation and the claim work-list
  will read.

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

**The repository has one copy, and the working tree is no longer clean.** ~~No
commits at all.~~ ~~Committed at `81ed2b4`, 805 files, working tree clean.~~
**Worse than when that was written.** One commit exists; **roughly 210 files of
work sit uncommitted on top of it**, some untracked, and no remote is configured.
So the position is now a single disk holding one old commit plus everything since,
in a form no tool can restore. The failure mode that took the project to zero has
not narrowed — it has widened, and this is the only item in this file that can
lose all the others.

*It has already started costing.* D4b could not baseline its three red tests
against a clean tree: `git stash` reverts the ~210 files to the initial commit,
which does not compile, and untracked files cannot be isolated by pathspec. So
"pre-existing and unrelated" was established by reading assertions rather than by
running them. That worked because the markers are unconditional `fail(...)` calls
and self-evidently prior — **it will not work for a failure that is neither.**
Bisecting is unavailable for the same reason.

Two fixes, both cheap, neither optional: **commit at every task boundary**, which
this task list already provides for free; and **configure a remote**, private if
that matters. Either alone halves the risk. Neither is a design decision and both
have been deferred across six versions.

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

**The civilization count in that line was never measured.** It is `SizingEstimate`,
the sizing readout, not a founding result: `max(1, round(civilized / REGIONS_PER_CIVILIZATION))`
over the constant 40, which counts nothing and has no elements — `round(130/40)` = 3. The
200-year dial does not enter the term. A real founding produces **zero** civilizations,
which is what the Open row below says, and the two only appeared to disagree because an
estimate was quoted inside a measurement. **The regions and sites in this line cannot be
told apart from the readout either** — `SizingEstimate` gives civilized ≈ 130 and, at a
`NORMAL` sites-per-region of 1.0, sites = 130, the same two numbers. Agreement under
current data is not identity, the same trap this file has recorded before; whether those
two were read from the run is unestablished, so the only number here confirmed measured is
the 2,600.

**The line stays unreadable; the next one will not be.** Nothing recovers what was read
from that run — the numbers are gone and re-founding would produce a different world, not
an answer. What T2.3 changes is the source: every term in every sizing readout now prints
what it rests on, so a paste of `/dwarfcraft sizing` into this file carries `[measured]`
on the founded extent and `[not built yet]` on the civilization count, and cannot be
quoted flat months later by someone who was not here.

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
  reproducible.**~~ **Recurred.** It failed once during E5 on a resolve-time
  comparison and passed on every subsequent run. It is a **wall-clock benchmark
  asserting a complexity class**, which is a test whose failure mode is the
  machine being busy — the original entry's worry was that a test failing half the
  time gets ignored, and then ignored when it means something. Worth converting to
  a count of operations rather than a duration, or moving out of the default
  suite. Either is better than a red that everyone learns to re-run.
  **Recurred again in D3, passing and failing on consecutive runs of one unchanged tree.** That is
  four versions of the same flake, and the original worry has now happened: it is being reported as
  known-unrelated without being read. It is the one item here fixable in an afternoon, and every
  pass that defers it spends the attention it would have cost.

**Documents that disagree with the tree.** `CLAUDE.md` points at
`@docs/architecture.md` and `@TASKS.md`; neither exists, so its instruction to
check items off a task list is unfollowable. `mod_version` is 0.1.0 while this
file is at 0.6.0. `AnnualCycle`'s javadoc says twelve stages, then eleven, then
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
| Displacement producers | **Three of five, as of AR7.** Death, hand-over and finding all write the slot with their own dated event, composing as one fold over the years. Repatriation and sacking do not exist: repatriation is blocked on the civilization layer below, and sacking on a conquest outcome in the history plus a destruction event type (the latter is AR10's). Nothing is stubbed for either |
| The civilization layer | **Not built, and the settlement plan said it was.** No civilization is created outside a test; every real world's roster is empty, and the stages that walk it iterate nothing. Five consumers wait on it: subject choice, repatriation, artifact claims, the ethics layer keyed by civilization, and the CIV work-list stages. ~~**The fork is which tier mints them** — a worker holds no chronicle, so anything a worker must read cannot be a function of years run.~~ **The fork is closed, and it dissolves rather than resolving.** DF places every founding civilization at year 1, behind the stage driver's first branch and ahead of the dispatch, so the whole placement path is unreachable from year 2 onward. A roster fixed before one stage of history steps is seed-time data, which any worker can read without holding a chronicle — the constraint that made this a fork never applies to it. **One exception, and it is held with a trigger, not a counter-example:** stage 12 mints a live type-0 civilization when a site breaches the underworld, drawn from races flagged EVIL (GOBLIN alone in vanilla raws). It needs a site on the ground and a resolved feature shell, so it blocks on site realisation exactly as holy relic minting does, and lands in the same held-with-a-trigger row shape rather than being stubbed. **Research is on file — Entry 7 (Category 2), confirmed by Entry 24 — but its territory finding is now falsified and must not be built from.** ~~Territory is a decoupled claim layer of three concentric tiers with per-tile ownership tracked independently of site locations.~~ The bitmap is computed **purely from where sites are**, and the tiers are not three radii of one thing: `areas` and `territory` hold block coords (world tile >> 4) and are indexes into two full-map bitmaps on `world_data`, while only `territory_frontier` holds world-tile coords and is derived as claimed tiles having an unclaimed neighbour. All three exist at year 0. Claiming is **per-site stamping at a hardcoded radius of 16 world tiles** across all 17 call sites, never diffusion, and **no contest or border-pressure step exists anywhere**. `areas` and `territory` are append-only with no erase; the frontier alone is maintained, re-tested yearly in stage 8 and erased where a tile is no longer on an edge. So territory is not a partition question and never was — it is a stamp per site plus one yearly edge sweep |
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