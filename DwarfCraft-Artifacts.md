# Artifacts — named objects, claims, and where the world thinks they are

*Section numbers here are local. They take an `S`-prefix when the system is filed
against the systems map.*

---

## 1. What an artifact is

An artifact is an ordinary item that something happened to.

It is not a better item. It has no stats, no powers, no durability advantage, and
no bond to whoever carries it. Physically it is exactly the item it was before.
What it has is **a name, and a record of itself in the world.**

Three things exist together:

1. **A flag on the item.** One bit, set once, never cleared while the item exists.
2. **A reference from the item to its record.** So any stack in the world can
   answer *am I something, and which something*.
3. **A record in a world-global registry.** The name, who made it, who claims it,
   where it is, and where the world thinks it is.

*That is the conceptual shape, not the storage.* The flag and the reference are
**one component holding the record's id** — presence is the bit, value is the
reference. *Flagged with no record* is therefore not expressible, which is better
than two fields and a guard policing the gap between them.

**The latch is consequently the absence of a remove path**, not the absence of a
clear. A removal is the same defect as a clear, and a scan that only looks for
writes cannot see it.

The flag and the record are minted together in one operation and destroyed
together. There is no state where an item is flagged with no record, or a record
points at nothing. **One minting function, no second door** — enforced by a source
scan asserting nothing outside that function writes the flag, in the same shape as
the literature system's third-door guard.

### 1.0 A named object need not be a work

The record covers two kinds of thing: **a text**, which carries its work and stays
findable by it, and **a thing**, which travels as a bare identifier.

The distinction is tagged on disk and closed — there is no third shape. A thing
carries an identifier rather than a resolved item so that **the registry stays
parseable without a world loaded**, which is what lets tooling and tests read a
save that has no server behind it.

### 1.0.1 Names come from a register chosen by the occasion

A name is stored as *which register, which line* — the same shape as a work's
title, and therefore not a second field.

**Which register is chosen by why the naming happened, never by what was named.**
A lookup keyed on the object would be *what is this thing like* wearing a
different hat, and that is the sweep §1.1 exists to forbid.

Objects and works do not share a register. Book registers read as books down to
the line, so an object drawing one reads as a book somebody wrote rather than as
an object with an unusual name. The lookup takes a per-occasion register first and
a general object register otherwise, so a new voice — relics, regalia, weapons
named in war — is a new file and no code.

**An object with no name is not a state this system has.** Untitled is a designed
outcome for a letter; for an object a missing register is a fault, and it fails at
the mint rather than producing a nameless record.

### 1.1 Naming is a consequence of an event, never a property of the object

Nothing becomes an artifact by being good. Nothing is promoted because it is
valuable, well-made, rare, or old. **Something happens that deserves a name, and
an object is named** — and in most cases the object is created for the purpose in
the same breath as the event that names it.

This is the load-bearing rule of the whole system and every trigger obeys it. It
is also what makes the system cheap: nothing ever recomputes artifact status from
an object's properties, so no sweep, no re-evaluation, and no ordering problem
between the object's history and its status.

### 1.2 Artifact status and quality are separate axes and must never merge

An item has a **quality** from 0 to 5, and it separately either **is or is not an
artifact**. A masterwork sword is usually not an artifact. An artifact is often an
ordinary item that someone named.

These display as two distinct properties. They are never combined into a single
tier label, never shown as a sixth quality grade, and never sorted onto one axis.
Conflating them is the single most common misreading of this kind of system and
it is a one-line mistake to make in a tooltip.

---

## 2. Physical quality

**Held — blocked on skills.** Recorded here so the shape is not re-derived later.

Quality is rolled once, at the moment an item is crafted, from two inputs and
nothing else: **the crafter, and which skill the job used.** No workshop, no
material value, no world state, no room quality. It is a pure function of one
agent's stored numbers plus randomness, which makes it cheap to compute and
impossible to recover from the item afterwards — so it is stored, along with the
crafter's skill level at that moment.

*Storing the skill level is free provenance.* "Made by a competent hand" is
answerable from the item alone, with the maker's identity unresolved — which
matters here, because makers are tombstoned and a maker may be nothing but a name.

### 2.1 The roll

The score is a base draw plus a skill term plus small attribute terms, scaled by
the crafter's condition, then two flat bonuses:

