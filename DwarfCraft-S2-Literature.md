# §2 — Literature

Books are the first system built entirely out of §1's parts. Nothing here needs new
infrastructure: a global registry with lightweight local pointers is the tombstone ledger
again, provenance through tombstones is §1.5 paying off, and the persistence split in §1.6
is what decides which half of a book is kept and which is re-derived.

That split is one rule: **persist anything that can be the target of a reference; seed-derive
anything nothing can point at.** A work has an id, an author, a title and a place in the event
log, so it is minted at the moment of its causing event and kept forever. A cave layer has none
of those, so a seed suffices. The criterion is referenceability, not size or cost.

It has one exception, and the exception sharpens it (§2.4): a referenceable object and its
single physical carrier share a lifetime and are destroyed together. Everything *else* pointing
at either — a library's holdings, a rumour, a recorded home — is left to dangle and repaired
lazily at read time, by dropping the clause that failed to resolve. Strong ownership on the
referent, no back-pointer maintenance anywhere.

The design rests on one sentence, and everything below serves it:

> **A book records what its author believed at the moment they wrote it.**

Not what is true. That distinction is the entire mechanic — if books were always right they
would be a lookup table with pages, and reading would be retrieval rather than judgement.

---

## 2.1 Content and carrier

A book is **two objects**.

```java
/** GLOBAL — composed once, lightweight, permanent. Never culled, never pruned. */
public record WrittenContent(
    WorkId id,
    Optional<TitleTuple> title,    // (set, lineKey, binding, seed) — never a String, per §1.8
    Optional<FigureId> authorId,   // may outlive expansion — expected, not an error
    Identifier form,               // registry-backed, not an enum
    List<ContentReference> refs,   // refs[0] is the SUBJECT; the agenda appends (§2.4)
    SiteId composedAt,
    int composedYear,
    Judgement quality) {}          // no page field — length is asked at bind time (§2.3)

public record ContentReference(
    ReferenceTarget target, ReferenceRole role, Optional<KnowledgeGrant> grant) {}
```

One abstract work can back a hundred physical copies. One physical codex can bind several
distinct works by carrying several carrier entries with different page ranges.

**Binding is a local operation and has no generated analogue.** World simulation always produces
the one-work-one-carrier form; DF's binder — which collapses several carrier entries into one
holding a list of work ids — is reached only from the loaded map, and no worldgen path invokes
it. So a bound codex is something a player or a scribe made, never something a founding
produces, and there is nothing to reconcile against. Binding records no binder: DF stamps the
merged entry with no maker, and neither do we.

**Literary form is discoverable knowledge held by a person, not a civilization.** An author
must know the concept of a Chronicle before *they* can write one; a civ-level scholar flag exists
in DF and is never consulted (§2.4). Forms are a data-driven registry — **26 writable types**,
each declaring which title set it draws from, whether works in it argue, and whether readership is
bookkept; a pack may add more. **One** of them, `letter`, declares no title set and ships untitled
by design.

A reference **carries a knowledge payload**, `Optional<KnowledgeGrant>`, and the scholarly engine
is what constructs one (§2.4). It shipped empty until §2.5's role gate had a producer, which is
why the field waited.

### Reference roles

Ten roles, adopted whole:

```java
public enum ReferenceRole {
    SUBJECT, NARRATOR, CHARACTER, WRITER, RECIPIENT, CHAPTER,
    MORAL_LESSON, ASSOCIATED_POEM, ASSOCIATED_MUSICAL_COMPOSITION, VALUE_AGENDA
}
```

A Chronicle is not a special data structure — it is one work referencing many events, each
tagged `CHAPTER`. A biography is one work with a `SUBJECT`.

`MORAL_LESSON` and `VALUE_AGENDA` mean a reference target is not always an entity. A work can
be *about* an abstract value, so targets include `EthicType` and `ValueType` tokens (§7) and
knowledge flags, not only figure, site and event ids.

### Copy count is derived, not stored

There is no `copyCount` field. Copying emits an event, events are never pruned (§1.9), so the
number of copies is a query against the log — the same reconstruction idiom as artifact
custody. Rarity falls out of it: a work that exists in two copies is rare because two copy
events exist. No fame flag, no rarity tier, no curated list.

**Copying never mints a new content record.** Every physical copy in the world points at the
same record, so there is exactly one author fact per work, permanently.

### The carrier is a vanilla book

The physical item is a **vanilla `written_book` carrying a custom data component**. The
component is authoritative; vanilla's own fields are a projection rendered from it at write
time, for display and search only.

| Vanilla field | Our component |
| --- | --- |
| `title` | The rendered title, cut to vanilla's 32-character limit |
| `author` | The rendered byline |
| — | Content id, author figure, composition year and site, page range |

Vanilla's title field is a bounded string — an overrun is a serialization failure, not a clipped
tooltip — so the projection cuts at 32 characters while the `TitleTuple` keeps the whole thing.
Generated titles overrun it often enough that **clamping is the common case, not the edge**. The
item name is cut with an ellipsis and **page one carries the title in full**, so nothing is lost —
only abbreviated where the platform forces it. A `custom_name` component would dodge the cap and
bake a second rendered English string into the save, which is what `TitleTuple` exists to prevent.

This gets the reading screen free, which is the whole reason to use it, and no custom UI has
to be built. If a bespoke screen is ever wanted, the component already holds everything it
would need — the migration is a renderer swap, not a data change.

Vanilla's two book states map onto the carrier lifecycle at no cost:

| Vanilla state | Meaning here |
| --- | --- |
| **Writable book** | Mutable. The blank journal — what a player writes in, what a scribe copies onto. |
| **Signed book** | Immutable. A completed historical work. Non-editability is correct behaviour, not a limitation. |

**Page limits become fiction.** Roughly 100 pages of 256 characters is about 25,000
characters. A work exceeding it becomes **multiple volumes**, which is better than an
infinitely capacious item and yields incomplete sets in ruins for free.

### Provenance outlives the author

The composition event pairs author to work; the work itself is never destroyed. A book from
year 200 read in year 400 refers to a figure whose region was evicted long ago.

This is a normal state, not an exceptional one, and it is the concrete case that pays for
tombstones. Resolution is a ladder and **no caller may assume an expanded figure**:

```java
public AuthorView resolveAuthor(FigureRegistry registry) {
    return registry.lookup(authorId)      // expanded figure, OR tombstone stub
            .map(AuthorView::of)
            .orElse(AuthorView.UNKNOWN);  // still renders, just without a name
}

public record AuthorView(Optional<NameTuple> name, boolean isRemembered) {
    public Component byline() { /* "by X" | "by X, of whom nothing else is remembered" | "by an unknown hand" */ }
}
```

*"Written by Urist Stonebeard, of whom nothing else is remembered"* is strictly better than a
blank byline, and it costs one small stub. DF's own display path has two outcomes only — the
real name or the clause silently omitted — because it has no tombstone to fall back to.

**Nothing is ever repaired.** No integrity sweep, no reconciliation stage, no repair pass —
not for provenance, not for anything, anywhere in this document (§4.6). Readers tolerate
failed lookups because they must, and tombstones exist so that tolerating a failure still
produces a name.

---

## 2.2 Titles

The architecture is chosen for one property above all others:

> **Adding a new nameable object type costs one method. Adding a new title style costs no code
> at all.**

### Templates are data

Title templates live in **moddable text files**, not in a switch statement:

```
# data/<namespace>/dwarfcraft/text/book_art.txt
[NAME]
[ADJ] [NO_ART_NAME]
[NAME] and the [ADJ] [NOUN]
The Sun Sets on [NAME]
And [ANY_PRONOUN] Sang '[NAME]!'
```

```
# data/<namespace>/dwarfcraft/text/book_instruction.txt
A Treatise on [NAME]
Commentary on [NAME]
Errors In [NAME]
Better [NO_ART_NAME]
```

The set loader is generic, keyed by token name and cached on first resolve — not a
book-specific feature, and reusable by any other system needing authored phrasing.

**No string is ever concatenated.** The subject occupies exactly one `[NAME]` slot; everything
around it is that line's own authored text.

### The pipeline

Form → text set by flag match → **uniform** random line → token substitution in place.

