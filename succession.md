# Succession — design document (Entry 60)

Living document. Takes the next changelog number on the day it ships.

Task prefix: **V** (`sim.vacancy` is the package the pass already lives in).

---

## 0. What this entry is

Entry 59 seats one ruler per civilization at year 1 and never replaces them. Every
civilization dies of old age, all 72 in the five-hundred-year census are gone by year 241,
and the world then stands empty for half its pre-history. The mechanism that fills a seat
already exists — F3.2 built `Vacancy`, `Promotion`, `VacancyPass` and the fifth mint door —
and **nothing hands it a vacancy**.

This entry builds the driver: what ends a tenure, what a vacant seat *is*, when the fill
runs, and in what order the arms are tried. It is a universal pass over every entity that
holds offices, which is civilizations and site governments both, because that is what DF
does and because F2.4 recorded the second call as owed.

---

## 1. Findings this is built on

Three research returns against the executable. Verification status is carried per claim so a
later pass can tell a traced read from an inference.

### 1.1 The pass shape — verified

A per-entity annual update calls one body. That body does four things in a fixed order:

1. **Pass A — sort.** Copies the entity's declared offices into a local vector and
   insertion-sorts it. **Writes nothing to game state.** The office list itself is never
   reordered.
2. **Pass B — materialise and scan.** Allocates a seat record for every declared office that
   does not have one, stamps the entity as having received offices, sets the seat active
   only if the office's requirements are met, skips superseded offices, and builds the
   worklists every later tier consumes. **An office Pass B skips is invisible to the entire
   cascade.**
3. **Drain.** Walks the queued vacancies pushed at the moment each holder's tenure ended,
   one declared-rule resolution per entry, then clears the queue.
4. **Residue.** Walks every seat still vacant and runs the tier cascade over it.

### 1.2 The declared-rule function is the exception path — verified

The declared-rule function has exactly two arms, selected by one bit: an heir arm and a
by-position arm. **There is no elected arm and no appointment arm in it.** The by-position
arm requires the candidate to currently hold one of the office ids the position names, so an
office declaring no by-position source **admits nobody through it at all**.

24 of 30 vanilla offices declare neither succession token. For those the function returns
having done nothing, and every worldgen fill is the residue cascade. **The cascade is the
main road, not a fallback.**

### 1.3 Seat ordering is least-senior first — verified, and it is counterintuitive

The insertion sort is descending on precedence and the seat loop walks it forward. Precedence
is a raws-declared int, lower is more senior, the monarch is 1. So **the monarch's seat is
filled last** in any pass that has several vacancies.

This corrects an earlier reading in this project's own notes, and the conclusion drawn from
that reading — that senior-first ordering is what stops a fresh promotee taking a second seat
— is dead. The promotee is excluded because the tier 2 pool builder rejects anyone holding
**any** office. Two rules agreed under current data and only one of them is the rule.

### 1.4 The residue cascade — verified, read in full

Per seat, entry gates run first: the seat must be active; the throttle roll (§8.4); a landed-title
detour if the office declares a landholder tier; then **if the office declares an appointer,
tier 1, else tier 2**. The `else` is load-bearing (§7.1).

- **Tier 1** is not a roster scan. The appointer is located, and the candidates come out of
  **that officeholder's own revealed agreements**, filtered to promises of office where the
  promise was made by them. It is "honour a promise you personally made". Cap 10, one uniform
  draw, plus a precedence rule of its own.
- **Tier 2** draws from the entity's living roster: alive, not a child or baby, not a ghost,
  not cursed, no mercenary/slave/prisoner link to this entity, not a religious profession
  unless the entity is a religion, and **holding no office at all**. Survivors are bucketed by
  sex. A fast path is taken whenever the four class and creature lists are empty — which is
  always in vanilla — and **the fast path never calls the eligibility predicate**. There is no
  score and no ordering: every pick is `if n <= 1 take element 0, else uniform`. The winner is
  erased from the pool, so nobody takes two seats in a pass.
- **Tier 3** collects the entity's sites, picks one by **uniform draw with no retry** — a
  drawn site whose group fails any test abandons the seat for this pass — takes the default
  inhabitant group, decrements the site inhabitant count and then the group's population count
  at **index 0, not indexed by race**, and mints a figure: race from the group's spec, caste
  from the office, **sex read off the caste rather than rolled**, ordinary adult age band with
  no seniority bonus, standard profession, civ id set, birth year stamped.
- **Tier 4 does nothing.** Failure advances to the next seat. The seat is left vacant,
  unparked and unflagged, and retried next pass. The contrast is deliberate: the live-play
  router parks failures in candidate lists; the worldgen pass does not.

### 1.5 The eligibility predicate — verified, with three gates dead in vanilla

Gates that run: ghost bit, child/baby profession, prophet/pilgrim/monk profession unless the
entity is a religion, member link (to the parent civilization when the office is hereditary),
`CAN_LEARN` caste bit, active curse, precedence. Gates declared by nothing in vanilla and
therefore not built: **sex requirement, creature list, class list.**

The predicate's by-position argument is NULL in both the heir arm and both residue tiers.
**Only the by-position arm passes it.**

### 1.6 The heir arm — verified

Generation 0 is the departing holder. Children are gathered through child links, deduplicated
by a pass stamp. **The stamp is applied before the liveness test**, so a dead child is
consumed and unreachable for the rest of the pass. Failed candidates contribute their own
children to the next generation, and the loop exits the moment the candidate list is
non-empty — **children, or grandchildren, never both**, and the descendants of the children
who *qualified* are never examined.

The pick is uniform, with one exception that matters: **a candidate set of exactly one is
taken deterministically and consumes no draw at all.** Zero candidates falls through to the
by-position arm, not back to the caller.

### 1.7 Tenure ends eight ways, and six of them require nobody to die — verified

There is exactly one vacate instruction and one install instruction.

- **Install is unconditional.** It writes current holder and last holder together. Installing
  onto an occupied seat silently overwrites the incumbent, and the previous holder is not
  recoverable from the record afterwards.
- **Vacate writes the current holder only.** The last-holder field keeps the departing figure.
  **It is not what supplies the departing-holder argument, and V6.1 is where that was settled**:
  the field has no traced reader and is carried for parity, and what the heir arm switches on is
  the queue entry the vacate pushed, which names the seat *and* the figure who left it.

The reachable routes: death (two handlers), **the successor resigning every office they
already hold, recursively**, live-play unit teardown (two sites, identity not pinned), the
battle resolver, the per-civ and per-site steps, the beast stepper, the intrigue driver, the
generic link-severance routine (leaving or being expelled from the entity), **entity
dissolution**, and night-creature promotion. Two further routes write nothing at all: silent
replacement, and supersession, where the seat keeps its holder and is simply never visited
again.

**Consequence for us, stated because it falsifies a shipped assumption:** a predicate that
reads roster liveness sees none of the six no-death routes. Resignation-on-promotion,
expulsion, dissolution, transformation, replacement and supersession all end tenures with
every roster member alive.

### 1.8 The event — verified

One event type, carrying entity, figure, link type, office id, appointer and promise-to
fields. It **opts in to prunability** through a real override, so the record of a succession
dies with the successor. A figure minted out of a population count emits the same event and
nothing else: **legends cannot distinguish a promotion from an invention.**

Two side effects: taking office registers the figure as a plotter, and an office carrying the
espionage responsibility mints an intrigue plot on the new holder.

