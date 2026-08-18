# DwarfCraft — The Annual Cycle

Background machinery. The ordered pass that advances one simulated year.

Source: Entry 13, verified against the binary's 17-state machine
(`prepare_civs_step`, jump table at `0x20eee08`) and its nine `move_*` work-lists.
Follows DF except where marked **DIVERGENCE**.

**Placement.** Not Substrate. Depends on it — §S4 tiers, §S7 catch-up,
`lastSimulatedYear`, `SimCalendar` — and on Ethics & Values (§E3's cultural
drift). Nothing in Substrate depends on this.

---

## §A1 — One machine, two scopes

A single stage list, invoked as `runYear(scope, year)`.

| Scope | Actor source | When it runs |
|---|---|---|
| **Global** | Skeleton | continuously, regardless of player position |
| **Region** | that region's figures | eagerly at founding; then on re-entry and while resident |

The stages are the same code at both scopes. Scope affects **work-list
construction only** and stops there — a stage that steps `civ_actor` does not
know or care where the list came from.

**Founding is not a third scope.** At world creation the machine runs at global
scope *and* at every civilized region's scope, for every year of the chosen
pre-history (§S7.1). The civilized area is bounded, so this is finite: it is the
same machine invoked many times, not a separate worldgen path. This is what makes
the world-age dial mean what a player expects — pick 500 years and the whole
civilized world is 500 years old at spawn, uniformly, not just its kings.

Two separate machines were rejected: aging is aging whether the figure is a king
or a farmer, and two implementations drift until figures behave differently
depending on tier — the exact incoherence the two-tier design exists to hide.

**Global history never waits on a region.** Kings die, wars end and civilizations
fall while the player is elsewhere.

**Region history is lazy only for gaps during play.** Every civilized region is
founded at world creation, so nothing is thin because it went unvisited. What
remains lazy is the years a region owes after being evicted — tracked by
`lastSimulatedYear` and run on re-entry.

---

## §A2 — The year is a parameter, never a global. DIVERGENCE.

DF reads `cur_year` from a single global inside every stage. It can: there is one
world, fully resident, and every entity is at the same year by construction.
That is why its year-rollover stage is eleven instructions — advancing time is
`addl $1` on one address.

We have many clocks. A region catching up from year 40 runs stages at year 40
while global history is at year 300.

**No stage may read a current-year global.** The year is passed down and used.
`SimCalendar` provides world-scale time only; region catch-up supplies its own.
A `SimCalendar.year()` call inside a stage is a defect — the region would
silently see 300 — and this is enforced by a source scan over the stage package,
the same guard used for value prose.

---

## §A3 — Work-lists

**Stages do not reach into the figure ledger. They consume named lists.** This is
the architecture; the stage ordering is only an execution order over it.

Lists are a data-driven registry. Systems register as producers or consumers.
Adding a list, or a consumer for one, touches nothing that already runs.

Shipped lists, following DF's naming:

| List | Built from | Consumed by |
|---|---|---|
| `civ` | civilizations in scope | per-civ step, validation |
| `site` | sites in scope | per-site step, validation |
| `religion` | religions in scope | per-religion step |
| `beast` | beast actors | actor step |
| `civ_actor` | civilized actors | actor step |
| `plotter` | plotters | actor step |
| `scribe` | the living, minus everyone at the per-author cap (§2.4) | composition step |
| `single` | the living residents of a site in scope who hold no spouse (§3.1) | proposal, finalisation |

**Lists are rebuilt every year, not assigned at mint.** DF's night-creature
promotion moves a figure out of `hf_civ_actors` and into `hf_beast_actors` — actor
category is mutable state, and a figure changes category as their life changes.
Membership derived at rebuild time is the only correct model.

**Actor membership is backed by durable per-figure state**, not recomputed from
scratch — a figure is a plotter because something made them one. The list is the
yearly snapshot of that state within scope.

---

## §A4 — The stages