- **Base:** one uniform draw.
- **Skill:** two independent draws over a range proportional to skill level.
  **Two draws, not one.** This makes the distribution triangular rather than flat
  — a skilled crafter is *reliably* good, and both tails are rare. Collapsing this
  to a single draw of double the width gives an identical mean and a completely
  different game, and every test of the mean will pass.
- **Preferences:** a flat bonus if the crafter personally likes the item type, and
  another if they like the material. **These are personal likes, not material
  tiers** — a smith who prefers iron gets the bonus on iron and nothing on
  diamond.

### 2.2 The ladder, and the coin flip at the top

The score maps to a tier through fixed thresholds. **The top tier is a two-way
branch, not a bonus:** above the highest threshold, a one-in-three roll gives
tier 5 and otherwise gives tier 4. Failing it does not mean *no upgrade* — it
means tier 4.

**There is no score at which quality stops being random.** Mastery raises the rate
of exceptional results and never produces a guaranteed one. This applies to any
tier ladder this project ships, not just this one.

### 2.3 Crafting trains inside the roll

The same operation that rolls quality awards the skill experience and the
attribute improvement points for the attempt. One call, no separate hook, so
*forgetting to grant experience* is not a reachable state.

### 2.4 Written works do not use this

A written work's physical carrier has no meaningful quality — it is stamped at
zero and never rolled. A work's merit is a separate value on the work itself,
covered by the literature system.

That merit is currently a draw shifted by how many works its author has already
composed, and **that is a divergence with three known problems**: the shift is
unbounded where it should decay, it saturates the top tier after roughly thirteen
works, and it has no noise floor, so an author's first work can never be
plausibly bad in the way a novice crafter's first sword can. All three resolve the
same way — shift by practice that decays rather than by a tally that only rises —
and all three are blocked on skills existing. **Filed as a named divergence with
its unblocking condition, not as a constant to re-tune.**

---

## 3. The record

### 3.1 Shape

The record is a self-contained world fact. It holds:

- an identity and a generated name — **the existing title, not a second field**.
  Whether that generator reads correctly for objects that are not works is open
- **a creation event** — maker, site and year, each of which may be absent, but the
  event itself may not. A record with no creation is an old save, not a state
- **three lists of bare ids** for who claims it
- **where it is** — one exclusive location
- **where the world thinks it is** — a separate, frozen snapshot
- fame counters, once anything accrues them

*The registry is the existing artifact ledger, not new storage* — it already holds
named objects keyed by id, and a second registry would give every object two
records and two places to be.

Its **only pointer to another object is the item it names.** Everything else is
bare ids resolved on demand. There is no pointer to a civilization, a religion, a
site, or a figure.

### 3.2 Affiliation lives on the claimant, mirrored back as ids

A record does not say *I am the heirloom of family X*. The family's own record
says *I claim this artifact, as an heirloom*, and the artifact keeps that family's
id in a list.

Answering "whose is this" is therefore an **outward walk**, and for family claims
it is two hops: id in the list → resolve the claimant → read the claim type off
the claimant's record.

This is the property that makes the whole system survive our architecture. Regions
found lazily and independently; sites realise and unrealise. **A region can drop
and rebuild the claimant side without the artifact record meaning anything
different.** A record with unresolvable claim ids is not broken — it is an object
whose claimants are not currently loaded, or are dead, and both render through
tombstones.

### 3.3 Nothing is repaired, and nothing is recomputed

When a figure is culled, the records referencing them keep the id. Readers tolerate
a failed lookup and drop the clause. There is no repair pass, no back-reference
fixing, no refcount, and no lineage table.

**Each record type declares its own relationship to culling, and the default is
survive.** A record opts in to being invalidated; it does not opt out. Adding a
new record type means answering one question about that type, not amending a
central policy.

*Consequence worth knowing:* fame is computed from an object's own log of what it
killed, and those victims are looked up live. Once a victim is culled, that kill
stops counting. We tombstone rather than delete, so **our named objects keep
qualifying where an unmodified version of this design would silently stop** — a
divergence created by a system already shipped, not chosen here.

---

## 4. Claims

A claim is why someone wants an object. It is not ownership — **anyone can
physically pick up any artifact regardless of who claims it.** Claims produce
motivation and nothing else.

### 4.1 Four types, held by three kinds of claimant

