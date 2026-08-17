package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.dwarfcraft.sim.text.WordTables;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleRenderer;
import com.dwarfcraft.sim.title.TitleTuple;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.WrittenBookContent;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The carrier as vanilla sees it (§2.1): a written book whose component is authoritative and whose
 * own title and author are a projection of it.
 *
 * <p>Runs with no text sets and no lexicon, so a title renders to its bare subject. That is a
 * shipped fallback rather than a stubbed one ({@link TitleRenderer} widens to {@code [NAME]} when a
 * set is gone), and it keeps these assertions about the projection rather than about which line
 * {@code book_art.txt} happens to hold today — that pipeline has its own tests.
 */
class BookProjectionTest {
	/**
	 * Encoding a page means encoding a {@link net.minecraft.network.chat.Component}, which reaches
	 * the built-in registries. Empty pages never did, which is why this test did not need it until
	 * §2.3 put text on them.
	 */
	@BeforeAll
	static void bootstrapMinecraft() {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
	}

	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");

	private static final Name STONEBEARD = name("stonebeard");

	/** Concept paths, so a failure names what went in rather than what the lexicon says. */
	private static final NameRenderer NAMES = rendered -> rendered.parts().stream()
			.map(part -> part.concept().getPath())
			.reduce((a, b) -> a + " " + b)
			.orElseThrow();

	private static final TitleRenderer TITLES =
			new TitleRenderer(NAMES, WordTables.NONE, TextSets.EMPTY);

	private final ContentLedgerData contentData = new ContentLedgerData();
	private final ContentLedger content = new ContentLedger(contentData);

	private final FigureLedgerData figureData = new FigureLedgerData();
	private final TombstoneLedgerData tombstones = new TombstoneLedgerData();
	private final FigureLedger figures = new FigureLedger(figureData, tombstones, (site, race) -> {
	});

	// Nobody has argued about who wrote anything here, so every byline below is the record's own
	// author; contested authorship has its own tests (§2.6).
	/**
	 * How long each work here narrates to, recorded as it is built. Supplied rather than read off
	 * the record, because a work's length is what its author had to say (§2.3) — what this file is
	 * about is what ends up on the cover.
	 */
	private final Map<WorkId, Integer> lengths = new HashMap<>();

	private final BookProjection projection = new BookProjection(content, figures, TITLES,
			new ClaimLedger(new ClaimLedgerData()),
			new FixedPages(work -> lengths.getOrDefault(work, 1)));

	/**
	 * <b>Half the done criterion.</b> A work longer than one book is bound as numbered volumes, each
	 * naming the same record and holding a different part of it (§2.1).
	 *
	 * <p>Thirty thousand characters is over the ~25,000 one book holds and under two books' worth,
	 * so the second volume is deliberately a short one: a split that padded the last volume to a
	 * hundred pages would claim the work has pages it does not.
	 */
	@Test
	void aWorkTooLongForOneBookBecomesNumberedVolumes() {
		int pages = Volumes.pagesFor(30_000);
		WrittenContent work = register(work(0, Optional.of(title(STONEBEARD)), pages));

		List<WorkCarrier> volumes = Volumes.bind(work.id(), pages);

		assertEquals(2, volumes.size(), "a work of " + pages + " pages did not become two volumes");
		assertEquals(1, volumes.getFirst().excerpts().getFirst().volume());
		assertEquals(2, volumes.getLast().excerpts().getFirst().volume());
		assertEquals(new PageRange(0, Volumes.PAGES_PER_VOLUME),
				Volumes.rangeOf(1, pages).orElseThrow());
		assertEquals(new PageRange(Volumes.PAGES_PER_VOLUME, pages - Volumes.PAGES_PER_VOLUME),
				Volumes.rangeOf(2, pages).orElseThrow());

		assertEquals("Stonebeard, Volume 1", projection.cover(volumes.getFirst()).title().raw());
		assertEquals("Stonebeard, Volume 2", projection.cover(volumes.getLast()).title().raw());

		// Every volume is the same work: one author fact, one title, however many objects.
		assertTrue(volumes.stream().allMatch(volume -> volume.carries(work.id())));
		assertNotEquals(volumes.getFirst(), volumes.getLast());
	}

	/** And a work that fits in one book is not a volume of anything. */
	@Test
	void aWorkThatFitsInOneBookIsNotNumbered() {
		int pages = Volumes.pagesFor(Volumes.CHARACTERS_PER_VOLUME);
		WrittenContent work = register(work(0, Optional.of(title(STONEBEARD)), pages));
		List<WorkCarrier> volumes = Volumes.bind(work.id(), pages);

		assertEquals(Volumes.PAGES_PER_VOLUME, pages, "the boundary case is not the boundary");
		assertEquals(1, volumes.size());
		assertEquals("Stonebeard", projection.cover(volumes.getFirst()).title().raw());
	}

	/**
	 * <b>The other half.</b> One physical codex carrying several distinct works, each over its own
	 * pages — which is a count of excerpts and not a second kind of item.
	 */
	@Test
	void oneCodexCarriesSeveralWorksOverDistinctPageRanges() {
		Figure scribe = mint(1);
		WrittenContent first = register(work(0, Optional.of(title(STONEBEARD)), 8, scribe.id()));
		WrittenContent second = register(work(1, Optional.of(title(name("ironhand"))), 5));

		WorkCarrier codex = new WorkCarrier(List.of(
				WorkCarrier.Excerpt.of(first.id(), 1),
				WorkCarrier.Excerpt.of(second.id(), 1)));

		assertTrue(codex.isCodex());
		assertTrue(codex.carries(first.id()));
		assertTrue(codex.carries(second.id()));
		assertNotEquals(codex.excerpts().getFirst().work(), codex.excerpts().getLast().work());

		WrittenBookContent cover = projection.cover(codex);

		assertEquals("Stonebeard and Other Works", cover.title().raw());
		assertEquals("several hands", cover.author(),
				"a codex bound from two hands was credited to one of them");

		// And a codex whose works are all one author's is that author's, not "several".
		WrittenContent third = register(work(2, Optional.of(title(STONEBEARD)), 4, scribe.id()));

		assertEquals("stonebeard", projection.cover(new WorkCarrier(List.of(
				WorkCarrier.Excerpt.of(first.id(), 1),
				WorkCarrier.Excerpt.of(third.id(), 1)))).author());
	}

