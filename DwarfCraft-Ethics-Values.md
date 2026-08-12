# DwarfCraft — Ethics and Values

Background machinery. Sits on the Substrate; feeds conversation, history
generation, reputation, and the deferred crime and territory systems.

Source: Entry 7. Follows DF except where the Substrate forces divergence — the
one such place is §E5, and it is marked.

**Placement.** This is not Substrate. Substrate defines how things exist; this
defines what societies sanction and what people care about. It depends on
Substrate (§S8.2's derivation mechanism, §S12's claim primitive, the registry
conventions) and nothing in Substrate depends on it.

---

## §E1 — Two systems, deliberately separate

Ethics and values are parallel and never derived from one another. Four
structural facts keep them apart, so the separation holds without needing a rule
anyone has to remember:

1. **Different shape.** An ethic is categorical — a trigger maps to one stance
   from a fixed set. A value is scalar — a type carries a strength on a range.
   No arithmetic converts one to the other.
2. **Different key space.** Ethics are keyed by *acts* (THEFT, TREASON,
   EAT_SAPIENT_OTHER). Values are keyed by *abstractions* (LAW, LOYALTY, TRUTH).
   There is no THEFT value and no LAW ethic; the mapping cannot be written
   because the two lists are not about the same kind of thing.
3. **Different owner.** Ethics are civic — they originate with the collective and
   describe what a society sanctions. Values are personal — properties of an
   individual's psychology. An individual *inherits* ethical stances and may
   override sparsely; they *have* values natively.
4. **Religion contributes values but not ethics.** A belief system generates a
   64-slot value profile and sits in the values chain. It does not appear in the
   ethics chain at all. Faith shapes what you care about, not what your society
   criminalises.

**They are allowed to contradict, and nothing reconciles it.** A figure valuing
LAW at +45 inside a culture where THEFT is ACCEPTABLE is not an inconsistency to
be corrected. That combination is the reason for the split.

**No consumer may read one to infer the other.** Reputation and plots each pick a
side explicitly. A convenience method computing a value from an ethical stance,
or vice versa, is a defect.

---

## §E2 — Ethics: one enum, two resolution roots

Stances are a single continuum of social response, from ACCEPTABLE through
informal sanction (SHUN, MISGUIDED, APPALLING) to formal sanction (PUNISH_*) to
UNTHINKABLE. Feeling and consequence are **not** split into separate axes.
APPALLING already means "we revile this and no law touches it."

The distinction consumers need comes from **where the chain is rooted**, not from
a second field:

| Consumer | Root | Question answered |
|---|---|---|
| Crime, punishment, law | jurisdiction (site or civ) | what does this authority prescribe? |
| Reaction, conversation, plots | figure | what does this person think? |

Same enum, two entry points. A figure whose personal stance is ACCEPTABLE inside
a civ prescribing PUNISH_SERIOUS is someone breaking a law they do not believe
in — expressible at zero extra structural cost.

**Ethic triggers and stances are data-driven registries.** The initial set follows
Entry 7's taxonomy (~21 triggers, ~17 stances). Whether the full set ships or a
curated subset is content, not structure — see §E9.

---

## §E3 — The ethics chain

Two tiers plus a sparse personal layer:

```
Civilization baseline  →  Cultural identity  →  Personal override
```

- **Civilization baseline** is the root, loaded from data. Always complete: every
  registered trigger has a stance.
- **Cultural identity** is a sparse layer that may drift from the baseline over
  time.
- **Personal override** is sparse and usually empty. See §E5.

No religion tier. That is deliberate, not an omission (§E1.4).

---

## §E4 — The values chain

Four tiers, one deeper than ethics:

```
Civilization baseline  →  Cultural identity  →  Belief system  →  Personal profile
```

**The belief system tier is reserved now and empty until religion is designed.**
Resolution passes through it. Building the chain three-deep and inserting a
fourth later would change every resolution path above it; an empty reserved tier
costs a pass-through and nothing else.

Belief systems carry a 64-slot value profile generated independently per
religion. Strengths run on a stated scale (Entry 7 gives −50..50); the exact
range is a tuning constant.

**Values are descriptive.** The confirmed consumption is prose: strength
thresholds map to template-bank sentences, which is what conversation topics
read. Whether values gate labour priority or dialogue is unconfirmed in DF and
**must not be built** until it is. Do not add mechanical hooks on speculation.