| Type | Held by | Meaning |
|---|---|---|
| **Symbol** | A civilization, against a specific office | Regalia. The crown *of the office*, not of the person holding it |
| **Heirloom** | A family, keyed by its head | Passes down a line. **Held — see §4.4** |
| **Treasure** | A figure, personally | Mine, because I want it |
| **Holy relic** | A civilization | Sanctified. **Held — see §9.2** |

### 4.1.1 A claim is one span, and its shape refuses bad pairings

A claim names a claimant, an object, a type, and the span it has been held for.

**The claimant and the type must agree, and disagreement is unrepresentable.** A
figure cannot hold regalia; regalia attaches to an office and not to whoever
currently fills it. This is refused where the claim is constructed rather than
validated afterwards, so it cannot exist in memory or on disk.

**Renouncing closes the span. Re-claiming reopens the same claim** and keeps the
year it was first filed — one claim is one span, not a log of changes of mind, and
the gap in the middle is deliberately not recorded.

*Write order is part of the design.* The claimant's own row is written before the
mirrored id on the object. A torn write therefore reads as **an object nobody
claims** — benign, and indistinguishable from the truth — rather than as a
claimant that cannot be resolved, which is the same shape as an unloaded claimant
and would teach readers to tolerate real corruption.

### 4.2 What each type produces

The type is read **once, at the instant a motivation is created, and then
discarded.** Nothing downstream carries it; the goal or plot that results holds
only the object's id.

- **Treasure** drives *repatriation*: a civilization hauls home what it claims as
  treasure, moving the object between sites and dating the move. This is a real
  producer of movement during the founding.
- **Treasure and Heirloom** drive *theft plots*: a figure forms an intent to
  acquire the object. Heirloom additionally requires a living owner.
- **Symbol and Holy relic produce no motivation at all.** Nobody plots to steal
  regalia. This is a strange and specific fact and should not be smoothed over
  into "all claims generate goals."
- A separate **recovery** goal exists, dispatched at the army level against an
  object's *believed* location — so a force can march on the wrong place.

### 4.3 Recovery targets belief, not truth

This is the point where the belief layer becomes behaviour rather than flavour. A
faction acting on a claim acts on **where it thinks the object is**, which may be
years stale. Raiding an empty ruin because the last thing anyone heard was wrong
is a correct outcome, not a bug.

### 4.4 Heirloom is held

A claim is an heirloom if the claimant's kind **has families** — breeds in pairs
and is capable of learning — and a personal treasure otherwise. The test is
evaluated at claim time from race and caste, never stored, so it is not a
migration when it lands.

Until races land, **every claim is Treasure.** Nothing mechanical is lost:
Heirloom and Treasure both generate theft plots, and the only difference is which
registry holds the claim.

**Do not close this with a blanket "all figures have families" flag.** That
answer is exactly what the races rework exists to give.

Families are keyed by their head figure, since no family identity exists and
minting one would decide what the rework decides.

---

## 5. Where an object is

### 5.1 Two states a writer may produce, and one that means *unlocated*

An artifact is either **at a site** — kept, or scattered there — or **carried by a
figure**. Those are the two a placement writer may produce, and no writer produces
anything else.

**A third reading exists and is not a placement:** *unlocated*, which is what a
record says when nothing has placed it. It carries two real situations — a save
written before the slot existed, and a holder who lived at no site at all. It is
the absence of the information, not a loose-in-the-world state, and nothing may
write it as an outcome.

The location is a live mutable pair, not a home. It is rewritten routinely.

### 5.2 The two rewrites

Every location change is one of two shapes, and they are opposites:

**Placed at a site.** The site is recorded, the building is cleared, the owner is
cleared, exact coordinates are reset, and a flag is raised meaning *the last thing
that happened to this object's placement was that it was lost somewhere here.*

**Now carried.** The whole site block is wiped, an owner figure is installed, and
that flag is cleared.

That one flag is a genuine state machine, written by disjoint sets of callers, and
it decides how the object is placed when its site is realised: **scattered, put it
somewhere in the site; kept, put it in its building or on its owner.**

**The flag lives inside the at-site state, not beside it on the record.** A field
on the record would admit *carried and scattered* — a combination with no meaning
that every reader would then have to handle. Inside the state it cannot be written
down.

*It is written before anything reads it, which is the one case where that is
correct.* Nothing realises a site yet. But the flag records **which of two things
happened**, and once the moment passes the answer is not recoverable from anything
the record keeps — the migration that had to reconstruct it from the displacement
log is the standing proof. A field nothing reads is a cost; a fact nothing can
re-derive is a loss.