	/**
	 * The three rungs of §2.1's ladder, on the field a player actually reads. The middle one is the
	 * whole return on tombstones: a stripped author still has a name.
	 */
	@Test
	void theBylineFallsThroughTheResolutionLadder() {
		Figure alive = mint(1);
		Tombstone stripped = new Tombstone(FigureId.of(REGION, 2), name("ironhand"), 1100,
				OptionalInt.of(1160), Optional.empty());
		tombstones.append(stripped);

		assertEquals("stonebeard", author(0, Optional.of(alive.id())));
		assertEquals("ironhand, of whom nothing else is remembered",
				author(1, Optional.of(stripped.id())));
		assertEquals("an unknown hand", author(2, Optional.of(FigureId.of(REGION, 404))),
				"an author the ledger has never heard of took an error path instead of a byline");
		assertEquals("an unknown hand", author(3, Optional.empty()));
	}

	/**
	 * Untitled is a shipped state, not a failure: a form drawing from no text set gets no title at
	 * all (§2.2), and a work the ledger has forgotten reads the same way to whoever is holding it.
	 */
	@Test
	void aWorkWithNoNameStillHasACover() {
		WrittenContent untitled = register(work(0, Optional.empty(), 4));

		assertEquals("An Untitled Work",
				projection.cover(WorkCarrier.of(untitled.id(), 1)).title().raw());
		assertEquals("An Untitled Work",
				projection.cover(WorkCarrier.of(WorkId.of(REGION, 404), 1))
						.title().raw(),
				"a book naming a work nobody remembers failed to produce a cover at all");
	}

	/**
	 * Vanilla encodes the title through {@code Codec.string(0, 32)}, so an overrun is a save that
	 * refuses to write rather than a tooltip that looks wrong. Cut here, where it is visible, and
	 * only on the projection — the tuple still holds the whole title.
	 */
	@Test
	void aTitleTooLongForVanillaIsCutRatherThanRefused() {
		Name long_ = name("averyconsiderablylongwindedname");
		WrittenContent work = register(work(0, Optional.of(title(long_)), 400));
		WorkCarrier volume = Volumes.bind(work.id(), 400).getFirst();

		String title = projection.cover(volume).title().raw();

		assertEquals(WrittenBookContent.TITLE_MAX_LENGTH, title.length());
		assertTrue(title.endsWith("…"), () -> "cut without saying so: " + title);
		assertTrue(WrittenBookContent.CODEC
				.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, projection.cover(volume))
				.result().isPresent(), "the cover would not survive being saved");
	}

	/** The projection is derived on every ask and stored nowhere: no copy depth, ever (§2.4). */
	@Test
	void aProjectedBookIsAlwaysAnOriginal() {
		WrittenContent work = register(work(0, Optional.of(title(STONEBEARD)), 4));
		WorkCarrier carrier = WorkCarrier.of(work.id(), 1);

		assertEquals(0, projection.cover(carrier).generation());
		assertEquals(projection.cover(carrier), projection.cover(carrier));
		assertFalse(projection.cover(carrier).pages().isEmpty(),
			"a projected book opens on nothing; §2.3 puts front matter on page one of every work");
		assertFalse(projection.cover(carrier).title().raw().isBlank());
	}

	private String author(int ordinal, Optional<FigureId> hand) {
		WrittenContent work = register(work(ordinal, Optional.of(title(STONEBEARD)), 4, hand));

		return projection.cover(WorkCarrier.of(work.id(), 1)).author();
	}

	private WrittenContent register(WrittenContent work) {
		content.register(work);
		return work;
	}

	private Figure mint(int ordinal) {
		return new ProfessionMint(figures).professionTaken(ORIGIN,
				new FigureDraft(FigureId.of(REGION, ordinal), STONEBEARD, DWARF, 1102,
						OptionalInt.empty(), Optional.empty(),
						Identifier.withDefaultNamespace("librarian"), Optional.of(ORIGIN),
						Optional.empty(), DeedCounts.EMPTY, Genome.EMPTY));
	}

	private WrittenContent work(int ordinal, Optional<TitleTuple> title, int pages) {
		return work(ordinal, title, pages, Optional.empty());
	}

	private WrittenContent work(int ordinal, Optional<TitleTuple> title, int pages,
			FigureId author) {
		return work(ordinal, title, pages, Optional.of(author));
	}

	/** Builds the record and remembers how long it narrates to; the record itself holds no length. */
	private WrittenContent work(int ordinal, Optional<TitleTuple> title, int pages,
			Optional<FigureId> author) {
		WrittenContent work = new WrittenContent(WorkId.of(REGION, ordinal), title, author,
				id("poem"), List.of(), ORIGIN, 1102, new Judgement(5));

		lengths.put(work.id(), pages);
		return work;
	}

	private static TitleTuple title(Name subject) {
		return new TitleTuple(id("book_art"), TextSet.keyOf("[NAME]"), new Binding.OfName(subject),
				7L);
	}

	private static Name name(String concept) {
		return new Name(id("dwarvish"), id("person"), List.of(new Name.Part(id(concept), id("noun"))));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
