# DwarfCraft — The Substrate

The layer beneath history. Defines how things exist, how they are referred to,
when they are paid for, and what happens when nothing is watching them.

Sources: Entries 1, 1b, 1c, 1d, 1e, 1g, 2, 5, 5b, 5c, plus one rule folded from 5d.

Marked **DIVERGENCE** where DwarfCraft departs from the reference implementation.
Every such point is one where no prior art exists and the design is ours alone.

---

## §S0 — Scope

The Substrate defines representation, reference, generation, persistence and
rendering. It defines no mechanics: nothing here says what a figure wants, what a
war does, or how a grudge resolves.

**Boundary test:** *does this thing exist regardless of what happened?*
Rosters, identities, seeds, the lexicon, renderers, ledgers — Substrate.
Wars, plots, honour, crime, diplomacy — History, built on top.

Everything in History addresses the world through the Substrate. Nothing in the
Substrate reads upward.

---

## §S1 — Records and instances

**Nothing is a thing. Everything is a reference to a record that may or may not
currently be expanded.**

Identity is permanent, small, and always resolvable. Embodiment is expensive,
disposable, and produced on demand. These are separate properties with separate
lifetimes, and conflating them is the single most common failure this document
exists to prevent.

Four verbs, used precisely throughout the design:

| Verb | Transition | Cost | Reversible |
|---|---|---|---|
| **mint** | nothing → record | small, permanent | no |
| **realise** | record → observable instance | large, transient | yes |
| **evict** | instance → dropped | frees memory | yes |
| **tombstone** | record → stub | strips heavy state | no |

A record is authoritative. An instance is a view of it. When the two disagree,
the record wins — except where the instance is dirty (§S6.3), which is the one
case the design must handle explicitly rather than by rule.

---

## §S2 — Reference discipline

Three rules, non-negotiable, applying to every system in the mod.

**§S2.1 — Reference by ID, never by object pointer.**
Figures, works, artifacts, sites and events hold each other's IDs. Nothing holds
a live reference to anything that can be evicted or stripped. This is what makes
tombstoning safe: a holder does not discover that its target was stripped, it
simply receives a smaller answer.

**§S2.2 — Never index generated content positionally.**
Regenerated content is not guaranteed to reload at the index it was created at.
Anything referring to generated content across a load boundary uses a stable ID.
Position is a rendering detail, never an identity.

**§S2.3 — Resolution always succeeds, and may return less.**
`resolve(id)` returns a full record, a tombstone, or a well-formed absence. It
never fails, never nulls, and never triggers a region load. Callers are written
against the minimal view and treat richer results as a bonus.

```java
sealed interface FigureView permits Figure, Tombstone {
    FigureId id();
    Name name();
    int birthYear();
    OptionalInt deathYear();
}
```

The consequence: **references are never repaired.** No load-time sweep, no
cleanup pass, no dangling-pointer class of bug. A book naming a stripped author
resolves to a name with no story behind it — which is what a half-remembered
figure actually is.

---

## §S3 — Population tiers

Two resolutions, one accounted transfer between them.

**§S3.1 — The tiers.**

- **Statistical layer** — bounded integer counts per site and faction. No
  identity, no simulation cost, no per-person storage.
- **Figure layer** — full records: name, lineage, birth year, profession, site,
  deeds, relationships, reputation counters.

**§S3.2 — Role makes the figure.**
A villager is minted as a figure the moment it takes a profession. Not before,
not on any other trigger. A newborn is jobless and therefore statistical until it
grows up and claims a workstation, at which point it acquires a name, a birth
year, and — if both parents were figures — a real lineage.

This holds identically during world generation and during play. Minting during
generation is simply the case where it happened before the player arrived.

**§S3.3 — Encounter is explicitly a non-trigger. DIVERGENCE.**
Trade, combat, naming, proximity and conversation mint nothing. A player can walk
through a village, see forty villagers, and mint zero figures. The reference
implementation promotes on contact; we do not, because contact-triggered minting
makes figure count a function of player traffic rather than of world history.

**§S3.4 — Minting is a transfer, not a duplication.**
Minting a figure debits the source population pool in the same operation. The
person leaves the headcount exactly as they acquire an identity; the total is
conserved. Any aggregate summing both tiers stays correct.