### 5.3 There is no stored provenance

One location slot, rewritten in place. Once a holder dies, the library that
commissioned a book is unrecoverable from the object. **The trail is in events or
nowhere** — which is fine, because the events exist and are dated.

Custody is reconstructed on demand by asking the event log which events reference
this object. It is never stored as an ordered chain.

### 5.4 Who moves things

Each of these is a distinct dated event and a distinct writer of the location:

- **A figure dies carrying it.** It stays where they fell, registered to that
  site, scattered. The single largest source of movement, and it needs no theft
  system.
- **It is handed over.** Someone the dying holder was linked to, living where he
  lived and grown, takes what he carried. Hand to hand — it never touches the
  ground.
- **It is found.** Nobody was there, it lay scattered, and someone who grew up in
  that place *afterwards* turned it up.
- **A civilization repatriates its treasure.** Between sites, dated. **Blocked:**
  nothing attaches a civilization to a site or a figure, so there is nowhere to
  haul it home to.
- **A site is sacked.** Its holdings are destroyed, back to front — conquest burns
  libraries. **Blocked:** needs a conquest in the history and a destruction event
  to record it with.

**The movers compose, so they are one fold over the years rather than five
handlers.** A book bequeathed is then carried by the heir, and what happens when
*they* die is a question about the slot as it stands, not about the mint. Two
properties then fall out rather than being enforced: a producer whose premise has
stopped being true writes nothing, and rows emerge in the order they happened.

**Nothing here rolls a number.** The founding holds no randomness at this stage, so
every choice is a function of what the pass has already written.

**Adulthood is what separates finding from inheriting.** An infant is not an heir;
a finder is someone who reached that age after the loss. Without that they are two
spellings of one event.

**Only what is scattered can be found.** An object in a place's keeping is not
lost, and taking it is theft — which is a plot, and belongs to the motivation
layer rather than here.

*Measured, and this is currently a branch that cannot fire.* In a founded world of
235,274 named objects, 603 rows move — 601 of them *lost, its holder lived at no
site*, two bequests, **and nothing scatters at all**. Finding only picks up
scattered objects, so it has no reachable input. The cause is upstream: nearly
every author still holding a book at death had no home site. **That is a fact about
the founding, not about this layer**, and it is the reason the census task exists.

---

## 6. What the world believes

### 6.1 One census, taken once

At the moment the founding ends and play begins, the world writes down where every
named object is. **That snapshot is never updated again.**

On the first day of play it is accurate — it is a snapshot of the final state of
history, not an early one, so everything that happened across the whole founding is
already in it. It degrades from there, as things move that nobody wrote down.

*The census is the claim ledger's shared prior, not a second one.* The built claim
ledger already expresses what everyone believes absent better information. When
composition lands, the census **seeds** that prior rather than sitting beside it —
two structures answering one question is how this project drifts.

*It is stored; every actual answer is computed on top of it.* We do not track what
every figure believes about every object. We store one snapshot and compose each
knower's answer when someone asks.

**The snapshot is a query over the log, not a copy of the slot.** One rule covers
every state: *the most recent event that named a site, and that event's year.* The
log is read backwards, destination before origin — a site-to-site move names both,
and the arrival is the more current. Something still at a site takes its arrival
year; something in a hand takes the year it left the last place it was seen, which
is one year because the row covers both halves of the move and the snapshot has no
finer resolution.

**Copying the slot would lose more than carried objects.** A place with no shelf
hands a book to its author, and if he outlives the founding, *no row ever mentions
the object at all* — so the failure class is wider than "carried at the instant"
and just as silent. The fallback is the creation event: last seen where it was
made.

**An object no site was ever named for gets no entry — not an entry saying
nowhere.** Absence composes; a floor of nowhere does not. §6.3 makes this the
floor every knower reasons from, so a stamped nowhere is a shared prior actively
asserting the thing is unplaced, which rumour then has to argue against rather
than simply supply.

### 6.2 A belief is composed per knower, in three passes

1. **Seed from the census.** Everyone starts from the same prior.
2. **Refine from that knower's rumours.** Only rumours that have come into effect,
   and only those describing events *later* than what the answer currently holds.
   Later facts win.
3. **Refine from that knower's own sightings.** A knower's own statement outranks
   common knowledge.