A form matching no set gets **no title at all**. In DF that is exactly one form — **Letter** —
special-cased with an early return before any text is appended and before the substitution pass,
so the string stays as passed in. Dialog sits in the artistic set and takes an ordinary generated
title. Not every written thing is titled, but only one is untitled.

**Nothing a world generates has ever taken the untitled branch (C5b).** An unlearned author draws
from §2.4's two-element seed, guide and essay both declare a set, and letter — the one form
declaring none, since dialog's missing set was corrected to the artistic one (C6) — waits on C1b's
facet census — so a founding produces no untitled work, and the guard asserting *titled forms are titled and untitled ones are not* has only
ever evaluated the first half. The branch is exercised against an author handed their form outright
(`UntitledFormComposesUntitledTest`); a founding doing it is C5b's done criterion and is disabled
until the census lands.

**The standing rule, third occurrence.** *An assertion over generated output only covers the cases
generation currently reaches* — after C1g's union over reachable states and C3c's determinism test.
A guard written against a pipeline's full taxonomy is a statement about the taxonomy and not about
the run. Where the two differ, the premise is asserted rather than described, so the guard fails
when it stops being narrow instead of quietly staying half-vacuous.

| Token | Fills with |
| --- | --- |
| `[NAME]` | The subject string |
| `[NO_ART_NAME]` | Same, with a leading article stripped |
| `[ANY_PRONOUN]` | Uniform pick over He/She/I/You/We/They/It |
| `[ANY_AGE]` | An age term |
| `[ADJ]`, `[NOUN]` | Drawn from the language tables (§5.3), palette-filtered per culture |
| `[PHRASE]` | An authored text set, whose lines are themselves written in tokens |

`[ANY_PRONOUN]` and `[ANY_AGE]` are authored sets too, not Java lists — a language pack
replaces a file rather than patching code. `[PHRASE]` being a set rather than a table draw is
what puts recursion into shipped data instead of only into tests.

**Substitution repeats until no token remains.** Not an optimisation detail — the fallback
below depends on it. An unknown token renders bracketed and visible rather than blank, and a
token that keeps producing tokens fails loudly instead of truncating.

### Titles are stored as tuples, not text

`TitleTuple` holds the chosen set, a **key for the chosen line**, and the subject bindings. The
English string is produced at display time by the same renderer that renders names. A save
written in one language reads correctly in another, and a pack that rewrites `book_art.txt`
retitles every existing book in every existing save.

Baking the string here would destroy translatability exactly as baking a first name does
(§1.8).

**The line is identified by a key derived from its own text, never by its position.** Position
would make a modder's one-line insertion silently retitle every book below it in every existing
save — no error, nothing to notice. Keys make insertion and reordering free and confine the
damage to lines whose wording actually changed, which orphan their titles and re-roll. This
fragility is a cost of the tuple divergence: DF stores the composed string and has none of it.

### Every nameable type supplies its own subject

```java
public interface TitleSubject {
    /** One implementation per nameable type. Returns the binding for a [NAME] slot. */
    Binding titleSubject(Identifier form, RandomSource rng);   // Identifier, not an enum — forms are data
}
```

A figure returns their name. A site returns a noun for what it is. An event returns a noun for
what happened, drawn from a **per-class noun table** — *the Attack*, *the Coup*, *the
Betrayal*, *the Razing*, *the Revolt*, *the Ransom*. Nouns come from the event type itself,
never from however the event was narratively described elsewhere. The title generator never
knows what kind of thing it is naming.

### Composite subjects delegate to a participant

This is the mechanic that makes generated titles read as written rather than assembled, and it
costs almost nothing.

An event first derives its own noun from its type — each type offering a pair to choose
between, *the Attack* or *the Invasion*, *the Razing* or *the Destruction*. Then it rolls, and
on success **discards that noun entirely** and delegates: it gathers its related entities —
figures who were there, the site it happened at, artifacts involved, factions — picks **one
uniformly at random**, and asks *that* object for a subject instead.

Even odds for most event types. **Certain** for the many event types with no noun of their own.

```java
public class EventSubject implements TitleSubject {
    private static final int DELEGATE_CHANCE = 50;

    @Override
    public Binding titleSubject(ContentForm form, RandomSource rng) {
        List<TitleSubject> participants = relatedSubjects();
        boolean mustDelegate = eventNoun().isEmpty();
        if (!participants.isEmpty() && (mustDelegate || rng.nextInt(100) < DELEGATE_CHANCE)) {
            return participants.get(rng.nextInt(participants.size()))
                               .titleSubject(form, rng);   // own noun discarded
        }
        return eventNoun();
    }
}
```

So a book about a battle is, about half the time, titled after a person who fought in it, the
fortress it happened at, or a sword carried there. **The title approaches its subject
sideways**, which is how real titles work and something no amount of template authoring would
produce on its own.

**Generalise this well past books.** Any time we name something after a complex event, naming
it after a participant is usually better.

### Restraint with proper names

A site without a name always yields a generic noun for its type — *the Mountain Halls*, *the
Dark Fortress*, *the Catacombs*. A site **with** a name still goes generic roughly **two-thirds
of the time**.

```java
public class SiteSubject implements TitleSubject {
    @Override
    public Binding titleSubject(ContentForm form, RandomSource rng) {
        if (!site.hasName()) return genericNounFor(site.type(), rng);
        return rng.nextInt(3) == 0 ? site.name() : genericNounFor(site.type(), rng);
    }
}
```

The obvious implementation uses the proper name whenever one exists. Deliberately not doing so
gives a library whose titles vary in register instead of being a wall of proper nouns. **Most
books about Kragspire are titled about "the Fortress."**

A named site whose type ships **no** nouns keeps its name. That is widening (§S10.4) — having
nothing to draw from is a different failure than having a name and choosing not to use it, and
collapsing the two would discard a perfectly good name.

### Noun tables are directories, not registries

A reference class is a directory of authored sets, one file per type id. Nothing in Java names
a table, and **a type with no file simply has no noun** — which is what makes "certain to
delegate" fall out for free rather than needing a flag. Same shape as the `[NOUN]` fallback
below: the absence does the work.

### The self-referential fallback

When a work has no titleable reference at all, pass the **literal token `[NOUN]`** as the
subject. `[NAME]` is replaced by the text `[NOUN]`, and because substitution loops, the next
pass fills it with a random noun.

A missing subject becomes a random one for free, with no special-case branch. Worth copying
verbatim — but it silently fails if the substituter does not loop.

---

## 2.3 What is on the pages

**Front matter, then generated prose.**

DF has no book bodies — a work is a title, a form, an author and a set of references, and you
never read one. Minecraft's difference is that its UI visibly promises text, and a book screen
of bare metadata reads as an unfinished feature. There is nothing to translate here, so this is
ours to design. But the machine is not new: DF's legends mode already turns event records into
English sentences. We are pointing that machine at a page.

### Page one is the title page

Title, form, byline, composition year, site of composition, page count, quality, and the topics
covered. Real text on a real page, and every signal §2.6 asks a player to weigh is visible on
it.

**Length is derived, never stored.** A work is as long as its author had to say, so page count
follows narration rather than a roll — which makes a thick book thick because its author knew a
lot, a better signal than a number. Carriers hold a volume ordinal and a damage state, not a
page range: the ordinal is stable, so a carrier holding volume two still holds volume two after
a bank deepens, while its contents legitimately move. How much a torn book lost is derived the
same way, so the loss shifts with the text and nothing is written down.

### The body is narrated from the author's knowledge pool

**DF's narrator is omniscient. A book's narrator must not be.**

The sentence renderer draws not from the event log but from what that figure believed in the
year they wrote. This is the whole reason to build it: stale and secondhand wrongness stop
being features to implement and become wrong sentences on the page, produced by the ordinary
path. The design sentence at the top of this document becomes literally how the text is made.

```java
public interface EventNarrator {
    /** Renders one event as this knower holds it, in this register. */
    List<Component> narrate(EventAccount account, KnowledgePool pool, int year, Identifier register);
}
```

An **account** is one event as a knower holds it — a type, the year they think it happened, and
role slots filled with bindings, each gated on a knowledge flag. It is assembled from the claim
ledger, never from a record, and it is never persisted.