### 1.9 Carried as unverified

- 7 of 20 drain callers were not mode-censused.
- Entity position flag bit 29, which gates a call on the death path, is unnamed.
- Whether any live-play path enqueues onto the succession vectors; on the evidence it does
  not, but the live-side clearing was not chased.
- The bit-6 (hereditary) census is windowed, not exhaustive: register-form read-modify-write
  and wide stores were not covered.
- One untyped `-1` write in the beast stepper, and the identity of the two unit-band vacate
  callers.
- The vacate census assumes an assignment-holding function touches either the vector or one
  of eight helpers. A function handed a bare seat pointer touching neither would be missed.

---

## 2. Corrections to shipped work

Edited in place in the changelog, strikethrough for the wrong claim, per the house rule.

**2.1 F3.2: "a vacancy is not stored and this does not store one."** Falsified. A seat is a
record that exists whether or not anyone sits in it, and vacancy is a value on it. Two states
our model cannot currently tell apart — an office nobody has ever materialised a seat for, and
a seat that exists and is empty — are distinct in DF and the distinction is load-bearing,
because Pass B allocates only the residue and an office it skips is invisible to everything
downstream.

**2.2 F3.2: "roster order decides between qualifying candidates, and it is not a draw."**
Falsified. Tier 2 spends a uniform draw, and roster order is inert precisely because the draw
is uniform over the same multiset. Under the design authority rule this is a rework, not a
standing divergence.

**2.3 F3.2's candidate arm was not shallow and the apology comes out.** Alive, adult, holding
no office is very nearly DF's tier 2 pool builder verbatim. What it is missing is the ghost
bit, the curse check, the mercenary/slave/prisoner link exclusions and the religious-profession
gate. Only the last has anything to read in this tree today.

**2.4 The nine-gate list was going to be built as the centrepiece and that was wrong about
where the centre is.** The fast path skips the predicate entirely, so in a real world the gate
list runs on the heir arm and on tier 1, and nowhere else. Three of its gates are dead in
vanilla.

**2.5 The landholder appointed-to-hereditary transition does not exist.** The titles declare
both tokens statically; which arm runs is decided at fill time by whether a departing holder
exists. The behaviour is real and emergent. The census behind this is windowed.

**2.6 The four precomputed candidate vectors have real readers.** The standing "no confirmed
reader" doubt is wrong. They are live-play work-queues with dirty-marker flag bits; heir
selection bypassing them is a worldgen/live-play split, not a dead field.

**2.7 The succession event's appointer fields are not always -1.** Tier 1 passes real values.
Ours will always be -1, and that is now a consequence of not building tier 1 rather than a
copied constant.

**2.8 Anything asking "is this seat vacant" must read the seat.** Not the roster, not
liveness. §1.7.

---

## 3. The seat record (§60.1)

A **seat** is a record per (entity, office, index), created by the pass and never by the
roster copy.

- `current` — the figure holding it, or empty.
- `lastHolder` — the figure who held it most recently. **Written on install alongside
  `current`, and retained when `current` is cleared.** A model that discards it cannot tell a
  never-occupied seat from a vacated one, which is why it is kept — but **nothing reads it**
  (V6.1). The departing holder the arms switch on is the queue entry's, written by the same
  vacate, and the two are separate readers of one event on purpose: a seat written empty with no
  entry beside it is the half-pair the one vacate exists to make unbuildable.
- `active` — §4.2.

**The id is derived, not counted.** DF walks a per-entity counter; we derive from
`(entityId, officeId, index)`, for the reason F3.2's promotion ordinal is derived: a stored
counter is a migration and a derived id in year 200 is a function of the committed record
alone. An office declaring several seats gets several indices.

**Install refuses an occupied seat, and this is a deliberate divergence.** DF's install is
unconditional and silently clobbers both holder fields. Every DF caller that reaches it on an
occupied seat is on a path we do not build — live-play teardown, the battle resolver, the
intrigue driver. So the behaviour is unreachable here, its only effect would be to lose a
holder silently, and the house rule is to make it unbuildable rather than forbidden. The guard
asserts the refusal **and** asserts that vacate-then-install is a path that works, because a
guard asserting an absence has to assert the presence of what replaced it.

**Unbuildable, as shipped by V0.3, means the seat's state is its type.** A vacant seat and a
held seat are two records under one sealed interface; `install` is declared on the vacant one and
nowhere else, and `vacate` on the held one, so neither mistake is a call that fails — each is a
call that does not exist, and `held.vacate().install(successor)` is the only sequence the
language will accept. Two things fall out that V0.2 had to write guards for. The fourth state —
a holder who is not also the last holder — has nowhere to live, because the held record carries
one figure and reads it out as both; and vacating a seat nobody holds is unwritable on the same
terms as the overwrite. What remains a thrown refusal is the read off disk, which is the one
input no writer of ours produced. The guard is a reflective one — that no install is reachable
from a held seat, through its own type, the interface, or a third state, the sealing being what
makes that list closed — because the thing being asserted is that a line of source does not
compile, and a test cannot contain that line.

`Incumbency` as shipped is typed on `CivId` and is a separate question from the seat. The task
reconciles rather than assumes: if it carries a dated span it is tenure history and stays; if
it is only "who holds this", the seat replaces it.

---

## 4. The pass (§60.2)

Four steps, in DF's order, on one body handed a bare entity.

### 4.1 Pass A — sort

Copy the entity's declared offices, sort **descending by precedence**, walk forward. Least
senior first. This is counterintuitive enough that a guard asserts the order against a
fixture with three offices of known precedence, because the natural implementation sorts the
other way and nothing else in the build would notice.

### 4.2 Pass B — materialise, activate, scan

Per declared office, in sorted order:

- skip if superseded (§8.3);
- count existing seats for this office; occupied ones are counted and dropped, vacant ones are
  counted and **enqueued**; only the shortfall is allocated;
- allocate the shortfall as seats with no holder;
- stamp the entity as having received offices;
- set the seat active **only if the office's requirements are met** — for us, the population
  requirement only (§8.2).

**How many seats an office demands is one, and it is one because nothing declares otherwise.**
No shipped office template carries a seat count, so every office is a single seat at index 0 and
the shortfall is the difference against that. The allocation is written against the indices
nothing occupies rather than against a count, because a seat's id is derived from its index
(§3) — allocating a taken index is not a duplicate record, it is one id naming two. Re-arms on
a template declaring a count.

**Pass B is simultaneously the creator and the vacancy scanner, and that is not a
simplification to tidy.** An office is a declaration until this runs. A vacant-but-active seat
is a real object with an identity, which is what lets the same seat be retried year after year
rather than re-invented.

### 4.3 Drain

Forward loop over the queue pushed at vacate time (§5). One declared-rule resolution per
entry (§6). Resolve the departing holder; a figure the record can no longer produce degrades
to empty rather than aborting. Clear the queue afterwards — it does not accumulate; the empty
seat is what persists.

**The pass no longer always hands back an empty queue, and V2.3 is why.** Every entry the pass
was *handed* is consumed. What can be on the queue it returns is an entry the pass itself pushed:
a seat a successor resigned mid-pass, offered once at the moment it fell. Filled or not it goes
forward — next year's drain consumes it doing nothing if somebody is sitting there, and a seat
still empty is one Pass B scans into the residue anyway. This is not the accumulation the drain
was built to rule out, which was an entry surviving *its own* pass unresolved.

