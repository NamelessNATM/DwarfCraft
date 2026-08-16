package com.dwarfcraft.sim.birth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dwarfcraft.sim.sizing.SizingConstants;

import org.junit.jupiter.api.Test;

/** The wanted count of §4.1: capacity minus tracked residents, capped, and floored at zero. */
class BirthQuotaTest {
	private static final BirthQuota QUOTA = BirthQuota.STANDARD;

	/** <b>The done criterion.</b> A site wants what it has room for and nothing more. */
	@Test
	void aSiteWantsItsCapacityMinusThePeopleItAlreadyTracks() {
		assertEquals(20, QUOTA.wantedAt(20, 0));
		assertEquals(13, QUOTA.wantedAt(20, 7));
		assertEquals(1, QUOTA.wantedAt(20, 19));
	}

	/**
	 * <b>The done criterion.</b> Floored at zero, and this is not a defensive clamp: nothing credits
	 * a birth back into the statistical pool (§7.1), so a settlement that accumulates more tracked
	 * people than it was founded to hold is an ordinary outcome — and a negative quota would be a
	 * place that wanted people removed.
	 */
	@Test
	void aSiteThatHoldsMoreThanItsCapacityWantsNobody() {
		assertEquals(0, QUOTA.wantedAt(20, 20));
		assertEquals(0, QUOTA.wantedAt(20, 41));
		assertEquals(0, QUOTA.wantedAt(0, 0));
	}

	/**
	 * Self-limiting without a cooldown (§4.1): the wanted count falls by one for each person the site
	 * gains and reaches zero on its own.
	 */
	@Test
	void theQuotaClosesItselfAsResidentsAccumulate() {
		int capacity = SizingConstants.WORKSTATIONS_PER_SITE;

		for (int tracked = 0; tracked <= capacity; tracked++) {
			assertEquals(capacity - tracked, QUOTA.wantedAt(capacity, tracked));
		}

		assertEquals(0, QUOTA.wantedAt(capacity, capacity));
	}

	/** The cap bounds how many tracked people a settlement accumulates, however large it grows. */
	@Test
	void theCapBoundsASettlementLargerThanIt() {
		BirthQuota small = new BirthQuota(4);

		assertEquals(4, small.wantedAt(100, 0));
		assertEquals(1, small.wantedAt(100, 3));
		assertEquals(0, small.wantedAt(100, 4));
	}

	/** Nonsense in is a defect in the caller's accounting, not a number to clamp. */
	@Test
	void negativeInputsAreRefused() {
		assertThrows(IllegalArgumentException.class, () -> new BirthQuota(-1));
		assertThrows(IllegalArgumentException.class, () -> QUOTA.wantedAt(-1, 0));
		assertThrows(IllegalArgumentException.class, () -> QUOTA.wantedAt(20, -1));
	}
}
