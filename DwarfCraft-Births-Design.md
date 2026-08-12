# DwarfCraft — Births, Marriage and Lineage

Design document. Covers Entry 3, Entry 3b, and the marriage and death halves of
Entry 51.

**Section number unassigned.** This belongs under the substrate rather than as a
player-facing system — a player never opens a births screen. `§S3.2` already
names the minting doors and this work adds one, so the numbering wants deciding
against `DwarfCraft-Systems.md`. A citation sweep follows the implementing work,
not this document.

---

## 1. What this is for

Nothing puts people into the world. A site's founding headcount is its ceiling
forever, and the measured figure supply is 0.067 per site-year against a modelled
band of 0.5–19.2 — an order below the floor of a band that was itself modelling a
world with births in it.

This is that missing half. The scope is deliberately the entry and not the
subject: birth as DF performs it, the couples it requires, and the lifespan it
needs to be laid out against.

**Scope rule.** An entry is implemented at the depth it reaches. Later entries
refine and propagate; pulling their content forward commits to design that hasn't
been read yet. Two entries are admitted beyond Entry 3 because Entry 3 does not
stand up alone: 3b supplies the subject the gene mixer operates on, and 51's
marriage half supplies the couples the birth guard tests. One condition is
admitted from Entry 18 — see §4.

---

## 2. Death is a deadline

**This reworks shipped code.** 0.4.0's universal pass rolls death during the
annual sweep. DF does not roll at all: a value is drawn from the species age
range when the figure comes into existence and kept as that figure's death year,
and the sweep only asks whether that year has arrived.

These are different systems rather than different tunings. A rising annual
probability cannot answer *when will this person die*, and births make that
question load-bearing — whether a child is born before its father dies, whether
an heir reaches adulthood, whether a lineage has three generations or one, all
require the answer in advance. Under the standing rule, a shipped decision is not
grounds for divergence.

**The death year is derived, never stored.** From figure identity and world seed,
uniform within the race's declared minimum and maximum age. This matches
personality and the initial ethic overrides: derive, then let events overwrite. A
violent death writes the real year on top; the derived value is unreachable
afterwards.

**Consequences carried from Entry 51 and adopted:**

- Attributes and personality do not decline with age. An old figure is exactly as
  capable as a young one, only visibly older. Nothing needs building for this —
  it is a decision not to build the decay everyone expects.
- Beast-tier creatures never die of old age. They are routed out of the aging
  branch entirely rather than given a long lifespan.
- Downstream processing is cause-agnostic. Succession, widowhood and any future
  ghost eligibility branch on the death year being set, never on how.

**Not adopted:** the curse bypass, which has no substrate here. Recorded rather
than declared inert.

**Aging itself stays out.** In DF it is appearance-only — body size across life
stages, wrinkling that starts at exactly 60, hair that never stops growing. It
belongs with the appearance work the genes feed, not here.

**Not queryable.** The death year is engine-internal. Exposing it — to a
command, a book, a conversation — would make the world an oracle, which §2.6 of
the literature work spent an entire system avoiding.

---

## 3. Marriage

Entry 51's first half, adopted. Only the parts with something to read.

### 3.1 Two phases, and the gap between them is the point

**Proposal.** Each site takes roughly a one-in-three chance per year to attempt a
match. It draws one local candidate and one from a world-wide singles pool,
checks neither already holds a spouse link, runs the eligibility gate, and — if
it passes — schedules the marriage for a date up to a year out.

**Finalisation.** On that date both candidates are re-validated from scratch:
still alive, still unmarried, still eligible. Only then is the link created.

The re-validation is not a safety check bolted onto a scheduler. It *is* the
design. A year is long enough for either party to die, move, or marry someone
else, and DF chose to let that happen rather than to reserve the pairing.

**Translation note.** The annual pass has one tick per year, so a date within the
year has no clock to land on. The pending marriage is held in a scheduled store
and drained by the next pass, which preserves the gap and the re-validation while
losing the day-level granularity. The gap is what matters; the day is not.

### 3.2 The eligibility gate

Shipped, because the inputs exist:

- **Same race.** Exact match.
- **Neither holds a spouse link.**
- **Orientation compatible.** Read from flags rather than a hardcoded
  opposite-sex rule — same-sex and opposite-sex pairing both arise from
  individual orientation. Orientation is **derived** from figure identity and
  seed against a per-race distribution, never stored, on the same footing as
  personality.