**The queue holds a seat and the figure who left it** (`Departure`, V6.1). The departing holder
handed to the declared-rule function is read off the entry rather than off the seat's last-holder
field: the pair is written by one call, about one event, and the field is parity carriage with no
reader (§1.7, §3). The recursion of §5 does not go through the queue at all — the promotee is in
hand at the moment the seat falls, and it is passed down directly.

**An entry is consumed however it went, settled by V1.3.** It is
consumed when the arm answered with nobody, when some earlier entry had already filled the seat,
and when Pass B skipped the office out from under it — three absences rather than three rules,
because a seat Pass B did not enqueue is not visitable and a seat that is already held has no
`install` to offer (§3). A queue naming a seat the entity has no record of is refused: nothing
deletes a seat, so that queue belongs to another entity and the seat it names is going unresolved
there.

**What makes this a drain rather than a retry list is that the seat carries its own vacancy.** A
queue that carried the vacancy would have to keep an entry alive across years, and an entry that
survives its pass can be pushed twice — a seat empty for forty years arriving at year 41 as forty
entries naming it. This is what §2.1 bought.

### 4.4 Residue

Every seat still vacant, in Pass A's order, through the cascade (§7). Walked over Pass B's
worklist rather than over whatever the drain left, because the order is the load-bearing part: it
decides which seat spends the first draw (§10), and a list rebuilt from the drain's leavings would
be in the order they happened to fall empty.

**The drain and the residue are one body, and the difference between them is two lines** (V1.3).
Different worklists, different orders, different arms; and otherwise the same walk — resolve the
seat as it stands *now*, skip it if something already filled it, offer it, install what comes back.
Splitting them would put the mid-pass seat state on both sides of a boundary, and §7.2's pool
filter — a candidate must hold no office at all — is only answerable because the figure the drain
seated three entries ago is holding one by the time the residue asks.

**Every choice of a person is behind a seam and the body spends no randomness.** The two arms are
one interface with two methods, so the body sorts, materialises, walks and installs, and does not
read a roster or reach a mint. That is what keeps it out of `sim.vacancy`, where membership is
minting rights, and it is what lets §11's draw-count parity measure the arms rather than the walk.
An arm that fills nobody is a real year rather than a test fixture: it is what a polity with
nobody left answers, which is the state entry 59's census says every civilization ends in.

---

## 5. What ends a tenure (§60.3)

Three routes are built because their generating condition exists here. Five are held, each
with a named trigger, and each is a row rather than a stub.

**One vacate instruction, settled by V2.1.** `Polity.vacate(seatId)` writes the seat empty, keeps
the departing figure on it, and pushes the seat onto the entity's queue in the same call. Every
route below reaches this and there is no second way in: the seat's own vacate is package-private,
there is no bare enqueue, and the vacant state is not constructed anywhere outside the record — the
three ways to write half the pair, closed structurally rather than by convention, because both
halves fail silently and look like a year in which nobody qualified.

**Built:**

1. **Death.** The vacate is written synchronously in the death handler, walking the figure's
   entity links for office links. The fill is not done here — it is enqueued.

   **The walk is the route's and the vacate is the seat's, settled by V2.2.**
   `TenureEnd.byDeath(figure, polities)` finds every seat of every entity handed to it that the
   dead figure is sitting in and puts each through the one instruction. One figure, however many
   seats, across however many entities — a king who is his own general and mayor of a hillock
   leaves three, in two stores that cannot see each other's records. The seats are found by
   *reading them* (§2.8) rather than by trusting a roster, in the entities the caller's link walk
   named and no others: a route that scanned every polity in the world to find one dead king is
   the whole-world scan this project does not write. Nothing there fills, nothing there is dated,
   and no arm is reachable from it.
2. **Resignation on promotion.** A successor resigns every office they already hold, and this
   recurses: the seats they vacate are refilled immediately, depth-first, across entities,
   before the drain's next queue entry.

   **Built by V2.3, as the death walk with one seat held back.**
   `TenureEnd.byPromotion(figure, taken, polities)` is `byDeath` minus the seat the promotion
   was into — a promotion is a figure leaving everything *except* the office that promoted them
   — and it returns the vacated entities beside the ids, in the order the walk found them,
   because the refill needs to know what fell. The refill is `SuccessionPass`'s and happens at
   the install: taking a seat is the top of a step rather than the end of one, so a monarch's
   succession can open a generalship, whose successor opens a mayoralty in another entity, all
   inside the drain's first queue entry. **Immediate rather than enqueued, and that is not
   tidiness**: the seat is vacant from the moment of the promotion, and every later question in
   the same pass — §7.2's pool of figures holding no office, §7.4's rank rejection — is asked
   against the state it left. A resigned seat gets one declared-rule resolution, at the moment
   it falls; if nobody takes it, it keeps the entry the vacate pushed and is an ordinary
   vacancy next year, because this year's residue walks Pass B's list and Pass B saw it
   occupied.

   **The reach is the caller's link walk**, exactly as the death route's is: the pass is handed
   the other entities alongside the one being stepped, a promotee's office in an entity nobody
   named is not resigned, and no step of this scans for one. **A seat elsewhere is only offered
   if that entity's own pass would have visited it** — active, declared, not superseded — which
   is Pass B's skip list read at the door rather than a second rule.

   **Termination is a bound, not a hope.** A seat may be resigned once per pass; each level of
   the recursion consumes at least one out of a fixed set, so the depth cannot exceed it. The
   second resignation of a seat is refused loudly: it is a tenure with no year in it, and it is
   the shape a cycle between two figures arrives in. Nothing about the arms is relied on, which
   matters because neither arm is built yet.
3. **Entity dissolution.** Our civilizations dissolve; the tenures under them end.

   **Built by V2.4, and it is the route that is not about a figure.**
   `TenureEnd.byDissolution(polities)` walks the entities handed in rather than one figure across
   them, and puts every seat any of them has a holder in through the one instruction. A
   civilization's fall takes its own offices *and* the offices of the site governments it founded,
   which is why it takes a list: those are separate entities in a separate store, and a fall that
   ended only the civ's seats would leave every mayor of every hillock serving a polity that no
   longer exists — unreachably, because a fallen entity is never stepped again. Which governments
   those are is the caller's link walk, as it is for the other two routes; a government carries no
   back-reference to its parent, and nothing here scans for one.

   **It reads no liveness, and that is §2.8 rather than an omission.** Everybody in a seat leaves
   it, alive or dead. Dissolution is one of the six routes that end tenures with the whole roster
   alive, and that our own dissolution predicate happens to require a dead roster today is a fact
   about the predicate rather than about the seats — `VacancyPass`'s gate on a fallen civilization
   carried exactly that inference in a comment and it is corrected in place.

   **The entries it pushes are never drained, and they are pushed anyway.** No pass reads them;
   the queue dies with the record holding it. Suppressing the push to keep the record tidy would be
   a second way to write a seat empty, which is the half-pair the one instruction exists to make
   unbuildable. Nothing is deleted and nothing is dated: the seats stay as records carrying the
   officers who last held them, and when the fall happened is `DissolutionStage`'s to record.

**Held with a trigger:** expulsion and voluntary departure (needs membership severance),
battle deaths (needs war), night-creature transformation (needs the promotion), live-figure
teardown (needs player-bound figures), the beast stepper.

**The interregnum is stage ordering, not a rule, and is reproduced by placing the drain
rather than by writing a delay.** Death enqueues; the fill happens at the head of that
entity's step in the *following* year. A figure dying late in year N has their seat resolved
early in year N+1. Filling at the death site is the obvious tidy-up and it deletes a year of
vacancy that DF has.

