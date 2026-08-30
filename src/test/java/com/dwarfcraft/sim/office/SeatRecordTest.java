package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * V0.2's done-criteria — a last holder survives a vacate, a never-occupied seat and a vacated seat
 * are different states, and the id is a function of the committed record alone (§60.1) — and V0.3's:
 * install on an occupied seat is not a call that fails, it is a call that does not exist.
 *
 * <p>Written against the record's own writers rather than against a constructed state, because what
 * is being asserted is that the transitions preserve the field — a test that assembled the vacated
 * seat by hand would pass over a {@code vacate()} that dropped it.
 */
class SeatRecordTest {
	private static final long SEED = 0x5EA7_0002L;

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier MONARCH = Identifier.fromNamespaceAndPath("dwarfcraft", "monarch");

	private static final RegionId REGION = RegionId.of(SEED, 4, -2);
	private static final FigureId FOUNDER = FigureId.of(REGION, 0);
	private static final FigureId HEIR = FigureId.of(REGION, 1);

	/**
	 * <b>The criterion.</b> The departing figure is what the heir arm searches from (§6), so a vacate
	 * that cleared both fields would leave the succession with no seed and no way to know it had one.
	 */
	@Test
	void theLastHolderSurvivesAVacate() {
		Seat.Vacant vacated = Seat.materialised(MOUNTAINHOME, MONARCH, 0).install(FOUNDER).vacate();

		assertEquals(Optional.empty(), vacated.current());
		assertEquals(Optional.of(FOUNDER), vacated.lastHolder());
		assertTrue(vacated.isVacant());
		assertTrue(vacated.wasEverHeld());
	}

	/**
	 * <b>The second criterion, and the one the old model could not state at all.</b> Under
	 * vacancy-as-absence both of these were the same nothing; the pair here is what §2.1 says is
	 * load-bearing.
	 */
	@Test
	void aNeverOccupiedSeatAndAVacatedSeatAreDifferentStates() {
		Seat fresh = Seat.materialised(MOUNTAINHOME, MONARCH, 0);
		Seat vacated = Seat.materialised(MOUNTAINHOME, MONARCH, 0).install(FOUNDER).vacate();

		assertTrue(fresh.isVacant());
		assertTrue(vacated.isVacant());

		assertFalse(fresh.wasEverHeld());
		assertTrue(vacated.wasEverHeld());
		assertNotEquals(fresh, vacated);

		// And they are the same seat: the distinction is in the record's state, not in its identity.
		assertEquals(fresh.id(), vacated.id());
	}

	/** Taking office writes both fields, which is DF's install instruction and the whole of it. */
	@Test
	void installWritesTheCurrentHolderAndTheLastHolderTogether() {
		Seat held = Seat.materialised(MOUNTAINHOME, MONARCH, 0).install(FOUNDER);

		assertEquals(Optional.of(FOUNDER), held.current());
		assertEquals(Optional.of(FOUNDER), held.lastHolder());
	}

	/**
	 * <b>V0.3's criterion, and the reason it is one test rather than two.</b> §3's divergence is that
	 * install refuses an occupied seat; V0.3 is that it refuses by not being there. A guard asserting
	 * only the absence would be green on a record with no route to a successor at all — which is the
	 * failure mode this project has shipped before — so the same test walks the route that replaced
	 * it, and the route is the only one there is.
	 *
	 * <p>The absence is asserted by reflection because the thing being asserted is that a line of
	 * source does not compile, and a test cannot contain that line. What it can do is establish that
	 * nothing a {@link Seat.Held} is reachable through — its own type, the interface, or a third
	 * implementation somebody adds later — offers an install to hand a holder to.
	 */
	@Test
	void onlyAVacantSeatHasAnInstallAndVacateThenInstallIsThePathThatWorks() {
		assertEquals(List.of(), installsOn(Seat.Held.class),
			"a held seat can be installed into, so DF's silent overwrite is expressible again (§3); "
					+ "the successor's route is vacate() first, which is what keeps the departing "
					+ "holder in the record");
		assertEquals(List.of(), installsOn(Seat.class),
			"the interface offers an install, so any seat has one whatever state it is in; the "
					+ "divergence is that filling a seat is something only a vacant seat can do");

		assertEquals(List.of(Seat.Held.class), installsOn(Seat.Vacant.class).stream()
				.map(Method::getReturnType).toList(),
			"a vacant seat has no install, or its install does not hand back a held seat; the "
					+ "refusal above is only worth having if the seat can still be filled");

		// The other half of the pair, retired the same way: a tenure ends for somebody who was in the
		// seat (§1.7), so vacating one nobody holds is not a caller disagreeing with the record any
		// more — it is a call with no receiver.
		assertEquals(List.of(), Arrays.stream(Seat.Vacant.class.getMethods())
				.map(Method::getName).filter(name -> name.equals("vacate")).toList(),
			"a vacant seat can be vacated; ending a tenure starts from the figure holding it");

		// And nothing else can implement Seat, so the absence cannot be routed around by a third
		// state that carries an install of its own.
		assertEquals(List.of(Seat.Vacant.class, Seat.Held.class),
				List.of(Seat.class.getPermittedSubclasses()),
			"the seat's states changed; a state outside this pair is one the guards above never saw");

		Seat.Held held = Seat.materialised(MOUNTAINHOME, MONARCH, 0).install(FOUNDER);
		Seat.Held succeeded = held.vacate().install(HEIR);

		assertEquals(Optional.of(HEIR), succeeded.current());
		assertEquals(Optional.of(HEIR), succeeded.lastHolder());
		assertEquals(held.id(), succeeded.id(), "a succession is the same seat, changing hands");
	}