This must be structurally impossible to forget. The debit and the mint are one
call, not two — a promotion path that can return without debiting is a defect,
not a caller's responsibility.

**Amended by §A6.5: a beast has no source pool.** The rule above is about a person
leaving a settlement, and a beast was never in one — its body comes out of the
wilds, which is not a headcount this world keeps. So the one mint that debits
nothing is the one whose origin site is absent, the absence is expressible only by
the quota door, and a *civilized* draft that arrives without an origin is still
refused. What §S3.4 protects is that nobody can be produced out of a settlement
for free, which is unchanged; what it turned out to also be asserting was that a
settlement is the only place anybody can come from, and that emptied every village
in the world.

**§S3.5 — One-way and one-shot.**
Nothing demotes. A villager who later loses their profession stays a figure —
they are already in the record and things point at them. Minting is idempotent
per unit, guarded by a flag the mint itself sets.

**§S3.6 — The bound is job sites, not traffic.**
A settlement can only employ as many villagers as it has workstations. Figure
count over a long save therefore grows in proportion to how much history actually
happened, and is capped by world structure rather than by playtime.

---

## §S4 — Generation tiers

Three tiers with a strict one-directional dependency.

| Tier | Extent | Generated | Unloaded |
|---|---|---|---|
| **Skeleton** | whole civilized world | once, at world creation | never |
| **Region** | 512 × 512 blocks (32 × 32 chunks) | on player approach | yes, during play |
| **Chunk** | 16 × 16 | vanilla | vanilla |

**§S4.1 — Regions read the Skeleton and never mutate it.**
This read-only direction is the entire consistency guarantee. Two adjacent
regions agree on shared global facts — a shared king, a road crossing the border,
a war both were part of — because neither can have changed them.

**§S4.2 — Region approach is the trigger, not chunk load.**
Terrain streams on vanilla's own schedule. History populates a beat behind it on
a bounded worker pool. The player never waits on the heavy layer to start moving.

**§S4.3 — Chunk borders never show history seams**, because history is not
generated at chunk scope at all. This is the whole reason for three tiers rather
than two.

**§S4.4 — Chunk tier is untouched.** Terrain, ore, structures and biomes remain
vanilla. The mod places loot tables, not items; vanilla owns chest contents.

**§S4.5 — Parallel generate, serial commit.**
Workers build region data into scratch buffers in parallel. A single-threaded
commit stage briefly locks the global registries to install results and resolve
shared references. IDs are deterministic from `(regionId, localOrdinal)` so
workers need no coordination and no shared counter.

**§S4.6 — Region size is a starting figure, not a measured one.**
512 is chosen as a middle: coarse enough that walking does not constantly
re-trigger generation, fine enough that local history feels local. Bytes-per-region
must be instrumented before the sizing is calibrated.

---

## §S5 — Seeds and randomness

**§S5.1 — Derive, do not store. DIVERGENCE.**
Region seeds are `hash(worldSeed, regionX, regionZ)` — O(1) storage, no
save-format entry, and defined for regions that have never existed. The reference
implementation stores an array only because it drew its seeds as independent
random values and had nothing to derive them from; that is an artefact of how
they were produced, not a design position.

**§S5.2 — Keep one advantage of stored seeds via an override slot.**
A per-region override map, empty in the common case, lets a scripted event or a
worldgen fixup pin a seed without paying array-sized storage for every region
that never needed it.

**§S5.3 — All generation runs inside a pushed, seeded RNG scope.**
Scope is keyed on the region seed, carries a provenance tag and a depth counter,
and is popped on close. Without this, generating a region mid-session consumes
draws from the shared stream and desynchronises everything relying on it — a bug
that presents as *unrelated systems behave differently depending on where the
player walked*, which is close to undebuggable.

```java
try (RandomScope scope = RandomScope.push(seeds.forRegion(pos), Tag.REGION_GEN)) {
    return RegionGenerator.build(pos, scope.random());
}
```

The provenance tag is not decoration. It is what makes *"which subsystem consumed
this randomness"* an answerable question.

**§S5.4 — Reproducibility is not durability.**
A seed rebuilds the same pristine thing forever. It says nothing about preserving
what happened to that thing since. Any design sentence relying on a seed to carry
a change is wrong.

---

## §S6 — Persistence

**§S6.1 — The dividing rule.**

> Derive anything that is a pure function of stable inputs.
> Persist anything that recorded something that happened, or that anything else
> can point at.

