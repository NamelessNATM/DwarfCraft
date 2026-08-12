# §2 — Literature

Books are the first system built entirely out of §1's parts. Nothing here needs new
infrastructure: a global registry with lightweight local pointers is the tombstone ledger
again, provenance through tombstones is §1.5 paying off, and pre-placed objects positioned
at realisation is the third persistence policy from §1.6.

The design rests on one sentence, and everything below serves it:

> **A book records what its author believed at the moment they wrote it.**

Not what is true. That distinction is the entire mechanic — if books were always right they
would be a lookup table with pages, and reading would be retrieval rather than judgement.

---

## 2.1 Content and carrier

A book is **two objects**.

```java
/** GLOBAL — composed once, lightweight, permanent. Never culled, never pruned. */
public class WrittenContent {
    ContentId id;
    Optional<TitleTuple> title;    // (set, lineKey, binding, seed) — never a String, per §1.8
    Optional<FigureId> authorId;   // may outlive expansion — expected, not an error
    Identifier form;               // registry-backed, not an enum
    List<ContentReference> refs;   // what it is about, and in what role
    SiteId composedAt;
    int composedYear;
    int quality;
    int pages;
}

public record ContentReference(ReferenceTarget target, ReferenceRole role) {}
```

One abstract work can back a hundred physical copies. One physical codex can bind several
distinct works by carrying several carrier entries with different page ranges.

**Literary form is discoverable knowledge.** A civilization must invent the concept of a
Chronicle before anyone in it can write one. Forms are a data-driven registry — **26 writable
types**, each declaring which title set it draws from, and a pack may add more. Two of them
(`letter`, `dialog`) declare no set and ship untitled by design.

A reference carries **no knowledge payload until §2.5's role gate exists**. Shipping the field
early would be a persisted field with no reader, which is the defect §2.4 asserts against.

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
Generated titles will overrun this often enough to matter for the item tooltip, which is where a
player first meets a book. Whether to prefer shorter lines on overrun needs real generated
output to judge (§2.9).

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

A form matching no set gets **no title at all**, and at least one form yields an empty title by
design. Not every written thing is titled.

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
    Binding titleSubject(ContentForm form, RandomSource rng);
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
That only works if the books in one place belong together. A chest's books are a query against
that site's own history, so a ruin yields works by authors who died there, about figures buried
nearby. A global pool would produce unrelated items and make the layer read as thin.

| Where | What is in it |
| --- | --- |
| **Villages** — the librarian's chest | Recent, local, mundane. Teaches that books are readable and that reading does something. |
| **Ruins** | Authors who died there, civilizations that fell, often the last surviving copy. |

---

## 2.4 Composition, copying, distribution

### Books are composed during simulation

Content and physical item are created **together, at the moment of composition**, during the
annual pass. Never at site load.

```java
public class BookComposition {
    static final int MAX_BOOKS_PER_AUTHOR = 3;

    public static void compose(FigureId author, WorkListScope scope, int year) {
        if (scope.history().bookCountFor(author) >= MAX_BOOKS_PER_AUTHOR) return;
        WrittenContent content = ContentComposer.compose(author, scope, year);
        scope.contentLedger().register(content);
        scope.history().record(new CompositionEvent(author, content.id(), year));
    }
}
```

The per-author cap is the only available control (§1.9) — these objects have no prune path, so
production is bounded rather than the results collected. Book count is bounded by figure count,
which is bounded by site count, which sizing already caps (§1.2). The unbounded content-table
problem does not arise because the civilized world has edges.

This is also the first stage that produces a legends record, closing the open item that gates
estimate validation.

### Two kinds of named thing

DF splits its named objects, and the split is worth stealing deliberately:

| Kind | Belief machinery | Example |
| --- | --- | --- |
| **Knowledge object** | You know it or you don't — a membership set of ids | A text |
| **Locatable object** | Global prior plus per-knower deltas | A physical artifact |

