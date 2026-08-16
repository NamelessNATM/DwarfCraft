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
personality and the initial ethic overrides: derive, then let events overwrite.

### 2.1 This amended §A7.1 — landed as §A7.2

§A7.1 keeps its text verbatim and is marked amended rather than rewritten. What
follows is the argument the amendment carries.

§A7.1 does not object to *storing* a lifespan. It objects to one existing at all:
death is decided during the universal pass from the figure's state that year, and
a pre-rolled span would be "a ceiling that real causes override, two mechanisms
doing one job." Derivation from identity and seed does not clear that — a pure
function fixed at mint is a pre-rolled span computed lazily. The objection has to
be answered, not sidestepped.

**They are not two mechanisms doing one job. They are two mechanisms doing two
jobs.** One answers *when would age alone kill this figure*. The other answers
*did something kill them first*. A figure speared at 34 does not have their
derived year of 91 overridden — the question is simply never asked again, because
nothing asks it of the dead. There is no ceiling and no reconciliation, because
nothing ever recorded 91 as a prediction about that figure. DF runs exactly this
pair and it is not a conflict there either.

**And the collision §A7.1 predicts has already had somewhere to happen.** Two
mechanisms are running in this tree side by side: the actor step records a
slaying when a hero puts down a beast, and the sweep records a natural death.
Both land on the same recording path, which branches on whether a death year is
already present and never on what set it. There is no overwrite in either
direction and nothing to reconcile. §A7.1 predicted a ceiling and an override;
what the code has is two causes and one field, and it has been that way for a
while without anyone noticing a problem, because there is not one.

*An earlier draft of this section claimed nothing in this tree kills by war,
murder or beasts. That was false — beasts are figures and heroes kill them — and
the correction is the stronger argument, since a prediction of collision answered
by evidence of no collision beats one answered by the collision being
hypothetical.*

**Under the standing rule this settles it.** §A7.1 is a divergence from DF whose
argument is a design preference rather than an untranslatability claim — the DF
mechanic translates perfectly, it was simply judged worse. A shipped decision is
not grounds for divergence; a divergence without an untranslatability argument is
provisional and gets re-opened. This is that re-opening.

**What the amendment must say**, on the record and in the manner §A6.4 already
uses: that a derived death year is permitted; that a real cause landing first
wins unconditionally and immediately, with no write-back and no correction; and
that the derived year is consulted only for a figure still alive.

**The guard gets rewritten, not stepped around.** `nothingRollsALifespan` exists
because the word is the concept, and shipping the concept under another name
would leave the test green over exactly what it was built to catch. It is
replaced by guards with teeth: nothing persists a death year, and nothing outside
the natural-death check reads one. That second guard is the one that matters —
it is what keeps a derived year from leaking into prose, planning or anything a
player can see.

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
match. It draws two candidates **from that site's own pools**, checks neither
already holds a spouse link, runs the eligibility gate, and — if it passes —
schedules the marriage for a date up to a year out.

**Finalisation.** On that date both candidates are re-validated from scratch:
still alive, still unmarried, still eligible. Only then is the link created.

The re-validation is not a safety check bolted onto a scheduler. It *is* the
design. A year is long enough for either party to die, move, or marry someone
else, and DF chose to let that happen rather than to reserve the pairing.

**A pending match reserves nobody.** The pool is not filtered on who is already
promised, so two proposals may name the same person in one year and one of them
loses at re-validation. That is the case this shape exists for; filtering would
hide it.

**Translation note.** The annual pass has one tick per year, so a date within the
year has no clock to land on. The pending marriage is held in a scheduled store
and drained by the next pass, which preserves the gap and the re-validation while
losing the day-level granularity. The gap is what matters; the day is not.

### 3.1a Both candidates come from one site — correction

An earlier reading had one local candidate and one drawn from a world-wide pool.
That was wrong. The candidate pools are **fields of a site's own populace** — six
of them, bucketed by the figure's sex and by which sexes they would marry — so
the combined pool the second draw reads is the union of *that site's* buckets
matching the orientation needed. Marriages are local, and the pre-bucketing is
why the scheduler needs to know nothing about orientation.

**This collides with something.** §4.2 gates births on the couple being at the
same site, and nothing in this project moves a married figure to their spouse. A
world pool across 614 sites would have made nearly every marriage cross-site and
every one of them barren — a world with thousands of marriages and no children,
where the search would have started at the birth sweep, which would have been
working correctly the whole time.

### 3.2 The eligibility gate

Read at instruction level, complete function. Eight checks in execution order,
any failure rejecting. Entry 51 had three of them wrong; the corrections are
below.