**The third pass is thinner than it sounds, deliberately.** First-hand outranks
hearsay *between* holders, but not within one — the belief layer holds one
statement per knower per aspect and stores nothing about how it was acquired.
Ranking a sighting above a rumour of the same date would need first-handness
recorded, and that is the same thing §6.5 discards. The rank is missing because a
decision was already made, not because it was forgotten.

The same composition runs against a civilization's pool to answer *what does this
civ believe*, and against a figure's to answer *what does this person believe*.

**Beliefs are held at the granularity the producers speak in.** Every writer of an
object's location names a settlement, so belief is about settlements. A position
*inside* one is region state re-derived at every realisation — a belief nothing
could produce, and nothing should be able to express.

### 6.3 The census is a floor

**The floor and the escape from it are one comparison, not two rules.** Anything
dated before the snapshot is shadowed — claim and retraction alike. Anything at or
after it answers. Ties go to the knower.

Two people can disagree about where something is, **but only in one direction.**
Nobody can hold a belief staler than the shared prior — the world never forgets
where something was at the end of history. Anyone can be more current, if they saw
it or heard from someone who did.

### 6.4 Rumours can retract, not only overwrite

There are rumour kinds meaning *it is not at that site*, *not in that region*,
*not held by that person*, and *it was destroyed*. A retraction resets the matching
field rather than replacing it. So belief can go from wrong to *unknown*, which is
a state the world genuinely needs and which pure overwriting cannot produce.

**A retraction must come back as itself and not as silence.** Where nothing sits
beneath a belief the two are the same answer; here they are not, because a
retraction that composed as *nothing said* would fall straight back to the census
and the world would re-learn what it had just been told was false.

*Only the site retraction exists.* The region and holder kinds each need a positive
aspect to retract and nothing produces one — each is one aspect and no migration
when a producer lands.

### 6.3 The census is a floor

### 6.5 The date shown is the date of the event believed in

Not the date the knower learned it. *"It was last seen at the fortress in the
autumn of year 112"* refers to when it was there, not when the speaker heard.
Learning-time exists only as a gate deciding whether a rumour is usable yet, and
is discarded after.

### 6.6 What this depends on

**Transmission does not exist yet.** Nothing travels, so nothing sees a ruin and
nothing carries news. The pools and the composition are buildable now and will
answer correctly; what they will answer, until travel lands, is the census.

That is the right order. This system produces **the things worth having rumours
about** — objects that moved during the founding, each with a claim someone could
be wrong about. Transmission with nothing to transmit is plumbing.

### 6.7 Identity awareness, not misattribution

A witness either **knows who they saw**, or **has only a list of appearances that
person was seen under**. That is a binary awareness test at the level of names,
and it is what we implement.

**A witness is never wrong about who they saw.** Appearance-level misattribution
is cut. It would need a face system we do not have, and it is a known source of
difficulty where it already exists on the book side.

---

## 7. Destruction and immunity

### 7.1 The rule

**Attrition can never destroy a named object. Events always can.**

Deleting history at random is unacceptable; deleting it because something happened
is the point.

### 7.2 We get that protection differently

Artifacts here **wear like any other item.** No durability immunity, no fire
immunity. Enchanting remains the only source of increased power in this mod, and
an unbreakable item is a stat.

This is a deliberate divergence and the argument is that **we already have the
protection by another route**: the record is independent of the item and outlives
it. The reason the immunity exists elsewhere is that the record and the item share
a lifetime there, so wearing out the sword deletes the story. Here it does not.

When the item is destroyed, the record survives and the object becomes a thing
that *was* — nameable, discussable, findable in books, with a dated destruction
event. That is a better outcome than an indestructible sword.

**Destruction is an account added, never a record removed.** The event goes in its
own slot beside the creation, written once. Everything else rides across untouched
— a burned crown is still named, still made by somebody, still last seen at the
hold, still wanted by whoever wanted it.

*Two readers have to know.* Nothing may displace a destroyed object, and site
listing must skip one — otherwise a realisation puts the burned book back on its
shelf.

### 7.3 Destruction propagates as an ordinary rumour

There is no separate *tell the world it is gone* channel. Destruction files a
retraction into the local pool and travels like any other news. Given §6.1, this
is the only way the world can ever learn an object is gone.

*Local means whoever was there* — the site that held it, or the figure carrying
it. An object destroyed nowhere tells nobody. The hold that held it answers
unknown from that moment; a hermit who never heard still answers with the census,
which is the difference between a retraction and a broadcast.