**Placed by V3.1, and the death route reaches the vacate from both places a death is written.**
`PerCivStage` and `PerGovernmentStage` call one body (`SuccessionStep.over`) in §A4's step phase;
`AgingAndDeathStage` and `ActorStepStage` call `SuccessionStep.died` in the universal phase below
them. There is no timer, no pending list, no year on a queue entry and no branch that refuses a year
— the whole of the mechanic is which phase each call is in, which is why the criterion is asserted on
the year boundary rather than on a stage index: a build that reordered the list would satisfy an
index assertion and fill the throne in the same breath as burying the king.

---

## 6. The declared-rule arms (§60.4)

Two arms, one bit.

**Heir arm** — taken when a departing holder exists *and* the office declares hereditary
succession.

- Seed the frontier with the departing holder; stamp them.
- Per figure, gather child links.
- **Stamp before testing liveness**, so a dead child is consumed and cannot be revisited
  through another path. This is the ordering, not an accident of ours, and it is asserted.
- Run the full gate list (§6.2) with the by-position requirement waived.
- Passing candidates accumulate; **failing candidates push their own children onto the next
  generation**.
- Exit the moment the candidate list is non-empty. Children or grandchildren, never both. The
  descendants of qualifying children are never examined.
- One candidate is taken deterministically **with no draw consumed**. More than one is a
  uniform draw. Zero falls through to the by-position arm.

**Built by V4.1, the walk.** `HeirArm.gather` seeds the frontier with the departing holder and
stamps them with the seed, walks a generation whole, and returns the moment one produced anybody —
so the answer is a set of children or a set of grandchildren and never a set holding both. The two
dispositions are the only two there are: the qualifying accumulate and are never expanded, the
refused are expanded and are never the answer. **The stamp goes on before the resolve and before the
liveness test**, so a dead child is spent out of the search and a second path down to it — the other
parent's line, any lineage that converges — finds it stamped and does not reconsider it. A dead
figure contributes nothing, its own children included: the line through a predeceased child is cut
rather than walked around, which is the literal reading of §1.6's two dispositions and is asserted so
that changing it is a decision. A figure the world cannot produce is skipped, which is the drain's
degrade one table across.

**Two seams, and the gate one is load-bearing for the tests.** `Lineage` is the child links, read and
never written — `Relations` is the pass's write surface and an arm holding it could author descent
while walking it. `HeirGate` is the gate list, bound per opening by `HeirGate.declared` because the
seat, the year and the mid-pass seat list are the same for every figure a lineage of forty reaches.
All four properties above are properties of the walk rather than of the gates, and a fixture driving
them through §6.2 fails a candidate for being nine, being a stranger, being a priest or already
outranking the seat — every assertion would then hold for either reason. The predicate seam is V1.3's
`SeatFill` one layer down.

**Built by V4.2, the pick.** `HeirArm.fill` lands beside the walk: gather, then take one. One
candidate is taken deterministically and **consumes no draw at all** — DF's `n <= 1` branch never
reaching the generator, rather than a uniform draw over a pool of one — and more than one is a
uniform draw over the generation the walk stopped at, never a score and never the eldest. **The
empty gather is not returned**: a line that ran out, a line every generation of which was refused
and a childless holder are one outcome, and that outcome is the by-position arm rather than an
answer to the caller, which is why V4.3 landed first. The stream goes with it unspent, so a dry
search into a by-position pool of one costs nothing across both arms.

**By-position arm** — taken when there is no departing holder, or the office is not
hereditary. Requires the candidate to currently hold one of the offices the position names. We
ship no office naming one, so **this arm admits nobody**, which is DF's behaviour for 24 of
its 30 offices and not a gap. The arm is built anyway, because the fall-through from the heir
arm lands in it and an arm that is absent rather than empty changes what happens when the heir
search comes up dry.

**Built by V4.3.** `ByPositionArm.fill` reads the source off `Office#by_position` — a fourth,
defaulting-to-empty field on the office record, whitelisted by the loader, refused when an office
names itself — builds the pool out of `Opening#seats()`, and runs the gate list through §6.2's
*declared* entry point rather than the waived one. The pool is the seats' holders rather than a
roster scan because the by-position gate refuses everybody who is not sitting in a named office, so
the scan's survivors are a subset of what the seats already hold. One candidate is taken with no
draw, several are a uniform draw (§10), and one person holding two named offices is one candidate.
A holder the ledger can no longer produce is skipped, which is the drain's degrade one table across.

**Built by V6.1, the switch.** `DeclaredRule.fill` is the function itself: a departing holder *and*
`Office#hereditary` takes the heir arm, and everything else takes the by-position arm. The bit is a
fifth, defaulting-to-false field on the office record, whitelisted by the loader and declared by the
two thrones a mortal people sits a ruler in — `monarch` and `druid`. The goblin `demon` does not
declare it: an immortal at the head of a civilization has no line to pass anything down, and the
reading re-arms on a raws census of the goblin leader's succession token.

**The departing holder is the queue entry's, and that is the whole of the switch.** `Seat#lastHolder`
names the same figure in every world this tree can build today and is carried for parity (§1.7), so
a switch reading the field passes every behavioural test — the guard is a fixture that hands the
drain an entry naming somebody the seat does not, and asserts the arm was handed the entry's figure.
The other half is a scan: `Polity#vacate`, which writes the seat empty and pushes the pair in one
call, has exactly one caller in the build (`TenureEnd`, the routes of §5). One entry per departure,
offered once, is what makes the heir arm one-shot a fact about the call graph rather than a habit.

**Which arm ran is asserted on the seams rather than on the answer**, because the two arms agree
almost everywhere: the by-position arm admits nobody in the shipped world and a dry heir search falls
through into it, so "empty" is what both give for most seats of most years. The fixture gives the two
arms different living answers and asserts on whether the lineage was walked at all.

**No elected arm.** There is no election test anywhere in the worldgen function; elections are
a live-play router concern. Not built, not stubbed, named here so a later pass does not read
the absence as an oversight.

### 6.2 The gate list

**Built by V5.1, and each gate is asserted against the thing that writes its input.**
`CandidateGates.refusal` answers with the gate that refused rather than with a false, and the
reason is §7.4's trap rather than legibility alone: the precedence rejection and tier 2's
"holds no office" pool filter agree on every case this tree can currently produce, so a
predicate that could only say *no* would be tested by one fixture and would be found to have
been agreeing by accident on the day a pool admitted an officeholder. Four gates run:

- **child/baby** — an age against the people's own `adult_age`, which is the threshold the
  marriage gate reads, so nothing can disagree about the boundary year. Asked about the year
  the pass is running, never a clock.
- **religious profession unless the entity is a religion** — read off the profession the mint
  wrote. `ReligiousProfessions` holds one id, `minecraft:cleric`, and the set is non-empty
  because §2.3 is right that this is the one gate with something to read: worldgen writes
  `dwarfcraft:unexplained` for everybody, and the only religious office in reach of either
  producer is the villager who claimed a brewing stand. **A god is what a religion is here** —
  the entity a worship link names, and the only entity kind a figure belongs to that is not a
  polity. Nothing steps a deity as a polity today, so the exception is unreachable and it is
  written anyway: an exception that is absent rather than false refuses every candidate for
  every seat a religion ever declares, silently, on the day one does.