- **Age gap within tolerance**, where the tolerance widens with age rather than
  being a flat cutoff. Young figures need close matching; old ones get a lot of
  room.

Recorded against their entries, not built, because nothing writes their inputs:
caste exclusions, prisoner and imprisoner links (no crime system), deity sphere
matching (no religion). A gate condition reading a field nothing writes is the
same defect as a field nothing reads.

**One formula needs confirming.** The age-gap tolerance was read as the minimum
across both candidates of `(currentYear − theirAge) / 2`, floored at 10 years.
That expression is a birth year rather than an age, and halving a birth year is
not a tolerance. Either the read is off by a step or the formula is stranger than
it looks. This is a small binary question and it should be settled before the
gate ships, not approximated.

### 3.3 Widowhood

Entry 49's family-tree work is out of scope, but a death that leaves the spouse
link intact removes the survivor from the singles pool permanently, and after two
centuries the pool is nothing but widows. The minimum: on death the link becomes
a deceased-spouse link, and the survivor is eligible again. No grudges, no
network effects, no extended family — those are Entry 49's.

### 3.4 Explicitly not built

The lover relationship. In DF it is fully independent of marriage — being lovers
neither fast-tracks a match nor is required for one. Building half of an
independent system to decorate this one is exactly what the scope rule forbids.

---

## 4. The birth guard

**Five conditions, adopted whole from Entry 18.** Both figures must share the
same site, be the same race, be opposite sexes, hold a real spouse link with each
other, and neither may be on a breeding cooldown.

The spouse condition is Entry 18's rather than Entry 3's, and it is admitted
because the alternative is incoherent: marriage is in scope *because* births need
couples, so a guard that does not read the spouse link would make the entire
marriage system decorative. The cooldown comes with it — it is the other half of
the same guard, and without it a couple produces a child every year of their
adult life, which converts a figure famine into a figure flood in one version.

Nothing else from Entry 18 is admitted.

---

## 5. What a birth actually does

**Copied from a parent:** race, civilisation id, population id. In DF these move
as one block from whichever parent the simulation is currently stepping; that
detail is Entry 18's and is out — copy from the mother.

*Caste is not copied, because there is none.* A tree walk found races as a
datapack registry and no caste anywhere. Copying a field nothing declares is not
a simplification, it is a new field nothing reads.

**Cultural identity:** the mother's; the father's if she has none; and if neither
has one, the mother adopts her own figure id as her culture and the child copies
that. A lineage without a culture becomes one, rooted on the earliest mother.

**The self-seeding fallback needs a gate here, and does not in DF.** DF's worlds
have cultures before anyone is born, so the fallback is the rare case. Both
shipped scopes here return no cultures at all, so adopting it verbatim fires it
for *every* founding mother and the world ends up with one culture per lineage —
which is not a bootstrap, it is a world where culture means nothing because
everyone has their own. Until cultures have a producer, the fallback stays
unwired and a child with no parental culture simply has none. The chain ships;
its last link waits.

**Mixed:** appearance and colour genes, from both parents. §6.

**Not transferred at all:** personality, skills, attributes. Personality already
derives from figure identity here, so a child gets its own without any work. No
skill profile is allocated — DF's newborn leaves birth with a null slot, filled
lazily on first grant. Neither of these is an omission to be corrected later.

**Newborn is a full figure immediately.** Never abstract-then-promoted. There is
no intermediate state and nothing to promote from.

### 5.1 Heritability is appearance only, and that is the design

Inheritable capability is a known trap. The moment a stat passes down, the game
acquires dynasty min-maxing and *breed the best soldiers* as a dominant strategy
that has nothing to do with the fiction. DF avoids it completely.

Appearance is exactly the right thing to make heritable: visible, makes lineage
legible at a glance, confers no advantage.

**And family resemblance comes free anyway.** Siblings draw personality from the
same race distribution their parents drew from, so they cluster without any
shared-draw mechanism. *The Stonebeards are a stubborn lot* becomes an emergent
statistical impression rather than a coded rule — and it degrades gracefully,
because occasionally a Stonebeard isn't.

### 5.2 Birth is not an event

There is no birth event type. Parentage lives entirely in a two-way parent/child
link, and prose is rendered from the link type at read time — *gave birth to*,
*sired*, *was born to*. Store the relationship, render the sentence.

This is the same shape the literature work already uses, and the same one Entry
1h found across the engine: events are the collectable tier, relationships are
the durable one.

---

## 6. Genes

One mixer, three entry conditions.