Referenceability is the criterion. Terrain is seed-derived because nothing can
point at a specific rock. A book is persisted because a rumour, a library, an
author and a reader can all point at it.

**§S6.2 — What is not in regions.**

| Thing | Lives in | Reason |
|---|---|---|
| Tombstones | global always-loaded ledger | resolving a sword's *"belonged to King X"* must never force-load X's home region |
| Written works | global content ledger | a book in inventory must keep working after its home region drops |
| Artifacts, battle records, events | global | referenceable, therefore persisted, therefore not region-scoped |
| Physical books in chests | vanilla chunk data | the mod places loot tables; vanilla owns the chest |
| Where a persisted object currently sits | derived at realisation | identity persisted, position derived |

The Skeleton and the tombstone ledger never unload. Everything else is either
region-scoped or derived.

**§S6.3 — Eviction and write-back. DIVERGENCE — no prior art.**
A clean region is dropped and re-derived from its seed. This is the common case.
A dirty region is flushed before release, or the player's changes silently revert
to pristine on re-entry.

The reference implementation never evicts anything during play, so its working
set only ever grows and it can rely on *"still resident at save time"* as a safety
net. A world someone walks across continuously cannot. The dirty flag, the
write-back path, and the definition of dirty are all ours.

Destroy-and-rebuild is a single atomic operation, not two separately callable
steps. A cache that can be freed by one call and reallocated by another admits an
entire class of use-after-free by construction; folding the rebuild into the
allocate path removes it.

**§S6.4 — Region state worth persisting.**
`lastSimulatedYear` — a region either owes annual passes or does not, and that
must survive eviction or catch-up recomputes from the wrong baseline.

**§S6.5 — Read every format ever written; write only the current one.**
Save-format migration is handled by keeping old readers and deleting old writers.
Old saves load, new saves use the new layout, and the old format disappears as
worlds are re-saved. No migration tool, no version branch in the writer, no user
action. The cost is a reader that can never be deleted — which is why the number
of formats carried is a deliberate decision, not an accident.

---

## §S7 — Founding and catch-up

**§S7.1 — The civilized area is bounded, and it is founded eagerly.**
Minecraft's world border is ±29,999,984 blocks — roughly 1.4 × 10¹⁰ regions. A
fixed civ roster spread across that is indistinguishable from an empty world, and
unbounded growth means the civ list has no ceiling and "how many civilizations
exist" has no answer.

So the Skeleton covers a **finite** civilized area. Beyond it, terrain generates
forever and history does not: no history layer, no region catch-up, nothing to
simulate. Vanilla wilderness.

At world creation, **every civilized region runs the full pre-history at full
resolution.** There is no thin-spine version of a region the player has not
visited yet.

**§S7.1a — The boundary is a feature, not a budget concession.** The known world
has edges. Books describe a bounded map. A figure said to have travelled beyond
the known lands actually did. Walking far enough means leaving history behind, and
that is legible to a player in a way an arbitrary render distance is not.

**§S7.1b — Founding cost is chosen, not fixed.** Size and civilization density are
player-set at world creation (see the sizing menu design). Cost scales with **site
count, not area** — a small dense world and a large sparse one can cost the same.
Reference points: a modest world founds in seconds and stores a megabyte; a
200-player configuration at ~1,400 sites founds in minutes and stores on the order
of a gigabyte. Both are bounded by parameters the player set and neither can grow
past them during play.

**§S7.1c — Density and figure count are the same dial.** Sites bound job sites,
and job sites bound figures (§S3.6). Civilization density therefore sets figure
count as much as it sets map fullness. The corner that actually bites is high
density × large world × long pre-history, and any storage estimate shown to a
player must account for pre-history length — a 500-year crowded world and a
50-year crowded world are very different files.

**§S7.1d — Append-only Skeleton growth beyond the boundary is structurally safe**
but not built. New entries harm no prior read, so extension remains available as
an opt-in later. Recorded so it is not reinvented badly.

**§S7.1e — The Skeleton is never generated client-side.** Clients are untrusted
and could fabricate history; shipping the Skeleton leaks every site and artifact
in the world; disconnects and version drift produce divergent output from
identical input; and founding happens at world creation when no players are
connected at all. Servers get an offline pre-generation command instead, following
the established terrain pre-generator pattern.