### 7.4 Attribution is asymmetric between founding and play

The founding records **who** destroyed something and for which civilization. Live
play records only that it happened and where.

That asymmetry is deliberate and general: **history is authored, the present is
witnessed.** The founding is a narrator with full information; play is a world
seen from inside it.

It is enforced by shape rather than by discipline: **the live door has no argument
for a maker**, so attributing in play is not a mistake anyone can make. The founding
has a third form for acts with a place and a year but no named actor — so *nobody
in particular, here, then* is expressible, and an empty event is not.

*And a plausible false event is worse than a missing one.* A creation derived from
where an object currently lies would date every existing object to its present
resting place, and nothing downstream could tell that from the truth. Records
predating the event load without one.

### 7.5 Safety must be declared, not derived

Elsewhere the wear-destroy check has no artifact test at all — it is safe only
because the timer it reads never advances. Called directly, it destroys an
artifact without objection.

We declare the invariant at the destroy path rather than inheriting a safety that
holds because of a fact established somewhere else. Our wear path will have more
entry points, and a guard that holds by coincidence breaks silently the first time
one of them skips the timer.

---

## 8. Copies, transformation, and inheritance

### 8.1 A copy is a new named object

When a work is copied, the result is **a wholly separate artifact**: its own
identity, its own generated name, and its own dated creation. The two share the
text and nothing else.

**The creation records that this volume was made, here, then — not who made it.**
The founding knows places, and at the moment of copying it does not know a person;
where a copyist exists at all they sit on the copy event and are reached by a join.
An earlier draft of this section credited the copyist on the creation, which would
have required the live door to accept a maker — the one thing §7.4 makes
unbuildable. **The doc was wrong rather than the rule**, and *a copy made at
Kragspire in 112* is already the sentence worth having.

**A copy is still a text.** It carries its work and stays findable by it (§1.0).
What changes is what it is *called*: the occasion is *a volume was copied*, not *a
work was composed*, so it draws from the object register rather than the title
register (§1.0.1). **The original is known by its work; a copy is known by
itself** — which is the Content/Carrier split becoming visible in play rather than
staying an implementation fact.

Neither points at the other. The relation between them is held by a third party —
the library's list of what it has copied — so **nothing needs reconciling when a
copy is made or destroyed.** No refcount, no lineage, no repair.

*That third party is load-bearing rather than decorative.* A site's holdings are
its records plus its copy events, and once a copy has a record of its own the
event must stop standing in for it — otherwise the same volume is shelved twice.
Counting the event only where it made no object also buys something the event
alone could never express: **a copy that has since moved or burned stops being
counted where it was made.**

This is a rework of the current copy pipeline, which produces printings of one
work distinguished by a volume ordinal. The change makes finding a copy an event
rather than an inventory result, and both halves already exist: we have a name
generator and we have creation events.

### 8.2 Transformation preserves the name

Where a named item is *transformed into another form of itself* — a diamond sword
upgraded to netherite — **the name and the record survive the transformation**,
recorded as its own dated event distinct from creation, copying, and destruction.

The object is the same object. A player who names a weapon and then upgrades it,
and loses the name, has found a bug rather than learned a rule.

**The transformation is written into a log, not a field** — a thing can be reforged
more than once — and it names both ends. The mod writes the new item's reference
itself rather than trusting the base game's copy: **inheriting the reference would
leave the name looking right while the record described the old form forever.**

*The cut costs something, and the direction was chosen rather than defaulted.* A
named shulker box dyed, a map extended, a firework star faded, a shield decorated —
each of these is a transformation by §8.2's reading, and each currently returns an
ordinary object. **Multiplication is permanent and systemic; a lost name on a
shulker box is neither.** Each closes individually by being added to the
transformation path.

### 8.3 Inheritance is cut

Where a named item is *consumed as material to make something else* — smelting a
named sword into a nugget — **the product is ordinary and the name is gone.**

The mechanic being declined would promote the product and copy the name onto it.
It is the one mechanic in this system that lets a named object multiply, and
everything else here treats naming as something that happens once, for a reason.

**This was not already true, and assuming it was would have been the mistake.**
Smelting is safe by construction — its results are built fresh. But the base game
assembles a whole class of results by applying the input's own component patch to
the recipe's template, through one shared helper, and **two of those recipes do not
consume their input.** Cloning a named book or duplicating a named banner would
have left two live items pointing at one record: the exact multiplication this
section declines, reachable in the shipped game with none of our code involved.