Shipped, because the inputs exist:

- **Orientation × sex, cross-checked both ways.** Each figure's sex selects a
  mask tested against the other's orientation flags, then the mirror test. A sex
  value that is neither of the two recognised values falls through to reject.
  **Only the marry bits ever open a marriage** — the romance bits do not. The
  romance-inclusive branch exists, is reachable only through a wrapper with zero
  callers anywhere in the binary, and is dead. Orientation is **derived** from
  figure identity and seed against a per-race distribution, never stored.
- **Same race.**
- **Neither figure is a child.** *Correction: Entry 51 read this as two excluded
  castes. It is not caste — it is profession, rejecting the child and baby
  professions.* We have no caste and do not need one; what this needs is an
  adulthood threshold on race data, which the lifespan range is already adding.
- **Neither is a parent, child or sibling of the other.** *Entry 51 missed this
  entirely.* The gate reads the first mother and father link off each figure and
  rejects on a shared mother, a shared father, or either being the other's
  parent. **Grandparents, aunts, nieces and cousins are not checked** — the ban
  is one generation deep and full or half siblings, nothing wider. It reads
  exactly the links §5.2 creates, so it is a no-op until births run and becomes
  real the moment they do.
- **Age gap within tolerance.** Settled: `tolerance = max(10, younger figure's
  age / 2)`, and the pair is rejected unless the difference in birth years is
  strictly inside plus or minus that. The earlier reading of a halved birth year
  was a misread — the expression is an age. Young figures need close matching; a
  sixty-year-old gets thirty years of room.

Recorded against their entries, not built, because nothing writes their inputs:

- **Ghosts.** A flag check on a system that does not exist here.
- **Captives.** Two link types across two link spaces — no crime system.
- **Slavery.** *Correction: Entry 51 read this as a deity-sphere match. It is
  nothing of the kind.* Neither figure a slave accepts immediately; exactly one
  being a slave rejects; both being slaves requires them to be settlers at the
  same site. No slavery system exists here, so the check is absent rather than
  declared inert.

**The gate compares no location at all** for non-slaves — no site, no region, no
entity. Co-location is an artifact of the scheduler drawing one candidate from a
site pool and the other from a world-wide pool, which means **marriages are
cross-site by design** and are how a bloodline leaves the place it started.

### 3.3 Family heads are recorded, not built

Finalisation does one thing beyond creating the link: it merges a lineage-head
field between the couple, so a married pair is recorded under one family. The
winner is decided by a prestige score built from link strength, office precedence
and a hero-reputation term, falling to a coin flip on an exact tie.

This is worth knowing and not worth building. Every input to the score — offices,
precedence, reputation — is absent here, which would leave a coin flip wearing a
scoring function's clothes, and nothing in this project reads a lineage head.

**One thing it does settle.** The lineage-head field and the cultural-identity
field are two different fields at two different offsets. §5's culture chain reads
the second and is unaffected by any of this — which was worth confirming, because
one field doing both jobs would have made a marriage silently rewrite a child's
culture.

### 3.4 Widowhood

Entry 49's family-tree work is out of scope, but a death that leaves the spouse
link intact removes the survivor from the singles pool permanently, and after two
centuries the pool is nothing but widows. The minimum: on death the link becomes
a deceased-spouse link, and the survivor is eligible again. No grudges, no
network effects, no extended family — those are Entry 49's.

### 3.5 Explicitly not built

The lover relationship. A binary read found no path at all connecting the lover
system to the marriage queue — the scheduler's candidate pools are filled and
drained independently, and the finaliser never looks at lover state. It is not a
fast track and not a precondition; it is a separate system that happens to be
about the same subject. Building half of it to decorate this one is exactly what
the scope rule forbids.

---

## 4. Births are swept, not polled

**Nothing walks the figure ledger looking for fertile couples.** A per-site sweep
converts a site-level quota into a small number of scheduled events, and the
per-couple work happens only when a scheduled event fires. Cost is bounded by the
quota rather than by population.

**A correction that changes this section.** Entry 18's five-condition guard —
same site, race, opposite sex, spouse link, ready-to-breed flag — was read off a
figure-stepping birth routine. That routine has exactly one caller, and it
iterates the beast work-list. **It is the beast reproduction path.** The
civilized population grows through the sweep below, which has a different shape
and a different set of checks. Building the five-condition guard would have given
us monsters breeding correctly and nobody else.

### 4.1 The quota is a target, not a rate

Per site: a wanted count derived from the site's infrastructure level, capped,
then reduced by the number of tracked residents the site already has. Floored at
zero.

