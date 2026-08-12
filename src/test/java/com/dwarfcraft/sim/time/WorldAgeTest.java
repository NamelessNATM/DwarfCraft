package com.dwarfcraft.sim.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.GenerationTime;
import com.dwarfcraft.sim.sizing.SizingEstimate;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

/**
 * §A9: the world-age dial, and what it means for every year the simulation reads afterwards.
 */
class WorldAgeTest {
	/** <b>Done criterion, first half.</b> Year zero is a choice, not an error. */
	@Test
	void aWorldWithNoPreHistoryIsAValidWorld() {
		WorldAge none = new WorldAge(0);

		assertFalse(none.hasPreHistory());
		assertEquals(WorldAge.FIRST_YEAR, none.currentYear(0),
			"a world with no pre-history does not begin in year zero");
		assertEquals(WorldAge.NONE, none);
	}

	/** The clock is the dial plus the play: one definition of now, not two (§A2). */
	@Test
	void theCurrentYearIsThePreHistoryPlusTheYearsPlayed() {
		WorldAge old = new WorldAge(500);

		assertEquals(500, old.currentYear(0), "play does not begin at the end of pre-history");
		assertEquals(501, old.currentYear(SimCalendar.TICKS_PER_YEAR));
		assertEquals(510, old.currentYear(10 * SimCalendar.TICKS_PER_YEAR));

		// And a world with no pre-history is the same expression with a zero in it, not a
		// different case: the origin moved, nothing else did.
		assertEquals(10, WorldAge.NONE.currentYear(10 * SimCalendar.TICKS_PER_YEAR));
	}

	/**
	 * The dial and the lazy path agree without being introduced. A region entered on the first day
	 * of a five-hundred-year world owes five hundred years, which is the span pre-history ran
	 * (§S7.1) — that is what makes it the same history rather than a matching number.
	 */
	@Test
	void aRegionEnteredOnTheFirstDayOwesTheWholePreHistory() {
		WorldAge old = new WorldAge(500);
		CatchUpSpan owed = new RegionState().owed(old.currentYear(0));

		assertEquals(500, owed.years());
		assertEquals(RegionState.FIRST_YEAR, owed.fromYear());
		assertEquals(500, owed.toYear());

		// A region in a world with no pre-history owes nothing on the first day, which is the
		// same rule producing the honest answer for a world where nothing has happened.
		assertEquals(0, new RegionState().owed(WorldAge.NONE.currentYear(0)).years());
	}