- **member link** — a `MEMBER` link to the entity whose seat it is, kind read rather than
  assumed, so a foreigner who worships the civilization's gods is not on its roster. DF asks
  for the link to the *parent civilization* when the office is hereditary; a government here
  holds no reference to the civilization it was derived from (§S3.5.1), so the entity asked
  about is its own. Re-arms on a parent link.
- **precedence** — the target must strictly outrank every office of this entity the candidate
  already sits in, so a sideways move is refused with the demotion. A seat of an office the
  table cannot resolve refuses nobody: a dangling id is an absence and an absence is not a
  rank (§S3.6.3).

**A stripped record is refused, and it is not one of DF's gates.** DF's predicate reads a
struct that always exists; a tombstone carries no race and no profession, so the two gates that
keep children and priests out of thrones cannot be asked at all — and "nothing is known about
them" is not a qualification. Unreachable today, because the shape exists and nothing strips a
figure into it (§S8.4).

**The by-position requirement is a second entry point rather than a nullable argument**, because
waived and declared-and-empty have opposite outcomes for the same candidate. The heir arm and
both residue tiers pass nothing and the fourth gate is the last one asked; V4.3 passes the
office ids the position names, and a source naming none admits nobody — which is what an office
declaring no by-position token does in DF, in 24 of its 30 cases.

**Not built, because vanilla declares them nowhere:** sex requirement, creature list, class
list. **Not built, because nothing here writes their input:** the ghost bit and the active
curse. Both kinds are declared absent with the census that establishes it, so "deliberately
absent" and "forgotten" stay distinguishable — and the two censuses are different on purpose. A
dead gate re-arms when a template declares the token, so its guard scans the office files *and*
the office record's fields, there being nowhere else one could be declared. An absent system
re-arms when the system arrives, so its guard scans the code: half a system is a field, a flag
or a call named for one.

~~**A finding this gate list produces before it has a caller:** births write no entity membership,
so as things stand every heir the arm gathers fails the member gate.~~ **Closed by V5.1a.** A birth
copies the mother's affiliation onto the child's draft — DF's civilisation-id copy, which had
nowhere to go until the slot arrived with T3.1 — and the third door writes the
`MEMBER` link in the same call it mints the person, so the two cannot come apart. The father
supplies an id and a genome and nothing else, so a child cannot be born into the wrong parent's
polity even by mistake, and no worship link descends: a god is drawn per figure and never per
civilization (§59.7).

**One membership descends and the founding writes two**, and the shortfall is a carrier and not a
decision. A figure record holds one primary entity, so a child born to a founder inherits the
civilization and not the government of the site she was founded at — the second link the founding
writes has nothing that crosses a tier boundary. It re-arms the day a figure record carries its
whole tie list; until then a heir arm at a site government's seat is refused by the member gate,
which is the same refusal, now for a stated reason rather than for all seats at once.

**And the copy had no source outside a founding's own ten, which V5.1b closes.** V5.1a made a child
take its mother's affiliation; no mother outside a civilization's founding cohort had one. A region
founds settlements with a people and a headcount and no maker, so the whole population three
centuries of pre-history produced belonged to nothing and was refused by the member gate for every
seat of every entity — the same inertness the gate list was built to be distinguishable from, one
tier down. **A founded site's residents are now seeded with the civilization holding their ground**,
read off the territory record at the commit, once, by the founding.

- **Held, not influenced.** §59.11 stamps two things and only the first is ownership. Reading the
  disc instead would hand every village within six regions of a capital to whoever was nearest,
  which is a conquest system's answer reached without a conquest system. The cost is that a village
  outside anybody's held ground still belongs to nobody; it re-arms the day a claim can grow.
- **Contested ground seeds nobody.** `Territory.claimants` is explicit that two civilizations may
  hold one region and that nothing resolves it, so nothing here resolves it either — picking the
  first would make a villager's polity a function of founding order.
- **Two columns, because there are two doors.** A resident arrives through the profession door and a
  child through the birth door, and the commit report counts them apart: a seed reaching one and not
  the other is a first generation that belongs to something and a second that does not, which is a
  lineage the heir arm walks off the end of one hop from the throne. Both are asserted off zero.
- **A beast is not a resident.** It comes out of the wilds and pays nobody (§A6.5); an affiliation
  would be the first thing this world had said about whose people a monster is.
- **One writer, and a scan says so.** The play path commits against `RegionOwners.nobody()`, so
  somebody recruited in year 305 belongs to nothing. That is a stated shortfall with a re-arming
  condition — live membership, a person joining or leaving a polity during play — and not a second
  writer of the same fact reached by a different route. A second writer would not crash or count
  wrong; it would produce two populations founded on two rules, and the only symptom would be that
  the heir arm's answers stopped being explicable.

---

## 7. The residue cascade (§60.5)

### 7.1 Tier 1 is not built, and the entry gate is why the guard matters

Tier 1 draws candidates from the appointer's own promises of office. We have no agreements, no
intrigue perspectives and no promises, and there is no proxy: the mechanic is that the office
goes to someone who was *owed* it, and every substitute available today drops exactly that.
Same refusal as holy relic minting.

The danger is the entry gate. **If an office declares an appointer, tier 1 runs and tier 2 is
not reached.** An office declaring an appointer in a world with no agreements is permanently
and silently unfillable. So:

- no shipped office template declares an appointer;
- **a source scan asserts that, and it is written before the templates**, so the day one
  declares an appointer the build fails rather than a seat quietly staying empty forever;
- the trigger that unholds this is an agreement or promise system.

The landed-title detour is held on the same terms: it needs holdable-land links with no
counterpart here.

**Built by V7.1 — which is to say, deliberately not built, and the guards are the deliverable.**
Tier 1 has no arm, no stub, no field and no proxy condition. Two guards hold it shut and they are
different kinds of statement: `NoOfficeDeclaresAnAppointerTest` is green and says the token is
nowhere — not in a shipped template, not in `src/main/java`, not through the loader's whitelist —
and `TierOneIsHeldOnAnAgreementSystemTest` is red and says *why that has to stay true and what would
change it*, in the form `NothingHeldIsForgottenTest` keeps for the four held branches of Artifacts.
Same refusal as holy relic minting, now with the same shape.

**The loud failure is at the loader, because that is the only door the token has.** The entry gate
cannot make the choice §1.4 describes: `Office` carries no component an appointer could live in, so
no office value in any world this tree can build declares one and there is nothing for the gate to
branch on. A runtime branch would first require the field, and the field *is* the half-built arm the
scan exists to catch. So the refusal moved one layer earlier and one layer louder — a pack declaring
the token fails the load, naming tier 1, naming the agreement system that closes it, and saying that
there is no proxy — rather than loading into a world where the office falls through to tier 2 and a
roster draw is quietly substituted for a promise nobody made. **Held is refused differently from
misspelled**, and both messages are asserted: `precedance` is somebody reaching for a field that
exists and gets the list of accepted fields; the appointer token is understood perfectly well and
refused on purpose.

**The two per-seat entry gates the cascade needs were already placed, and V7.1 is where that was
established rather than assumed.** *Active* is asked once, at Pass B's enqueue (§4.2, `SeatScan`), so
an inactive seat is not on the worklist the residue walks at all; and it is asked a second time
structurally, by `Opening`, which refuses to be constructed around one. No draw rides on either,
which is the property §1.4 is about. *The tier choice* is the paragraph above. The throttle roll
(§8.4) and the landed-title detour are absent with their own censuses. So **a cascade bound to
`SeatFill#byCascade` opens at tier 2 unconditionally**, and that is a fact about this build rather
than a simplification of DF: the day an agreement system lands, the token becomes a field, the branch
becomes real, and the marker that has been failing since V7.1 is what says so.