The gate does its work at the point the sentence is drawn: **a teller may only use lines every
slot of which they can fill.** A knower without the lineage flag does not get a redacted
sentence, they get a different one — which is how someone who cannot name a king actually
talks. `[NAME]` is withheld alongside its slot, deliberately: §2.2's random-noun fallback exists
for a title with nothing to be named after, and letting it fire here would have an author who
cannot name the king confidently name a doorway.

The register is an `Identifier`, not a content form — a dialogue register is not a literary
form, and a narrator taking one could not be called by two of its three intended consumers.

### The renderer is machinery, not part of books

An event-to-sentence renderer is wanted by rumours, dialogue, legends and books alike. It is
its own background system; books are one consumer. Books do not ship until it does — that is
what "ships whole" means here — but it is not owned by this section.

### Sentence banks are authored data

Same loader as titles, same token vocabulary, same recursion. The banks are written offline
during development and shipped as datapack text files, expanded deterministically at runtime.
No network, no runtime model, fully moddable, and they enter through the authored door like
every other generated resource (§1.8).

Three things keep two accounts of one battle from reading identically: a bank per event type
**and** per form; per-author register drawn from the derived personality (§1.7); and the
delegation trick from §2.2 applied at sentence level, so an account of a siege sometimes runs
through a person who was there.

A fourth arrives free from the seed. The draw is seeded on the account, the register, the year
and the **speakable** slots, so two knowers holding different knowledge of one event diverge
deterministically — same knower, same words every time the book is opened; different knowers,
different words.

**Repetition is the failure mode that would kill this.** Books are meant to be read side by
side. Two sources agreeing should read as corroboration, not as the same paragraph twice. Bank
depth is the mitigation and it is authoring cost, not engineering cost.

### Placement is the design

Because pages are provenance and belief, **the relationships between books are the content.**
That only works if the books in one place belong together. A ruin should yield works by authors
who died there, about figures buried nearby. A global pool would produce unrelated items and make
the layer read as thin.

**But belonging together is not the same as never having moved.** A book that is in a ruin
because it was written in that ruin is a fact about the generator. A book that is in a ruin
because someone carried it there and died is a story, and it is the only one of the two worth
finding. How a work reaches a place is §2.4's location model; what this section asks of it is
that the answer be legible on the page — an author, a year, a site of composition that may not
be the site you are standing in.

| Where | What is in it |
| --- | --- |
| **Villages** — the librarian's chest | Recent, local, mundane. Teaches that books are readable and that reading does something. |
| **Ruins** | Works whose last transition left them here. Authors who died on the spot, civilizations that fell, often the last surviving copy. |
| **Anywhere else** | A body in a cave, a bandit camp, a shipwreck — wherever the last person carrying it stopped. |

The third row is not a special case and needs no generator of its own. It falls out of the
location model the moment a figure dies away from home carrying their own work.

---

## 2.4 Composition, copying, distribution

### Books are composed during simulation

Content and physical item are created **together, at the moment of composition**, during the
annual pass. Never at site load. The composer runs in both clocks — a founding writes books, and
so does a world two hundred years into play.

```java
public class BookComposition {
    public static void compose(FigureId author, WorkListScope scope, int year) {
        WrittenContent content = ContentComposer.compose(author, scope, year);
        scope.contentLedger().register(content);
        scope.carriers().mint(content, PlacementOrigin.of(author, scope, year));
        scope.history().record(new CompositionEvent(author, content.id(), year));
    }
}
```

**There is no per-author work cap, and the one this document carried was a misreading.**
`MAX_BOOKS_PER_AUTHOR = 3` was adopted as DF's own bound. DF's gate counts *artifacts the figure
is carrying* — a vector of held artifacts of any kind, not a book list. Three carried heirlooms
block composition as hard as three carried books; a scholar who shelves everything they write is
never blocked at all; and the vector drains when its holder deposits or dies. It throttles
itinerant hoarders and nothing else.

So the constant modelled an axis that does not exist, and it is **deleted rather than re-tuned.**
A constant that bounds the wrong quantity is worse than no constant, because it reads as a
solved problem.

**Production is bounded at the eligibility gate, which is where DF bounds it.** In generation
that is the profession gate — a scholarly profession, a periodic roll, and a domain-matched
knowledge requirement, so a philosopher who knows no philosophy is refused. That gate is what
makes authorship rare rather than universal, and it is the difference between a literate class
and a literate world. It is blocked on the races-and-professions rework and named as such in
§2.9; until it lands, generation admits everyone alive and over-produces by roughly an order of
magnitude. **That is the known defect, and it is not a cap's job to fix it.**

**Eligibility is profession and knowledge, and never office.** Rank is not a term in the gate: DF's
own rulers write books, and the world tier's people are its civilizations' founding rulers, so the
`scribe` list names kings and is right to. **A "not a ruler" check would be a hardcoded exception
standing in for the gate above**, and it would be wrong from the other side the moment a region's own
people hold office — it would strike a resident scholar off the list for having been crowned. The one
thing it costs is worth stating: the world tier holds rulers and nobody else, so a world scope that
composed at all would produce a literature written entirely by kings. That is a fact about who that
tier holds (§S3.5), and what fixes it is the gate above refusing most kings for the same reason it
refuses most farmers.

**The live clock needs its own gate and does not inherit that one.** DF's eligibility rule sits
on the generation wrappers only; its live composition path runs behind a low per-tick roll inside
autonomous NPC behaviour, with no profession test found above it. A running world therefore has
no upper bound on works from DF's side, and ours is unbounded in a way DF's is not: DF's
histories end, and a Minecraft save does not. **This is the one place the referenceability rule
costs something real** — works are exactly the objects nothing can safely delete — and the gate
is ours to design rather than adopt.

This is also the first stage that produces a legends record, closing the open item that gates
estimate validation.

### Where a book is

**One mutable location slot per object, and provenance lives in the event log or nowhere.**

The mint stamps an origin: the site the author was at, if that site can hold a work at all. If it
cannot — the author is travelling, or the site has nowhere to shelve — the work is stamped to the
*person* instead, and it travels with them.

```java
public sealed interface Whereabouts {
    record AtSite(SiteId site) implements Whereabouts {}      // structure identity: see below
    record Carried(FigureId holder) implements Whereabouts {}
    record Nowhere() implements Whereabouts {}                // lost; not at a site, not on anyone
}
```

**Structure-level identity is deliberately absent from v1.** DF stamps a site *and* a building,
and that is the shape this eventually takes — but no building system exists here to allocate or
resolve an id, and minting one now guesses at a scheme the realisation work will decide. The
site alone answers everything the current writers ask: death resolves to a site, and the mint's
carried fallback keys on whether the site has a library at all. Which shelf a work sits on is a
realisation question and arrives with realisation.

**The scattered/shelved distinction waits with it.** Its only reader is layout, and shipping a
flag nothing reads is the decision this section has declined six times.

The three states are exclusive and DF has all three. **The mint is not privileged** — it is
simply the first writer. Every subsequent transition overwrites the slot and mints its own dated
event: acquisition moves a work to a holder, and death moves it to wherever its holder died.

**Death is a displacement mechanism, and we already have deaths.** A scholar who leaves home
carrying their work and dies in a cave has put a book in a cave. No theft system, no war, no
looting — just a figure who did not come back. That single writer is what turns the shelf model
into a world worth searching, and it is DF's own: both its death handlers rewrite the location
and stamp a *lost* event recording where it ended up.

**A work that arrived by death is scattered, not shelved.** DF carries a flag set only by its
death handlers and cleared by every acquisition, and site layout reads it to decide between a
building and a random spot in the site's footprint. A sacked or emptied place does not re-shelve
its books neatly, and that is a one-bit distinction rather than a system.

**Nothing stores where a work came from.** Once a holder dies, the library that commissioned it
is unrecoverable from the object — DF accepts this deliberately, keeping one slot and putting the
trail in the events. We adopt it whole. **Provenance is an event-log query, never a field**,
which is the same idiom as copy count above and the reason the journal is worth having.