- **Two parents.** Per trait, either a byte blend of both parents' values, or an
  allele-pair pick where the trait is stored as adjacent values and a roll
  selects which is inherited. Blend is the default and the only model any shipped
  content should need; the allele models exist and go unused, as they do in DF.
- **No parents, gene pool available.** Roll uniformly inside that trait's
  declared minimum and maximum for the civilisation.
- **No parents, no pool.** Fully unbounded roll.

The same loop serves body-shape traits and colour traits — one system, two
applications.

### 6.1 What a trait is, and what ships

Traits are declared by race data, not by code.

**Colour traits ship on the overlay path.** A surveyed race mod turns out to run
two separate texture systems: race skins are finished full-colour images with no
tinting anywhere in the render path, while every body-part overlay — hair, beard,
ears, horns, tails, eyes — is fully greyscale and receives a runtime colour. That
second system is exactly the mask-and-palette shape a gene needs, and it happens
to cover the traits that read as inherited anyway. Hair and beard colour are the
classic visible family resemblance, and beard colour is not a small thing in a
mod about dwarves.

*One caution.* In the surveyed implementation the part colour is blended half and
half with a global display tint before it reaches the pixel. That halves the
expressed range, so two children with genuinely different genes render nearly
alike — the mechanism would appear to work while producing no visible variation.
The gene's colour must reach the part directly.

**Skin tone does not ship**, because race skins are authored per variant. Four
colours of one race means four complete images with identical geometry, and a
gene cannot index a set of hand-drawn files in any way that survives a fifth one
being added. Skin tone needs masked art that does not currently exist anywhere.

### 6.2 The overlay component, and where a gene plugs into it

The surveyed mod's part system is separable, and a survey confirmed it: the part
container is around two hundred lines with no reference to roles, quests, dialogue
or factions, serialised under its own tag, and defaulting to a fully-configured
NPC that does nothing. It is a component that happened to be living inside a
toolkit.

Its only couplings are a tint getter on the mod's own entity, a visibility check,
and an availability field that exists to hide an NPC until a quest is done —
which is a field to drop rather than a system to untangle.

**That tint getter is exactly the seam.** It is the single point where a colour
reaches a greyscale part, so it is where a gene's value arrives. The shape to
adopt: a per-part record of identifier, colour and visibility, stored under one
tag, read by a render layer that tints the part.

**Adopt the shape, write the code.** Two hundred lines of part container is
cheaper to write against a villager on this loader than to port, relicense and
unpick from another entity hierarchy — and the authoring GUI, which is the part
that is genuinely not separable, is something this project does not want. Races
are declared as data here, not built by an operator through menus.

**The art is the other way round.** Greyscale part overlays — hair, beard, ears,
horns, tails — are expensive to produce and cheap to receive. They are worth
asking for explicitly, with a licence named in writing. Hair, beard and ears
cover what this system needs; the rest is for races that do not exist yet.

**Shape traits ship the mechanism and no data.** They need model variants or a
scaling rig per race. The mixer treats them identically when the table fills.

An empty trait table is not a field nothing reads. It is a table with no rows.

---

## 7. Population accounting

Minting currently debits — mint and debit are one operation, because until now
minting meant naming someone who already existed in the crowd.

**A birth is a third door, and it does not debit.** The structural test that
asserts two named doors and fails on a third moves to three.

**Open, needs a decision — see §11.** Whether a birth also increments the
site's abstract headcount. DF's births do not; the two layers are decoupled
there, and the only confirmed mass sink on the abstract side is war casualties.
Following DF means births fix the figure supply and leave site populations
declining, which keeps that problem visible instead of accidentally half-solving
it. Diverging means inventing an accounting rule DF does not have.

---

## 8. Deeds and honours

**Deeds are counters, not objects.** Kill count, battles participated, years
employed and so on live as plain numbers on a figure's profile. There is no deed
log and nothing searches history.

**Only counters with a writer ship.** Years employed has one. The rest are
declared as the registry gains producers — a counter nothing increments is a
stored zero.

**Honours are threshold checks** against those counters, no traversal.

**Honours are recorded, not built.** A tree walk found no position, office or
title system anywhere — the only thing named `Titles` is the book-title pipeline.
Honours grant titles; nothing grants titles here, so there is nothing to attach
to. The counters ship, the thresholds do not, and this becomes an entry-scoped
item for whenever positions arrive.