Fifteen, in five phases. DF's seventeen minus what dissolves (§A9), with the year
increment moved to the end (§A4.2), plus composition (§2.4) — which DF runs inside
its per-site step and which is separate here because its cap is per author —
marriage's two phases (§3.1), which are separate stages for the reason the phases
are two: a whole year of the cycle runs between a promise and the marriage that
honours it — and the site sweep (§4), which is separate from the per-site step
because what it steps is a pool of couples and the per-site step has a site.

**Build**
1. **Build entity lists** — `civ`, `site`, `religion` for the scope.
2. **Build actor lists and census** — `beast`, `civ_actor`, `plotter`; count
   eligible predators and hero-capable figures.
3. **Shuffle** — every list (§A5).

**Maintain**
4. **Quota top-up** — bring actor counts to their floors (§A6).

**Step**
5. **Per-civ** — *deferred* (economy, Entry 34b). Slot exists, empty.
6. **Per-site** — **live**: book copying, feeding §S9.3's copy-count-as-fame.
6b. **Composition** — **live**: a scribe writes something, content and carrier
   settled together (§2.4). Steps the `scribe` list, which is where the
   three-works-per-author cap is applied — production is bounded, not filtered.
6c. **Proposal** — **live**: each site takes roughly a one-in-three chance to
   match two of its own residents, and schedules the marriage for the coming year
   (§3.1, §3.1a). Steps the `single` list, whose membership —
   living, unmarried, resident of a site in scope — is what keeps the beasts out
   without anything checking a category.
6d. **Finalisation** — **live**: drains the matches this scope owes in its own
   year, re-validates each pair from scratch — still alive, still co-located,
   still unmarried, still past the gate — and only then writes the spouse link
   (§3.1, §10.8). Rows are **selected by scope**: it reads only the ones both of
   whose figures it can see, because §A8.4 lets no bond reach out of scope and
   catching that throw would be tolerating a violation rather than avoiding one.
   A promise is spent by the pass it was owed to whether or not it becomes a
   marriage. **After the proposal, not before**: both stages read the same
   build-phase `single` list, and the drain is the only thing in the cycle that
   writes a spouse link, so running it first would hand the proposal a pool of
   people it had just married.
6e. **Site sweep** — **live**: each site turns a quota — its capacity minus the
   people it already tracks, floored at zero (§4.1) — into booked conceptions,
   drawing uniformly and without replacement from a pool rebuilt from scratch
   every pass (§4.2). Steps the `resident` list, which holds everyone alive
   living at a site in scope: one list for both halves, because the pool is a
   subset of the headcount the quota closes against. Enrolment is a pair
   question — a spouse link that resolves, both alive, both at one settlement,
   she female and he male — so it lives beside the sweep rather than in the
   list's membership rule. **After both marriage phases**, so a marriage made
   this year can conceive this year; nothing it does can affect either phase,
   because it writes no link and a booking reserves nobody (§4.3).
7. **Per-religion** — *deferred*. Slot exists, empty.
8. **Actor step** — the expensive one. War, intrigue, relics, outcasts are all
   deferred; what is live now is relationships, deeds, and §E3's cultural drift.

**Universal**
9. **Aging and death** — every figure in scope, cheap (§A7).

**Close**
10. **Validate** — invariant checks (§A8.3).
11. **Advance the year.**

**§A4.1 — Empty slots are declared, not omitted.** A deferred stage exists in the
list and runs as a no-op. Inserting its system later changes no ordering above it.

*This used to cite §E4's reserved belief tier as the same reasoning, and that tier
has since been retired (T1.5).* The reasoning is not what failed there — the
premise was, because religion turned out to need an entity rather than a rung, so
the slot being reserved was reserving the wrong shape. A stage slot is not in that
position: the order of the annual pass is the thing being held, and it is known.
Reserve a slot when the shape is settled and only its contents are missing.

**§A4.2 — The year increments last. DIVERGENCE.** DF increments at stage 13, so
stages 14–16 are logically part of the following year while stages 1–12 belong to
the previous one. That split is an artifact and a source of off-by-one stamping.
Every stage in one pass stamps the same year.

**§A4.3 — Stages may declare a cadence.** DF gates one stage on
`cur_year % 10 == 0`. Generalised: a stage declares how often it runs, and the
machine skips it otherwise. Not everything is annual, and this is the cheapest
available lever on catch-up cost.