**§S7.2 — Density does not depend on where the player walked. DIVERGENCE from
earlier design.** Every civilized region has the same historical resolution.
A village visited on day one and a village found in year three of play have
equally deep records, because both were founded at world creation. The earlier
rule — "presence generates historical density" — is **withdrawn**. It solved a
problem that only existed while the civilized area was assumed unbounded.

**§S7.3 — Catch-up survives, at a much smaller scale.**
Regions still evict, and a player can be away from one for years. `lastSimulatedYear`
still records what a region owes, and the annual pass still runs the gap on
re-entry. The difference is that the gap is now years of play rather than
centuries of pre-history.

**§S7.4 — The commit filter is retained and not applied at founding.**
The machinery — simulate into scratch, commit only figures that left a trace —
still exists and still works. Founding does not use it. During-play gaps are
small enough that filtering them would save little, so it is off by default there
too.

It is kept rather than deleted because it is working, tested code whose cost is
zero when unused, and because it is the natural lever if per-region density ever
needs bounding.

**§S7.5 — Where the filter is used, lineage closes upward before commit.**
Parent links are walked from the survivor set, so anyone with a surviving
descendant is kept transitively. A living villager never has a broken ancestry —
only a shallow one.

**§S7.6 — Where the filter is used, aggregates cover the dropped.**
Casualty counts, kill tallies and battlefield accumulations key on counts and
places, not individuals. Dropping the individuals leaves the aggregates correct.

**§S7.7 — Reproducibility.** Founding is a pure function of the world seed, the
Skeleton, and the chosen pre-history length. Where the filter is applied,
notability is computed inside the pass from the pass's own outcomes, so it too
depends on nothing external.

---

## §S8 — Tombstones and forgetting

**§S8.1 — There is no culling mechanism.**
The reference implementation culls for memory: it never evicts, so its working set
is monotonic and it must delete. Regions evict here, so the RAM problem does not
exist.

The disk question is answered by the civilized area being **bounded** (§S7.1).
Total figure count is a function of parameters the player set at world creation —
world size, civilization density, pre-history length — and cannot grow beyond them
during play. It does not scale with how far or how long anyone walks.

Note that **bounded is not the same as small.** A modest world stores a megabyte;
a large, crowded, long-history world stores on the order of a gigabyte. Both are
fine, because both are what the player asked for and neither grows afterwards. The
argument is that the total is fixed at creation, not that it is always cheap.

No age window. No office-protection list. No do-not-cull flag.

Note also that this is a different argument from the one §S7 previously carried.
Eager founding at full resolution records *more* than the old filtered scheme did;
it is affordable because the thing being recorded is bounded and chosen, not
because most of it is discarded.

**§S8.2 — Personality is derived, never stored.**
Personality is the largest per-figure cost in the reference implementation — 43%
of the world file — and is a deterministic function of the figure's own identity.
It is therefore never persisted, for anyone, alive or dead, and re-derived at
realisation. This is the largest single storage win available and costs no
behaviour.

**§S8.3 — Tombstones exist as a shape, not as a scheduled process.**
Stripping a record to its stub remains available: identity, name, birth year,
death year, death location. Measured at 64 bytes uncompressed, 18 on disk.
Nothing currently triggers it.

**§S8.4 — If a stripper is ever added, the trigger is incoming references, not
age.** Strip only when nothing points at a figure: no work names them, no artifact
bears their mark, no living figure descends from them, no site lists them as
founder. That makes stripping incapable of breaking anything by construction, and
requires reference counters maintained at the same chokepoint discipline as the
population debit (§S3.4).

Age-based expiry is explicitly rejected: it empties the deep past and preserves
only the recent, which is backwards for a mod about recorded history.

**§S8.5 — Stripping is non-destructive and therefore addable later** without a
save migration. It is not built now.

---

## §S9 — Content and carrier

**§S9.1 — The split.**
The abstract work — title, author, form, subjects, quality — is a lightweight
global record. The physical object is a carrier: an item holding the work's ID and
a page range. One work backs a hundred copies; one codex binds several works.

**§S9.2 — Generated and authored works share one path.**
World-generated works and player-written works are the same data type, produced by
the same route, indistinguishable downstream.