**Later systems are additional writers, not new machinery.** Looting, conquest, trade and theft
each land as another transition on the same slot with its own event. The shape is correct today
with two writers and correct later with ten. Nothing is stubbed for them, and no event kind ships
empty waiting for a producer — a named constant reads as resolved and survives if nothing tracks
it.

### Form is chosen from the author, not the civilization

The composer refuses outright if the author has no knowledge record at all. Otherwise it builds
a **candidate list per author** and draws from it uniformly.

| Source | Admits |
| --- | --- |
| **Unconditional seed** | Guide and Essay, weighted 1 and 10. The list is never empty |
| **Personality facets above 60** | Manual, Chronicle, Letter, ShortStory, Novel, Play. *Which facet admits which is not yet censused, so the row ships admitting nothing and all six are uncomposable (C1b)* |
| **The author's own history knowledge** | Biography, Genealogy, Encyclopedia, CulturalHistory, AlternateHistory, TreatiseOnTechEvolution |
| **Astronomy** | StarChart, StarCatalogue |
| **Geography** | Atlas |
| **Philosophy** | Dialog, Dictionary |
| **A known-forms vector, per kind** | A learned poetic form admits Poem, a musical one MusicalComposition, a dance Choreography — and the *specific* form is never itself drawn |

The facet row is live wherever composition runs — personality is derived from the figure's own id
(§S8.2), so it needs no knowledge pool carried and applies in worldgen today. That is why an
invented pairing could not sit there waiting to be corrected: it was not a dormant guess, it was
wrong data in every generated world. Six forms nobody can compose is a gap somebody notices; six
forms composed by the wrong axis is a world that looks finished.

**This table is a census transcript, not a spec.** It records the rows one pass happened to read.
Four shipped forms — autobiography, comparative_biography, cultural_comparison,
biographic_dictionary — appear in no row and are therefore uncomposable (C1c); all four sit inside
DF's title masks, so the omission is the table's rather than the design's. Where the table and the
binary disagree, the binary wins and the table is corrected in place. C1b and C1c are answered by
one read of the chooser, not two, and a test fails until both land: every shipped form must be
admitted by some author, with nothing excepted. If the chooser has no arm for one of the four, that
is a finding recorded here — DF's gap, not ours — and not licence to invent a row.

**The performed types are content forms, and the exemption that said otherwise is gone (C1d).**
`written_content_type` is one flat enum of 26 in which Poem, MusicalComposition and Choreography
sit beside Essay, Guide and Atlas; `written_content` carries `type` **and** a separate
`poetic_form` id commented *"or musical composition or dance"*. A work in tumbling verse is
`type = Poem` **and** a reference into a separate registry — the specific form never occupies the
type field. So the type is drawn exactly when the vector is non-empty.

**The vector is typed, and the kind travels with the entry (C1f).** An untyped vector admitted all
three types from any non-empty one, so a dancer was admitted to `poem` — a failure that composes
the wrong form rather than none. Nothing here can infer a kind from an id, because those registries
are DF's and are not enumerated here; each entry states its own kind, and the producer, when there
is one, has to.

One consequence is open. `WrittenContent` carries one `form` where DF carries two fields, so a
composed poem has nowhere to record *which* poetic form it is in — the vector is read as a gate and
its entries are discarded. Owed by whatever first generates a vector. Nothing does yet, so the
three stay unreachable in a generated world — that is the vector missing, not the row.

**The individual must know it, not the civilization.** A civ-level scholar flag exists in DF and is
never consulted on this path. This **corrects §2.1's** earlier reading that a civ must invent a
form before anyone can write one — that came from a design write-up, and the binary says otherwise.

Two consequences worth stating, because both were live options before the census. A uniform draw
over all 26 forms is not a simplification of DF's rule; DF's floor is a two-element list. And the
essay weighting means most books are essays by construction, which is why the instruction set
carries the corpus (§2.2).

### Subject is chosen before the title, and gated by affiliation

**Subject always precedes title.** The title is generated from the chosen reference, so a work
with no reference cannot have a real title — which is why placeholder references and untitled
books are the same defect, not two.

Two engines, both writing `refs[0]` with role `SUBJECT`:

**Scholarly.** Pick a discipline the author has any flag set in, derive the form from that
discipline, enumerate the set bits and draw one uniformly. The reference points at the flag
itself, which is what makes §2.5's grant mechanism reachable — a book *is* the carrier of a
specific piece of knowledge.

**The discipline coupling runs backwards here, and means the same thing (C3).** The composer draws
the form first — the refusal lives there, and a work id burned on an author the composer then
declined would leave a hole nothing wrote — so the subject engine is handed the form rather than
choosing it. It asks the table above which branches admit that form and draws the discipline from
those: a star chart is about astronomy because astronomy is what a star chart could have come from.
A form no branch admits implies no discipline, and there the whole pool is eligible, which is the
same statement as its being admitted unconditionally. The discipline is drawn before the fact
within it, so a scholar with one fact of surgery and thirty of geometry writes about the surgery
half the time; a flat draw over every bit held would be a different rule.

The engine answers *nothing* for an author with no knowledge record, for one who knows nothing, and
for one who knows nothing under the branch their form came from. That last empty answer is what
lets the two engines sit beside each other rather than one inside the other.

**Narrative.** Three relatedness tests over the global event log — **the author's own id, an entity
id, and a site id** — feeding the author's subject pool below, from which a subject is drawn and its
other objects harvested through the event's related-id accessors into further references.

**Importance decides what is kept, not what is written about.** It governs retention in the pool:
when the pool is full, a new event displaces the entry it lands on only by outscoring it. The pick
itself is a **uniform draw with retries** over what the pool holds. Those are different rules and
produce very different worlds — scoring the pick by importance would have every scholar in a
generation writing about the same war, because the same event outranks everything for all of them.
Drawing uniformly means a figure writes about something *they* know, which is the point of the pool
being per-author.

Each test is a separate method on the event, and each answers from fields the event already
holds rather than by consulting any registry — which is what lets history be queried without a
graph store, at the cost of a linear scan per question. Events with no site or entity inherit a
stub that answers *no*; the test is never absent.

**Relatedness includes being mentioned.** The figure test is not a single field comparison. For
the event classes the composer actually meets it is a discriminated union: the principal figure,
*or* whichever figure a narrative payload names — dreamt about, prayed to, glorified, envied,
murdered, defeated, separated from a lover. So a work may be about the man who envied its author,
on the strength of the envy. **Narrative payload participates in relatedness on equal footing
with structural fields**, and that is what makes the secondhand book reachable without a
separate index.

**The gate is affiliation, not attendance.** An event qualifies through the author's civilization
or site as readily as through the author personally. A scholar who never left home may write about
a war his people fought before he was born, and will do it from a knowledge pool holding only what
he was told. That is the secondhand book of §2.6, and it falls out of the gate rather than being
arranged. What the gate refuses is the event no one connected to the author was ever part of.

**Belief is not consulted here.** DF's rumour store is not read on this path, and ours is not
either: §2.6's fallibility layer decides whether what a book *says* is true, and this decides only
what it may be *about*. The two are orthogonal, and the belief layer has no producer until §53 — so
gating on belief would select from an empty set and every book would stay untitled.

**Neither engine spends randomness on a path where it produces nothing (C3c).** A stage that draws
and discards is *reproducibly* wrong, so it passes every determinism test; the property is asserted
against stream position on the `References` seam rather than on one implementation.

### The subject pool is a cache, not a scan

The narrative engine does not re-read the event log per work. It maintains a **bounded per-author
pool of related event ids** — capped, filled by resuming a monotonic cursor over the log, and once
full, replacing an entry only when a new event outscores the one it hashes onto. The subject is
then drawn from that pool.

This is a knowledge pool in all but name, and adopting it is not an optimisation. Our event log
will be longer-lived than DF's, and a linear scan per composition is the cost the cache exists to
avoid.

Its behaviour is the design, not a side effect:

- **A figure with few related events writes about the same few things.** That is what a provincial
  scholar should do.
- **A travelled figure has a full pool and writes widely**, which is the payoff for going
  anywhere and the reason the pool must not be re-derived per work.
- **Nothing is retired.** A used subject is not removed or flagged. The next work draws from the
  same pool.