---

## §A5 — Shuffle

**Every work-list is shuffled every year, inside a `RandomScope`.**

A stable order is systematically biased: whoever sits early always acts first,
always gets first pick of mates, targets and opportunities. Over three hundred
years that compounds into low-ID figures quietly dominating history.

Shuffling inside a seeded scope gives determinism *and* fairness. Stable ordering
gives only the first. This supersedes any earlier suggestion of sweeping in
`FigureId` order.

---

## §A6 — Quotas

**A floor of actors is guaranteed. Population is not managed.**

DF counts actors, not people — predators and hero-capable figures — and tops them
up when short. It is ensuring the cast is never empty, which is a different
concern from how many villagers exist.

This matters here because figure count is bounded by job sites (§S3.6), which
guarantees nothing *interesting* exists. A sparse region could catch up three
centuries and produce a record of nobody doing anything.

**§A6.1 — Per-region floor, no global cap. DIVERGENCE.** DF's
`min(300, area/100 + 5)` caps total actor count across one world of known size.
Our civilized area is also bounded (§S7.1), but its size is player-chosen, so a
fixed global cap would mean a large world felt emptier than a small one — the
opposite of what the sizing menu promises. The floor is per-region instead, which
holds density constant as the boundary grows.

**§A6.2 — Heroes ramp, predators do not.** DF clamps the hero quota by
`min(cur_year, 300)` while predators sit at full quota from year one. A young
world is dangerous and has nobody to handle it; heroes accumulate as history
lengthens. Carried unchanged — it is one clamp and it makes a world earn its
legends.

**§A6.3 — Top-up mints at a random site.** Not the most plausible site by any
criterion. DF places an actor and lets subsequent simulation explain them, which
is cheaper than modelling where a hero would arise and produces better history
than justifying one.

**§A6.4 — §S3.2 is amended: minting has two doors.** Profession-taking and quota
top-up. The structural test changes from one call site to two named ones and
remains enforceable. This is a deliberate amendment, not a workaround — the
alternative was routing quota mints through a profession they did not take.

**§A6.5 — A beast's body comes out of the wilds, not out of a settlement.**

The top-up drew every actor out of a site's generated headcount, beasts included.
A founding census at the shipped dials read the result: 11,220 of 12,280 figures
had stood as a beast, every one of the world's 614 sites was exhausted, and the
civilized population of a three-century world was 1,060 people — under two per
site. Marriage needs two civilized adults alive at one site and births need a
married couple; neither had a population to run on. The world had converted
itself into its own monsters.

**This is a DF alignment, not a new feature.** DF's boss-tier creatures are
creature-definition instances placed in lairs. They are never drawn from a civ's
headcount, and drawing them from one was a divergence nobody chose — it followed
from there being exactly one place a person could come from.

**So a beast has no origin site, and nothing pays for it.** No site, no debit, no
home village on the record. §S3.4's rule is that a person and the headcount they
leave arrive together; a beast leaves none, because it was never in one. The
absence travels with the draft to the commit stage, which is what makes this
checkable rather than a convention: a *civilized* figure that lost its origin is
still refused, because the buffer records which of the two an absent origin means.

**Not a per-region beast pool.** The obvious alternative keeps §S3.4 literally
true by establishing a bounded wilds headcount per region and debiting that. It
was rejected: it caps how many beasts a region can ever produce, so a long-lived
region eventually cannot fill its floor and stops having monsters for a reason
nobody can see from inside the game. DF does not bound the wilds and neither does
this. The bound on beasts is the floor and the heroes who kill them.

**And not the second door made third.** A beast is minted through the quota door
(§A6.4) with an absent site, because it is the same event — the region fell below
its floor and the world supplied somebody. Only who pays differs. The structural
test still enumerates two doors, and gains one that pins the debit-free shape to
the beasts specifically.

