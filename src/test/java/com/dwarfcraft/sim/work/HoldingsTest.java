package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * What a place holds, as a set of ids (§2.4).
 *
 * <p><b>What this class exists to keep true.</b> A shelf is deduplicated — the same work arriving
 * twice is one entry, so a place is never described as holding a book twice over; both directions
 * are indexed, so which places hold a work is a probe rather than a walk over every shelf in the
 * world; and the order is the id order in every process, because the copy pass draws from this set
 * and a draw over a set that orders itself differently per run is not reproducible (§S7.7).
 */
class HoldingsTest {
	private static final long SEED = 0x0C0B_1E50_0000_0007L;
	private static final RegionId REGION = RegionId.of(SEED, 2, -3);

	private static final WorkId PSALTER = WorkId.of(REGION, 0);
	private static final WorkId CHRONICLE = WorkId.of(REGION, 1);
	private static final WorkId TREATISE = WorkId.of(REGION, 2);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId TOWN = SiteId.of(REGION, 1);
	private static final SiteId FORTRESS = SiteId.of(REGION, 2);

	/**
	 * <b>The done criterion, first half.</b> Adding a work a place already has leaves one entry. A
	 * shelf is what is here, and three copies of one book is one thing being here.
	 */
	@Test
	void aWorkAddedTwiceIsOneEntry() {
		Holdings holdings = new Holdings();

		assertTrue(holdings.add(MONASTERY, PSALTER), "the first copy to arrive is news");
		assertFalse(holdings.add(MONASTERY, PSALTER), "a second copy of what is here is not");
		assertFalse(holdings.add(MONASTERY, PSALTER));

		assertEquals(List.of(PSALTER), List.copyOf(holdings.at(MONASTERY)),
			"three copies made three entries; the shelf is counting items rather than works");
		assertEquals(1, holdings.size(MONASTERY),
			"the size the copy budget reads grew with copies rather than with the collection");
	}

	/**
	 * <b>The done criterion, second half.</b> Which places hold a work is asked of the work, not
	 * found by opening every shelf — and it is the count §2.4 reads fame off: how many places wanted
	 * it, rather than how many copies exist.
	 */
	@Test
	void whichPlacesHoldAWorkIsAMembershipQuery() {
		Holdings holdings = new Holdings();

		holdings.add(MONASTERY, PSALTER);
		holdings.add(TOWN, PSALTER);
		holdings.add(TOWN, PSALTER);
		holdings.add(FORTRESS, CHRONICLE);

		assertEquals(sitesById(MONASTERY, TOWN), List.copyOf(holdings.places(PSALTER)),
			"a work is held by the places that took a copy, each of them once");
		assertEquals(List.of(FORTRESS), List.copyOf(holdings.places(CHRONICLE)));
		assertTrue(holdings.places(TREATISE).isEmpty(),
			"a work nobody has copied anywhere is held nowhere");

		assertTrue(holdings.holds(TOWN, PSALTER));
		assertFalse(holdings.holds(TOWN, CHRONICLE));
		assertFalse(holdings.holds(MONASTERY, TREATISE));
	}

	/**
	 * The order is the id order however the works arrived. A shelf built in one order and a shelf
	 * built in another are the same shelf, which is what lets a region be dropped and re-derived and
	 * hand the same book to the same chest (§S6.3).
	 */
	@Test
	void theOrderIsTheIdOrderAndNotTheArrivalOrder() {
		List<WorkId> byId = worksById(PSALTER, CHRONICLE, TREATISE);

		Holdings arrived = new Holdings();
		arrived.add(MONASTERY, TREATISE);
		arrived.add(MONASTERY, PSALTER);
		arrived.add(MONASTERY, CHRONICLE);

		Holdings reversed = new Holdings();
		reversed.add(MONASTERY, CHRONICLE);
		reversed.add(MONASTERY, PSALTER);
		reversed.add(MONASTERY, TREATISE);

		assertEquals(byId, List.copyOf(arrived.at(MONASTERY)));
		assertEquals(byId, List.copyOf(reversed.at(MONASTERY)),
			"two shelves holding the same works iterate differently; a seeded draw over them "
				+ "would pick a different book in each");
		assertEquals(List.copyOf(arrived.at(MONASTERY)), List.copyOf(reversed.at(MONASTERY)));
	}

	/** A place with no books, and a place the world has never heard of, answer the same way. */
	@Test
	void aPlaceThatHoldsNothingIsAnEmptyShelf() {
		Holdings holdings = new Holdings();
		holdings.add(MONASTERY, PSALTER);

		assertTrue(holdings.at(TOWN).isEmpty());
		assertEquals(0, holdings.size(TOWN));
		assertFalse(holdings.holds(TOWN, PSALTER));
		assertEquals(List.of(MONASTERY), List.copyOf(holdings.sites()),
			"a place that was asked about got a shelf it never had");
	}

	/** Nobody edits a shelf through a view of it. Books arrive by being copied there (§2.4). */
	@Test
	void theViewsAreReadOnly() {
		Holdings holdings = new Holdings();
		holdings.add(MONASTERY, PSALTER);

		assertThrows(UnsupportedOperationException.class,
			() -> holdings.at(MONASTERY).add(CHRONICLE));
		assertThrows(UnsupportedOperationException.class,
			() -> holdings.places(PSALTER).add(TOWN));
		assertThrows(UnsupportedOperationException.class,
			() -> holdings.bySite().put(TOWN, Collections.emptyNavigableSet()));
		assertThrows(UnsupportedOperationException.class,
			() -> holdings.bySite().get(MONASTERY).add(CHRONICLE));
	}

	/** The order a shelf is expected to iterate in, stated by sorting rather than by transcribing. */
	private static List<WorkId> worksById(WorkId... works) {
		List<WorkId> sorted = new ArrayList<>(List.of(works));
		sorted.sort(Comparator.comparing(WorkId::uuid));
		return sorted;
	}

	private static List<SiteId> sitesById(SiteId... sites) {
		List<SiteId> sorted = new ArrayList<>(List.of(sites));
		sorted.sort(Comparator.comparing(SiteId::uuid));
		return sorted;
	}
}
