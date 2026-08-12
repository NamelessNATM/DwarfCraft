package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.narrate.EventAccount;
import com.dwarfcraft.sim.narrate.EventNarrator;
import com.dwarfcraft.sim.recall.Recollection;
import com.dwarfcraft.sim.recall.Subjects;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleRenderer;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What is on the pages of a work: front matter, then what its author had to say (§2.3).
 *
 * <h2>Nothing here is stored</h2>
 *
 * <p>A page is produced when a book is looked at, out of the ledgers and the sentence banks, and
 * thrown away again. There is no pointer into a bank, no cached text and no page count written
 * anywhere — so a pack that deepens a bank re-narrates every book in every existing save, and a
 * work whose author is later found to have believed something else says the new thing. That is the
 * whole reason the banks ship as data.
 *
 * <p><b>It is also why length lives here.</b> How long a work runs is how much its author had to
 * say, which is a fact about their knowledge pool in the year they wrote — not a number anybody
 * rolled. {@link WorkLength} is that answer, and it is the only one: no record stores a page count
 * for this to disagree with.
 *
 * <h2>The author is not the narrator of record</h2>
 *
 * <p>Every account on these pages is assembled against the <em>author's</em> holder id, never
 * against {@link HolderId#common()} and never against the event log. An author who never heard of a
 * battle writes nothing about it; one who heard a stale version writes the stale version. Neither
 * is implemented here — both are what comes back out of {@link Recollection} when it is asked as
 * that person, which is the design sentence of §2.3 made literal.
 */
public final class Pages implements WorkPages {
	/** The title page, which every work has and which is page zero of it. */
	private static final int FRONT_MATTER_PAGES = 1;

	/**
	 * How much of a damaged volume is lost, as a fraction of it: never less than a page, never more
	 * than half from either end. A book torn to nothing would be an item that opens on emptiness,
	 * which reads as a bug rather than as damage.
	 */
	private static final int MOST_LOST = 2;

	/** How many words the quality scale is read in on a title page. */
	private static final int BANDS = 5;

	private final ContentLedger content;
	private final FigureLedger figures;
	private final TitleRenderer titles;
	private final ClaimLedger beliefs;
	private final KnowledgePoolData pools;
	private final Recollection recollection;
	private final EventNarrator narrator;
	private final Subjects subjects;

	public Pages(ContentLedger content, FigureLedger figures, TitleRenderer titles,
			ClaimLedger beliefs, KnowledgePoolData pools, Recollection recollection,
			EventNarrator narrator, Subjects subjects) {
		this.content = Objects.requireNonNull(content, "content");
		this.figures = Objects.requireNonNull(figures, "figures");
		this.titles = Objects.requireNonNull(titles, "titles");
		this.beliefs = Objects.requireNonNull(beliefs, "beliefs");
		this.pools = Objects.requireNonNull(pools, "pools");
		this.recollection = Objects.requireNonNull(recollection, "recollection");
		this.narrator = Objects.requireNonNull(narrator, "narrator");
		this.subjects = Objects.requireNonNull(subjects, "subjects");
	}

	/**
	 * The whole work, page zero first: the title page, then the body.
	 *
	 * <p>A work the ledger cannot resolve has no pages at all — not an error page and not a blank
	 * one. The cover already reads <em>An Untitled Work</em> for it, and a book of a work nobody
	 * remembers is a book with nothing in it, which is the honest render of that state (§2.1).
	 */
	public List<Component> of(WorkId work) {
		Objects.requireNonNull(work, "work");

		Optional<WrittenContent> record = content.resolve(work);

		if (record.isEmpty()) {
			return List.of();
		}

		List<Component> body = body(record.get());
		List<Component> pages = new ArrayList<>(body.size() + FRONT_MATTER_PAGES);

		pages.add(titlePage(record.get(), body.size() + FRONT_MATTER_PAGES));
		pages.addAll(body);

		return List.copyOf(pages);
	}

	/**
	 * The pages one physical object holds: its volume of the work, less whatever it has lost.
	 *
	 * <p>The volume is sliced out of the current narration, so the same carrier yields different
	 * text after a bank is deepened — deliberately. What it may never yield is a different
	 * <em>volume</em>, which is why the ordinal is the one thing the carrier stores (§2.1).
	 *
	 * <p>A volume past the end of what the work now narrates to reads as empty: a work that has
	 * shrunk leaves its later volumes holding nothing, which is a book whose text is lost rather
	 * than a crash.
	 */
	@Override
	public List<Component> of(WorkCarrier.Excerpt excerpt) {
		Objects.requireNonNull(excerpt, "excerpt");

		List<Component> whole = of(excerpt.work());

		if (whole.isEmpty()) {
			return List.of();
		}

		Optional<PageRange> range = Volumes.rangeOf(excerpt.volume(), whole.size());

		if (range.isEmpty()) {
			return List.of();
		}

		List<Component> volume = whole.subList(range.get().firstPage(), range.get().lastPage() + 1);

		return List.copyOf(torn(volume, excerpt));
	}

	/**
	 * How many pages {@code work} runs to right now — the title page plus whatever its author had to
	 * say. Never zero, even for a work the ledger has lost: an item has to be openable.
	 */
	@Override
	public int pages(WorkId work) {
		return Math.max(1, of(work).size());
	}

	/**
	 * Page one: title, form, byline, year, place, length, quality, topics (§2.3).
	 *
	 * <p>Every signal §2.6 asks a player to weigh is on it, which is the point of the page — a
	 * misattributed work carries its wrong byline here, and a poor one says so.
	 */
	private Component titlePage(WrittenContent work, int pages) {
		List<Component> lines = new ArrayList<>();

		lines.add(work.title()
				.map(titles::render)
				.map(Component::literal)
				.map(Component.class::cast)
				.orElseGet(() -> Component.translatableWithFallback(
						"dwarfcraft.book.untitled", "An Untitled Work")));

		lines.add(Component.translatableWithFallback(
				"dwarfcraft.content_form." + work.form().getNamespace() + "." + work.form().getPath(),
				work.form().getPath()));

		lines.add(Component.translatableWithFallback("dwarfcraft.book.page.byline", "Written by %s",
				AuthorView.resolve(figures, work.author()).byline(titles.names())));

		lines.add(Component.translatableWithFallback("dwarfcraft.book.page.composed",
				"In the year %s", work.composedYear()));

		// The place is named only if this caller can name it. Resolving a site means reaching into
		// the region that holds it, and a render may not load one (§S2.3) — so an unresolvable site
		// is a line that is not printed rather than a raw id shown to a player.
		place(work).ifPresent(lines::add);

		lines.add(Component.translatableWithFallback("dwarfcraft.book.page.length", "%s pages",
				pages));

		lines.add(quality(work.quality()));

		topics(work).ifPresent(topics -> lines.add(Component.translatableWithFallback(
				"dwarfcraft.book.page.topics", "On: %s", topics)));

		return joined(lines);
	}

	/**
	 * The body: every event this work is about, as its author held it, in the register its form
	 * asks for.
	 *
	 * <p>An event the author has nothing on contributes nothing — not a gap, not a note, not a line
	 * saying so. A book is what somebody wrote, and nobody writes a paragraph about the thing they
	 * never heard of. A work whose every subject is like that is a title page and no more, which is
	 * a real and legible object: a work its author could not fill.
	 */
	private List<Component> body(WrittenContent work) {
		HolderId author = work.author().map(HolderId::of).orElseGet(HolderId::common);
		KnowledgePool pool = work.author().map(pools::pool).orElse(KnowledgePool.EMPTY);
		List<Component> sentences = new ArrayList<>();

		for (ContentReference ref : work.refs()) {
			if (!(ref.target() instanceof ReferenceTarget.OfEntity entity)
					|| !(entity.id() instanceof EventId event)) {
				continue;
			}

			Optional<EventAccount> account = recollection.recall(event, author, beliefs);

			if (account.isEmpty()) {
				continue;
			}

			sentences.addAll(
					narrator.narrate(account.get(), pool, work.composedYear(), work.form()));
		}

		return paginate(sentences);
	}

	/**
	 * Sentences packed into pages, greedily, and never split across one.
	 *
	 * <p>A sentence longer than a page gets a page of its own and overruns it rather than being cut
	 * mid-clause: the reading screen wraps, and half a sentence on a page is a rendering artefact a
	 * player would read as damage — which is a thing this system means something specific by.
	 */
	private static List<Component> paginate(List<Component> sentences) {
		List<Component> pages = new ArrayList<>();
		List<Component> page = new ArrayList<>();
		int length = 0;

		for (Component sentence : sentences) {
			int cost = sentence.getString().length() + 1;

			if (!page.isEmpty() && length + cost > Volumes.CHARACTERS_PER_PAGE) {
				pages.add(joined(page));
				page = new ArrayList<>();
				length = 0;
			}

			page.add(sentence);
			length += cost;
		}

		if (!page.isEmpty()) {
			pages.add(joined(page));
		}

		return pages;
	}

	/**
	 * What is left of a damaged volume.
	 *
	 * <p>How much is gone is drawn from the work, the volume and which end it went from — so one
	 * torn book is missing the same pages every time it is opened, without a number having been
	 * written down anywhere. It shifts when the narration does, which is correct: the damage is
	 * <em>most of the front</em>, not <em>pages one through six</em>.
	 */
	private static List<Component> torn(List<Component> volume, WorkCarrier.Excerpt excerpt) {
		if (!excerpt.damage().isDamaged() || volume.isEmpty()) {
			return volume;
		}

		RandomSource random = RandomSource.create(
				excerpt.work().uuid().getMostSignificantBits() * 31L + excerpt.volume());

		int first = excerpt.damage().lostOpening() ? lost(volume.size(), random) : 0;
		int last = volume.size() - (excerpt.damage().lostEnding() ? lost(volume.size(), random) : 0);

		// Both ends of a one-page volume would meet in the middle. A torn book keeps a page: an
		// object that opens on nothing reads as broken, and this one is meant to read as damaged.
		return first < last ? volume.subList(first, last) : volume.subList(0, 1);
	}

	private static int lost(int pages, RandomSource random) {
		return 1 + random.nextInt(Math.max(1, pages / MOST_LOST));
	}

	/**
	 * Which band a quality falls in (§2.6). Words rather than a number, because a title page is a
	 * thing a player reads and <em>quality 63</em> is a number out of a system they cannot see.
	 *
	 * <p>The English travels with the key, as every other book string does: a dedicated server
	 * loads vanilla's language file and nothing else, so a bare key would print itself onto the
	 * title page of every book in a headless world.
	 */
	private static Component quality(int quality) {
		int band = quality * BANDS / (Judgement.MAX_QUALITY + 1);

		return switch (band) {
			case 0 -> Component.translatableWithFallback("dwarfcraft.book.quality.poor",
					"Poorly made");
			case 1 -> Component.translatableWithFallback("dwarfcraft.book.quality.plain",
					"Plainly made");
			case 2 -> Component.translatableWithFallback("dwarfcraft.book.quality.well_made",
					"Well made");
			case 3 -> Component.translatableWithFallback("dwarfcraft.book.quality.fine",
					"Finely made");
			default -> Component.translatableWithFallback("dwarfcraft.book.quality.masterful",
					"A masterwork");
		};
	}

	/**
	 * Where it was written, if this caller has anything that can name a site without loading its
	 * region. The shipped wiring does not, so the line is usually absent — an omission rather than
	 * an id, because a title page is read by a player (§2.5).
	 */
	private Optional<Component> place(WrittenContent work) {
		return subjects.binding(work.composedAt())
				.filter(Binding.OfName.class::isInstance)
				.map(Binding.OfName.class::cast)
				.map(place -> Component.translatableWithFallback("dwarfcraft.book.page.at", "At %s",
						titles.names().render(place.name())));
	}

	/** The topics a work says it covers, or nothing if it names none. */
	private Optional<Component> topics(WrittenContent work) {
		List<String> named = new ArrayList<>();

		for (ContentReference ref : work.refs()) {
			if (ref.target() instanceof ReferenceTarget.OfTopic topic) {
				named.add(Component.translatableWithFallback(
						"dwarfcraft.topic." + topic.token().getNamespace() + "."
								+ topic.token().getPath(),
						topic.token().getPath()).getString());
			}
		}

		return named.isEmpty() ? Optional.empty() : Optional.of(Component.literal(
				String.join(", ", named)));
	}

	/**
	 * Several lines as one page.
	 *
	 * <p>Flattened to text here rather than kept as a component tree, because a page <em>is</em> a
	 * string to vanilla's book screen. Flattening at the render is the same discipline the cover
	 * follows (§2.1): the tuple and the ledgers keep the structure, and only the projection loses
	 * it — so the day a bespoke reading screen exists, this is what changes and nothing stored does.
	 */
	private static Component joined(List<Component> lines) {
		StringBuilder page = new StringBuilder();

		for (Component line : lines) {
			if (!page.isEmpty()) {
				page.append('\n');
			}

			page.append(line.getString());
		}

		return Component.literal(page.toString());
	}
}