**The race table splits in two.** A wild race — `dragon`, `roc`, `hydra`,
`minotaur` ship — is flagged in its own file and is never founded into a site's
headcount, and a people is never drawn as a beast's body. A flag rather than a
second registry because everything downstream of a mint holds a race *id*: the
natural-death band, the name composer, the personality digest. Their declared age
ranges are read by nothing, since a beast is routed out of the natural-death
branch entirely (§A7.2) and has no settlement to marry into.

**Consequence, recorded rather than fixed.** The top-up still asks for a site
before it mints anything, so a region holding no settlement gets no beasts —
which is the wilderness, and exactly where monsters belong. Every civilized region
holds a site at the shipped dials, so nothing is short today. Reopening it means
giving the stage a way to place an actor with no site at all, which is the same
change as §A10.3's.

---

## §A7 — Two granularities

The costs are not the same and must not be conflated.

| | Touches | Cost | DF reference |
|---|---|---|---|
| **Actor step** | work-lists only | expensive | stage 12, 3,840 insns |
| **Universal pass** | every figure in scope | trivial | stage 14, 25 insns |

DF's expensive stage never touches the figure database. It steps `move_beast`,
`move_civ_actor`, `move_plotter_actor` and the entity lists. The universal sweep
is a loop calling one function per figure.

**This is what makes catch-up affordable.** Cost is `actors × years` for the
expensive work plus `figures × years` for a trivial pass — not population × years
for everything. Founding commits all of it; where the commit filter is used at all
(§S7.4) it discards most of the cheap half, which is acceptable because it was
cheap.

**§A7.1 — Aging derives; death is rolled. AMENDED BY §A7.2.** Age is
`year − birthYear` and needs no sweep. Death is decided during the universal pass,
from the figure's state that year. It is not a lifespan rolled at mint: most
figures die of causes unknowable at birth — war, murder, beasts — so a pre-rolled
span would be a ceiling that real causes override, two mechanisms doing one job.

The first sentence stands unchanged: age is still a subtraction and nothing
sweeps to maintain it. What §A7.2 replaces is the second half — how death by age
is decided. The original text is kept rather than rewritten, because the argument
against it is only readable next to it.

**§A7.2 — §A7.1 is amended: death by age is a derived year, not an annual roll.**
Three things, and they are the whole amendment:

1. **A derived death year is permitted.** For each figure, the year age alone
   would kill them is a pure function of that figure's identity and the world
   seed, drawn uniformly across the range its race declares. It is derived at the
   point of asking, exactly as personality and orientation are.
2. **A real cause landing first wins, unconditionally and immediately.** A figure
   killed by anything else dies then, of that. Nothing is written back, nothing is
   corrected, and nothing was ever recorded as a prediction — the derived year is
   not a ceiling, a reservation or a plan, and no code path reconciles it with
   what happened.
3. **The derived year is consulted only for a figure still alive.** Nothing asks
   it of the dead, which is why point 2 needs no machinery to enforce.

**Why this is not the ceiling §A7.1 rejected.** §A7.1's objection is that a
pre-rolled span and a real cause are two mechanisms doing one job. They are two
mechanisms doing two jobs: one answers *when would age alone kill this figure*,
the other answers *did something kill them first*. A figure speared at 34 has no
year overridden, because nothing ever asked the question of them again and
nothing ever recorded an answer. DF runs exactly this pair and it is not a
conflict there either.

**And the two mechanisms already coexist in this tree.** §A7.1 predicted a
collision; the collision has had somewhere to happen and has not happened. The
actor step records a slaying — a hero puts down a beast, and beasts are figures —
while the universal sweep records a death by age, and both arrive at the same
`recordDeath`, which branches on whether the figure already has a death year and
never on what killed them. Neither needed an overwrite path and neither needed
reconciling with the other. Evidence beats prediction: this is not an argument
that the ceiling has nothing to press against, it is two mechanisms running side
by side without one.

**Under the standing rule this was always re-openable.** §A7.1 diverged from DF on
a design preference rather than an untranslatability claim: the DF mechanic
translates perfectly, it was judged worse. A divergence without an
untranslatability argument is provisional. This is the re-opening, and it lands
where §A6.4 lands — an amendment on the record, not a quiet rewrite.