Two things fall out of that. Birth pressure is a function of how developed a
place is, so a hamlet produces a trickle and a city produces a stream without
either being tuned. And it is self-limiting — as tracked residents accumulate the
wanted count falls to zero on its own, with no cap to pick and no cooldown to
tune.

**This maps unusually well.** A site's capacity here is its workstation count,
which §7.2 called a Minecraft number standing in for a population model. It is
the same *kind* of number DF uses: workstations are infrastructure. The
translation is direct rather than invented.

### 4.2 Enrolment, and what is checked where

The sweep rebuilds each site's candidate pool from scratch every pass — no
persistent pool, nothing to keep in sync. A resident enrols if:

- they are alive;
- they hold a spouse link, and the spouse resolves;
- the spouse is alive, and **she is female and he is male**;
- both are at the same site.

*That third condition is a correction.* The literal reading — the spouse is male —
has a hole that only one kind of couple falls through: two men each pass it, since
each is the other's male spouse, and one of them would enrol as a mother. Asking
one fact of both ends closes it. Whether DF closes the same hole somewhere unread
or simply has it is unsettled and cheap to check; either way this is what ships.

Note what it still does *not* do. There is no race check, because the marriage
gate already made one. There is no orientation check and no opposite-sex rule —
nothing reads an orientation and nothing branches on a same-sex couple; a pair
that cannot supply a mother and a father simply does not enrol. And
**co-location is checked here** rather than in any gate, which is why §3.2 found
the marriage gate comparing no location at all.

Then the sweep draws uniformly from the pool until the quota is met, and books
each draw.

### 4.3 Three hops, each re-validated

Booked → conceived → born. Every hop re-runs the eligibility test rather than
trusting the booking, which is what makes the deferral safe.

At conception, the father's genes are snapshotted onto the mother and the birth
is booked. That snapshot is why a father can die, travel or be paged out between
conception and birth without the birth failing — the mixer runs against stored
genes rather than a live parent.

*Scope note.* Donated genetics was filed as an Entry 18 refinement and excluded.
It comes in, because it is not a refinement of this path — it is a load-bearing
part of it. The excluded thing was a different birth routine entirely.

**Translation.** DF spreads this across a ring of day slots, and an annual pass
has no days to land on. The hops survive at year granularity: the sweep books a
conception for the coming year, and the next year's pass drains it into a birth.
That preserves the re-validation, gives gestation a real duration, and gives the
gene snapshot something to do. It is the same pending-store shape §3.1 already
uses for marriage.

**And the queue is world state, not figure state** — which matters here more than
it does in DF. Regions are evictable. A couple can be evicted between conception
and birth and the birth still fires, because the booking never lived on them.

---

## 5. What a birth actually does

**What a birth copies is three questions with three answers, not one block.** DF
moves race, civilisation id and population id together because it has all three.
Here:

- **Race** is a field, and is copied.
- **Population id** is real but spelled differently: a pool is keyed by site and
  race, so the mother's home site plus the race *is* what names it, and the child
  is placed at its mother's site.
- **Civilisation id does not exist.** Nothing maps a person or a site to a
  civilisation — civilizations are dated spans in world history that nobody is a
  member of. Adding a field so the copy could happen would be the caste decision
  again: a new field nothing reads, so the sentence could be implemented literally.

*Caste is not copied either, because there is none.*

**Cultural identity has nothing to read at either end.** Cultures are keyed by
civilisation and no figure names one, so there is no maternal culture to prefer
and no paternal one to fall back to. The chain is documented at the birth rather
than written, because a chain over three absences is two dead branches guarding a
link that must not fire.

The design still stands and is worth keeping stated: mother's, then father's, and
if neither has one the mother adopts her own figure id and the child copies that
— a lineage without a culture becoming one, rooted on the earliest mother. **The
last link stays unwired even once the first two have inputs.** In DF cultures
exist before anyone is born, so self-seeding is the rare case; here it would fire
for every founding mother and give a world one culture per lineage, which is not
a bootstrap but a world where culture means nothing because everybody has their
own.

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
- **No parents.** Roll uniformly inside the trait's declared range. **The race
  registry is the gene pool.** DF rolls against a civilisation's abstract
  population and falls back to an unbounded roll when there is none — here the
  statistical population is empty world-wide and permanently so (§7), which would
  make the unbounded fallback the only live path and give every quota-minted
  figure a random appearance rather than a plausibly racial one. Since D1 already
  declares each trait's range per race, that declaration *is* the distribution,
  and the poolless case never arises.

The same loop serves body-shape traits and colour traits — one system, two
applications.

### 6.0a The two models are not a preference, they are a distinction

