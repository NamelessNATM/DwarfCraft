package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A ruin's books as a query against that site's own history (§2.4).
 *
 * <p><b>What this class exists to keep true.</b> No shelf is stored anywhere: what a place holds is
 * folded from the two records that already say it — a work says where it was composed, a copy event
 * says where a copy was made — so the answer survives a save, a region drop and a re-derivation
 * without anything having been written down about the building.
 */
class SiteLibraryTest {
	private static final long SEED = 0x0C0B_1E50_0000_0004L;
	private static final RegionId REGION = RegionId.of(SEED, 2, 3);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId TOWN = SiteId.of(REGION, 1);

	private static final WorkId PSALTER = WorkId.of(REGION, 0);
	private static final WorkId CHRONICLE = WorkId.of(REGION, 1);

	/**
	 * <b>The done criterion.</b> Writing a book puts the first copy where it was written, every copy
	 * event adds one where it was made, and the place's shelf is exactly that fold.
	 */
	@Test
	void aPlacesShelfIsItsOwnCompositionsAndItsOwnCopies() {
		World world = new World();
		world.compose(PSALTER, MONASTERY);
		world.compose(CHRONICLE, TOWN);

		assertEquals(Map.of(PSALTER, 1), world.shelf.holdings(MONASTERY),
			"a work is not on the shelf of the place that wrote it; writing it is the first copy");

		world.copies.install(CopyEvent.atSite(PSALTER, MONASTERY, 41));
		world.copies.install(CopyEvent.atSite(PSALTER, TOWN, 60));

		assertEquals(Map.of(PSALTER, 2), world.shelf.holdings(MONASTERY));
		assertEquals(2, world.shelf.held(PSALTER, MONASTERY));

		// The town copied something it never wrote, which is how a work travels (§2.4). It is on the
		// town's shelf and it did not leave the monastery's.
		assertEquals(Map.of(CHRONICLE, 1, PSALTER, 1), world.shelf.holdings(TOWN));

		assertEquals(2, world.shelf.volumes(MONASTERY));
		assertEquals(2, world.shelf.volumes(TOWN));
	}

	/** A place nobody ever wrote at or copied at holds nothing, and says so without failing. */
	@Test
	void aPlaceWithNoHistoryHoldsNothing() {
		World world = new World();
		world.compose(PSALTER, MONASTERY);

		assertTrue(world.shelf.holdings(TOWN).isEmpty(),
			"a site with no history of its own was given books out of the world at large");
		assertEquals(0, world.shelf.held(PSALTER, TOWN));
		assertEquals(0, world.shelf.volumes(TOWN));
	}

	/**
	 * <b>The shelf survives being asked of a reloaded save, in the same order.</b> Both indexes are
	 * derived rather than written, so this is the reload that would catch either one being rebuilt
	 * differently — and the order is what a seeded draw over the shelf depends on (§S5.1).
	 */
	@Test
	void theSameQuestionAfterAReloadGivesTheSameAnswerInTheSameOrder() {
		World world = new World();
		world.compose(PSALTER, MONASTERY);
		world.compose(CHRONICLE, MONASTERY);
		world.copies.install(CopyEvent.atSite(CHRONICLE, MONASTERY, 61));

		Map<WorkId, Integer> before = world.shelf.holdings(MONASTERY);

		ContentLedgerData works = roundTrip(ContentLedgerData.CODEC, world.works);
		CopyLedgerData log = roundTrip(CopyLedgerData.CODEC, world.log);

		ContentLedger content = new ContentLedger(works);
		Map<WorkId, Integer> after =
				new SiteLibrary(content, new CopyLedger(content, log), Originals.none())
						.holdings(MONASTERY);

		assertEquals(before, after, "a reloaded save gave a different shelf");
		assertEquals(List.copyOf(before.keySet()), List.copyOf(after.keySet()),
			"the shelf came back in a different order, so a seeded draw over it would pick a "
					+ "different book after a restart");
	}

	private static <T> T roundTrip(com.mojang.serialization.Codec<T> codec, T value) {
		Tag encoded = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(IllegalStateException::new);
		return codec.parse(NbtOps.INSTANCE, encoded).getOrThrow(IllegalStateException::new);
	}

	/** The two ledgers a shelf is folded out of, and nothing else. */
	private static final class World {
		private final ContentLedgerData works = new ContentLedgerData();
		private final ContentLedger content = new ContentLedger(works);
		private final CopyLedgerData log = new CopyLedgerData();
		private final CopyLedger copies = new CopyLedger(content, log);
		private final SiteLibrary shelf = new SiteLibrary(content, copies, Originals.none());

		private void compose(WorkId id, SiteId site) {
			content.register(new WrittenContent(id, Optional.empty(), Optional.empty(),
					Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript"), List.of(), site, 40,
					new Judgement(3)));
		}
	}
}
