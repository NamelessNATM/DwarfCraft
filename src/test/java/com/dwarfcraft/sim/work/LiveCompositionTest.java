package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * §2.7's one data path: <b>a work composed during play is the same object as a work composed during
 * generation</b>, and it reaches the world only through a scribe.
 *
 * <p><b>The failure this guards has no symptom.</b> A player's book that carried any mark of its
 * clock — a different form, a missing author, an id shaped differently, a proxy nobody asked for —
 * would round-trip, render and read perfectly. It would only be wrong in that the ledger could be
 * asked which books a player wrote, and §2.7 says it may not be able to. So the sameness is
 * asserted field by field against a work the generation clock composed, rather than trusted because
 * both calls happen to build the same record type.
 *
 * <p>The author here is an ordinary {@link FigureId} because that is all the live door is given: a
 * player's historical figure (§1.4) is one of these and nothing in this path knows the difference,
 * which is precisely the property being tested.
 */
class LiveCompositionTest {
	private static final long SEED = 0x11FE_C0DE_0000_0007L;
	private static final RegionId REGION = RegionId.of(SEED, -4, 9);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);

	private static final FigureId PLAYER = FigureId.of(REGION, 100);
	private static final FigureId MONK = FigureId.of(REGION, 101);
	private static final FigureId SCRIBE = FigureId.of(REGION, 102);

	private static final int YEAR = 412;

	/**
	 * How long a work runs, for a test about who composed and who copied rather than about what is
	 * on the pages. Narrated length is {@link Pages}' answer and needs a claim ledger; a copy being
	 * the same volumes as its original does not depend on which number it is.
	 */
	private static final WorkLength LENGTHS = work -> 4;

	/**
	 * <b>The done criterion, first half.</b> Two works, one from each clock, differing in nothing the
	 * ledger can be asked about.
	 */
	@Test
	void aPlayersWorkIsIndistinguishableFromAGeneratedOneInTheLedger() {
		World world = new World();

		// One author through both clocks, deliberately. Form is chosen from the author now (§2.4), so
		// two different people are supposed to write different things and comparing a player against
		// a monk would be a test of whose facets landed where rather than of which clock ran. Holding
		// the author fixed is what leaves the clock as the only difference between these two calls.
		WrittenContent live =
				world.live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(1)).orElseThrow();
		WrittenContent generated = world.generate(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(1));

		// Everything except the one field that is supposed to differ between any two works at all:
		// which work it is.
		assertEquals(generated.form(), live.form(),
			"the two clocks chose different forms for one author from one stream; form is the field "
					+ "title selection reads, so a player's book would be titled differently (§2.2)");
		assertEquals(generated.composedAt(), live.composedAt());
		assertEquals(generated.composedYear(), live.composedYear());
		assertEquals(generated.refs(), live.refs());
		assertEquals(generated.title(), live.title());

		// Same roll from the same stream: the judgement is not softened or sharpened for a player, so
		// quality and length — the signals §2.6 asks a player to weigh — mean the same thing on both.
		assertEquals(generated.judgement(), live.judgement(),
			"the two clocks judge a work differently, so quality read off a title page would silently "
					+ "mean 'who wrote it' rather than 'how good it is' (§2.6)");

		assertEquals(Optional.of(PLAYER), live.author(),
			"a player's work has no true author on it; §2.7 says the author is the player's own "
					+ "figure and not a proxy for one");

		// And the record is in the world's ledger by the same route, answering the same questions.
		assertTrue(world.content.isRecorded(live.id()));
		assertEquals(Optional.of(live), world.content.resolve(live.id()));
		assertEquals(Optional.of(PLAYER), world.attribution().recorded(live.id()));

		// Including the one a shelf is folded out of: a work says where it was composed, and nothing
		// about the answer changes because a player composed it (§2.4).
		assertTrue(world.content.composedAt(MONASTERY).containsAll(List.of(live.id(), generated.id())));
	}

	/**
	 * <b>The done criterion, second half.</b> Writing enters nothing into the world. The record
	 * exists; there is no book, no copy, and nothing that can be asked where it is — until a scribe
	 * copies it, which is the act that produces every one of those.
	 */
	@Test
	void aWorkEntersTheWorldOnlyWhenAScribeCopiesIt() {
		World world = new World();
		WrittenContent work = world.live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(2)).orElseThrow();

		assertEquals(1, world.copies.copies(work.id()),
			"composing logged a copy event; the copy writing implies is not an act anybody performed, "
					+ "and logging one would make every work born already wanted (§2.1)");
		assertEquals(0, world.copies.size());

		// Nobody holds an opinion about where it is. Worldgen composition mints a proxy and live
		// composition does not (§2.4), so asking after a player's book has no answer.
		assertTrue(world.artifacts.objectsOf(work.id()).isEmpty(),
			"a work composed during play was made findable; §2.7 says it is exactly as unfindable as "
					+ "any book written during play");
		assertEquals(0, world.artifacts.size());

		// Then a scribe picks it up, and that is what puts a physical book in the world.
		List<WorkCarrier> volumes = world.scribes().copy(work.id(), MONASTERY, YEAR + 3, SCRIBE);

		assertEquals(Volumes.bind(work.id(), LENGTHS.pages(work.id())), volumes,
			"the copy a scribe made is not the volumes the work binds into; a copy is the same "
					+ "object the original is, byte for byte (§2.4)");
		assertEquals(2, world.copies.copies(work.id()));
		assertEquals(1, world.content.size(), "copying minted a second content record (§2.1)");
	}

	/**
	 * <b>Every live composition gets an id of its own, and the counter survives the save.</b> A
	 * region's ids are derived and need no counter because a re-run allocates the same ones again; a
	 * live act happens once, so the count is written down. Losing it would hand the next author an id
	 * that books already in the world point at — and the ledger would refuse the second work rather
	 * than the first, which is the wrong end to notice it at.
	 */
	@Test
	void liveIdsAreUniqueAcrossAReload() {
		World world = new World();
		Set<WorkId> ids = new HashSet<>();

		for (int work = 0; work < 8; work++) {
			ids.add(world.live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(work)).orElseThrow().id());
		}

		assertEquals(8, ids.size(), "two live compositions were given the same id");

		World reloaded = world.reloaded();

		for (int work = 0; work < 8; work++) {
			WorkId id = reloaded.live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(work)).orElseThrow().id();

			assertTrue(ids.add(id), "a reloaded world reissued " + id.display() + "; the live ordinal "
					+ "did not survive the save, and the works after it would collide with books "
					+ "already in the world");
		}

		assertEquals(16, reloaded.content.size());
	}

	/**
	 * And a live id is not a region id. Both are plain {@link WorkId}s to every reader — which is the
	 * point of §2.7 — but they are derived from different tuples, so a work composed during play can
	 * never collide with one a region generates later on ground the player was standing on.
	 */
	@Test
	void aLiveIdIsNamedByTheWorldAndNotByARegion() {
		World world = new World();
		WorkId live = world.live.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(3)).orElseThrow().id();

		for (long ordinal = 0; ordinal < 64; ordinal++) {
			assertNotEquals(WorkId.of(REGION, ordinal), live);
		}

		assertEquals(WorkId.ofWorld(SEED, 0), live,
			"the first live composition is not the world's first live ordinal; ids are a pure "
					+ "function of the tuple that names them (§S5.1)");
	}

	/**
	 * <b>Writing is unbounded.</b> The three-work cap is the generation clock's list membership rule
	 * (§2.4); §2.7 caps propagation instead, so a player who writes a thousand books gets a thousand
	 * records and no scribe is any busier for it.
	 */
	@Test
	void thereIsNoCapOnWriting() {
		World world = new World();

		for (int work = 0; work < 50; work++) {
			world.live.compose(PLAYER, Math.min(work, 2), MONASTERY, YEAR, RandomSource.create(work));
		}

		assertEquals(50, world.content.size(),
			"the live clock capped how much an author may write; §2.7 bounds propagation and not "
					+ "writing, and a cap here is the wrong half of that");
		assertEquals(0, world.copies.size(), "none of it propagated, and none of it should have");
	}

	/** A tally of works is not signed, and a caller passing one has read the wrong field. */
	@Test
	void negativePracticeIsRefused() {
		World world = new World();

		assertThrows(IllegalArgumentException.class,
			() -> world.live.compose(PLAYER, -1, MONASTERY, YEAR, RandomSource.create(4)));
	}

	/**
	 * A world upgraded from the layout written before this clock existed reads its works and starts
	 * its ordinals at zero — which is the count it actually has, because no build that wrote that
	 * file could compose on the live clock at all.
	 */
	@Test
	void aFileFromBeforeTheLiveClockLoadsAndComposesFromZero() {
		World world = new World();
		world.generate(MONK, 0, MONASTERY, YEAR, RandomSource.create(5));

		CompoundTag v1 = (CompoundTag) ContentLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, world.works).getOrThrow(IllegalStateException::new);

		// A genuine v1 file: the version it was written under, none of the fields this build added,
		// and the page count every entry carried while length was rolled rather than narrated.
		v1.putInt("dataVersion", 1);
		v1.remove("next_live_ordinal");
		LegacyContentFiles.withStoredPages(v1);

		ContentLedgerData loaded = ContentLedgerData.CODEC.parse(NbtOps.INSTANCE, v1)
				.getOrThrow(IllegalStateException::new);

		assertEquals(1, loaded.size(), "a v1 content file lost its works");

		ContentLedger content = new ContentLedger(loaded);
		WorkId first = new LiveComposition(content, SEED, Titles.untitled(), Judge.rolled(),
				Forms.unlearned())
				.compose(PLAYER, 0, MONASTERY, YEAR, RandomSource.create(6)).orElseThrow().id();

		assertEquals(WorkId.ofWorld(SEED, 0), first);
		assertFalse(loaded.entries().isEmpty());
	}

	/** The world's resident ledgers, and the two clocks composing into them. */
	private static final class World {
		private final ContentLedgerData works;
		private final CopyLedgerData log;

		private final ContentLedger content;
		private final CopyLedger copies;
		private final ArtifactLedger artifacts = new ArtifactLedger(new ArtifactLedgerData());
		private final LiveComposition live;

		/** Region ordinals the generation clock has used, so its works do not collide with each other. */
		private int generated;

		private World() {
			this(new ContentLedgerData(), new CopyLedgerData());
		}

		private World(ContentLedgerData works, CopyLedgerData log) {
			this.works = works;
			this.log = log;
			this.content = new ContentLedger(works);
			this.copies = new CopyLedger(content, log);
			this.live = new LiveComposition(content, SEED, Titles.untitled(), Judge.rolled(), Forms.unlearned());
		}

		/**
		 * The same world after a save and a load. Both files go through their own codecs, because the
		 * ordinal is the one thing here that has to be on disk to be right.
		 */
		private World reloaded() {
			return new World(roundTrip(ContentLedgerData.CODEC, works), roundTrip(CopyLedgerData.CODEC, log));
		}

		private ScribeCopy scribes() {
			return new ScribeCopy(content, copies, LENGTHS, true);
		}

		private Authorship attribution() {
			return new Authorship(content, new ClaimLedger(new ClaimLedgerData()));
		}

		/**
		 * What the generation clock produces, through its own library and its own commit — the same
		 * seams, the same judge, and the id space of a region rather than of the world.
		 */
		private WrittenContent generate(FigureId author, int practice, SiteId site, int year,
				RandomSource random) {
			RegionLibrary library = new RegionLibrary(() -> Optional.of(WorkId.of(REGION, generated++)),
					RegionLibrary.ObjectIds.none(), Titles.untitled(), Judge.rolled(), Forms.unlearned());

			WrittenContent work = library.compose(author, practice, site, year, random)
					.orElseThrow(() -> new IllegalStateException("the region ran out of work ids"));

			content.register(work);
			return work;
		}
	}

	private static <T> T roundTrip(Codec<T> codec, T value) {
		Tag encoded = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(IllegalStateException::new);
		return codec.parse(NbtOps.INSTANCE, encoded).getOrThrow(IllegalStateException::new);
	}
}
