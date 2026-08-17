package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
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

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * §2.7's operator removal: <b>removing the content record removes the work from every copy at
 * once</b>, and a work that propagated keeps naming the figure who wrote it until it does.
 *
 * <p><b>The two halves are one design.</b> Attribution is what makes a griefed server able to say
 * whose book this is, and the record is what makes that answer reach every copy — because it is the
 * only place the answer is kept (§2.1). So removing it is not a bulk edit of a hundred items: it is
 * one map entry, and the hundred items were always asking. Nothing here confiscates, sweeps or
 * rewrites an item, and the assertions below are deliberately made against books that were bound
 * <em>before</em> the removal — the objects a player is already carrying.
 *
 * <p>Runs with no text sets and no lexicon, like {@code BookProjectionTest}: a title renders to its
 * bare subject, so what is asserted here is what the cover says about the ledger rather than which
 * line {@code book_art.txt} holds today.
 */
class ContentRemovalTest {
	private static final long SEED = 0x0E3C_0DE0_0000_0003L;
	private static final RegionId REGION = RegionId.of(SEED, 2, -7);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId FORTRESS = SiteId.of(REGION, 1);

	private static final FigureId PLAYER = FigureId.of(REGION, 1);
	private static final FigureId SCRIBE = FigureId.of(REGION, 2);

	private static final int WRITTEN = 1102;
	private static final int REMOVED = 1140;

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

	private final CopyLedgerData log = new CopyLedgerData();
	private final CopyLedger copies = new CopyLedger(content, log);

	private final FigureLedgerData figureData = new FigureLedgerData();
	private final TombstoneLedgerData tombstones = new TombstoneLedgerData();
	private final FigureLedger figures = new FigureLedger(figureData, tombstones, (site, race) -> {
	});

	private final BookProjection projection =
			new BookProjection(content, figures, TITLES, new ClaimLedger(new ClaimLedgerData()), LENGTHS);

	private final SiteLibrary shelves = new SiteLibrary(content, copies, Originals.none());

	/** A length for a test about removal rather than about what is on the pages (§2.3). */
	private static final FixedPages LENGTHS = FixedPages.of(4);

	/**
	 * <b>The done criterion, first half.</b> One removal, and every copy that exists — bound before
	 * the removal, held anywhere, in the hands of a player who is not here — stops carrying the work.
	 */
	@Test
	void removingTheRecordRemovesTheWorkFromEveryCopyAtOnce() {
		mintAuthor();
		WrittenContent forgery = register(work(0, PLAYER, 6));

		// It propagated: a scribe copied it at the place it was written and again somewhere else, so
		// there are books on two shelves and in one imaginary player's inventory.
		scribes().copy(forgery.id(), MONASTERY, WRITTEN + 4, SCRIBE);
		scribes().copy(forgery.id(), FORTRESS, WRITTEN + 9, SCRIBE);

		List<WorkCarrier> inTheWorld = Volumes.bind(forgery.id(), LENGTHS.pages(forgery.id()));

		assertEquals("stonebeard", projection.cover(inTheWorld.getFirst()).author());
		assertEquals("Stonebeard", projection.cover(inTheWorld.getFirst()).title().raw());
		assertEquals(3, copies.copies(forgery.id()), "the work did not propagate, so nothing is proven");
		// Two at the monastery: writing it put the first copy on that shelf and a scribe added one.
		assertEquals(2, shelves.held(forgery.id(), MONASTERY));
		assertEquals(1, shelves.held(forgery.id(), FORTRESS));

		assertEquals(Optional.of(ContentRedaction.of(forgery, REMOVED)),
				content.remove(forgery.id(), REMOVED));

		// The record is gone, and so is everything derived from it — with no second call anywhere.
		assertFalse(content.isRecorded(forgery.id()));
		assertEquals(Optional.empty(), content.resolve(forgery.id()));
		assertEquals(0, content.size());

		for (WorkCarrier copy : inTheWorld) {
			assertEquals("An Untitled Work", projection.cover(copy).title().raw(),
				"a book bound before the removal still carries the removed work's title; the cover is "
						+ "derived through the ledger on every ask (§2.1), so this one was not");
			assertEquals("an unknown hand", projection.cover(copy).author());
		}

		// Including on the shelves the copies had reached, which is what a ruin's loot is drawn from.
		assertEquals(0, shelves.held(forgery.id(), MONASTERY));
		assertEquals(0, shelves.held(forgery.id(), FORTRESS));
		assertEquals(0, shelves.volumes(MONASTERY));
		assertEquals(0, shelves.volumes(FORTRESS));
		assertTrue(content.composedAt(MONASTERY).isEmpty());

		assertEquals(0, copies.copies(forgery.id()),
			"a removed work still counts copies; the count asks whether the work exists first (§2.1)");
		assertEquals(2, copies.size(),
			"the copy events were pruned; they record acts that happened and are never pruned (§1.9)");
	}