A gene is a single bounded number, and for a colour that number is an index into
the race's palette rather than a colour itself. That makes the choice of mixing
model a statement about what the trait *is*.

**Blend requires an ordered scale.** Averaging beard length, or a palette running
light to dark, gives a meaningful middle. Averaging an index into an arbitrary
set — red at 10, blue at 200 — gives whatever happens to sit at 105, which is
nonsense wearing the shape of heredity.

**Allele is the model for categorical traits.** Taking one parent's value whole
is exactly right where there is no middle to find, and it is why the model exists
rather than being a curiosity DF ships unused.

So a palette that blends must be a gradient, and a palette that is a set of
unrelated colours must declare allele mixing. This is a constraint on the *data*,
which no code can check, and it belongs in the documentation of any shipped
palette.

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

Sites are founded full — capacity is the workstation count, twenty, and exactly
that many people are credited in. Until beasts were moved to the wilds, the quota
top-up drained every one of them: **614 of 614 sites exhausted, zero left, and
1,060 civilized figures in a 300-year world.** Beasts were being made out of
townspeople.

**With beasts drawn from the wilds instead, both tiers are populated for the
first time.** No site exhausts, the median site keeps 13 of its 20, and the
civilized population rises 4.4× to 4,620. The statistical layer is a real layer
now rather than a spent budget, which means the no-parent gene roll has a
population behind it, an exhausted site is an edge case rather than the steady
state, and anything reading occupancy gets a number that means something.

### 7.1 What a birth does

**A birth mints a figure and does not touch the pool.** A birth is a new person,
not a promotion — the pool is the anonymous residents a name can be drawn *from*,
and a child was never one of them. This is what DF does: births produce
historical figures, and the abstract population is a separate ledger they never
feed.

The structural test asserting two named minting doors asserts three, and still
fails on a fourth.

This makes births the first producer of ordinary people in the project. Everyone
alive today is an actor a quota recruited to fill a floor; a child born to two of
them is the first person in the world who exists for no reason except that they
were born.

### 7.2 What is still unsolved, and is not in scope

A site holds twenty people because a village has twenty workstations, and nothing
ever credits that number back. The beast fix stopped the drain; it did not add a
source. So a settlement's anonymous population can still only fall, and capacity
is still a Minecraft number standing in for a population model.

Births do not fix this and should not be asked to — they add named figures, not
anonymous residents. What a settlement's population means, and whether it can
grow, is a substrate question with its own entry work behind it.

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

**Decided: villagers are replaced, and vanilla breeding is removed rather than
repurposed.** Feeding two of anything will not produce a child. Births come from
the annual sweep and from nothing else, so §4's pipeline is the only path into
the world.

### 9.1 What this reverses

An earlier version of this section kept `VillagerEntity` as the carrier — race as
mod data keyed to the vanilla object, with a renderer swap — on the grounds that
trading, workstations and points of interest keep working because nothing
replaces them. That reasoning was sound and the decision is overridden anyway,
because the races have to fight, mine and build, and a villager does none of
those.

**The bill stands even though the decision changed**, and it should be paid
deliberately rather than discovered. A surveyed race mod registered its own
entities alongside the villager and had to rebuild trading from scratch: no
profession levelling, no trade-lock or restock cycle, no price drift, no Hero of
the Village discount, infinite stock. Job sites went the same way — jobs picked
from a menu rather than claimed from a workstation, so no lectern-to-librarian
pathfinding and no job loss when a block breaks.

Each of those is a separate decision: rebuild it, or drop it and say so. The
failure mode is not choosing, and finding out which ones were dropped by playing.

### 9.2 What survives from the villager work

The race table is keyed by entity uuid, not by villager, so it carries over to
whatever entity the races become. Its lifecycle hooks mostly do too — a race is
still forgotten when its entity dies. The zombification carry is the part that
does not: a custom race does not zombify unless something is written to make it,
so that half becomes moot rather than wrong.

### 9.3 Births need no entity at all

Worth stating because it is easy to lose: the birth pipeline is complete and
measured, and none of it touches an entity. A world founds, marries, conceives
and bears children with nothing rendered anywhere. What the entity work adds is
somewhere for those people to stand.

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
| Birth attempt driver | **Closed.** A per-site sweep, not a figure walk. The figure-stepping path is beast-only. §4 |
| Do civilized births run during DF's worldgen | The site sweep is called from a worldgen batch; the conception and birth drains have no call site in any stage body. The negative is solid, the positive is not — and it sits awkwardly against the finding that worldgen's only figure source is birth. Does not block anything here; recorded because it may mean the earlier claim needs narrowing |