**§S9.3 — Copy count is fame.**
Rarity and renown fall out of a single integer rather than a separate flag.
Libraries and scribes hold a baseline desired-copies behaviour, which is why
literature survives the collapse of its civilization and ends up scattered.

**§S9.4 — Lazy population is the payoff.**
A freshly generated ruin spawns a copy of a pre-existing global work without
simulating that region's literary history at all. This is the general shape:
**local realisation reads from global records and generates nothing global.**

**§S9.5 — The split generalises.**
Tombstone/figure, work/carrier, name-tuple/rendered-text and artifact-record/item
are the same idiom at four scales: cheap globally-resolvable identity, expensive
local instance. New systems adopt this shape by default and justify departures.

---

## §S10 — Meaning and rendering

**§S10.1 — Names are stored as meaning, not as text.**
A name is a tuple of concept IDs plus part-of-speech tags, a language ID and a
name-type ID. No slot is ever baked to a string — including the first name, whose
baking in the reference implementation destroys its translatability permanently.

**§S10.2 — Renderers read the same tuple.**
A native renderer substitutes each concept through that language's cipher. An
English renderer pulls the correct grammatical form and injects glue words. Both
consume the identical tuple; meaning lives upstream of any specific text.

The consequence is free: a name can render differently per observer, and a future
"learn this language" mechanic is a change of renderer with zero change to stored
data.

**§S10.3 — One algorithm, N cultures.**
Composition logic is identical everywhere. Culture controls only *which* concepts
are eligible, via a select/subselect/cull palette over the semantic groups.
Distinct-feeling output comes from filtering a shared pool, not from bespoke
generators per culture.

**§S10.4 — Fallbacks widen, never empty.**
An unspecified modifier palette falls back to the entire lexicon rather than to
nothing. A filter that can produce an empty candidate table is a defect.

**§S10.5 — Rendering is shared, not duplicated.**
A figure's title-noun is its rendered name. Work titles, artifact names and
character names run through one renderer rather than three string builders.

**§S10.6 — Seven slots, and the order they occupy.**

| slot | pool | role |
|---|---|---|
| 0 | front compound | compound head |
| 1 | rear compound | compound tail |
| 2 | adjectives | outer adjective — the **higher** ordering value |
| 3 | adjectives, second draw | inner adjective |
| 4 | the-X | hyphenated prefix |
| 5 | head nouns | head noun |
| 6 | of-X | of-phrase object |

Seven slots, six pools; the adjective pool is drawn twice. A name is a
**slot-tagged list, not an indexed tuple** — roles are carried by the slot
identifier, which is also the palette key and the part-of-speech tag, and an
omitted part *is* the representation of an absent slot. So the table is read as the
canonical order parts occupy when present, adding a slot is an append rather than a
save migration, and a fixed-arity sentinel has nothing to guard.

**The two adjectives are distinguished by list position alone** — same slot id, same
part of speech — so ordering them is a reorder of two adjacent parts, not an
assignment across two named fields. Drawn alone, an adjective takes the outer
position.

**§S10.7 — Name type selects the grammar; culture selects the words.**
Two independent ids, neither derived from the other: the name type picks the grammar
body, the palette set picks which table each slot draws from (§S10.3). A category
never selects a probability.

The grammar is **two independent booleans** — carries a compound, carries the full
descriptive form — not one three-way choice:

| class | compound | full form |
|---|---|---|
| A | always | never |
| B | 2/3 | 2/3 |
| C | never | always |

Class B is a uniform three-way draw over compound-only, both, and full-form-only;
A and C are the degenerate corners of the same table. Our objects: Figure and Site
are A, artifacts and written works B, regions, civilizations, beasts and deities C.
**A settlement's own name is a bare compound, and the polity that owns it takes the
descriptive form** — *The Lost Black Door* is a civilization or a region, never a
town. The rows are a data-driven registry; the two booleans are the architecture.

**§S10.8 — The head noun and its adjective are forced to opposite tables.**
A category carries two word tables: table 0 unioned from its select groups, table 1
from its subselect groups or — where none is declared — the whole lexicon (§S10.4),
with the cull list subtracted from both. One coin picks which table supplies the head
noun; **the adjective takes the complement, computed rather than rolled.** The second
adjective is always table 1.