### 7.2 Tier 2 — the entity's roster

Pool: alive, not a child, no office held, no mercenary/slave/prisoner link to this entity, not
a religious profession unless the entity is a religion. Ghost and curse have no counterpart.

The class and creature lists are empty, so **the fast path is the only path**, and the fast
path does not call the eligibility predicate. Building the slow path would be building a
branch nothing takes. Named absent with its re-arming condition: the day a template declares
one of those four lists, the slow path is owed.

Pick: uniform, `n <= 1` taken deterministically with no draw. Winner erased from the pool.

**Built by V7.2.** `RosterTier.pool` builds the pool and `RosterTier.fill` takes one out of it, the
way the walk and the pick sit beside each other in the heir arm. The pool comes off `Roster` — the
entity's own people, living and dead, satisfied by `WorldHistory#rosterOf` — and **membership is not
asked of it**, because a figure that reaches the tier is on that roster by construction and one that
is not is unreachable from it. The tier takes no `Offices` and wants none: precedence is the gate
list's rule, and a tier that could resolve a rank is a tier that could start comparing them.

**The filters are the pool builder's own and the predicate is not called**, which is the fast path
rather than a shortcut — asserted on the source, because a tier that ran the gate list would answer
identically for every world this tree can build. What is shared with §6.2 is two *readings* rather
than two gates: what counts as a religion (one definition, or a priest is eligible on one path and
refused on the other for the same seat) and where a people's childhood ends (the race file's own
`adult_age`). The slow path is absent with its census: no office record field the four lists could be
declared in, and nothing in the build naming an allowed or rejected one.

**The mercenary, slave and prisoner exclusions have no tie to read**, which is a code absence and not
a data one: `EntityLinkKind` ships member and worship because those are the two the founding writes.
The guard is the enum's own census plus a scan, and it re-arms on a link kind rather than on a
template.

**The erasure is the office filter, not a second structure.** DF removes the drawn figure from its
pool vector; ours is rebuilt per opening off `Opening#seats()` as they stand *at this point in the
pass*, so the figure the residue seated two seats ago is holding an office by the time the next seat
asks and the filter that keeps officeholders out is what erases them. One rule doing both jobs rather
than a vector and a rule that have to agree — and it is what §4.4's one body buys.

**And the pick is the third writing of §10.1**: one candidate taken deterministically with the stream
untouched, more than one a uniform draw over the pool, never a score, never the first eligible and
never roster order, which is §2.2 in the place F3.2 was wrong.

### 7.3 Tier 3 — mint from the population

Collect the entity's sites. **One uniform draw, no retry** — if the drawn site cannot pay, the
seat is abandoned for this pass and retried next year. Not "try the next site": the absence of
a retry is what makes a seat's fill a function of one draw rather than of site-list order.

Debit: settlement headcount, then the population count. DF debits the count at index 0 rather
than indexed by race; our population is a scalar with a race tag, so index 0 is the only count
and we agree **arithmetically**. Recorded as agreement, not identity.

Mint: race from the settlement's spec, adult band with no seniority bonus, sex derived from
the id as everywhere else in this tree, birth year stamped, membership written. This is
F3.2's promotion door, which already debits and already draws its age from the founder band.
What changes is that the site is chosen **inside** the pass by a draw rather than resolved
before it — a rework of F3.2's "the site is required rather than optional, resolved before the
pass is asked".

**Built by V7.3.** `MintTier.fill` collects the entity's sites, draws one, and either mints out of it
or leaves the seat. It lives in `com.dwarfcraft.sim.vacancy` because membership of that package is
minting rights, which is the split `SeatFill` names: the pass that decides *when* a seat is filled
may not be able to mint the person who fills it.

**The no-retry rule is asserted twice, and the second assertion is the one a retry cannot survive.**
The behavioural half is a two-site entity with one settlement drained and one full, which must answer
with nobody a share of the time — a tier that walked on fills that seat every pass. The arithmetic
half is *two* drained sites, which must cost **exactly one draw**: a retry spends a second one
reaching the second site and a loop spends more, and all three tiers return the same empty answer, so
the measurement is against a reference stream rather than against the outcome.

**`Holdings` is the seam, and it is forbidden to filter.** It answers with the entity's sites, the
ones that can pay and the ones that cannot alike. A seam that answered with the payable ones only
would make the drained site unreachable and every draw a guaranteed mint — the retry written one
layer down, where no test of the tier can see it. The site's people is on the same seam rather than
beside it, because the debit will not accept a race the site does not hold: a site drawn from one
source and a race read from another is a thrown accounting error at the mint.

**The site draw obeys §10.1 like every other pick**: one site is taken deterministically with the
stream untouched. Rule 1 is stated for the heir arm *and the tiers*, and this is a tier; rule 3's
"one draw" is about the absence of a second, which is what the two-drained-sites measurement pins.

**The preimage of a promoted figure's id widened from a civilization to an entity** (`FigureId.ofEntity`),
because the cascade is typed on `EntityId` and a site government is the same thing to a seat. Nothing
derived before it moved — a `CivId` hashes exactly as it did — so no id in any existing save changed.

**A god is declared absent.** F3.2's arm drew one from the civilization's pantheon; a pantheon is
derived from a civilization and this tier is handed an entity, so writing one would mean deciding
what a site government's gods are. §7.3 enumerates what the mint writes and a worship link is not on
it. Re-arms on a pantheon reachable from an `EntityId`.

**Nothing calls it yet**, and F3.2's `VacancyPass` still stands beside it: both build `Promotion`, the
mint call-site guard names both files, and it goes back to naming one on the day the cascade is bound
to `SeatFill#byCascade`.

### 7.4 Precedence

An int on the office template. Lower is more senior. Every shipped office declares one.

Two uses: the sort order of §4.1, and a rejection — a candidate holding an office of
precedence at or above the target is refused, so figures only move up.

**And a trap worth writing down:** with least-senior-first ordering, the precedence rejection
and the "holds no office" pool filter agree on every case our tree can currently produce.
They are not the same rule. The guard asserts each against its own producer.

### 7.5 Tier 4

Advance to the next seat. No parking, no flag, no gate relaxation. The seat stays vacant and
is retried next pass. Asserted as an outcome that writes nothing, because "nothing happened"
and "the pass did not run" are the pair this project keeps having to tell apart.

**Built by V7.4, which is to say the cascade is bound and tier 4 is the line that is not in it.**
`WorldgenFill` is both arms of `SeatFill` — the declared rule (§6) for a seat something pushed, tier
2 then tier 3 (§7.2, §7.3) for one nothing did — and `byCascade` hands back whatever tier 3 answered.
An absence reaches the pass as the empty install. **There is no fourth arm returning empty**: a
fourth arm is the same behaviour with a place for somebody to hang a parking list, a flag or a retry
counter on later. It lives in `com.dwarfcraft.sim.vacancy` for `MintTier`'s reason — it calls the
tier that mints, and membership of that package is minting rights — and it carries the year's stream,
because `SeatFill` takes none on either arm and the pass body spends nothing.

