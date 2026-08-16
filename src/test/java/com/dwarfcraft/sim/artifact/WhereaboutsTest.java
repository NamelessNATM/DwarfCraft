package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.SiteShelf;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * §2.4's location slot: one place per locatable object, three states, and nothing between them.
 *
 * <p>The questions here are whether the slot survives a save and whether the three states are all
 * the states there are. The second is mostly answered by the compiler — a sealed interface with
 * three records has no fourth case and no way to be both — so what is tested is the part that
 * escapes the compiler: the tags on disk, and the reader for the version that had no slot at all.
 */
class WhereaboutsTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = new RegionPos(0, 0).id(WORLD_SEED);

	private static final SiteId LIBRARY = SiteId.of(REGION, 0);
	private static final SiteId FAR_HOLD = SiteId.of(REGION, 4);
	private static final FigureId SCHOLAR = FigureId.of(REGION, 900);

	/**
	 * A place that keeps books: two on the shelf, one of which is the work being minted. Anything
	 * above the copy composing implies is a library, which is the whole of the site question (§2.4).
	 */
	private static final SiteShelf SHELVES = (site, year) -> 2;

	/** A place with nowhere to put one: the work just written, and nothing else it has ever held. */
	private static final SiteShelf NOWHERE_TO_SHELVE = (site, year) -> 1;

	/**
	 * The slot itself, through NBT, in every state it has. A location that did not survive a save
	 * would put every book back where the last load happened to think it was.
	 */
	@Test
	void everyStateRoundTripsThroughNbt() {
		for (Whereabouts where : List.of(Whereabouts.kept(LIBRARY), Whereabouts.scattered(LIBRARY),
				Whereabouts.carriedBy(SCHOLAR), Whereabouts.nowhere())) {
			Tag encoded = Whereabouts.CODEC.encodeStart(NbtOps.INSTANCE, where).getOrThrow();

			assertEquals(where, Whereabouts.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow(),
					where + " did not survive a save");
		}
	}

	/**
	 * And through the ledger it hangs off, which is the file that actually gets written. Three
	 * proxies in three states, encoded and read back as a whole table.
	 */
	@Test
	void theSlotRoundTripsThroughTheLedger() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactLedger ledger = new ArtifactLedger(data);

		ledger.register(WorldgenProxyMint.forWorldgen(work(0, LIBRARY), ArtifactId.of(REGION, 0),
				SHELVES));
		ledger.register(WorldgenProxyMint.forWorldgen(work(1, FAR_HOLD), ArtifactId.of(REGION, 1),
				SHELVES));

		// The two states the mint does not produce, put there the way a later writer will.
		data.put(record(2, Whereabouts.carriedBy(SCHOLAR)));
		data.put(record(3, Whereabouts.nowhere()));

		ArtifactLedgerData reloaded = ArtifactLedgerData.CODEC
				.parse(NbtOps.INSTANCE, encode(data)).getOrThrow();

		// Entry order is by derived id, so the states are compared as a set: what is being asked is
		// that each proxy came back in the state it went out in, not what order the table holds.
		assertEquals(data.entries(), reloaded.entries());
		assertEquals(Set.of(Whereabouts.kept(LIBRARY), Whereabouts.kept(FAR_HOLD),
						Whereabouts.carriedBy(SCHOLAR), Whereabouts.nowhere()),
				Set.copyOf(whereabouts(reloaded)));
	}

	/**
	 * The slot is written as a tagged state rather than as whichever field happens to be present.
	 * Inferring it from presence would leave the file able to say both and able to say neither,
	 * which is the ambiguity the sealed type exists to make unwritable.
	 */
	@Test
	void theStateIsTaggedOnDisk() {
		assertEquals("at_site", tag(Whereabouts.kept(LIBRARY)));
		assertEquals("at_site", tag(Whereabouts.scattered(LIBRARY)));
		assertEquals("carried", tag(Whereabouts.carriedBy(SCHOLAR)));
		assertEquals("nowhere", tag(Whereabouts.nowhere()));

		// Being lost is the tag and nothing else: there is no where to write down.
		assertEquals(List.of("kind"), keys(Whereabouts.CODEC
				.encodeStart(NbtOps.INSTANCE, Whereabouts.nowhere()).getOrThrow()));
	}

	/**
	 * <b>Three states, and the codec knows all three.</b> The compiler settles exhaustiveness for
	 * every {@code switch} over this type; what it cannot settle is that the dispatch enum kept up,
	 * and a fourth record with no tag would fail to encode at the moment somebody first moved a
	 * book into it.
	 */
	@Test
	void theThreeStatesAreAllTheStatesThereAre() {
		assertEquals(3, Whereabouts.class.getPermittedSubclasses().length);
		assertEquals(Whereabouts.class.getPermittedSubclasses().length,
				Whereabouts.Kind.values().length);
	}

	/** Being nowhere carries nothing to tell two of them apart by, so it is one value. */
	@Test
	void lostIsOneValue() {
		assertEquals(Whereabouts.nowhere(), Whereabouts.nowhere());
		assertSame(Whereabouts.nowhere(), Whereabouts.nowhere());
		assertEquals(Whereabouts.nowhere(), new Whereabouts.Nowhere());

		// And it is not the same as being at a place or on a person, which is the whole point.
		assertNotEquals(Whereabouts.nowhere(), Whereabouts.kept(LIBRARY));
		assertNotEquals(Whereabouts.kept(LIBRARY), Whereabouts.kept(FAR_HOLD));
	}

	/**
	 * The mint is the first writer of the slot and it shelves the book where it was written, when
	 * that place keeps books. Not a privilege: every later transition overwrites this, and
	 * {@link #theSlotIsOverwrittenWhole} is what says so.
	 */
	@Test
	void theMintShelvesAWorkWhereItWasComposed() {
		ArtifactRecord proxy = WorldgenProxyMint
				.forWorldgen(work(0, FAR_HOLD), ArtifactId.of(REGION, 0), SHELVES).record();

		assertEquals(Whereabouts.kept(FAR_HOLD), proxy.where());
	}

	/**
	 * <b>And hands it to its author when the place has nowhere to put it.</b> Composing already put a
	 * copy on that site's shelf (§2.1), so a site holding exactly one book is a site whose whole
	 * literature is the manuscript just finished — no library, no building, nothing kept there before
	 * this. The author keeps it, and it goes wherever they do.
	 *
	 * <p>Ordinary rather than exceptional: this is every first work of every quiet place, and it is
	 * the state a later displacement has something to move.
	 */
	@Test
	void theMintHandsAWorkToItsAuthorWhenThePlaceKeepsNoBooks() {
		ArtifactRecord proxy = WorldgenProxyMint
				.forWorldgen(work(0, FAR_HOLD), ArtifactId.of(REGION, 0), NOWHERE_TO_SHELVE).record();

		assertEquals(Whereabouts.carriedBy(FigureId.of(REGION, 0)), proxy.where());
	}

	/**
	 * With no site to keep it and nobody named to carry it, a work starts lost. Nothing in worldgen
	 * composes anonymously — the library names the author it was handed — so this is the branch that
	 * exists rather than the branch that runs, and it is here because the alternative is inventing a
	 * shelf the world never had.
	 */
	@Test
	void anAnonymousWorkWithNowhereToGoStartsLost() {
		WrittenContent anonymous = new WrittenContent(WorkId.of(REGION, 0), Optional.empty(),
				Optional.empty(), Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"),
				List.of(), FAR_HOLD, 1043, new Judgement(50));

		assertEquals(Whereabouts.nowhere(), WorldgenProxyMint
				.forWorldgen(anonymous, ArtifactId.of(REGION, 0), NOWHERE_TO_SHELVE).record().where());
	}

	/**
	 * <b>The two paths through a real pass.</b> Two sites, one of which its scribes wrote at twice: a
	 * place shelves what it produces once it has a literature to shelve it in, and a place holding
	 * nothing hands a manuscript to whoever wrote it. Neither is configured — the difference is what
	 * the region's own library recorded, folded as of the year each work was written (§2.4).
	 *
	 * <p><b>So the library's own first book carries too</b>, and that is the whole content of asking
	 * the shelf in the composition year rather than at the freeze: a place is not a library on the
	 * strength of what it will eventually hold. The second work is the first thing this pass shelves
	 * anywhere.
	 */
	@Test
	void aRealPassStampsBothOrigins() {
		RegionScratch scratch = new RegionScratch(new RegionPos(0, 0), REGION, true);
		RandomSource random = RandomSource.create(WORLD_SEED);
		Library library = scratch.scope().library();

		FigureId prolific = FigureId.of(REGION, 1);
		FigureId lone = FigureId.of(REGION, 2);

		library.compose(prolific, 0, LIBRARY, 1000, random);
		library.compose(prolific, 1, LIBRARY, 1001, random);
		library.compose(lone, 0, FAR_HOLD, 1002, random);

		List<Whereabouts> where = new ArrayList<>();

		for (Proxied proxy : scratch.freeze().proxies()) {
			where.add(proxy.record().where());
		}

		assertEquals(List.of(Whereabouts.carriedBy(prolific), Whereabouts.kept(LIBRARY),
				Whereabouts.carriedBy(lone)), where);
	}

	/**
	 * <b>Laying a place's originals out reads the slot, not the works' birthplaces.</b> Both
	 * directions, because they are two different bugs: a book that left the site that wrote it is no
	 * longer laid out there, and a book that arrived from elsewhere is laid out where it now lies.
	 * Provenance stays on the content record and is a query over events; it is not a location index
	 * (§2.4).
	 */
	@Test
	void originalsFollowTheSlotRatherThanTheBirthplace() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactLedger ledger = new ArtifactLedger(data);

		ArtifactId stayed = ArtifactId.of(REGION, 0);
		ArtifactId travelled = ArtifactId.of(REGION, 1);

		ledger.register(WorldgenProxyMint.forWorldgen(work(0, LIBRARY), stayed, SHELVES));
		ledger.register(WorldgenProxyMint.forWorldgen(work(1, LIBRARY), travelled, SHELVES));

		// A set: the order is by derived id, and what is being asked is which books, not which order.
		assertEquals(Set.of(stayed, travelled), Set.copyOf(ids(ledger.originalsAt(LIBRARY))));

		// One of the library's own books is carried away and put down in another hold.
		data.put(ledger.resolve(travelled).orElseThrow().movedTo(Whereabouts.kept(FAR_HOLD)));

		assertEquals(List.of(stayed), ids(ledger.originalsAt(LIBRARY)),
				"a book that left the place that wrote it was still laid out there");
		assertEquals(List.of(travelled), ids(ledger.originalsAt(FAR_HOLD)),
				"a book that arrived from elsewhere was not laid out where it now lies");
	}

	/**
	 * <b>A book on a person is not on a shelf.</b> Neither carried nor lost belongs in what a
	 * realisation lays out: one travels with its holder and one is in no place the world can name,
	 * and there is no site either of them answers to.
	 */
	@Test
	void aCarriedOrLostOriginalIsLaidOutNowhere() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactLedger ledger = new ArtifactLedger(data);

		data.put(record(0, Whereabouts.carriedBy(SCHOLAR)));
		data.put(record(1, Whereabouts.nowhere()));

		assertTrue(ledger.originalsAt(LIBRARY).isEmpty());
		assertTrue(ledger.originalsAt(FAR_HOLD).isEmpty());
	}

	/**
	 * A transition replaces the whole slot rather than merging into it. Nothing of the old location
	 * survives, which is what keeps a book from being at a site and on a person at once, and it is
	 * also why provenance has to be an event-log query — the trail is not here to be read.
	 */
	@Test
	void theSlotIsOverwrittenWhole() {
		ArtifactRecord shelved = record(0, Whereabouts.kept(LIBRARY));
		ArtifactRecord carried = shelved.movedTo(Whereabouts.carriedBy(SCHOLAR));
		ArtifactRecord lost = carried.movedTo(Whereabouts.nowhere());

		assertEquals(Whereabouts.carriedBy(SCHOLAR), carried.where());
		assertEquals(Whereabouts.nowhere(), lost.where());

		// Same object throughout: only the slot moved.
		assertEquals(shelved.id(), lost.id());
		assertEquals(shelved.proxies(), lost.proxies());
		assertEquals(shelved.title(), lost.title());
	}

	/**
	 * <b>A save written before the slot existed loads as lost.</b> The site a work was composed at
	 * is still on its content record, but a codec cannot reach the content ledger, and shelving
	 * every old proxy back at its birthplace would be inventing a history the world never had — the
	 * scholar who carried it off is exactly the case v1 could not record. Silence rather than a
	 * guess, which is the same answer §S1 asks for everywhere else.
	 */
	@Test
	void aVersionOneSaveLoadsEveryProxyAsLost() {
		ArtifactRecord proxy = record(0, Whereabouts.kept(LIBRARY));

		Tag entry = ArtifactRecord.V1_CODEC.encodeStart(NbtOps.INSTANCE, proxy).getOrThrow();

		// v1's shape had no slot at all, so encoding one through the frozen reader must not emit it.
		assertTrue(!keys(entry).contains("where"),
				"the frozen v1 codec wrote a field v1 never had");

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(1))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactLedgerData loaded = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();

		assertEquals(List.of(Whereabouts.nowhere()), whereabouts(loaded));
		assertEquals(proxy.id(), loaded.entries().getFirst().id());
		assertEquals(proxy.proxies(), loaded.entries().getFirst().proxies());
	}

	/**
	 * <b>A save written before anything could move loads with an empty history.</b> v2 had slots and
	 * no log, and that is not a gap: nothing in a v2 world had a way to displace anything, so every
	 * book in it is where it started and no row claims otherwise. The slots themselves come back
	 * untouched, which is what makes this an added field rather than a rewritten table.
	 */
	@Test
	void aVersionTwoSaveLoadsWithNothingHavingEverMoved() {
		Tag entry = ArtifactRecord.V3_CODEC
				.encodeStart(NbtOps.INSTANCE, record(0, Whereabouts.kept(LIBRARY))).getOrThrow();

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(2))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactLedgerData loaded = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();

		assertEquals(List.of(Whereabouts.kept(LIBRARY)), whereabouts(loaded));
		assertEquals(List.of(), loaded.displacements());
	}

	/** And the log itself survives a save, or a world would forget where everything came from. */
	@Test
	void theDisplacementLogRoundTripsThroughTheLedger() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactLedger ledger = new ArtifactLedger(data);

		ledger.register(WorldgenProxyMint.forWorldgen(work(0, LIBRARY), ArtifactId.of(REGION, 0),
				NOWHERE_TO_SHELVE));

		ArtifactId book = ArtifactId.of(REGION, 0);
		Displacement move = new Displacement(book, Whereabouts.carriedBy(FigureId.of(REGION, 0)),
				Whereabouts.kept(FAR_HOLD), 1043);

		assertTrue(ledger.displace(move));

		ArtifactLedgerData reloaded = ArtifactLedgerData.CODEC
				.parse(NbtOps.INSTANCE, encode(data)).getOrThrow();

		assertEquals(List.of(move), reloaded.displacements());
		assertEquals(List.of(move), new ArtifactLedger(reloaded).historyOf(book));
		assertEquals(List.of(Whereabouts.kept(FAR_HOLD)), whereabouts(reloaded));
	}

	/** One writer, always the current layout: the upgrade happens by playing the world (§S6.5). */
	@Test
	void theLedgerWritesTenAndReadsThemAll() {
		assertEquals(10, ArtifactLedgerData.FORMAT.writeVersion());
		assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10),
				ArtifactLedgerData.FORMAT.readableVersions());

		assertEquals(10, NbtOps.INSTANCE.getNumberValue(
				field(encode(new ArtifactLedgerData()), SaveFormat.VERSION_KEY)).getOrThrow().intValue());
	}

	/** The value under {@code key}, read through the ops rather than through a tag subclass. */
	private static Tag field(Tag tag, String key) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().get(key);
	}

	/** The field names of an encoded map, in the order it wrote them. */
	private static List<String> keys(Tag tag) {
		return NbtOps.INSTANCE.getMap(tag).getOrThrow().entries()
				.map(entry -> NbtOps.INSTANCE.getStringValue(entry.getFirst()).getOrThrow())
				.toList();
	}

	private static List<ArtifactId> ids(List<ArtifactRecord> records) {
		List<ArtifactId> ids = new ArrayList<>();

		for (ArtifactRecord record : records) {
			ids.add(record.id());
		}

		return ids;
	}

	private static List<Whereabouts> whereabouts(ArtifactLedgerData data) {
		List<Whereabouts> where = new ArrayList<>();

		for (ArtifactRecord entry : data.entries()) {
			where.add(entry.where());
		}

		return where;
	}

	private static String tag(Whereabouts where) {
		return NbtOps.INSTANCE.getStringValue(
				field(Whereabouts.CODEC.encodeStart(NbtOps.INSTANCE, where).getOrThrow(), "kind"))
				.getOrThrow();
	}

	private static Tag encode(ArtifactLedgerData data) {
		return ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static ArtifactRecord record(int ordinal, Whereabouts where) {
		return ArtifactRecord.unclaimed(ArtifactId.of(REGION, ordinal),
				WorkCarrier.of(WorkId.of(REGION, ordinal), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.atSite(SiteId.of(REGION, 0), 1043), where);
	}

	private static WrittenContent work(int ordinal, SiteId composedAt) {
		return new WrittenContent(WorkId.of(REGION, ordinal), Optional.empty(),
				Optional.of(FigureId.of(REGION, ordinal)),
				Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"), List.of(),
				composedAt, 1043, new Judgement(50));
	}
}