Same-table draws produce *The Bloody Iron Anvil*, on-theme to the point of parody.
Complementarity produces *The Lost Anvil*, where the noun holds the culture and the
modifier reaches anywhere. No culture supplies a palette set yet, so both tables are
the same lexicon and the rule has no observable effect — which is why what is
asserted is that the complement is *computed from the noun's coin*, and not that
output straddles two pools. That assertion would be green for the wrong reason.

**§S10.9 — Glue belongs to a group of slots, not to a slot.**
English walks slot order 0→6: `"the "` once before the first non-empty slot of
{2,3,4,5}, a single space between consecutive non-empty slots, `-` only between 4
and 5, `"of "` before 6 — *Ironfist the Lost Black Gate-Door of Mountainhome*. The
native cipher emits three space-separated groups with **no separator inside a
group**: `[0 1] [2 3 4 5] [6]`. The hyphen, the article and `of` are English syntax
only.

Per-part glue agrees with the group latch only while exactly one slot of a group is
filled. Two adjectives is the first case where two are, so **grouping is structural
and the article is a property of the phrase**, not of whichever slot happened to be
drawn first. Ordering happens in the tuple rather than in a renderer, so a reordered
pair reorders the native fusion too — the trade already accepted when every language
became a cipher over one shared lexicon, recorded here so a later audit does not file
it as a defect.

**§S10.10 — The epithet layer is drawn, not earned.**
Dice inside one helper, taking the name kind and the RNG and nothing else: 40% a
descriptive layer over the compound, 10% epithet only. The layer appends slots 2–6
and has no path to slots 0/1, which are never re-drawn; the epithet-only arm wipes
them outright, giving *the Blessed Sword of Legends* with nothing in front of it.
That is intended — a beast whose name is only an epithet reads as a beast rather than
a person — and is recorded with its rate beside it because it will look like a bug
the first time a founding produces one.

~~A person acquires an adjective by becoming legendary.~~ **Struck: no fame test, no
stored flag, no caller decision exists.** The shape was right and the story about how
it is reached was invented. It stays visible because it is the more attractive design
and will be re-derived otherwise.

The layering happens once, at creation, and is stored. Per-render variation — the
same legend told differently by different tellers — is a proposal on the rumour work,
not a naming decision; the tuple/render split means storing it now forecloses
nothing.

**§S10.11 — The ordering key is required, paired, signed, and private.**
A signed value per concept, 1 to 7, higher sitting farther from the noun: colour and
direction at 1, abstract and temporal at 7, and **absent a reason, 2**. It lives on
the concept, not on a language, so every language in a world inherits the same value
and there is no per-language ordering table to build. On a tie there is no swap and
draw order stands; draws are seeded and scoped, so that is deterministic without a
further rule. Comparison is signed, and both parts are checked present before either
value is read — widening (§S10.4) can place a concept with no adjective form, and
therefore no ordering value, in the slot.

**A concept with an adjective form must carry a value and a concept without must
not.** Both directions fail at load, naming the concept. The rule is required rather
than defaulted because it fires in well under one name per world (§S10.12) and
nothing else reads the field: a value that should have been 7 and silently reads as 2
produces a slightly-wrong name that looks ordinary to anyone who does not already
know the rule, and is never reported. **The same rarity that makes the mechanic feel
like a discovery makes a wrong default permanently undetectable.**

~~The key generalises well past names — one scalar buying correct modifier order
anywhere we stack descriptors.~~ **Struck: falsified by census.** Four read
instructions binary-wide in two functions, one of them an export with no consumer at
all; item and artifact naming runs through the same generator and never touches it.
The rule stays **private to the name generator**, guarded by a source scan, and a use
elsewhere is an original proposal needing its own argument rather than an adoption.
Worth keeping beside the other instances: a well-formed, correctly-serialised,
externally-exported field with zero readers, in the one place that looks most like
proof of use.

**§S10.12 — Rarity decides verification, and a rate presumes a denominator.**
Per descriptive name: an adjective slot fills ~50% of the time, a second adjective
~0.5%, the two values tie ~44% — so the swap visibly changes an output in **~0.14%**
of them, well under once per founding. This cannot be verified by generating worlds
and looking: ten worlds would show nothing unusual, and a working rule is
indistinguishable there from one that never runs. The mechanic closes on forced
seeded tests (§S10.16).