A text has no position, true or believed. A famous book is made findable by minting a
**locatable proxy** — an artifact record holding the item and carrying a snapshot of the title.
Asking after a book resolves as an artifact question, and silently has no answer for any book
that is not one.

That keeps the expensive belief layer attached to a small, bounded set of objects, and it is
the same restraint as religion projecting values but never law (§7).

**Worldgen composition mints a proxy. Live composition does not.** A book written during play
has an item, a content record, and nobody holding an opinion about where it is.

### Distribution follows the split

| Object | How it reaches the world | Persisted |
| --- | --- | --- |
| **Proxied originals** | Pre-placed at composition, positioned at realisation | Existence, in the global ledger; placement derived |
| **Ordinary copies** | Site-seeded vanilla loot tables | Nothing — re-derives from seed |

Copies need no ledger because they are not locatable. The clean-region rule (§1.7) survives
untouched for the bulk of books, and only the small proxied set costs anything. Vanilla loot
tables are lazy — an unopened chest stores a table reference and a seed, so a clean region
drops and re-derives an identical table; an opened chest is vanilla's to persist and the mod
does not write there.

A book in a player's inventory after their region is dropped still works, because its content
record was never in the region.

### Copying runs in both clocks

Copying never mints a new content record and leaves no mark on the copy — **there is no copy
depth**, and it is not a signal a player can weigh.

- **During generation** — an annual-pass operation, producing a copy event.
- **During play** — an ordinary activity performed by a scribe, stamped with the figure who did
  it.

Libraries and scribes carry a **desired-copies count, default 2, held per library rather than
per work**. A place can acquire something it has never held, which is what makes a work travel;
under a global reading every work would saturate in the building it was written in and copying
would stop within decades. So the world-wide count is **the number of places that wanted it** —
fame as a fact about the world rather than a replication counter.

Nothing about this is aware of collapse; it is ordinary background behaviour whose consequence
is that when a civilization falls, its literature is already distributed across several
buildings in several places. **This is why literature survives civilizational collapse** — not
a special case, just the residue of a routine that ran for two hundred years.

**A library stores ids, not items.** Its name, a list of copied-work ids, and its
desired/supplies counts. The works live in the global ledger; the building holds references.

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
belief layer, nobody rumouring about it. That is DF's own asymmetry adopted, not a rule
invented here.

### Propagation is scribe-gated

Writing alone enters nothing into the world. **A scribe must copy it** — and scribes are
occupation-holders at sites (§1.3). This makes propagation earned, and disposes of the
unbounded-content worry: a player may write a thousand books, but only what a scribe picks up
enters the pipeline, and throughput is a function of how many scribes exist. **Writing is
unbounded; propagation is capped by the world's own capacity.**

**A live composition does not shelve.** A site's shelf is folded from works composed there
*during generation* plus copy events; were composition unconditional, a player's own work would
reach loot tables through its composition site and defeat the gate without touching it. Same
asymmetry as the proxy, for the same reason — worldgen composition places, live composition
does not. The scribe is therefore the only route from a live work to a physical book anywhere,
and the site stamped on a player's work is provenance alone.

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
| **Generated prose bodies** | DF has no book bodies and its legends narrator is omniscient. Minecraft's UI promises text; there is nothing to translate. The narrator reading the author's pool is a refinement DF's architecture has no place for |
| **Sentence banks as data** | A hardcoded English narrator cannot be localised or modded — the same argument that killed baked name strings |
| **Titles stored as tuples** | Storage layer only; the mechanic is unchanged. Required by §1.8. Carries a cost DF does not have — a title referencing a line rather than containing one can be orphaned by an edit, which is why lines are keyed by text and not by position |
| **Copy count derived from events** | Storage layer only. DF stores a desired count; we never prune events, so the actual count is a query |
| **Tombstone byline fallback** | DF's author clause is omitted when the id dangles. Tombstones make a name available where DF has none — an improvement its architecture cannot express |
| **Misattribution on `Claim<T>`** | No DF mechanism exists for it at any layer. A clean divergence, bounded to proxied works |
| **The journal** | No DF equivalent. Justified by content volume, and constrained so it never does the remembering for the player |
| **Griefing controls** | DF has no untrusted authors |
| **Vanilla copy generation always 0** | Vanilla marks copies-of-copies uncopyable at depth 2. There is no copy depth here (§2.4), so every book stays copyable — which makes a player copying a found work the same act as a scribe copying it. A vanilla mechanic disabled, not adopted |

