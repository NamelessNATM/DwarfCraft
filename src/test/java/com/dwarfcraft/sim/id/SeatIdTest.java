package com.dwarfcraft.sim.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * The seat id is derived from the triple that names the seat and from nothing else (§60.1).
 *
 * <p>The derivation is what replaces DF's per-entity seat counter, so what has to hold is that every
 * component of the triple is <em>in</em> the hash — a component that were dropped would make two
 * different seats one seat, silently, in a save.
 */
class SeatIdTest {
	private static final long SEED = 0x5EA7_0002L;

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId FOREST = CivId.of(SEED, 1);
	private static final GovernmentId HILLOCKS = GovernmentId.of(SiteId.of(RegionId.of(SEED, 1, 1), 0), 0);

	private static final Identifier MONARCH = Identifier.fromNamespaceAndPath("dwarfcraft", "monarch");
	private static final Identifier GENERAL = Identifier.fromNamespaceAndPath("dwarfcraft", "general");

	@Test
	void theEntityTheOfficeAndTheIndexEachNameADifferentSeat() {
		Set<SeatId> seats = new HashSet<>();

		seats.add(SeatId.of(MOUNTAINHOME, MONARCH, 0));
		seats.add(SeatId.of(FOREST, MONARCH, 0));
		seats.add(SeatId.of(MOUNTAINHOME, GENERAL, 0));
		seats.add(SeatId.of(MOUNTAINHOME, MONARCH, 1));
		seats.add(SeatId.of(HILLOCKS, MONARCH, 0));

		assertEquals(5, seats.size(), "two of these five seats derived the same id");
	}

	/**
	 * The same triple, derived twice with nothing passed between: the property that lets the pass
	 * name a seat it did not create, in a later year, on another worker.
	 */
	@Test
	void theSameTripleAlwaysDerivesTheSameId() {
		assertEquals(SeatId.of(CivId.of(SEED, 0), MONARCH, 2),
				SeatId.of(CivId.of(SEED, 0), Identifier.fromNamespaceAndPath("dwarfcraft", "monarch"), 2));
	}

	/**
	 * Two kinds off one parent, which is what the kind tag is mixed in for: the site government that
	 * holds an office and the seat of that office are not the same record and must not share a uuid.
	 */
	@Test
	void aSeatAndItsEntityNeverShareAUuid() {
		assertNotEquals(HILLOCKS.uuid(), SeatId.of(HILLOCKS, MONARCH, 0).uuid());
	}

	/** Round-trips through the generic decode: a seat id read back is a seat id and not a bare uuid. */
	@Test
	void aSeatIdSurvivesTheKindDispatch() {
		SeatId seat = SeatId.of(MOUNTAINHOME, MONARCH, 0);

		assertEquals(seat, SimIds.of(seat.kind(), seat.uuid()));
		assertEquals("SEA:" + seat.uuid(), seat.display());
	}

	@Test
	void anIndexBelowZeroIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> SeatId.of(MOUNTAINHOME, MONARCH, -1));
	}
}