	/**
	 * <b>The done criterion, second half.</b> A work that propagates keeps its author figure — on the
	 * record, on the event, and on the cover of every copy however far it travels.
	 *
	 * <p>That is §2.7's griefing answer before the removal is ever needed: propagation is earned
	 * through a scribe and the thing that spreads is fully attributable, so an operator asking whose
	 * book this is gets an answer from the book itself.
	 */
	@Test
	void aPropagatedWorkKeepsItsAuthorFigure() {
		mintAuthor();
		WrittenContent work = register(work(0, PLAYER, 4));

		for (int year = WRITTEN + 1; year < WRITTEN + 6; year++) {
			List<WorkCarrier> copied = scribes().copy(work.id(), FORTRESS, year, SCRIBE);

			assertEquals(Volumes.bind(work.id(), LENGTHS.pages(work.id())), copied,
				"a copy differs from the original; there is no copy depth (§2.4)");

			for (WorkCarrier copy : copied) {
				assertEquals("stonebeard", projection.cover(copy).author(),
					"a copy lost the author's byline; every copy points at the one author fact (§2.1)");
			}
		}

		assertEquals(Optional.of(work), content.resolve(work.id()),
			"copying changed the work's own record; the author fact is written once, permanently");
		assertEquals(Optional.of(PLAYER), work.author());

		for (CopyEvent event : copies.events(work.id())) {
			assertEquals(Optional.of(SCRIBE), event.scribe(),
				"a live copy did not name the hand that made it, so a propagated work is not "
						+ "attributable to whoever spread it (§2.7)");
		}
	}

	/**
	 * A removal is an append, not a drop: what stays is a tombstone naming the hand and the two
	 * years, and the id it names can never carry a record again.
	 *
	 * <p>The re-registration guard is the one that matters on a server. Live ids come from a counter
	 * that never goes back, so nothing would ever hand out a removed id by accident — but a record
	 * written back under one would restore a deleted work to every copy that still points at it, and
	 * it would do it silently.
	 */
	@Test
	void aRemovalLeavesATombstoneAndTheIdIsNeverWrittenAgain() {
		WrittenContent work = register(work(0, PLAYER, 4));
		ContentRedaction redaction = content.remove(work.id(), REMOVED).orElseThrow();

		assertEquals(Optional.of(PLAYER), redaction.author(),
			"the removal dropped the author; §2.7's answer to griefing is attributability, and a "
					+ "removal that made authorship unaskable would be the opposite of it");
		assertEquals(WRITTEN, redaction.composedYear());
		assertEquals(REMOVED, redaction.removedYear());
		assertEquals(List.of(redaction), content.redactions());
		assertEquals(Optional.of(redaction), content.redaction(work.id()));

		assertThrows(IllegalArgumentException.class, () -> content.register(work),
			"a removed work was registered again, which would restore it to every copy at once");
		assertThrows(IllegalArgumentException.class,
				() -> content.register(work(0, SCRIBE, 9)),
			"a removed id was reused for a different work; every book pointing at it would become "
					+ "a book about something else");

		assertEquals(Optional.empty(), content.remove(work.id(), REMOVED + 1),
			"removing the same id twice removed something the second time");
		assertEquals(REMOVED, content.redaction(work.id()).orElseThrow().removedYear(),
			"a second removal re-dated the first");
	}

	/** And a live composition after a removal is named by a counter that never went back. */
	@Test
	void aRemovalDoesNotHandTheNextAuthorAUsedId() {
		LiveComposition live = new LiveComposition(content, SEED, Titles.untitled(), Judge.rolled(),
				Forms.unlearned());
		WrittenContent first = live.compose(PLAYER, 0, MONASTERY, WRITTEN,
				net.minecraft.util.RandomSource.create(1)).orElseThrow();

		content.remove(first.id(), REMOVED);

		WorkId next = live.compose(PLAYER, 0, MONASTERY, REMOVED,
				net.minecraft.util.RandomSource.create(2)).orElseThrow().id();

		assertNotEquals(first.id(), next, "the ordinal counter was read off the ledger's size, so a "
				+ "removal handed the next author an id books already point at");
		assertEquals(WorkId.ofWorld(SEED, 1), next);
	}