---

## 2.9 Open

| Item | Note |
| --- | --- |
| Who files location claims | The composition mechanism exists and nothing produces a claim. No task in this section covers it, and DF's producer was never censused — Entry 53 is where rumour propagation lives. Without one the belief layer is inert, however correct |
| What makes a work contested | Misattribution has a door and a bound and no producer. DF has no mechanism at all, so nothing indicates when a work should acquire a wrong author — a copy made far from home, a work whose author was culled from memory, an author sharing a name with someone better known. Undesigned, not merely unbuilt |
| Where a player composes | A live composition takes a caller-supplied site. Nearest known site is the likely reading once realisation gives sites positions. Low stakes now that live composition does not shelve — the stamp is provenance, and nothing derives placement from it |
| Site of composition on page one | Named in §2.3 and currently absent. Sites live in regions and a book render may not load one, so the line needs a resolver answering site names from resident state. Proximity is one of §2.6's three weighing signals, so page one is a third short without it — and the journal and claim report want the same resolver |
| Sentence bank depth | Authoring cost, and the long pole. Books do not ship until the renderer does |
| Who creates location rumours | Not censused in DF. Ours will need a source |
| Whether the global prior is ever refreshed | If written only at creation, every baseline belief is frozen and all drift is rumour-borne |
| `WhereIsItem` handler | Reply jump table not decoded; the conversation cluster reaches the belief machinery but the handler's own arm is unconfirmed |
| Journal presentation | Never seen rendered. Revisit post-release |
| Canon threshold | How a work enters a civ's canon. Tuning constant, deferred |
| Invented type ids | Noun tables are keyed on placeholder site and event type ids. No type registry exists for either; the files get renamed when one lands, and nothing in Java changes |
| Form → set by flag match | Superseded: a form declares its own `title_set`. Forms with no set ship untitled |
| The 27th form | Research counted 27 types; the wiki lists 26 writable ones. Most likely a sentinel, shipped as 26 with a failing assertion if not |
| Noun binding re-roll | A title whose line vanished re-rolls within its set; a noun binding whose line vanished widens to a random noun instead, losing the table's register. Same one-line fix, unreachable until packs exist |
| Placeholder quality and pages | `RegionLibrary` supplies `quality = 0` and `pages = 1` because no composition step judges them yet. Zero is indistinguishable from *judged worthless*, and quality is a signal §2.6 asks a player to weigh. Both must be gone by composition; a named constant reads as resolved and will survive if not tracked |
| Title truncation | Vanilla caps item titles at 32 characters and generated titles will exceed it. Whether to prefer shorter lines on overrun or accept the cut needs real generated output — revisit at composition |
| Form classification | Composition stamps `MANUSCRIPT` for every work. Inert — form is read only by title-set selection, which degrades to untitled — but it gates real titles. Lands when `ContentForms` and `TextSets` reach the worker |
| Quality and writing skill | Quality is a uniform draw shifted by the works-composed tally. A tally is not a skill: a figure who trained without composing is identical to one who never trained. Confirm whether DF rolls against the writing skill before this hardens — it is stored, so changing it later is a migration |
| Which works get a proxy | Every worldgen work is proxied today, so findability means "written before the player arrived" — a technical fact, not a fictional one. §2.4's prose says famous books. Copy count is the natural gate and now means the number of places that wanted a work. Bounded but not small once births land |