---

## §E5 — Storage: derive, then overwrite. DIVERGENCE.

DF stores personal overrides as sparse per-individual tables. §S8.2 forbids
storing per-figure psychological state. Both are satisfied by splitting the
override's origin from its persistence:

1. **A figure's initial personal overrides derive from `(id, race, worldSeed)`**,
   by the same mechanism as §S8.2's personality. Outlier stances are free,
   deterministic, and cost no bytes.
2. **Events write on top.** A figure robbed in year 212 may harden on THEFT. That
   is a thing that happened, so it persists.
3. **Written overrides are recorded as claims (§S12)**, not as a mutable map on
   `Figure`. Dated, attributed, and appendable.

The third point is load-bearing. `Figure` stays immutable after mint, which §S2's
reference discipline and §S8's tombstone shape both depend on. A mutable field
here would be the first thing in the design that changes after mint, and it would
change the guarantees of everything holding a `FigureId`.

**Sparseness is real, not nominal.** Nothing is stored for a figure whose stances
never moved — which is nearly all of them.

**Catch-up gets this free.** §S7's unwitnessed centuries commit only figures that
left a trace. Ethical drift nobody observed writes nothing, and surviving figures
derive their stances like everyone else. The lower-resolution history costs
nothing here.

---

## §E6 — Resolution

**Walk up the sparse chain on query. Do not flatten at mint.**

Flattening reads faster but goes stale the moment a culture drifts, and cultural
drift is a designed behaviour (§E3). A figure minted in year 40 must reflect
their culture's year-300 stance, not a snapshot taken at birth.

Resolution order for ethics: personal → culture → civ → `NOT_APPLICABLE`.
For values: personal → belief system → culture → civ → neutral.

Resolution is a pure function of the chain's current contents. It performs no
loads and never fails — a missing entry at every tier resolves to the documented
default rather than throwing.

Catch-up runs centuries in one pass and will call this constantly. If profiling
later shows it to be hot, the fix is a per-pass memo keyed on
`(chainId, trigger)` and discarded with the pass — never a stored flattening.

---

## §E7 — Registry discipline

- Ethic triggers, stances, and value types are data-driven registries, consistent
  with the standing constraint on fixed lists.
- **Malformed tokens hard-fail at load**, naming the file and the offending
  token. No silent default, no skip-and-continue. This matches both DF's
  strictness and the loader conventions established for the lexicon.
- The stance → punishment-severity mapping is a data table. DF leaves this
  unresolved and so do we; crime is deferred and will own the table when it
  arrives.

---

## §E8 — Consumers

**Live now:**
- **Conversation** — value strength thresholds select prose templates.
- **History generation** — civ and culture ethics shape which events the annual
  pass produces. A culture where theft is ACCEPTABLE generates different history
  from one where it is PUNISH_EXILE, and that difference is visible in the
  record the player eventually reads.
- **Reputation** — reads ethics figure-rooted, for reaction.

**Deferred, but shaped by this section:**
- **Crime and punishment** — reads ethics jurisdiction-rooted (§E2), and owns the
  severity table (§E7).
- **Territory** — claim-versus-occupation is already covered by §S12's claim
  primitive. `MARKED_FOR_RECLAIM` surviving total loss of a site is a claim
  outliving its subject; no new structure is needed.

---

## §E9 — Open items

1. **Does the player face ethical consequence?** The standing constraint that
   nothing grades the player rules out an alignment meter or morality score. It
   does not obviously rule out *reaction* — a faction that finds theft
   unthinkable responding to a thieving player is a reaction, not a grade. Decide
   explicitly rather than letting the constraint decide by implication.
2. **Full taxonomy or curated subset.** Whether all ~21 ethic triggers and ~32
   value types ship. Content, not structure; the registries accept either.
3. **Value strength range.** Entry 7 gives −50..50. Tuning constant.
4. **Where DF puts the personal ethical override.** The claim that ethics
   originate in entity data and values in the individual is general knowledge,
   not asserted by Entry 7's notes. §E5 diverges on storage regardless, so
   nothing here depends on it — but if DF turns out to have no personal ethical
   override at all, §E3's third tier should be revisited rather than assumed.
5. **Cultural drift mechanism.** §E3 states that culture may drift from the civ
   baseline. What drives drift is History's problem, not this section's.