**The DF contrast is deliberate rather than a simplification.** DF's *live-play* office router parks
a failure in a candidate list and comes back to it; the worldgen function this is does not. Building
the parking structure here would be importing the other function's shape into the one we are running,
and the retry we do have is a property of the seat record — still vacant, still active, so Pass B
scans it as a vacancy again — rather than of anything the pass remembers.

**The absence is asserted against a producer and by whole-record comparison.** The real cascade is
bound to the real pass over a world that genuinely has nobody: a roster of one corpse and one child,
so tier 2 builds its pool and rejects both, and one settlement drained to zero, so tier 3 draws it
and cannot pay. `SeatFill.NOBODY` on the same pass gives the same empty year and proves nothing. What
is compared is the entity as a whole `Polity` and the world as its four stores encoded whole — so a
figure, a tombstone, a debit, a link, an incumbency or a bit on the seat all fail it, **and so does
the write nobody thought to look for**. The same class credits the settlement back and requires both
comparisons to move, because an absence asserted with no exercise of what replaces it is green in
exactly the broken world it was written to rule out. A year in which every tier declines also spends
**no randomness at all**, measured against a reference stream (§10.1, §11).

~~**Nothing wires it into a shipped world yet.** `Succession#arms()` still answers `SeatFill.NOBODY`;
the scope that hands a pass a ledger, a chronicle and the year's stream is §11's census work.~~
**Wired by V7.5.** `CivSuccession` is the world tier's succession, assembled out of the stores a
founded world already keeps, and its `arms(random)` answer with `WorldgenFill`. The stream is a
parameter on `arms` rather than a field on the scope, because a scope outlives the year and a fill
does not. The seats and the queue — the only two components of a `Polity` that cannot be recomputed —
go in `SeatBookData`, always-resident for the link store's reason. Tier 3's settlements come from the
site link book (`SiteHoldings`), which is the entity's own live ties and **not** `holding()`: at year
1 the *government* owns the site and the civilization holds the capital tie, so an ownership-shaped
holdings answers nothing for every civilization in the world. With it wired, F3.2's `VacancyPass` has
no reader left and was deleted, and the mint call-site guard names one file again.

---

## 8. Requirements, supersession and the throttle

### 8.1 Nothing un-qualifies

Once met, a requirement bit is never cleared. This was established exhaustively — set sites
only, zero clear sites, in any encoding, while the neighbouring active bit does have clear
sites. Sticky by design. A settlement shrinking never un-seats anyone.

### 8.2 Population requirement — built

We have settlement populations, so the input exists. Each office template declares a
threshold; Pass B sets the seat active when the settlement crosses it, and never clears it.

### 8.3 Supersession — the bit and the skip are built, the setter is held

An office is retired when a *different* office's requirements come up: the superseded office
is flagged, deactivated, and its holder formally demoted. The flag and Pass B's skip are
built. **The setter is held with a trigger — a template declaring a superseding office** —
because a ladder of offices where a town growing produces a baron is a data decision this
entry should not improvise. Held work gets no fields it does not already need and no stubs.

**The flag is per (entity, office) and not per seat, settled by V1.2.** A seat is the obvious
place for it and it is the wrong one: the skip's strongest case is an office superseded before
anybody ever materialised a seat for it, and on a seat-carried flag that case cannot be
written down at all. So Pass B is handed the entity's retired office ids and skips them
before it counts anything — no seat, no queue entry, and no stamp when they are the whole
roster.

### 8.4 The throttle — declared absent

The throttle reaches exactly one case: a site government of a market-less site, in worldgen,
on an office not flagged chat-worthy. We have no markets, so the generating condition is
absent and every pass is effectively forced. **Not built.** Building it would add a roll whose
branch is fixed, and the roll is not taken when forced, so not building it consumes no
randomness and diverges nowhere. Re-arming condition: markets.

---

## 9. Deliberate absences

Each is declared so that absent-by-decision and absent-by-oversight stay distinguishable.

| Absent | Why | Re-arms on |
|---|---|---|
| Tier 1 | No agreements or promises; no proxy preserves the mechanic. Guarded twice: a green scan that the token is nowhere, and V7.1's red marker naming the closer | An agreement system |
| Landed-title detour | No holdable-land links | Landholding |
| Elected arm | Does not exist in the worldgen function at all | Live-play office routing |
| Sex, creature-list, class-list gates | Zero vanilla declarations | A template declaring one |
| Tier 2 slow path | The four lists are empty, so the fast path is the only path | The same |
| Ghost gate, curse gate | No ghosts, no curses in this tree | Either system |
| `CAN_LEARN` caste gate | No castes at all, so there is no file it could be declared in | Castes |
| Throttle roll | No markets | Markets |
| Supersession setter | No office ladder declared | A superseding office |
| Espionage intrigue plot on install | No intrigue system | Intrigue |
| Plotter registration on install | Same | Same |
| Silent overwrite on install | Unreachable here; divergence argued in §3, unbuildable since V0.3 | — |

---

## 10. Randomness discipline

Three rules, all verified, all reproducible or the census in §11 goes red:

1. **A single candidate consumes no draw.** Both in the heir arm and in the tiers.
2. **Every multi-candidate pick is uniform over the pool**, never scored, never
   first-eligible.
3. **Tier 3's site is one draw with no retry.**

The seat order of §4.1 is what decides which seat spends the first draw, so getting the sort
direction wrong moves every draw in the pass without changing any count. That is the
bond-drift class exactly, and §11 is what catches it.

---

## 11. What this entry owes at close

- ~~**A succession census**, in F5.1's shape: worlds founded through the production path, run
  forward, compared entry by entry against a checked-in file of `(year, entity, office, seat
  index, arm taken, incoming figure)` and nothing derived. Regeneration behind an environment
  variable. A red census is a finding.~~ **Built by V10.1.** `SuccessionCensusTest` over
  `census/succession.properties`: 402 fills across 300 years of the shipped world tier's nine
  civilizations, compared whole-run on every build, regenerated behind
  `DWARFCRAFT_SUCCESSION_CENSUS`. Three fields sit beside the six, none of them a fold over the
  others: **which gate refused on the heir arm** (§6.2's reason rather than a boolean, because an
  empty search is "no children", "all dead" and "all refused" at once), **the tier 2 pool size**
  (an empty pool and a pool that refuses everybody both produce a mint and the identical row
  otherwise), and **the draws each fill spent**. The world is production's — the observer wraps
  the real `WorldgenFill` rather than restating it, and spends nothing — and
  `theObservedFillRunsTheShippedWorld` is what keeps that true.
- ~~**The five-hundred-year measurement is revisited, not silently inverted.** It currently
  *asserts* that every civilization dissolves and fails if one survives. That was correct
  output for a world with no succession. Re-measure reign lengths, ages at seating, and how
  many polities are alive at year 300 and 500.~~ **Done by V10.2, and the old world is the
  control rather than the deleted assertion.** `whatAFiveHundredYearWorldHoldsAtTheEnd` is gone
  from `RulersDieOfAgeTest`; `TheFiveHundredYearMeasurementTest` runs the same founding twice,
  and the old empty end is now asserted on the run with `Succession.none()` under it — so a
  survivor is a finding about the pass rather than a number somebody refreshed. **Six of nine
  polities are alive at both year 300 and year 500** against nought and nought on the control,
  36 seats standing with 24 held, over 461 tenures. Reigns and ages at seating are reported and
  not pinned: goblins reign 1/10/19 and are seated at 4/11/19, dwarves 1/52/128 and 36/100/151,
  elves 10/90/229 and 74/171/303 (min/median/max). The three polities that fall are the three
  settlements the census shows drained to zero — the drain is what ends a civilization now, not
  age. What is asserted is the mechanism: seats change hands, nobody is seated below their
  people's adulthood, and a civilization the record calls standing is one with somebody alive on
  its roster.