	@Test
	void aNegativePreHistoryIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new WorldAge(-1));
	}

	/**
	 * The ceiling is refused when constructed and clamped when it arrives from the dial. A game rule
	 * can be hand-edited in a save; a world is not worth refusing to open over one, and the clamp is
	 * what gets written down, so the world stays honest about the length it actually has.
	 */
	@Test
	void aPreHistoryLongerThanTheCeilingIsRefusedButTheDialIsClamped() {
		assertThrows(IllegalArgumentException.class,
			() -> new WorldAge(WorldAge.MAX_PRE_HISTORY_YEARS + 1));

		assertEquals(WorldAge.MAX_PRE_HISTORY_YEARS,
			WorldAge.clamping(WorldAge.MAX_PRE_HISTORY_YEARS + 5000).preHistoryYears());
		assertEquals(0, WorldAge.clamping(-5).preHistoryYears());
		assertEquals(300, WorldAge.clamping(300).preHistoryYears());
	}

	/**
	 * <b>What the ceiling actually bounds, at the corner that stresses it.</b> §S7.1 made founding
	 * eager — every civilized region runs its own pass of the same span — so the founding is the
	 * ceiling multiplied by the extent, and the extent is not this constant's to bound.
	 *
	 * <p>Large, Crowded and the ceiling is the top of every dial the menu offers. Pinning the corner
	 * rather than asserting the bound holds: the multiplier is what makes the difference between the
	 * two readings of this number, so it is the thing worth having a number for.
	 */
	@Test
	void theCeilingBoundsOnePassAndTheFoundingIsThatPassPerRegion() {
		SizingEstimate corner = new WorldSizing(WorldSize.LARGE, CivDensity.CROWDED,
				WorldAge.MAX_PRE_HISTORY_YEARS).estimate();

		assertEquals(2_019, corner.civilizedRegions(),
			"the worst-case extent moved; the ceiling's javadoc quotes this number");

		// What the ceiling holds: no single pass is longer than it, and at this dial every one of
		// those 2,019 regions runs a pass of exactly this span.
		CatchUpSpan onePass = new RegionState()
				.owed(new WorldAge(WorldAge.MAX_PRE_HISTORY_YEARS).currentYear(0));

		assertEquals(WorldAge.MAX_PRE_HISTORY_YEARS, onePass.years());

		// What it does not hold: the founding is that pass 2,020 times over — the world scope plus
		// every civilized region — which is the bound R3's wording claimed and R5's change removed.
		assertEquals((long) WorldAge.MAX_PRE_HISTORY_YEARS * (1 + corner.civilizedRegions()),
			corner.scopeYears());
		assertEquals(2_020_000L, corner.scopeYears());

		// And the sizing model already says out loud what that costs, which is the reason the
		// ceiling does not have to: it is a warning a player reads, not a limit this file enforces.
		assertEquals(GenerationTime.TENS_OF_MINUTES, corner.generationTime());
	}

	/**
	 * <b>The throw cannot fire during a founding.</b> It is a guard on constructing the value, and
	 * every route a dial takes into it clamps first — so what reaches a founding is an age that was
	 * already captured, in range, before the first pass ran.
	 */
	@Test
	void everyDialPathClampsBeforeTheThrowCanBeReached() {
		assertEquals(WorldAge.MAX_PRE_HISTORY_YEARS,
			WorldAge.clamping(Integer.MAX_VALUE).preHistoryYears());
		assertEquals(WorldAge.MAX_PRE_HISTORY_YEARS,
			WorldSizing.of(WorldSize.LARGE, CivDensity.CROWDED, Integer.MAX_VALUE)
					.sizing().preHistoryYears());

		// The one unclamped door is a stored value, and it is read at load — before foundOnce
		// decides whether there is a founding at all — rather than during one.
		CompoundTag tampered = new CompoundTag();
		tampered.putInt("dataVersion", WorldAge.DATA_VERSION);
		tampered.putInt("preHistoryYears", WorldAge.MAX_PRE_HISTORY_YEARS + 1);

		assertThrows(IllegalArgumentException.class,
			() -> WorldAge.CODEC.parse(NbtOps.INSTANCE, tampered),
			"a hand-edited age past the ceiling was accepted, or reported as something other than "
					+ "the guard refusing it");
	}

	/** Persisted, versioned, and readable back as the same world (§S6.5). */
	@Test
	void theAgeRoundTripsThroughItsFormat() {
		WorldAge age = new WorldAge(500);
		Tag encoded = WorldAge.CODEC.encodeStart(NbtOps.INSTANCE, age).getOrThrow();

		assertEquals(WorldAge.DATA_VERSION,
			((CompoundTag) encoded).getIntOr("dataVersion", -1),
			"the stored age carries no data version");

		assertEquals(age, WorldAge.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
	}

	/** A file from a build that stored it differently is refused, not guessed at (§S6.5). */
	@Test
	void anAgeFromANewerBuildIsRefused() {
		CompoundTag future = new CompoundTag();
		future.putInt("dataVersion", WorldAge.DATA_VERSION + 1);
		future.putInt("preHistoryYears", 500);

		DataResult<WorldAge> read = WorldAge.CODEC.parse(NbtOps.INSTANCE, future);

		assertTrue(read.isError(), "a world age from a newer build parsed as though understood");
	}

	/** Guards the constant the format is keyed on: it is a codec, so this is worth pinning. */
	@Test
	void theFormatIsTheCodec() {
		Codec<WorldAge> codec = WorldAge.CODEC;

		assertEquals(codec, WorldAge.FORMAT.codec());
	}
}