**What enforces it.** Two structural guards, replacing the source scan that
forbade the word *lifespan*: nothing persists a death year, and nothing outside
the natural-death check reads one. The second is the load-bearing one — it is
what keeps a derived year out of prose, planning, commands and anything else a
player can see. The universal pass consequently takes no draw at all: it compares
years.

**§A7.3 — A people may declare no lifespan, and then age never kills it.** The
band §A7.2 draws across is optional. Absent, the draw is *not made*: the universal
pass skips the figure before deriving anything, the same shape the beast exemption
has, and the derivation throws if anything asks it anyway.

**Why the absence and not a number.** DF writes no `MAXAGE` for goblins and that
is a statement about goblins — they die of violence or they do not die. T1.1 gave
them 250–300 because the schema could not say it, which is a divergence created by
a schema limitation and therefore provisional under the standing rule. The stand-in
was not neutral: an immortal race produces rulers who never vacate, and a
civilization seating its ruler at founding (§S3.1, T3.2) with replacement as the
only vacate mechanism turns into one with dynastic turnover the moment its
founder can die of age. That is a different polity, reached by a tuning number,
and no test would have flagged it.

**One field, absent-meaningful.** The lifespan is a `{min, max}` block that is
either declared or not — the shape §S3.1.1's value range already uses, and for the
same reason: never a sentinel band nobody reaches, and never an `immortal` boolean
beside a band, because two fields can disagree and the pair where the flag is set
and the band is present means nothing anybody chose. A band ending in four digits
is the other wrong shape — a number somebody can tune down by accident, and a
figure still standing inside a branch that will eventually kill them.

**What enforces it.** The pack-level typo guard refuses the flat `min_age` /
`max_age` pair by name rather than ignoring it, because an ignored unknown field
would now load as a people age never kills. A people with no band is run through
the longest pre-history the world supports and nobody dies of age, with the 250–300
band as the control that kills all of them over the same years.

**Amended at T4.1b: no shipped people declares the absence any more.** The goblins
carried it, on the DF-fidelity argument above. What that paragraph predicted came
true from the other side: with the world tier now stepping its own people, an
immortal people is a civilization *nothing in this build can ever dissolve*, and
since no tier can fill a vacancy yet (§S3.5), the last thing standing in every
world would always have been goblin. The shipped goblins therefore declare
`20–23`. **The mechanism is unchanged and is not deprecated** — the absence is
still the way a pack says age kills nobody, the pass still skips before deriving,
and the derivation still throws if anything asks. What moved is one data file, and
the tests that held the mechanism moved with it: they run on a fixture people
rather than on whoever happens to be immortal this week.

**§A7.4 — A people declares two ages, and only one of them is a threshold
anything crosses (T4.1b).** `adult_age` is **social adulthood**, the legal
threshold: offices, marriage, children, counting as an adult figure at all. Every
right an adult has opens there and every reader in the tree means this one.
`maturity_age` is **biological maturity**, when the brain finishes developing, and
it is always the later of the two — the human parallel is 18 and 25.

| people | social adulthood | biological maturity | lifespan |
| --- | --- | --- | --- |
| dwarf | 36 | 50 | 150–170 |
| elf | 68 | 94 | 300–320 |
| goblin | 4 | 6 | 20–23 |

**Biological maturity has no consumer and must not be given one.** It ships as
declared data with a named trigger, in the pattern of the race evil flag (§S3.7):
its plausible consumers are personality settledness and value drift, both unbuilt.
A reader added to justify the field would be a system invented backwards from a
number.

**Both are required, and the order is checked.** A file declaring maturity below
adulthood is refused rather than loaded, because the one mistake this shape invites
is writing the pair the wrong way round — `36` and `50` swapped is a legal-looking
file and an unreadable people, and nothing reads the field yet to notice. Equal is
allowed and means the two are not distinguished, which is what every wild race
declares: a beast has no biology modelled to finish.