The estimate is also arithmetically correct and was, for a while, actively harmful.
Every figure in it presumes descriptive names are being composed; until beasts were
wired the only production caller was class A, the adjective slots were unreachable,
and the true rate was zero. The rarity was read as an explanation for seeing nothing,
when it should have prompted the check. **Any frequency estimate in this project
names its denominator and says what makes it nonzero.**

**§S10.13 — An empty adjective pool fails at load. DIVERGENCE.**
The reference implementation's picker falls back to a random concept and a *random
part of speech*, logs an error and continues — a name that is structurally valid and
semantically garbage, with the ordering key then reading whatever those ids happen to
carry. The failure surfaces as slightly-wrong output rather than as a failure.

It ships one canonical data set where the condition looks unreachable; we ship an
extensible datapack registry a third party can cull a pool empty in. The generating
condition is absent there and present here. The route that actually reaches it is
narrower and worse than culling: a pack declaring an adjective **form** without
declaring the adjective **slot** leaves the pool empty, and §S10.4's widening then
fills the slot with nouns. Both halves are required of the same concept, and one
guard covers both routes.

Requiring the ordering key (§S10.11) is **not** a divergence: there is no behaviour
to adopt, only an uninitialised field, a parser truncating to a low byte, and heap
garbage where the token is omitted. Specifying a mechanic where none exists is not
departing from one.

**§S10.14 — The shape is one weighted draw; each rate is stated once.**
The reference implementation nests three selections; one weighted draw has the
identical distribution, and the nesting is an artifact of how the branches were
written. **One thing survives the collapse:** the arm carrying both shapes draws a
*fresh coin* for the of-phrase's word table, which is a real effect on output and
stays its own draw.

The rates are stated once in code rather than authored per name type. The objection
is to sixteen replicated immediates, not to their being in code — a datapack row is
settable per name type, and the rates are keyed on nothing, so a row would author a
distinction the generator does not make. *Revisit if confirmation shows the rates
differ by name type;* then the distinction is real and the row becomes correct.

**§S10.15 — ~~The first name is stored as a word id. Shipped.~~ Struck: not built.**
No first-name concept exists in source or lexicon data. A person's whole name is the
two compound halves, rendered joined — *Ironoath*, and no *Urist*. Entry 5's
translation described the slot; only the compounds were built, so the divergence
recorded as made had not been made, because there is nothing yet to diverge from.

The argument still holds and travels with the given name to whichever entry takes it:
the reference implementation draws the pool into a temp and bakes the native string,
destroying translatability permanently (§S10.1); we can express the id; no mechanic
is lost. The reflective scan refusing text in any slot already exists and will catch
a baked given name if one lands. It is filed rather than folded in because it changes
what **every person in the game is called**, which is a visible product decision and
must not arrive as a rider on an entry about adjective ordering.

*Recorded struck rather than deleted*, because a divergence register that quietly
loses rows is worse than one carrying a wrong row visibly.

**§S10.16 — What holds this.** Not observation; §S10.12 is why.

1. A seeded test forcing both adjective draws, asserting the outer slot holds the
   higher value. Mutation-checked: revert the swap, confirm it fails.
2. A data test over the shipped lexicon asserting the pairing invariant in both
   directions, and that a named pair orders correctly end to end.
3. A render test for the full-form glue: the article appears exactly once with both
   adjectives present, the hyphen only between slots 4 and 5, and the native form
   fuses slots 2–5 with no separator.
4. A load-failure test in both directions for §S10.11's pairing, asserting the
   concept's name is in the message.
5. A test that the reorder changes **nothing but order** — same concepts, same
   count, same everything else. The defect available here is a reorder that drops or
   duplicates a part, not one that splits a pair; §S10.6 makes the latter
   unrepresentable.
6. A source scan that no ordering read exists outside the name generator (§S10.11),
   **written before the field it fences** — a scan naming a package that does not yet
   exist means the package lands already unreachable, rather than someone wiring in a
   second reader later for good reasons.
7. A test that the adjective's table is computed from the noun's coin rather than
   rolled (§S10.8). Output-level assertions cannot see this until cultures land.

**§S10.17 — Held, and not confirmed.**

- **The shape rates are inferred.** They were measured on one name type that later
  turned out to be a separate false-identity mechanism, quarantined throughout. The
  immediate census makes it very likely the gates are identical across branches, but
  *"the rates are uniform everywhere"* is an inference and is not to be stated as a
  conclusion. One confirmation on a class-C type closes it; until then §S10.12's
  figures carry the caveat and the constants stay somewhere cheap to change.
