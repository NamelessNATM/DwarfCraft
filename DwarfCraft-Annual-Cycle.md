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

**Lists are rebuilt every year, not assigned at mint.** DF's night-creature
promotion moves a figure out of `hf_civ_actors` and into `hf_beast_actors` — actor
category is mutable state, and a figure changes category as their life changes.
Membership derived at rebuild time is the only correct model.

**Actor membership is backed by durable per-figure state**, not recomputed from
scratch — a figure is a plotter because something made them one. The list is the
yearly snapshot of that state within scope.

---

## §A4 — The stages

Twelve, in five phases. DF's seventeen minus what dissolves (§A9), with the year
increment moved to the end (§A4.2), plus composition (§2.4) — which DF runs inside
its per-site step and which is separate here because its cap is per author.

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
7. **Per-religion** — *deferred*. Slot exists, empty.
8. **Actor step** — the expensive one. War, intrigue, relics, outcasts are all
   deferred; what is live now is relationships, deeds, and §E3's cultural drift.

**Universal**
9. **Aging and death** — every figure in scope, cheap (§A7).

**Close**
10. **Validate** — invariant checks (§A8.3).
11. **Advance the year.**

**§A4.1 — Empty slots are declared, not omitted.** A deferred stage exists in the
list and runs as a no-op. Inserting its system later changes no ordering above it,
which is the same reasoning as §E3's reserved belief tier.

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

**§A7.1 — Aging derives; death is rolled.** Age is `year − birthYear` and needs no
sweep. Death is decided during the universal pass, from the figure's state that
year. It is not a lifespan rolled at mint: most figures die of causes unknowable
at birth — war, murder, beasts — so a pre-rolled span would be a ceiling that real
causes override, two mechanisms doing one job.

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