- **Composing feeds the pool.** A composition is itself an event related to its author, so an
  author's back catalogue becomes eligible subject matter — a scholar writing about their own
  earlier work, arriving from the ordinary path.

### Editions are derived, never stored

There is no revision link, no supersedes field, and no edition marker. DF has none — its work
record has no room for one and no channel between works except whole-to-component, where a
composition references a poem it contains. **Nor does it dedupe:** the same author may draw the
same subject repeatedly, and with a small pool that is the common case rather than the edge.

So an edition is not a feature. It is **the same author, the same subject, a later year**, and
that relation is already readable off the ledger. Adding a field would store what the data
already says, and every consumer would then have two answers that could disagree.

What makes the second work *different* is the author's pool having moved. A scholar who learned
more, or who heard a worse rumour in between, writes different sentences from the same machinery
(§2.3). **The diff is the information** — a location claim that shifted between editions tells a
player something no single book could.

**The composition year is stored on the work, and that is a deliberate divergence.** DF puts no
date on the record at all; its dates live on events, and its two dating events have opposite
lifetimes — the authorship event is keyed to a person and prunes with them, while the object-keyed
events survive. Recovering a date therefore means walking a chain that is lossy twice over. The
rule to take from that is *timestamp the record whose lifetime you control, not the event tied to
a mortal* — so the year sits on the work, ordering is a field read, and edition chains survive
their author.

**Transmission does not mutate a work.** Copying reproduces a record; it never derives a new text,
and there is no drift as a book travels. DF agrees on both counts, and its rumour layer separately
has no telephone-game distortion either. **Wrongness enters at composition, not in transit** —
two scholars writing differently about one event is our mechanism, and one text changing as it is
copied is not, and should not be built.

### The values agenda

For **11 of the 26 forms**, an even coin adds a second reference: the author's own strongest value,
chosen **best-of-three on absolute strength**, tagged `VALUE_AGENDA`.

**The eleven are censused, not inferred (C4b).** DF holds them as a 26-bit mask tested against the
drawn type, whose population count is exactly 11 — so the count is confirmed by the same read that
produced the membership: short story, novel, biography, autobiography, play, letter, essay,
comparative biography, cultural history, cultural comparison, alternate history. Neither available
guess was right. The knowledge-derived set summing to 11 was numerology, and *forms that argue*
fails too — `dialog` is out, `letter` is in, both biographies are in. **The membership was never
inferable from meaning.** The row lives on the form, `values_agenda`, because a pack adding a
twenty-seventh form has to say whether works in it argue.

**The value is the author's, never the form's.** The form says only *whether*; a field naming a
value would make every essay in the world argue the same one. **Absolute strength**, because the
scale is signed through indifference at zero and a value someone despises is as much a thing to
write a book about as one they revere — the reference records the type and not the strength, so
what separates arguing for tradition from arguing against it is the author. **Best-of-three**,
because one draw would make a figure's mild positions as likely to be argued as their fierce ones,
and a straight maximum would make every work by one author argue the same value forever.

Drawn from the author's **personal** tier alone (§E5.1), not the resolved chain: a strength
inherited from their culture is one everyone around them holds, so two scribes of one town would
argue identically and the mechanism would be a cultural readout with extra steps.

**An author who has studied nothing never argues (C4c).** The knowledge record is asked for before
the coin, where DF asks it. Absent and empty are one answer here, unlike in form choice where
absent is a refusal — nothing about values refuses, the work is still written. DF also *filters*
the candidate values by what the author studied, and that half is not adopted, because the rule
mapping a knowledge flag to a value slot has never been read out. The boundary holds under any
pairing, which is why it went in whole while the filter did not.

The agenda is **appended, never prepended**, and the title never sees it. `refs[0]` is the subject,
and §2.2 generates a title from the chosen reference — so a work with no subject that argues
something still has no real title, rather than acquiring one from what it argues.

### Two kinds of named thing

DF splits its named objects, and the split is worth stealing deliberately:

| Kind | Belief machinery | Example |
| --- | --- | --- |
| **Knowledge object** | You know it or you don't — a membership set of ids | A text |
| **Locatable object** | Global prior plus per-knower deltas | A physical artifact |

A text has no position, true or believed. A book is made findable by minting a **locatable
proxy** — an artifact record holding the item and carrying a snapshot of the title. Asking after
a book resolves as an artifact question.

**Every composed work gets one, and the "famous books only" reading was wrong.** DF's mint is
straight-line: compose the content, mint the item, mint the artifact record, with no test between
them. There is no fame threshold, no quality gate, no curated set. So the proxy is not a scarce
promotion — it is what composition *is*, and the belief layer attaches to every work rather than
to a chosen few.

**Both clocks mint one.** An earlier reading had worldgen composing proxies and live composition
not, presented as DF's own asymmetry. That asymmetry does not exist: DF's live composition path
mints an artifact record exactly as its generation path does. §2.7's restraint on player works is
therefore a divergence with its own argument, not an inherited rule.

What the proxy costs is bounded by the eligibility gate rather than by a selection rule — which is
why that gate is load-bearing and a cap is not.

### Distribution follows the split

| Object | How it reaches the world | Persisted |
| --- | --- | --- |
| **Works** | Minted at composition, placed when their region is first realised | Existence and whereabouts, in the global ledger |
| **Ordinary copies** | Site-seeded vanilla loot tables | Nothing — re-derives from seed |

Copies need no ledger because they are not locatable. Vanilla loot tables are lazy — an unopened
chest stores a table reference and a seed, so a clean region drops and re-derives an identical
table; an opened chest is vanilla's to persist and the mod does not write there.

**First realisation bakes; it does not re-derive.** DF re-runs placement on every visit and wipes
each object's coordinates unconditionally before doing so, taking its draws from a seed stored
once at founding — so layout is deterministic but disposable, and a book returns to a shelf every
time the site is laid out.

**That is the one thing here that cannot be copied.** DF can discard a position because nothing
in its world state can address a shelf; references reach the object's record, whose own location
is site-granular. **A player breaking blocks and moving chests is exactly what breaks that
precondition.** Minecraft has no transient map layer beneath a persistent world — the loaded map
*is* the world, and it persists.

So the seed derives the *initial* layout only, first realisation writes the result down, and
re-derivation is the fallback for regions never visited. DF already carries a
first-realisation-passed flag and declines to consult it on the placement path; we consult it.
Nothing is invented, and the divergence is one branch.

After baking, the world layer stops being authoritative about position. It records **where a work
was last known to be** — which is the field the belief layer wants anyway (§2.6) — while the
physical item is Minecraft's, in whatever chest a player left it.

A book in a player's inventory after their region is dropped still works, because its content
record was never in the region.

### Copying runs in both clocks

Copying never mints a new content record and leaves no mark on the copy — **there is no copy
depth**, and it is not a signal a player can weigh.

- **During generation** — an annual-pass operation, producing a copy event.
- **During play** — an ordinary activity performed by a scribe, stamped with the figure who did
  it.

The two clocks use **different budgets**, and the earlier reading — one desired-copies count,
default 2, driving both — was half right at best.

**Generation: the budget is a function of what a place already holds.** Attempts per pass scale
with the size of the destination's own collection, capped. A library that holds more gets more
attempts, so **a great library becomes great from a one-line rule with no special case**, and a
new one starts slow. Sources are the collections of other places, so a copy of a copy is
ordinary. Nothing consults a desired count here at all.

**Play: a stateless desire, a periodic census, and a queued order.** There is no live drive and
nothing tracks fulfilment. A pass diffs what a place wants against what is physically present and
reachable, and issues an order naming the work and the source item. Three properties are worth
copying exactly:

- **The order is the only persisted state.** Everything else — what is held, what is wanted, what
  is short — is recomputed from what exists. Only the commitment somebody made is written down.
- **The budget is a function of available workers, not of demand**, so the queue cannot outrun the
  labour that drains it. No cap constant to tune.
- **An abandoned order is released by revalidation, not by cancellation.** Each pass drops orders
  whose worker or activity no longer resolves. No cleanup path, no orphan handling — which matters
  more here than in DF, because a Minecraft NPC can vanish by chunk unload or player intervention
  in ways a DF unit cannot.

Duplicate orders for the same work are refused, so a repeating tick cannot pile up work.