- ~~**The headcount drain.** Tier 3 withdraws from settlements. Measure how much over 300 years,
  per rung of the ladder, because this is the door that refills the marriage pool and the
  births ceiling is measured broken.~~ **Measured by V10.3, off V10.1's census.** **431 withdrawn
  of 908 established across nine settlements = 90 the founding took + 341 the promotions did** —
  ten a settlement at year 1 (§S3.3.1's officeholder and the nine founders beside him), and one
  a mint after that. **The denominator is nine settlements, not the world's 614 sites**: succession
  reaches only a civilization's own sites (§7.3), and this world's nine each hold one, so a
  promotion draws from a pool of one site with no second to fall to. **Three of the nine are
  drained to zero** — 94/94, 105/105, 99/99 — and those three are where **the 72 empty offers and
  the 12 vacant seats at year 300** come from: tier 3 has nobody left to sell, so tier 4 exits. The
  12 are exactly the four seats each of the three fallen polities, against 24 held by the six
  standing, and the other six settlements keep between 65% and 86% of what they established.
  **This is a rate, not a ceiling**: the three that drain are the three goblin civilizations, and
  **268 of the 341 mints are theirs** — which the rows and the pools' own counter agree on
  independently. A goblin reign has a median of ten years against the dwarves' fifty-two (V10.2's
  reign table), so each of their four seats is re-sold about every twelve years while a dwarf seat
  is re-sold twice a century. **The drain is fast turnover meeting a settlement that establishes
  slowly**, not a demand no settlement could meet. **Carried forward:** what the rate should be is not answerable here. A settlement
  establishes about a hundred people in three centuries, one every three years; a goblin
  civilization asks for one a year and gets three centuries out of a stock that size, which is the
  arithmetic behind all three of them ending at exactly zero. Whether that is the drain being too
  hungry or the settlement growing too slowly is a question for whichever entry takes site
  population on, and it should be re-measured there rather than tuned here.
- ~~**Arm shares.** How many seats are filled by heir, by tier 2, by tier 3, and how many stay
  vacant. If the heir arm is under a few percent, that is a finding about our office templates
  rather than about the mechanism.~~ **Measured by V10.3.** Over **474 offers: heir 0,
  by-position 0, tier 2 61, tier 3 341, and 72 left empty.** **The two zeroes are not the same
  zero and are not interchangeable.** The by-position zero is **§1.2's shipped behaviour rather
  than a gap**: the arm requires a candidate to already hold one of the office ids the position
  names, and no shipped office names a source, so the arm admits nobody by construction — it is a
  gate with no producer, written down on `Office` and not a template somebody forgot to fill in.
  The heir zero is a **world-tier fact rather than a template one**: the arm was taken 19 times,
  on the two hereditary offices (12 monarch, 7 druid), and every one of those 19 reads
  `no_children` — never a gate refusal, never a dead child. The §11 worry this bullet was written
  around is therefore answered in the negative: **the office templates and the gate list are not
  what is keeping the arm at zero, the absence of descent at the world tier is.** What this census
  cannot settle is whether the arm ever fires in production, where `CivSuccession` is handed the
  server-wide relation ledger; that turns on whether a region-tier birth ever writes descent for
  somebody on a civ roster, and it is worth answering before the arm is judged. The **341 tier 3
  fills are 85% of every fill**, which is §1.2's "the cascade is the main road" measured, and
  **every one of them met a tier 2 pool of exactly zero** — not once did the pool hold people and
  refuse all of them, which is the reading that makes the mint rate a population fact rather than a
  filter fact and hands the finding back to the drain above.
- ~~**Draw-count parity.** A run where every civilization has exactly one candidate for every
  seat must consume no randomness in this pass at all.~~ **Asserted by V10.4.**
  `AParityRunSpendsNoRandomnessTest` runs the whole body — drain, residue, resignation recursion
  — over an entity whose every seat has exactly one taker, through the real `WorldgenFill`, and
  requires the stream to sit where it started. The per-arm halves of §10.1 each had a test; this
  is the run-level claim none of them makes, and it covers the walk as well as the arms. Tier 4
  is in the same pass, because a draw spent discovering a seat is unfillable would be spent in
  exactly the years a polity has nobody left. The control is one extra candidate, which moves the
  stream. Tier 3 is the named exception and is held over `Holdings.none()` here: the site pick
  obeys §10.1, but the mint after it draws a name and an age — which is why the census's 341
  mints spend four draws each while its 7 single-candidate tier 2 fills spend none.

---

## 12. Open questions carried forward

- The six unverified items in §1.9, restated verbatim rather than summarised.
- ~~Whether `Incumbency` survives §3's reconciliation or is replaced by the seat.~~ **Answered
  by V0.2: it survives, because it is dated and the seat is not.** The seat carries the current
  holder and the last holder — two figures, no years, overwritten in place at every succession —
  and that is what the pass reads and writes. `Incumbency` carries a holder and the `Span` they
  held the office over, appended and never rewritten, which is what answers a year-40 query while
  global history sits at 300 (§A8.1). Neither can produce the other: a seat keeps exactly one
  predecessor, and in a ledger of tenures "nobody holds this" and "no seat was ever materialised
  here" are the same absence, which is the distinction §2.1 says is load-bearing. The overlap is
  one fact, current occupancy, stated in both on purpose and written from one place, the way
  `Reign` and `Incumbency` already are at the founding.
- ~~Which of our annual stages the per-civilization and per-government steps sit at, and whether
  the drain at their head reproduces the one-year interregnum without a second mechanism.~~
  **Answered by V3.1: stage 5 of §A4 and directly after it, and yes.** `PerCivStage` replaces the
  no-op that has held the `per_civ` name since §A4.1 and `PerGovernmentStage` follows it, both in the
  step phase; the deaths are in the universal phase below them. Nothing was added to make the year of
  vacancy happen and nothing could be removed to make it shorter — a figure dying in year N dies with
  that year's steps behind them, and the drain that meets their seat is the head of the same entity's
  step in year N+1. The government's step comes after the civilization's, which buys exactly one
  thing: a monarch crowned at the civ step who was already a mayor is succeeded in that hillock in
  the same year rather than the next. What it does not yet buy is the resignation itself — the reach
  is the caller's link walk and a civilization holds no link to the governments it founded (§S3.5.1),
  so that seat is ended by that government's own pass rather than by the promotion, and the walk
  arrives with a government store.
- ~~Whether office templates are per-race, per-civ-template or shared — this entry needs a
  precedence value and a population threshold on each, and the table's shape is not decided
  here.~~ **Answered by V0.1: shared, one table keyed by the id a roster names** (`dwarfcraft:office`,
  loaded like every other registry in the tree). The data decided it rather than taste — the
  diplomat is named by two rosters, and precedence is read from the id alone at fill time, so a
  per-template copy would let two civilizations hold one office at two ranks with nothing able to
  reconcile them. A roster naming an office no pack ships still dereferences to an absence rather
  than failing the load (§S3.6.3); what stops that being silent is a test over the shipped data,
  not a cross-check between two loaders that have no ordering between them.