	/**
	 * A holder who is not also the last holder has nowhere to live: {@link Seat.Held} carries one
	 * figure and reads it out twice, so the disagreement is not rejected, it is absent.
	 *
	 * <p>Off disk is the exception, and it is the only one — a file is the one input no writer here
	 * produced. That row is refused rather than repaired.
	 */
	@Test
	void aSeatCannotBeHeldByOneFigureAndNameAnotherAsItsLast() {
		assertEquals(List.of("holder"), Stream.of(Seat.Held.class.getRecordComponents())
				.map(java.lang.reflect.RecordComponent::getName)
				.filter(name -> !List.of("entity", "office", "index", "active").contains(name))
				.toList(),
			"a held seat carries something other than the one figure in it; two fields for the "
					+ "current and the last holder are two things a writer could disagree about");

		assertThrows(IllegalArgumentException.class,
			() -> Seat.CODEC.parse(JsonOps.INSTANCE, rowNaming(HEIR, FOUNDER)).getOrThrow(),
			"a row naming a holder and a different last holder loaded; it has already lost which of "
					+ "the two is right, so there is nothing to repair it to");
		assertThrows(IllegalArgumentException.class,
			() -> Seat.CODEC.parse(JsonOps.INSTANCE, rowNaming(HEIR, null)).getOrThrow());
	}

	/** Sticky, per §8.1: a requirement met once is never unmet, and there is no writer that clears it. */
	@Test
	void activationIsIdempotentAndHasNoCounterpart() {
		Seat.Vacant active = Seat.materialised(MOUNTAINHOME, MONARCH, 0).activated();

		assertTrue(active.active());
		assertSame(active, active.activated());
		assertTrue(active.install(FOUNDER).vacate().active(),
			"a seat does not lose its activation by changing hands");

		// And activating does not cost the caller what it knew: a held seat activated is still a held
		// seat, so the state that carries vacate() is not laundered into the one that carries install.
		Seat.Held held = Seat.materialised(MOUNTAINHOME, MONARCH, 0).install(FOUNDER).activated();
		assertTrue(held.active());
	}

	/**
	 * <b>The third criterion.</b> The id is not on disk: it is recomputed from three fields that are,
	 * so a seat read back in year 200 names itself without a counter, a table or a trusted field.
	 *
	 * <p>Both states round trip, and which one comes back is read off who is in the seat rather than
	 * off a stored tag — a tag would be the second answer to "is this seat vacant" that §2.8 forbids.
	 */
	@Test
	void theIdIsAFunctionOfTheCommittedRecordAndIsNotCommittedItself() {
		Seat.Held seat = Seat.materialised(MOUNTAINHOME, MONARCH, 0).activated().install(FOUNDER);
		JsonElement written = Seat.CODEC.encodeStart(JsonOps.INSTANCE, seat).getOrThrow();

		assertFalse(written.toString().contains(seat.id().uuid().toString()),
			"the seat id is derived and nothing stores it: " + written);

		Seat read = Seat.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow();

		assertEquals(seat, read);
		assertEquals(seat.id(), read.id());
		assertEquals(SeatId.of(MOUNTAINHOME, MONARCH, 0), read.id());

		Seat vacated = seat.vacate();
		Seat readVacant = Seat.CODEC.parse(JsonOps.INSTANCE,
				Seat.CODEC.encodeStart(JsonOps.INSTANCE, vacated).getOrThrow()).getOrThrow();

		assertEquals(vacated, readVacant);
		assertTrue(readVacant.isVacant(), "the state came back as held, off a row with nobody in it");
		assertEquals(Optional.of(FOUNDER), readVacant.lastHolder());
	}

	/** The public installs declared anywhere on {@code type}, which is where the divergence lives. */
	private static List<Method> installsOn(Class<?> type) {
		return Arrays.stream(type.getMethods())
				.filter(method -> method.getName().equals("install"))
				.toList();
	}

	/**
	 * A stored seat naming {@code current} as its holder and {@code last} as its last, by hand.
	 *
	 * <p>Assembled by editing rows this build wrote rather than by spelling out how an id serializes,
	 * so the fixture cannot drift away from the format the loader actually reads.
	 */
	private static JsonObject rowNaming(FigureId current, FigureId last) {
		JsonObject row = heldRow(current);

		row.remove("last_holder");
		if (last != null) {
			row.add("last_holder", heldRow(last).get("current"));
		}

		return row;
	}

	/** The stored form of the monarch's first seat, held by {@code holder}. */
	private static JsonObject heldRow(FigureId holder) {
		return Seat.CODEC.encodeStart(JsonOps.INSTANCE,
				Seat.materialised(MOUNTAINHOME, MONARCH, 0).activated().install(holder))
				.getOrThrow().getAsJsonObject();
	}
}