Live copying depends on the occupation layer, which is blocked on the races-and-professions rework
(§2.9). The generation budget does not, and ships first.

Nothing about this is aware of collapse; it is ordinary background behaviour whose consequence
is that when a civilization falls, its literature is already distributed across several
buildings in several places. **This is why literature survives civilizational collapse** — not
a special case, just the residue of a routine that ran for two hundred years.

**Membership and multiplicity are different questions, and only the first is a set.** How many
copies of a work sit in one place is a fold over the copy log — §2.1 already refuses a stored
count — and the loot draw weights a chest by it, so a work with three copies on a shelf is three
times as likely to turn up. That is designed and stays. What must not exist is a *stored* tally
beside the set, because then two structures answer one question.

**A library holds a set of work ids, not items and not copies.** Deduplicated and monotone: a
place either has a work or does not, and holding three physical copies is not three entries. So
*who holds this book* is a membership test across places rather than a scan of items, and world-wide
fame is **the number of places that wanted it** — a fact about the world rather than a replication
counter. The works live in the global ledger; the building holds references, and a reference that
no longer resolves is dropped at read time.

### One structural test

DF builds a complete believed-location claim structure for written content — produced at five
sites, serialized, linked into witness reports, and read by nothing. Zero consumers against ten
for the artifact equivalent. It costs save bytes on every write and buys nothing.

Assert that **no persisted field lacks a reader**. Same family as the existing source scans,
and this is the defect it exists to catch.

---

## 2.5 What a book gives you

**Nothing is unlocked. Books grant beliefs, not capabilities.**

| Not this | Why |
| --- | --- |
| **No recipes** | Vanilla teaches by doing — you mine iron, you know iron tools. Recipe-by-reading is the wrong verb for this game, independent of progression. No vanilla recipes, no mod recipes. |
| **No map markers** | A book does not annotate the map. It gives you a fact you hold, which you act on yourself. |
| **No quest tracking** | No objectives, no waypoints, no completion state. |

### Books point, they do not track

A book can absolutely send you to a lost city — that is the best thing books do. What the game
does not do is manage the goal. Nothing opens a tracker, nothing draws a line, nothing notices
when you arrive. **The thing you find is the acknowledgement.**

A book cannot be a quest *giver* in any case: a directive needs someone who wants it done and
reacts when it is, and a book's author has usually been dead two centuries and wants nothing.
Living NPCs give directives; books give facts.

**No coordinates.** Books and NPCs speak the way a person would — a region, a direction, a
landmark, a place name you might hear again somewhere else. Coordinates are a waypoint with
extra steps and would make remembering pointless.

What makes this play rather than obstruction is that **the same fact turns up in more than one
place**. A book names the site, an old villager mentions the range it sat behind, another
work's author was born there. None is a full answer; together they are. Site-seeded loot and
shared knowledge pools give this for free.

It only holds if the world speaks *consistently* about where things are. Sources may contradict
because one is stale or secondhand — that is designed. Contradicting because the generator was
sloppy is what kills the layer.

### The journal

A record of what you have been told, and a place to write your own notes.

| Property | Rule |
| --- | --- |
| **Records claims, not truth** | An entry says *this chronicle, written 1043, said the tower stood past the eastern range* — never *the tower is at X* |
| **Nothing ever closes** | No completed state, no greying out, no checkmark. It is a record of what you learned, not a list of things outstanding |
| **Two sources, two entries** | Contradictions sit side by side and the player decides |
| **Never silently corrected** | Learning the tower fell writes a second entry. An auto-correcting journal is an oracle and voids every signal in §2.6 |
| **Books and conversation both** | One channel. A fact read and a fact heard are the same kind of thing, and each entry carries its source and date |
| **Cannot be lost** | Auto-entries are a view of the knowledge pool; player notes persist with it |

Minecraft plus Dwarf Fortress produces far more threads than a player can hold in their head,
which is why this exists at all. The line it must not cross is doing the remembering *for*
you — it holds what you were told, and what it means is yours to work out.

Revisit after release if the community wants otherwise.

### The grant mechanism

What a work teaches is carried by **its references, not by its form.** Each reference may carry
a knowledge payload, and only references in certain roles count toward the grant.

```java
public record KnowledgeGrant(KnowledgeCategory category, int mask) {}

public static void onRead(FigureId reader, WrittenContent work) {
    for (ContentReference ref : work.refs()) {
        if (!ref.role().grantsKnowledge()) continue;   // role gate
        ref.grant().applyTo(KnowledgePool.of(reader)); // OR the mask into the category
    }
    ReadershipLedger.record(reader, work.id());
}
```

Knowledge is a discrete flag tree stored as directories — `philosophy/metaphysics/causation`,
`mathematics/geometry/geometric_mean_theorem` — with the directory layout *being* the tree, so
nothing declares a category and nothing can disagree with it. A reference can point at a flag
directly, so a book can *be* the mechanism that carries a specific piece of knowledge. Display
renders the same id dotted.

**A flag's bit is authored, never assigned at load.** A grant persists as a mask, so deriving
bits from file or sort order would silently renumber every saved reader's knowledge the day a
pack adds a flag — the same defect as storing a line by its position (§2.2). Nothing persisted
may take its identity from where it sits in a file.

Form decides only **whether readership is bookkept**. It never decides what is learned. The
consequence worth stating plainly: **two Manuals grant different things.**

For villagers, knowledge gates who can write what. For the player it gates conversation and
nothing else.

### Three layers, none of them a UI feature

| Layer | Scope | Answers |
| --- | --- | --- |
| **Readership** | Per individual | Has *this person* read *this work*? |
| **Cultural canon** | Per civilization | Is this work well known here? |
| **Knowledge** | Per reader | What do you now believe? |

Readership lets an NPC recognise a work the player is carrying, or fail to. Canon makes a work
quotable in one civilization and unheard-of in the next.

### Reading lets you ask

Reading adds to the player's knowledge pool, and **held knowledge opens dialogue** (§S1). You
can ask about what you read; NPCs answer only from their own pools, refuse distinctly when they
cannot, and redirect toward someone better informed. A living witness can contradict a
two-hundred-year-old account.

The knowledge persists whether or not you still hold the book. Losing the item does not lose
the fact.

### The one exception, and why it is not one

Enchanting treatises (§4.7) do gate a capability. The distinction that resolves it:

> **A book never gates something vanilla gave you freely. It may replace the source of
> something vanilla already gated.**

Vanilla enchantments were always behind a random table roll and a random loot book. The rework
changes *what an enchanted book is*, not whether one is needed. No new lock is added.

**Nothing here gates vanilla.** A player who never opens a book loses no recipe, structure,
advancement or exploration path, and no book shortcuts vanilla exploration by revealing the
location of a vanilla structure.

---

## 2.6 Fallibility

### Truth is the default

**Most books are accurate.** An eyewitness account of a battle written the year after is simply
correct. A genealogy compiled by the family's own scribe is correct. The rule is *may not be
true*, not *is not true*. If books were reliably false, players would learn to ignore them.
**Because they are usually right, a wrong one costs something.**

### Wrongness has causes

| Mode | Source | Cost |
| --- | --- | --- |
| **Stale** | The book states what was true in 1043. History ticks live (§1.1), so old records become wrong by default | **Free**, and constant |
| **Secondhand** | The author never witnessed it and recorded a rumour that had already degraded | **Free** — emergent from the pool model and the narrator in §2.3 |
| **Deliberate** | Someone knowingly wrote a falsehood | Player path (§2.7) |

### Beliefs the book carries

A book has no location of its own. What it carries is a **frozen snapshot of what its author
believed about locatable things** — where an artifact lay, where a figure was last seen — as of
the composition year.

Belief resolves the way DF resolves it: a **global prior on the record**, then **per-knower
deltas composed at ask time**, never persisted.

**The prior has a home and a clock, and both already exist on the proxy.** DF's artifact record
carries a last-globally-known-location block with its own year — separate from the record's
current location, initialised to nothing, and written by the belief pipeline rather than by
placement. So an object has two answers at once: where it is, and where the world last thought it
was, dated.

