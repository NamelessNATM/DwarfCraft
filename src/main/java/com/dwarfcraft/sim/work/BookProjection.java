package com.dwarfcraft.sim.work;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.title.TitleRenderer;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A carrier as a vanilla {@code written_book} (§2.1).
 *
 * <p><b>The component is authoritative; vanilla's own fields are a projection of it.</b> Everything
 * a book is — which works, whose hand, which pages — lives in {@link WorkCarrier} and in the global
 * ledgers it points at. What this class writes into {@link WrittenBookContent} is the cover: a
 * title and a byline, for display and search, derived from those ids and never read back. Deriving
 * it again produces it again, so nothing here can go stale in a way that matters, and a pack that
 * rewrites the title lines re-covers every book in every existing save the next time one is bound.
 *
 * <p>That is also why the flattening to {@code String} is tolerable. Vanilla's title and author are
 * strings, so projecting them bakes one language onto the item — but onto the <em>projection</em>,
 * which is regenerable, and never onto the {@link com.dwarfcraft.sim.title.TitleTuple} that would
 * make the choice permanent (§S10.1). If a bespoke screen is ever wanted, the carrier component
 * already holds everything it would need and the migration is a renderer swap.
 *
 * <h2>What is deliberately not projected</h2>
 *
 * <p><b>No length.</b> How many pages a book runs to is how much its author had to say, which
 * {@link Pages} answers by narrating it. The projection asks at bind time and stores nothing —
 * which is why a carrier holds a volume ordinal and not a page range (§2.1).
 *
 * <p><b>No generation.</b> Vanilla counts how many times a book has been copied; §2.4 says there is
 * no copy depth and it is not a signal a player may weigh, so every projected book is an original.
 * Copying is recorded as an event against the work, where the count of copies is a query rather
 * than a number on any one item.
 */
public final class BookProjection {
	/**
	 * The longest title vanilla's component will encode ({@code Codec.string(0, 32)} — a longer one
	 * is a serialization failure, not a truncated tooltip), so a generated title that overruns is
	 * cut here rather than discovered at save time.
	 */
	private static final int TITLE_LIMIT = WrittenBookContent.TITLE_MAX_LENGTH;

	private static final String ELLIPSIS = "…";

	private final ContentLedger content;
	private final FigureLedger figures;
	private final TitleRenderer titles;
	private final Authorship attribution;
	private final WorkPages pages;

	public BookProjection(ContentLedger content, FigureLedger figures, TitleRenderer titles,
			ClaimLedger beliefs, WorkPages pages) {
		this.content = Objects.requireNonNull(content, "content");
		this.figures = Objects.requireNonNull(figures, "figures");
		this.titles = Objects.requireNonNull(titles, "titles");
		this.attribution = new Authorship(content, beliefs);
		this.pages = Objects.requireNonNull(pages, "pages");
	}

	/**
	 * A whole work as the physical objects that carry it: one book, or several numbered volumes if
	 * it does not fit in one (§2.1).
	 *
	 * <p>The split itself is {@link Volumes#bind}, which knows nothing about items — one record
	 * backs every volume, and what differs between them is a page range. This adds the covers.
	 */
	public List<ItemStackTemplate> bind(WrittenContent work) {
		Objects.requireNonNull(work, "work");

		List<WorkCarrier> volumes = Volumes.bind(work.id(), pages.pages(work.id()));
		List<ItemStackTemplate> books = new ArrayList<>(volumes.size());

		for (WorkCarrier volume : volumes) {
			books.add(book(volume));
		}

		return List.copyOf(books);
	}

	/**
	 * The item for a carrier: a vanilla written book holding the carrier component and the cover
	 * derived from it.
	 *
	 * <p>An {@link ItemStackTemplate} rather than a stack, because composition runs during the
	 * annual pass and a stack cannot be built before a world is loaded. The template is what loot
	 * and placement take; {@code create()} turns it into an item when there is a world to hold one.
	 */
	public ItemStackTemplate book(WorkCarrier carrier) {
		return new ItemStackTemplate(Items.WRITTEN_BOOK, DataComponentPatch.builder()
				.set(ModRegistries.CARRIED_WORKS, carrier)
				.set(DataComponents.WRITTEN_BOOK_CONTENT, cover(carrier))
				.build());
	}

	/**
	 * What vanilla shows for this carrier: the cover, and the pages narrated for it right now.
	 *
	 * <p>Resolved through the ledgers and the sentence banks on every call, and stored only as a
	 * consequence of building an item — which is regenerated from the carrier component whenever
	 * one is bound. Nothing read here is ever read back (§2.1).
	 *
	 * <p>{@code resolved} is true because {@link Pages} hands back text: the tokens were substituted
	 * where the author's knowledge decided which of them could be, and no selector survives to here.
	 */
	public WrittenBookContent cover(WorkCarrier carrier) {
		Objects.requireNonNull(carrier, "carrier");

		return new WrittenBookContent(
				Filterable.passThrough(title(carrier)),
				author(carrier).getString(),
				0,
				pages(carrier),
				true);
	}