**Merit protects nobody, and this is a confirmation rather than a change.** No
accomplishment grants survival in DF; only inheriting a protected title or
transforming into something ontologically different does. Culling was already
removed here, so nothing is built — but the finding retroactively supports that
removal. Counters exist to gate content: titles, honours, what a figure can be
said to have done. Not to decide who mattered.

---

## 9. Villagers

Villagers become the custom races, so vanilla's breeding gate is directly on the
path. Vanilla gates on beds, food and willingness. This system gates on marriage,
shared site and a cooldown.

### 9.1 A race is a villager, not a replacement for one

The surveyed race mod registers nine entity types alongside the villager and
leaves `VillagerEntity` untouched — and then pays for it in full. Nothing
implements the merchant interface, so trading is rebuilt from scratch as a role
holding two plain inventories matched by linear scan. What that costs, by its own
accounting: no profession levelling, no trade-lock or restock cycle, no price
drift, no Hero of the Village discount, infinite stock. Job sites go the same
way — jobs are picked from a menu rather than claimed from a workstation, so
there is no lectern-to-librarian pathfinding and no job loss when a block breaks.

That is the opposite philosophy to this one. Everything there is authored by an
operator through a GUI and persisted as NBT; nothing emerges from world state.
It is a useful thing to have read precisely because it shows the bill for
registering alongside, and the bill is every vanilla system the entity used to
participate in.

**A race is therefore mod data keyed to a vanilla villager**, with a renderer
swap — the same rule already applied to sites and to written works. The trading
hall keeps working, professions keep working, the point-of-interest system keeps
working, and none of it is reimplemented. Race lives in its own storage, keyed to
the vanilla object, exactly as everything else here does.

### 9.2 Vanilla breeding becomes a third birth trigger

Given that, the two breeding rules stop competing. Vanilla's bed-and-food gate is
not a rival birth system to be switched off — it is an *input* the simulation
does not otherwise have, and DF has no equivalent because DF has no player
feeding anyone.

So: when vanilla's gate fires, it does not spawn a baby villager. It calls the
same birth procedure the annual pass calls, producing a real figure with parents,
genes, a culture and a derived death year. The player-facing mechanic survives
unchanged — feed a trading hall, it grows — and what grows is a lineage rather
than a mob.

This is an original decision rather than an adopted one, and it carries its
untranslatability argument: the generating condition, a player deliberately
feeding a settlement, does not exist in Dwarf Fortress at all.

**Still needs a decision — see §11.** Whether the five-condition guard applies to
the vanilla trigger. Requiring a spouse link means a player feeding two unmarried
villagers gets nothing and no explanation, which is a bad silence. Waiving it
means the vanilla path can produce children the simulation's own rules forbid.

---

## 10. Invariants

Structural tests, in the established style — asserting the absence of an escape
hatch rather than the presence of a behaviour.

1. The death sweep contains no random draw. It compares years.
2. A figure's derived death year is identical when queried in any two years.
3. No event type names birth, and the narration path reaches no event package for
   parentage.
4. The birth path reads no parent personality, skills or attributes. Source scan.
5. No skill profile is allocated at birth.
6. Exactly three minting doors, named. Fails on a fourth.
7. The eligibility gate reads no field that has no writer.
8. The marriage finalisation path re-runs the full gate rather than a subset — a
   test that fails if any condition is checked at proposal and not at
   finalisation.

---

## 11. Open

| Item | Note |
|---|---|
| Do births increment site headcount | DF's do not. Following DF leaves site decline visible and unsolved; diverging invents an accounting rule DF lacks. §7 |
| Guard on the vanilla breeding trigger | Applying the five conditions means a player feeding two unmarried villagers gets silence; waiving them lets the vanilla path make children the sim forbids. §9.2 |
| Race renderer | A race is a villager with a renderer swap. Overlay layers are needed per race — hair, beard, ears — greyscale, tinted directly rather than blended. Skin tone needs masked art that does not exist. §6.1, §9.1 |
| Age-gap tolerance formula | Read as halving a birth year, which is not a tolerance. Small binary question, settle before the gate ships. §3.2 |
| Position/title system | **Closed.** None exists. Honours are recorded, not built. §8 |
| Caste | **Closed.** No caste in the tree. Not copied, not added. §5 |
| Culture self-seeding | Fallback ships unwired — both scopes return no cultures, so firing it verbatim gives one culture per lineage. §5 |
| Shape trait data | Mechanism ships, table empty, pending race models. §6.1 |
| Birth attempt driver | What walks the world and attempts a birth once a couple exists — stepping figures, or sweeping sites. Entry 18 hints at the former. Not yet read |
