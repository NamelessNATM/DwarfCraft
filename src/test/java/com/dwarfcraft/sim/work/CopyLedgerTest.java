package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * The world's copy log, and the live clock that writes into it (§2.1, §2.4).
 *
 * <p><b>What this class exists to keep true.</b> The count of copies is a fold over events and is
 * stored nowhere; a copy mints no content record and leaves no mark on the book it produces; and the
 * two clocks arrive at the same log by different doors — a region's pass through the commit stage,
 * a player's scribe straight into it — with nothing downstream able to tell which.
 */
class CopyLedgerTest {
	private static final long SEED = 0x0C0B_1E50_0000_0001L;
	private static final RegionId REGION = RegionId.of(SEED, 4, -1);

	private static final WorkId POEM = WorkId.of(REGION, 0);

	/** A length, for a test about the copy log rather than about what is on the pages (§2.3). */
	private static final WorkLength LENGTHS = work -> 4;
	private static final WorkId UNKNOWN = WorkId.of(REGION, 99);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId TOWN = SiteId.of(REGION, 1);

	private static final FigureId SCRIBE = FigureId.of(REGION, 0);

	/**
	 * <b>The done criterion, first half.</b> How many copies exist is asked of the log. Nothing sets
	 * it, nothing stores it, and the number moves only because another event exists.
	 */
	@Test
	void theCountIsAFoldOverTheEventsAndNothingElse() {
		World world = new World();
		world.register(POEM);

		assertEquals(1, world.copies.copies(POEM),
			"a work nobody copied is not in one copy; writing it is the first copy (§2.1)");

		world.copies.install(CopyEvent.atSite(POEM, MONASTERY, 40));
		assertEquals(2, world.copies.copies(POEM));

		world.copies.record(CopyEvent.byScribe(POEM, TOWN, 400, SCRIBE));
		assertEquals(3, world.copies.copies(POEM));

		// Both doors, one number: the fold cannot tell a monastery's year from a player's scribe.
		assertEquals(3, world.copies.events(POEM).size() + 1);
	}

	/** A work the world has no record of has no copies, which is not the same as none copied. */
	@Test
	void anUnrecordedWorkHasNoCopiesAndCannotBeCopied() {
		World world = new World();
		world.register(POEM);

		assertEquals(0, world.copies.copies(UNKNOWN));

		assertThrows(IllegalArgumentException.class,
			() -> world.copies.record(CopyEvent.byScribe(UNKNOWN, TOWN, 400, SCRIBE)),
			"the log accepted a copy of a work the content ledger does not hold");

		assertThrows(IllegalArgumentException.class,
			() -> world.copies.install(CopyEvent.atSite(UNKNOWN, TOWN, 40)),
			"the commit path installed a copy of a work that was never registered");
	}

	/**
	 * <b>A region committed twice does not double its own history.</b> Every other store gets this
	 * from derived ids; a log is a sequence and has none, so the anonymous event is the key.
	 */
	@Test
	void installingAGenerationPassTwiceInstallsItOnce() {
		World world = new World();
		world.register(POEM);

		CopyEvent year40 = CopyEvent.atSite(POEM, MONASTERY, 40);

		assertTrue(world.copies.install(year40));
		assertFalse(world.copies.install(year40), "a re-commit appended the same century again");
		assertEquals(2, world.copies.copies(POEM));

		// A different year at the same place is a different act, and is kept.
		assertTrue(world.copies.install(CopyEvent.atSite(POEM, MONASTERY, 41)));
		assertEquals(3, world.copies.copies(POEM));
	}

	/**
	 * And the live clock is not deduplicated, because there is nothing to deduplicate: one scribe
	 * copying one work twice in a year is two copies, and dropping the second would lose a book.
	 */
	@Test
	void aScribeCopyingTheSameWorkTwiceInAYearMadeTwoCopies() {
		World world = new World();
		world.register(POEM);

		CopyEvent act = CopyEvent.byScribe(POEM, TOWN, 400, SCRIBE);
		world.copies.record(act);
		world.copies.record(act);

		assertEquals(3, world.copies.copies(POEM));

		// The commit path refuses a signed event outright: a live copy is not a pass to install.
		assertThrows(IllegalArgumentException.class, () -> world.copies.install(act));
	}

	/**
	 * <b>The done criterion, second half.</b> A live copy mints no content record and leaves no mark
	 * on the copy: the volumes it hands back are the ones the work was always bound into, and the
	 * only trace of who made it is on the event.
	 */
	@Test
	void copyingMintsNothingAndMarksNothing() {
		World world = new World();
		WrittenContent poem = world.register(POEM);

		int worksBefore = world.works.size();
		List<WorkCarrier> original = Volumes.bind(POEM, LENGTHS.pages(POEM));

		List<WorkCarrier> copied = new ScribeCopy(world.content, world.copies, LENGTHS, true)
				.copy(POEM, TOWN, 400, SCRIBE);

		assertEquals(worksBefore, world.works.size(),
			"copying minted a content record; every copy points at the record that already exists");
		assertEquals(original, copied,
			"the copy differs from the original; there is no copy depth and no scribe mark (§2.4)");

		assertEquals(Optional.of(SCRIBE), world.copies.events(POEM).getFirst().scribe(),
			"the live copy did not record whose hand it was");
		assertEquals(poem, world.content.resolve(POEM).orElseThrow(),
			"the work's own record changed when somebody copied it");
	}

	/** The log survives a save exactly as it was written, in order, stamps and all. */
	@Test
	void theLogRoundTripsThroughItsOwnFormat() {
		World world = new World();
		world.register(POEM);

		world.copies.install(CopyEvent.atSite(POEM, MONASTERY, 40));
		world.copies.record(CopyEvent.byScribe(POEM, TOWN, 400, SCRIBE));

		Tag encoded = CopyLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, world.log)
				.getOrThrow(IllegalStateException::new);

		CopyLedgerData reloaded = CopyLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded)
				.getOrThrow(IllegalStateException::new);

		assertEquals(world.log.events(), reloaded.events());
		assertEquals(2, reloaded.size());
		assertEquals(1, reloaded.workCount());

		// And the derived index came back with it, so the count after a reload is the count before.
		assertEquals(3, new CopyLedger(world.content, reloaded).copies(POEM));
	}

	/** The two ledgers and the one work they are both about. */
	private static final class World {
		private final ContentLedgerData works = new ContentLedgerData();
		private final ContentLedger content = new ContentLedger(works);
		private final CopyLedgerData log = new CopyLedgerData();
		private final CopyLedger copies = new CopyLedger(content, log);

		private WrittenContent register(WorkId id) {
			WrittenContent work = new WrittenContent(id, Optional.empty(), Optional.empty(),
					Identifier.fromNamespaceAndPath("dwarfcraft", "poem"), List.of(), MONASTERY, 40,
					new Judgement(3));

			content.register(work);
			return work;
		}
	}
}