- **Civilizations have no live consumer.** None is created outside a test, so class
  C's flagship object cannot exercise any of this. Regions and beasts can.
- **Written works take their own path.** Whether a work title is a name tuple under
  §S10.7 or stays a separate mechanism lands with subject resolution, which has never
  run in production.
- **The epithet path has a residual.** Two callers were not identified, and the
  generator is not *intrinsically* creation-only even though every traced path uses it
  that way.

---

## §S11 — Generated content enters the authored door

**§S11.1 — Generate resources, not objects.**
Procedural content is emitted as datapack-shaped resources and handed to the
ordinary loader. It is never constructed at runtime through a parallel path.

The cost is serialising text that is immediately parsed. The benefits are one
parser, one format, one validation path, content indistinguishable downstream, and
modders able to inspect, override or hand-author anything the generator produces.

**§S11.2 — Generated languages are minted once per world, before history.**
One language per generator *key*, not per entity. Every entity wanting a divine
tongue references the same one by name.

**§S11.3 — Shared languages are deliberate scarcity.**
Giving every pantheon its own cipher produces a hundred unrelated tongues nobody
can learn to recognise. One shared language means divine names have a consistent,
learnable register, and the player eventually *hears* that a name is divine before
being told. Sharing is what makes the flavour legible.

**§S11.4 — Exactly one downstream distinction.**
A generated flag, set from a token in the emitted resource, excludes generated
languages from random-language picks. Nowhere else branches on origin.

---

## §S12 — Truth and belief

**§S12.1 — A shared primitive.**
Claims about the world are recorded separately from the world. A claim carries its
subject, its asserted value, the year of the state of the world it describes, and
who holds it. It may be correct, stale, secondhand or false.

```java
record Claim<T>(ClaimSubject subject, T asserted, int asOf, HolderId holder) {}
```

`asOf` dates the believed event, **not** the moment the holder heard of it. When a
holder acquired a claim is a gate — it decides whether the claim is usable yet —
and is discarded once passed. Storing it would make the delay part of the belief,
so two holders told the same news a decade apart would hold different-looking
beliefs about the same moment (D3).

**§S12.1b — Prior and deltas.**
A subject may carry a claim held by nobody in particular: the global prior, what
everyone has heard. Every other holder's claims are deltas over it, composed at ask
time — freshest wins, the holder taking ties — and **the composed answer is never
stored**. A delta older than the prior is shadowed by it, so no knower can be
staler than common knowledge without anyone being visited to make that true.

A **retraction** is the withdrawal a holder needs to get out from under the prior:
dated like a claim, carrying no value, blanking one aspect or a whole subject. A
withdrawal fresher than the prior composes to nothing at all, which is a different
state from never having diverged.

**§S12.2 — Both are recorded; neither is labelled.**
An NPC's account and a book's account may be right or wrong. The mod does not mark
which. Adjudication is the player's, and it is the mechanic — not a UI problem to
be solved by a truth indicator.

**§S12.3 — It is built once.**
Rumoured object locations, mistaken identity in plots, stale maps, secondhand
history and deliberate forgery are all the same structure. Systems consume the
primitive; they do not each implement a truth/belief pair.

**§S12.4 — Information physics follows from it.**
Because belief updates only through something physically carrying it, a message
that never arrives means a belief that never updates — permanently, with no
eventual-consistency fallback. That absence is the design, not a gap in it.

---

## §S13 — Open items

Carried forward. None block implementation of the above.

1. **What counts as dirty.** Does a caught-up annual pass dirty a region? Does an
   NPC dying in it? No reference implementation exists; this will be hit on
   contact with the first eviction bug.
2. **Region size calibration.** 512 is unmeasured. Instrument bytes-per-region
   before tuning.
3. **Notability filter contents.** Which traces qualify a catch-up figure for
   commit — survived to present, made an artifact, authored a work, founded a
   site, killed a beast, held office, has living descendants. Tuning, deferred
   until something runs.
4. **What global state a catching-up region reads.** If it reads only the
   immutable Skeleton, exploration order cannot affect outcomes. Confirm the
   Skeleton is genuinely sufficient.
5. **Claim decay.** Whether a claim's age affects how it is presented, or whether
   staleness is left entirely to the player to infer from the year.