**The cut is made once, at the shared helper**, so it covers the class rather than
the recipes we happened to think of — and a new recipe joining that class arrives
as a failing build naming it, rather than as a silent second copy.

*What is narrowed is a patch, not an item* — a description of something that does
not exist yet. The latch in §11.2 is untouched and *nothing clears the flag*
remains an empty set. **A guard was not weakened to make this fit.**

Enchanting is unaffected — it does not consume the item, so a named weapon stays
the same object and keeps its record.

---

## 9. What creates artifacts

### 9.1 During the founding

These are the shipping half. Each is an event that deserves a name, minting an
object in the same operation:

| Trigger | Generating condition | Producer today |
|---|---|---|
| **Composition** | A figure composes a work | Built |
| **Copying** | A scribe copies a work at a library | Built |
| **Deity generation** | A pantheon is formed | **Held — nothing forms one** |
| **Combat between figures** | Two named figures fight | Needs a producer |
| **Intrigue** | A plot resolves in an object changing hands | Needs a producer |
| **Sanctification** | Worship accumulates at a site | **Held — §9.2** |

Where a trigger's generating condition has no producer, **the trigger is not
stubbed.** Recorded here so *deliberately absent* and *forgotten* stay
distinguishable.

*Deity generation was listed as built and is not.* The annual cycle's religion step
is a declared no-op, and the only other mention of pantheons is the divine tongue
naming them as something it will need. **The naming half exists and the naming half
is not the trigger** — a thing that can be named is not a thing that happens.

**Each trigger stamps the occasion it minted for, carried from mint to install and
never stored.** No field on the record, no migration, and **nothing downstream can
begin deciding things about an object from why it was named** — which is §1.1 held
shut from the other side.

*The founding counts by act, never by object.* A tally sorted by what the records
turned out to be would be the forbidden sweep arriving as a statistic, and it would
answer wrongly here in any case, since both live triggers produce texts carrying a
work.

### 9.2 Holy relics are held

The condition is physical: a threshold of religious infrastructure at a site,
devoted to the claiming entity, checked in the yearly sweep. **Nothing is on the
ground yet, so there is nothing to count.**

A substitute condition was considered and rejected. Every proxy available today —
the civ has deities, the site has a temple in its abstract layer — drops the part
that makes the mechanic worth having, which is that **a relic appears where
worship physically accumulated** rather than where a civilization is nominally
religious.

Closes with site realisation. Costs nothing downstream in the meantime, since holy
relics generate no motivation.

### 9.3 During play — held

Two paths, both blocked, **neither stubbed and neither given fields.**

**A weapon earning its own name.** A two-stage ladder on one accumulation:
familiarity first, then fame. Needs live creatures holding live items with
per-item counters accruing. Nothing walks anywhere yet.

**The player naming a weapon after a feat.** *Design settled — do not
re-litigate.* The game notices the feat and offers the name: you kill something
that matters, and the prompt asks what you call the blade that did it. **The deed
is the game's judgement; the name is the player's.**

This is deliberately neither of the two obvious options. It is not a menu usable
on any item at any time, which makes naming meaningless. It is not a weapon that
names itself, which takes the choice away. Blocked on player-figure binding.

---

## 10. Familiarity and attachment — held

Recorded so the shape is not re-derived.

**One accumulation, two consumers, no interaction between them.**

- **Continuous:** a derived score from time held and times used, scaling how
  effective the item is **in that wielder's hands specifically**. The same weapon
  is genuinely better for a veteran than for a stranger.
- **Latched:** long possession plus repeated use, then a small roll, sets a
  permanent attachment. Attachment is the precondition for a weapon ever earning
  a name.

**Attachment changes what an actor reaches for, never what the item does.** The
naive version of a favourite weapon is a damage bonus. This version is a
preference strong enough that the actor will cross a settlement to fetch it, and
the story writes itself from the behaviour with no numbers shown to anyone.
**Prefer changing what an actor chooses over changing what an actor's choice
does.**

The accumulation counts **combat interactions, not handling** — one entry per item
a figure has fought with, not one per item touched. That is what lets the
structure be insert-only with no cap and no eviction: **the input rate is combat
events.** Any per-entity ledger keyed on frequent actions inherits a pruning
problem this one avoids by construction.