**The lifespan column is the *shortest* life, and the upper end is a decision.**
The number a people is described by is `min` — the age from which age can kill —
because that is the number the founding draw reads (§S3.3.1). The band above it is
20 years wide for the peoples who live centuries, which is what the shipped dwarf
already declared, and proportionally narrow for the goblins: a 20-year band on a
20-year life would make natural death a coin-flip between 20 and 40 rather than a
band.

---

## §A8 — Dated world-scale state

A region catching up at year 40 must see the world as it was in year 40, not as it
is now. Events are already dated and query correctly. **State is the problem:** who
rules this civ, whether a war is ongoing, whether a civilization still stands.

**§A8.1 — World-scale state is written with spans, not as current values.** Reigns
carry accession and end years. Wars carry start and end. Civilizations carry
founding and fall. "Who ruled in year 40" becomes a lookup against a span.

This costs a little storage on a small, always-resident structure and turns an
expensive question into a field access. The alternative — replaying dated events
forward to reconstruct year-40 state — is correct but pays a replay per query.

**§A8.2 — This increases depth rather than trading it away.** A world whose state
is only ever current cannot answer historical questions at all; spans make "who
ruled when this was built" answerable, which is the kind of question the mod
exists to support. Current state becomes a query for *now* against the same
spans — one mechanism, not two.

**§A8.3 — Annual validation.** DF validates entity diplomacy every year and
hard-fails on self-referential state. A pass running unattended for centuries
should assert its own invariants. Cheap insurance, and it fits the structural-test
discipline used elsewhere.

**§A8.4 — How far a bond may reach out of scope. AMENDED by C3, and the amendment
withdrawn by C3b. The original rule stands: both parties of a relationship are in
scope, whatever the kind.**

C3 narrowed it, on the reading that a marriage was cross-site by design — one half
of every pair drawn from a pool wider than the site — so at least one party in
scope, and the second absent only for the two marriage kinds. C3b removed the
world pool: §3.1a draws both candidates from the proposing site's own populace,
because §4.2 gates births on the couple living together and nothing moves a spouse
to their partner, so cross-site marriages would have been barren ones. With both
parties resident in one settlement, no pass writes a marriage it cannot see both
ends of.

The exemption is therefore deleted rather than left standing. A permission nothing
exercises is not free: it is a hole a later caller finds and uses, and the check
it weakens is the one that stops a region reaching into another's residency.
`LinkKind.mayReachOutOfScope` is gone with it. Should a link kind ever genuinely
need to cross — a marriage that follows a migration, say — the amendment is made
again, with a writer to point at.

---

## §A9 — What dissolves

**Event pruning.** DF's final stage deletes history events referencing culled
figures. We do not cull (§S8.1), so nothing dangles, so there is nothing to
prune. Its input — the culled-figure list — is never produced. Recorded here so it
is not reintroduced later as an optimisation.

**Stage 0.** A no-op in DF; world setup lives in the outer machine. Not carried.

**The mid-cycle year increment.** See §A4.2.

**The economy sweep.** Deferred (Entry 34b), slot declared empty.

---

## §A10 — Open items

1. **Per-region actor floor values.** Tuning. Needs a running pass first.
2. **Stage cadences.** Which stages are not annual, and how often. Tuning.
3. **Does global scope use the same quota mechanism?** Skeleton actors are rulers
   and officeholders, whose existence follows from offices rather than from a
   floor. Quotas are likely region-scope only — and since founding runs region
   scope for every civilized region (§A1), every region gets its floor at world
   creation regardless.
4. **`move_wgwg`'s producer.** DF's wandering-groups list is consumed by the actor
   step but filled outside the stage machine. If we want wandering groups, the
   producer is unidentified in the notes.
5. **~~Fresh-world start year.~~ Resolved.** The player chooses at world creation,
   matching DF's treatment of history length as a content dial. Year 0 must remain
   a valid choice producing an honestly empty legends record; §A6.2's hero ramp is
   inert there and meaningful at longer settings.
6. **Unverified DF roles.** Stages 6, 7, 9 and 11's labels are inference from
   globals and call targets; `FUN_008805e0`, `FUN_008bbb20`, `FUN_00c3fc90` and
   `FUN_0089e490` carry no identifying strings. Nothing above depends on them.