	/** The tombstone is on disk, or a reload would make a removed work registrable again. */
	@Test
	void redactionsSurviveTheSave() {
		WrittenContent removed = register(work(0, PLAYER, 4));
		WrittenContent kept = register(work(1, SCRIBE, 4));
		content.remove(removed.id(), REMOVED);

		ContentLedgerData reloaded = roundTrip(contentData);
		ContentLedger ledger = new ContentLedger(reloaded);

		assertEquals(1, reloaded.size());
		assertEquals(Optional.of(kept), ledger.resolve(kept.id()));
		assertEquals(Optional.empty(), ledger.resolve(removed.id()));
		assertEquals(Optional.of(PLAYER),
				ledger.redaction(removed.id()).orElseThrow().author());
		assertThrows(IllegalArgumentException.class, () -> ledger.register(removed));
	}

	/**
	 * A file written before an operator could remove anything reads with no removals — which is the
	 * number it has, not a default standing in for one nobody wrote down.
	 */
	@Test
	void aFileFromBeforeRemovalsLoadsWithNone() {
		register(work(0, PLAYER, 4));

		CompoundTag v2 = (CompoundTag) ContentLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, contentData).getOrThrow(IllegalStateException::new);
		v2.putInt("dataVersion", 2);
		v2.remove("redacted");
		LegacyContentFiles.withStoredPages(v2);

		ContentLedgerData loaded = ContentLedgerData.CODEC.parse(NbtOps.INSTANCE, v2)
				.getOrThrow(IllegalStateException::new);

		assertEquals(1, loaded.size(), "a v2 content file lost its works");
		assertEquals(List.of(), loaded.redactions());
	}

	/** A file claiming a work is both recorded and removed is refused rather than guessed at. */
	@Test
	void aFileHoldingBothARecordAndItsRemovalIsRefused() {
		WrittenContent work = register(work(0, PLAYER, 4));

		Tag encoded = ContentLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, contentData)
				.getOrThrow(IllegalStateException::new);
		CompoundTag contradictory = (CompoundTag) encoded;
		contradictory.put("redacted", NbtOps.INSTANCE.createList(List.of(
				ContentRedaction.CODEC.encodeStart(NbtOps.INSTANCE,
						ContentRedaction.of(work, REMOVED)).getOrThrow()).stream()));

		// Thrown rather than reported as a codec error, like the ordinal counter's own check: this is
		// a file that contradicts itself, and loading it half-way would decide whether a book that is
		// in somebody's inventory still says what it is.
		assertThrows(IllegalArgumentException.class,
			() -> ContentLedgerData.CODEC.parse(NbtOps.INSTANCE, contradictory),
			"a ledger holding a record and its own removal was accepted");
	}

	/** Removing an id nothing was recorded under leaves no tombstone for a removal that removed nothing. */
	@Test
	void removingAnUnknownWorkRemovesNothing() {
		assertEquals(Optional.empty(), content.remove(WorkId.of(REGION, 404), REMOVED));
		assertEquals(List.of(), content.redactions());
	}

	private ScribeCopy scribes() {
		return new ScribeCopy(content, copies, LENGTHS, true);
	}

	private WrittenContent register(WrittenContent work) {
		content.register(work);
		return work;
	}

	/** The author as a figure the ledger knows, so a byline is a name rather than an unknown hand. */
	private Figure mintAuthor() {
		return new ProfessionMint(figures).professionTaken(MONASTERY,
				new FigureDraft(PLAYER, STONEBEARD, id("dwarf"), 1080, OptionalInt.empty(),
						Optional.empty(), Identifier.withDefaultNamespace("librarian"),
						Optional.of(MONASTERY), Optional.empty(), DeedCounts.EMPTY, Genome.EMPTY));
	}

	private static WrittenContent work(int ordinal, FigureId author, int pages) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.of(title(STONEBEARD)),
				Optional.of(author), id("poem"), List.of(), MONASTERY, WRITTEN,
				new Judgement(5));
	}

	private static TitleTuple title(Name subject) {
		return new TitleTuple(id("book_art"), TextSet.keyOf("[NAME]"), new Binding.OfName(subject), 7L);
	}

	private static Name name(String concept) {
		return new Name(id("dwarvish"), id("person"), List.of(new Name.Part(id(concept), id("noun"))));
	}

	private static ContentLedgerData roundTrip(ContentLedgerData data) {
		Tag encoded = ContentLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data)
				.getOrThrow(IllegalStateException::new);
		return ContentLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded)
				.getOrThrow(IllegalStateException::new);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