Neither consumer can be backfilled for a figure simulated abstractly. A founding
figure who fought for two centuries has familiarity with nothing, **and that is
correct rather than a gap** — the alternative is inventing a history of use for
someone who was never rendered.

---

## 11. Storage

- The flag is one bit on the stack, set once, never cleared while the item lives.
- The record lives in a world-global registry, keyed by id, sorted for lookup.
- Claim membership is bare ids on both sides, resolved on demand.
- Belief is **one stored snapshot plus per-knower pools**; composed answers are
  never stored.
- The census has no sub-year resolution, because it is written at one instant.
- Fame counters live on the object and are cheap; the story is reconstructed from
  the event log.

### 11.0 Two id spaces, distinguishable by construction

Records minted during the founding take **derived** ids; records minted in play take
**random** ones. There is no shared ordinal space and there must not be one — a
founding counter is scoped to its region, and borrowing it in play hands out ids
that the next run of that region re-derives and installs a different record under.

The two spaces are separated by the uuid version nibble — 8 for derived, 4 for
random — so a collision is not merely unlikely, it is **unrepresentable**. That is
the guarantee, not a naming convention.

### 11.1 Clamp where untrusted data enters

Quality is bounded **at the point data enters from a pack**, not at each write and
not at each read. One choke point, after which every consumer may assume the range
without re-validating.

Our saves are long-lived and player-editable in a way a generated world is not, so
**the codec re-clamps on read as well.** That is a decision, not an oversight
inherited from elsewhere — a hand-edited save can otherwise carry a value nothing
in the code can compute.

### 11.2 Sticky state, and the one exception

Artifact status is a latch: set once, never cleared, exiting only when the object
does. This matches the other permanent facts in the project.

Where a flag is a **cache rather than a fact**, it is named so, and it has a
rebuild path. The prefilter marking *this figure may be holding something named*
is deliberately allowed to be a false positive and never a false negative — it
over-reports, every reader re-verifies, and its only job is skipping a loop. That
asymmetry is the whole design: a stale true costs one wasted scan, and a stale
false is unreachable because nothing clears without recomputing.

---

## 12. Open

| Item | Note |
|---|---|
| Combat and intrigue producers | Two founding triggers have no generating event today. Not stubbed |
| Heirloom claims | Held on the races rework. Every claim is Treasure until then |
| Holy relic minting | Held on site realisation |
| Naming-by-deed, the naming prompt, familiarity | Held on live figures and player binding. No fields, no stubs |
| Work merit | Three known problems, one fix, blocked on skills. Named divergence, not a constant to re-tune |
| Physical quality | Blocked on skills. Shape recorded in §2 so it is not re-derived |
| Transformation coverage | Only the netherite upgrade preserves a name. Dyeing a shulker box, extending a map, fading a firework star and decorating a shield currently strip it — the conservative direction, taken deliberately. Each closes by being added to the transformation path |
| Copy rework | The current pipeline ships printings. §8.1 is a change to built code, not new work |
| Finding cannot fire | Nothing scatters in a founded world, and finding only takes scattered objects. Upstream: authors dying with no home site. Not an artifact-layer fix |
| Copy volume | Copying is 85% of an always-resident ledger — 200,043 of 235,274 objects. Not forcing anything yet; the levers if it does are the copy rate and a bound per work, never a second class of artifact |
| Deity generation | Held. Nothing forms a pantheon; the religion step is a declared no-op. The naming half is built, which is not the same thing |
| The live copy clock mints nothing | Copying in play is a ledger operation with no world behind it, and the mint needs a stack. The event is logged object-less. Costs nothing today — nothing in the build calls it |
| Wear and fire never reach a named object | §7.2 asks for no immunity code, and there is none. But nothing in play destroys an artifact either — the entry points are vanilla's and unhooked. The rule is satisfied by an absence rather than by a path |
| Repatriation | Blocked on the civilization layer, which is not built — no civilization exists outside a test. Until it lands, no claim has ever been read by anything. Research on file: Entry 7, confirmed by Entry 24 |
| Sacking | Blocked on conquest existing in the history, and on a destruction event type |
| The mint has no *automatic* behavioural coverage | Narrowed, not closed. The door was observed to open, once, by hand. Nothing re-runs it — the source scans fire automatically and assert shape, never behaviour. A one-time fact, not a standing check |