	/**
	 * The pages of every excerpt this object binds, in the order it binds them.
	 *
	 * <p>A codex is its works one after another, each opening on its own title page — which is what
	 * a bound-together set of works physically is, and is why no separator is inserted between them.
	 */
	private List<Filterable<Component>> pages(WorkCarrier carrier) {
		List<Filterable<Component>> bound = new ArrayList<>();

		for (WorkCarrier.Excerpt excerpt : carrier.excerpts()) {
			for (Component page : pages.of(excerpt)) {
				bound.add(Filterable.passThrough(page));
			}
		}

		return List.copyOf(bound);
	}

	/**
	 * The cover title: the work's own rendered title, said to be a volume of something longer or one
	 * work among several where it is.
	 *
	 * <p>A codex is titled after the first work it binds and says so, because there is no single
	 * title for several works and inventing one would name a book nobody wrote. The volume suffix is
	 * skipped for a codex on the same ground — <em>volume two</em> of which of them?
	 *
	 * <p>A work the ledger cannot resolve and a work that was never titled produce the same cover.
	 * They are different facts, but not to a reader holding the book: both are a work with no name,
	 * and a form drawing from no text set ships untitled by design (§2.2).
	 */
	private String title(WorkCarrier carrier) {
		WorkCarrier.Excerpt first = carrier.excerpts().getFirst();
		Optional<WrittenContent> work = content.resolve(first.work());

		Component base = work.flatMap(WrittenContent::title)
				.map(titles::render)
				.map(Component::literal)
				.map(Component.class::cast)
				.orElseGet(() -> Component.translatableWithFallback(
						"dwarfcraft.book.untitled", "An Untitled Work"));

		if (carrier.isCodex()) {
			return clamped(Component.translatableWithFallback(
					"dwarfcraft.book.codex", "%s and Other Works", base).getString());
		}

		if (work.isPresent() && Volumes.volumeCount(pages.pages(first.work())) > 1) {
			base = Component.translatableWithFallback("dwarfcraft.book.volume", "%s, Volume %s",
					base, first.volume());
		}

		// Damage is on the cover because it is the difference between a book that is missing pages
		// and a work that was always this short, and a player holding one has no other way to tell
		// (§2.5). A deliberate excerpt would say something else here, which is the distinction a
		// stored page range could not make.
		if (first.damage().isDamaged()) {
			base = Component.translatableWithFallback("dwarfcraft.book.damaged", "%s, damaged",
					base);
		}

		return clamped(base.getString());
	}

	/**
	 * The byline, through the resolution ladder in {@link AuthorView}.
	 *
	 * <p>A codex whose works are not all by one hand says so rather than crediting the first of
	 * them: binding several authors into one object does not make the second one the first, and the
	 * ledger still knows exactly who wrote which. Anonymity counts as a hand of its own here — a
	 * volume by Urist bound with an anonymous one is two hands, which is true.
	 *
	 * <p><b>The hand is who the world says wrote it, which for a misattributed work is not who
	 * did</b> (§2.6). The cover is read through {@link Authorship} against
	 * {@link HolderId#common()}, so a book credited to the wrong scholar for two centuries carries
	 * that mistake on its cover and every copy inherits it — while {@link WrittenContent#author}
	 * goes on naming the composer, and a knower holding their own claim answers with the real hand
	 * when asked. Common knowledge rather than the reader's own beliefs because a stack has one
	 * cover and cannot carry a per-observer answer (§S10.2), and because a byline is what a book
	 * <em>says</em> — the reader's disagreement with it is the mechanic, not a re-render.
	 */
	private Component author(WorkCarrier carrier) {
		Set<Optional<FigureId>> hands = new LinkedHashSet<>();

		for (WorkCarrier.Excerpt excerpt : carrier.excerpts()) {
			if (content.isRecorded(excerpt.work())) {
				hands.add(attribution.believed(HolderId.common(), excerpt.work()));
			}
		}

		if (hands.size() > 1) {
			return Component.translatableWithFallback("dwarfcraft.book.author.several",
					"several hands");
		}

		return AuthorView.resolve(figures, hands.stream().findFirst().flatMap(hand -> hand))
				.byline(titles.names());
	}

	/** Vanilla's field is thirty-two characters wide, and an overrun is a save error. */
	private static String clamped(String title) {
		return title.length() <= TITLE_LIMIT
				? title
				: title.substring(0, TITLE_LIMIT - ELLIPSIS.length()) + ELLIPSIS;
	}
}