**The gap between those two is the mystery**, and it needs no generator. A book claims the crown
lay at the Tomb of Kings; the crown moved when the figure carrying it died in a cave; the book is
right about the year it names and wrong about now. Both halves are ordinary state, and the third —
how it got there — is the event log.

```java
public record LocationClaim(
        SubjectId subject,
        SiteId site, RegionId region, FigureId heldBy,
        int believedYear) {}   // the date of the believed EVENT
```

Four properties, all adopted:

- **The date is the date of the believed event**, not when the knower learned it. Acquisition
  time exists only as a gate deciding whether a rumour has propagated far enough to be usable
  yet, and is discarded after. Propagation delay for free, one less stored field.
- **Retraction is first-class.** Claims exist that say *not* at that site, *not* held by that
  figure — blanking a field rather than replacing it. "I heard it left the Tomb" is knowable
  without knowing where it went. One claim type wipes everything.
- **When nothing resolves, nothing is said.** Not a guess, not the bare prior — silence, which
  matches §S1's distinct refusal.
- **Nobody is staler than the floor.** Everyone shares the prior; divergence comes only from
  holding something fresher. Two NPCs can disagree, but no one is absurdly out of date. The
  same computation over a civilization's pool answers what the civ believes, at no extra cost.

### Misattribution

A work misattributed for two centuries is error rather than deception. This is a **deliberate
divergence** — DF has one author field, written only by the composer, read straight off the
record, with no per-knower attribution anywhere. There is nothing to adopt.

It is carried on `Claim<T>` (§1.10), the primitive already shipped, and **bounded to works with
a locatable proxy**. Only famous books have contested authorship; nobody argues about who wrote
a village ledger. The ledger never stops knowing the truth, the rendered byline can show an
inherited mistake, and a well-informed scholar corrects you.

### Weighing sources

**No truth meter, no confidence score.** Corroboration is emergent, and every signal is
metadata the title page already displays:

| Signal | Reads as |
| --- | --- |
| **Recency** | A book written near the events it describes beats one written centuries later |
| **Proximity** | An author who was there beats one who heard about it |
| **Corroboration** | Independent accounts agreeing outweigh a single source |

Site-seeded loot (§2.3) is what makes this playable: related accounts turn up in one place, so
comparison is possible at all. **The player learns to weigh sources the way a historian does**,
using information that costs nothing extra to store.

---

## 2.7 Player-written works

**One data path, no distinction.** A player-written work gets a content record, a true author —
the player's historical figure (§1.4) — a composition year and a site of composition. From that
point it is the same object as any other work.

It is also **exactly as unfindable as any book written during play**: no locatable proxy, no
belief layer, nobody rumouring about it.

**This was recorded as DF's own asymmetry adopted, and it is not.** DF's live composition path
mints an artifact record exactly as its generation path does; there is no worldgen/live split on
proxies at any layer. The restraint here is ours, and it stands on the arguments already in this
section rather than on precedent: a player may write without limit, propagation must be earned,
and an untrusted author is a case DF never has. **Marked as a divergence in §2.8 rather than
silently kept.**

### Propagation is scribe-gated

Writing alone enters nothing into the world. **A scribe must copy it** — and scribes are
occupation-holders at sites (§1.3). This makes propagation earned, and disposes of the
unbounded-content worry: a player may write a thousand books, but only what a scribe picks up
enters the pipeline, and throughput is a function of how many scribes exist. **Writing is
unbounded; propagation is capped by the world's own capacity.**

**A live composition does not shelve.** A site's shelf is folded from works composed there
*during generation* plus copy events; were composition unconditional, a player's own work would
reach loot tables through its composition site and defeat the gate without touching it. This is
the same divergence as the proxy and rests on the same argument — not on DF, which places in both
clocks, but on the player being an author the world has no reason to trust yet. The scribe is
therefore the only route from a live work to a physical book anywhere, and the site stamped on a
player's work is provenance alone.

The payoff is the point: **a book you wrote, copied by a scribe, propagating outward, found by
a stranger in a ruin two thousand blocks away.**

### Player books are fallible too

A player's work can be stale, secondhand, and wrong — including deliberately. **A player
writing a false account of where an artifact lies, which then propagates as a genuine
historical document, is forgery arriving without being built.**

### Griefing

DF has no untrusted authors, so there is nothing to adopt. Propagation is **on by default**,
and the mitigations are the ones every server with signs and books already relies on:

- Propagated works retain their author figure, so they are **fully attributable**
- Ops can remove a **content record**, which removes it from every copy at once rather than
  requiring a hunt for physical books. The id is tombstoned and can never be re-registered
- Signed authorship is itself a deterrent
- A server toggle governs propagation, and it governs the forgery feature too, because they are
  the same mechanism

Two limits worth stating rather than discovering. **A cover already baked onto a stack is not
re-rendered by removal** — resolution, shelving and loot all stop, but the vanilla title and
author strings written at binding time persist on items already in the world. Since the griefing
case is usually *about the text on the cover*, the removal guarantee is incomplete until the
renderer re-covers at read time (§2.3). And the toggle currently gates **all** live copying
rather than player-authored copying specifically, because a work carries no mark of which clock
wrote it — adding one would be the source field this section forbids. It narrows to the author
when a player has a figure to be.

---

## 2.8 Divergences from DF

Each requires an untranslatability argument or it is provisional.

| Divergence | Argument |
| --- | --- |
| **Generated prose bodies** | DF has no book bodies and its legends narrator is omniscient. Minecraft's UI promises text; there is nothing to translate. The narrator reading the author's pool is a refinement DF's architecture has no place for. **Bounded to the body:** subject choice is DF's affiliation gate (§2.4), adopted unchanged. Only what the sentences *say* comes from belief |
| **Sentence banks as data** | A hardcoded English narrator cannot be localised or modded — the same argument that killed baked name strings |
| **Titles stored as tuples** | Storage layer only; the mechanic is unchanged. Required by §1.8. Carries a cost DF does not have — a title referencing a line rather than containing one can be orphaned by an edit, which is why lines are keyed by text and not by position |
| **Copy count derived from events** | Storage layer only. DF stores a desired count; we never prune events, so the actual count is a query |
| **Tombstone byline fallback** | DF's author clause is omitted when the id dangles. Tombstones make a name available where DF has none — an improvement its architecture cannot express |
| **Misattribution on `Claim<T>`** | No DF mechanism exists for it at any layer. A clean divergence, bounded to proxied works |
| **The journal** | No DF equivalent. Justified by content volume, and constrained so it never does the remembering for the player |
| **Griefing controls** | DF has no untrusted authors |
| **Vanilla copy generation always 0** | Vanilla marks copies-of-copies uncopyable at depth 2. There is no copy depth here (§2.4), so every book stays copyable — which makes a player copying a found work the same act as a scribe copying it. A vanilla mechanic disabled, not adopted |
| **First realisation bakes** | DF re-derives placement on every visit and wipes coordinates unconditionally, which it can afford because nothing in its world state can address a shelf. A player breaking blocks and moving chests destroys that precondition, and Minecraft has no transient map layer beneath the world — the loaded map *is* the world. One branch changed; DF's own first-realisation flag already models it and simply is not consulted for layout |
| **Composition year stored on the work** | DF puts no date on the record and has no room for one; dates live on events, and the authorship event is keyed to a person and prunes with them. Recovering a date means a chain that is lossy twice. Storage layer only — the mechanic is unchanged, and the rule is to timestamp the record whose lifetime we control |
| **Player works do not place** | Not DF's asymmetry — DF mints a proxy in both clocks. Ours, on the argument in §2.7: unbounded authorship by an untrusted author is a case DF never has, since it has no untrusted authors at all |
| **No per-author work cap** | Not a divergence — a correction. DF's gate counts carried artifacts, not works, and throttles hoarders rather than authors. The constant is deleted and production is bounded at the eligibility gate, which is where DF bounds it |
| **Wrongness enters at composition, not in transit** | DF cannot represent transmission drift: copying reproduces a record and never derives a new text, and its rumour layer has no distortion either. Ours agrees — a copy is the same work. What DF lacks is a *body* for drift to appear in, so the divergence is §2.3's narrator, already argued above, and nothing is added here |

---

## 2.9 Open

| Item | Note |
| --- | --- |
| Who files location claims | **Narrowed, not closed.** Three DF producers are now identified: the artifact rumour record, the *stored* event minted alongside every composition, and the dated last-known-location block on the proxy. Every composed work is an artifact, so every work has something to be the subject of a claim. What is still missing is the pass that *files* one — Entry 53's rumour work remains the home, but the belief layer is no longer machinery-less, only producer-less |
| What makes a work contested | Misattribution has a door and a bound and no producer. DF has no mechanism at all, so nothing indicates when a work should acquire a wrong author — a copy made far from home, a work whose author was culled from memory, an author sharing a name with someone better known. Undesigned, not merely unbuilt |
| Where a player composes | A live composition takes a caller-supplied site. Nearest known site is the likely reading once realisation gives sites positions. Low stakes now that live composition does not shelve — the stamp is provenance, and nothing derives placement from it. Note the fallback is no longer a special case: a work composed with no eligible building is stamped to its author and travels, which is the ordinary carried state (§2.4) |
| Site of composition on page one | Named in §2.3 and currently absent. Sites live in regions and a book render may not load one, so the line needs a resolver answering site names from resident state. Proximity is one of §2.6's three weighing signals, so page one is a third short without it — and the journal and claim report want the same resolver |
| Sentence bank depth | Authoring cost, and the long pole. Books do not ship until the renderer does |
| Who creates location rumours | Not censused in DF. Ours will need a source |
| Whether the global prior is ever refreshed | If written only at creation, every baseline belief is frozen and all drift is rumour-borne |
| `WhereIsItem` handler | Reply jump table not decoded; the conversation cluster reaches the belief machinery but the handler's own arm is unconfirmed |
| Journal presentation | Never seen rendered. Revisit post-release |
| Canon threshold | How a work enters a civ's canon. Tuning constant, deferred |
| Invented type ids | Noun tables are keyed on placeholder site and event type ids. No type registry exists for either; the files get renamed when one lands, and nothing in Java changes |
| ~~Form → set by flag match~~ | Superseded: a form declares its own `title_set`. **One form ships untitled — Letter.** Dialog moved to the artistic set |
| The 27th form | Research counted 27 types; the wiki lists 26 writable ones. Most likely a sentinel, shipped as 26 with a failing assertion if not |
| Noun binding re-roll | A title whose line vanished re-rolls within its set; a noun binding whose line vanished widens to a random noun instead, losing the table's register. Same one-line fix, unreachable until packs exist |
| Placeholder quality and pages | `RegionLibrary` supplies `quality = 0` and `pages = 1` because no composition step judges them yet. Zero is indistinguishable from *judged worthless*, and quality is a signal §2.6 asks a player to weigh. Both must be gone by composition; a named constant reads as resolved and will survive if not tracked |
| ~~Title truncation~~ | **Closed.** The 32-character cap is vanilla's codec, so an overrun is a save error rather than a display one. The item name is clamped with an ellipsis; **page one carries the title in full**. Clamping is the common case once titles go live, not the edge |
| ~~Form classification~~ | **Closed by §2.4.** Chosen per author from a candidate list: a never-empty Guide/Essay seed, facet thresholds, the author's own knowledge bits, and known-forms vectors for the three performed types |
| A claim about something that does not exist | **Half closed.** Every composed work is now a real record, so a claim always has a referent and no work is unclaimable. What remains undesigned is the *fabricated* referent — a hoard that was never there — which §2.6's three wrongness modes still cannot produce, since all three presuppose something real to be wrong about. A stale claim about a real object that moved is now the common case and covers most of what this row was worried about |
| An NPC who knowingly lies | §2.6 routes *deliberate* falsehood to §2.7, the player path. Every NPC falsehood in the design is honest error from a stale or secondhand pool. A figure who holds the truth and says otherwise has no mechanism, and no DF precedent was found — an original decision needing its own argument |
| Title corpus depth | 150 instructional and 18 artistic, matching DF. Art multiplies through its adjective, noun, phrase and pronoun slots; instruction has one slot and carries 17 of 26 forms, so the asymmetry is load-bearing rather than incidental. Noun tables remain thinner and are blocked on site and event type registries |
| The civilization half of the affiliation gate | Nothing links a figure to a `CivId` anywhere in the tree, so affiliation answers the home site and empty for civ. §2.4's secondhand chronicler — the scholar writing about a war he never saw — cannot yet exist. The failure looks like success: books generate, titles render, and the only symptom is that nobody writes about a war they did not fight in |
| Prerequisite edges vs. the directory tree | **Settled.** Discovery needs a second relation the folders cannot express — which flag must already be known before this one can be discovered — and DF's edges cross word boundaries, so it is not derivable from the hierarchy. The predecessor is named in the flag's own file, one per flag, with a load-time check that every named predecessor resolves and the graph is acyclic. **Rejected:** a separate edge list per discipline, which is legible in one place but is a second structure that must agree with the first — the drift this project has hit repeatedly (`PERFORMED_TYPES` beside the enum, `mod_version` against this file, two copies of §S2), and a pack removing a flag would leave a dangling edge. Keeping the edge on the node extends §2.5's *nothing can disagree with the tree* to the second relation rather than carving an exception into it. **One predecessor, not many** — DF's tests read as single named bits, so prerequisites stay a forest: trivial acyclicity, one authored line per flag, and widening later is easy where narrowing after packs exist is not. DF hardcodes both the tables and the edges, so the divergence is where they are authored, not how they work |
| The live composition gate | The cap is deleted and generation is bounded by the profession gate, but **live composition has no bound at all**. DF's eligibility rule sits on its generation wrappers only, and its live path runs behind a low per-tick roll with no profession test above it. DF can afford that because its histories end; a Minecraft save does not. This is the one bound with no DF answer to adopt, and it is the direct cost of the referenceability rule — works are exactly what nothing can delete |
| The subject pool outlives the event log | Pools and cursors persist; the log does not. Today both are empty so nothing shows. **Whatever gives the event log writers must give it persistence in the same change** — otherwise a reload leaves every author holding dangling ids behind an advanced cursor that says those events were already read, and the pool cannot refill. Worse than empty, and silent |
| What decides whether a site keeps books | Held with a trigger. The rule is holdings-derived and therefore self-referential: it opens the carried branch exactly once per site, so a region's whole mobile literature is one volume. Measured, not assumed. DF asks whether the site has a library *building* — structural, independent of contents. Closes with site realisation and population, and **must not be closed by a population threshold before then**, since population is itself measured broken and about to move |
| Structure-level whereabouts | v1 stores a site and no building. DF stores both, and the second half arrives with realisation and the building system that can issue an id. Recorded so *staged* and *forgotten* stay distinguishable — the migration is a component added to a sealed record, which is a version bump and nothing else |
| Displacement producers | **Narrowed, not closed.** Three of §5.4's five ship — death, bequest and finding. Repatriation is blocked on a `CivId` being attached to a site, which nothing in the tree does; sacking is blocked on a conquest and on §7's destruction event, neither of which exists. Both are absences with named prerequisites and nothing is stubbed for either. Looting, trade and theft belong to the motivation layer and are unchanged |
| Scattered vs. shelved | The one-bit distinction is adopted, and only death sets it — but it now has a reader: finding takes what is loose at a site and leaves what the place keeps, so the bit decides an outcome rather than merely being stored. Whether a ruined or sacked site should scatter its whole collection is still undecided, and DF does not answer it — its site-death pipeline never touches the objects |
| Whether copies inherit a proxy | Every composed work mints an artifact record, and DF mints a separate one per physical copy while keeping only set membership in the holding place. Ours has no per-copy record and derives copy count from events. The two agree on what is *stored*; whether a copy is independently locatable is unresolved, and it decides whether a looted copy can be tracked separately from its original |
| Quality and writing skill | Quality is a uniform draw shifted by the works-composed tally. A tally is not a skill: a figure who trained without composing is identical to one who never trained. Confirm whether DF rolls against the writing skill before this hardens — it is stored, so changing it later is a migration |
| Which works get a proxy | Every worldgen work is proxied today, so findability means "written before the player arrived" — a technical fact, not a fictional one. §2.4's prose says famous books. Copy count is the natural gate and now means the number of places that wanted a work. Bounded but not small once births land |