package com.dwarfcraft.sim.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

/** §9.1: a race survives what happens to the villager carrying it. */
class VillagerRaceLifecycleTest {
	private static final UUID URIST = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private static final UUID ZOMBIE = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
	private static final UUID CURED = UUID.fromString("00000000-0000-0000-0000-0000000000c3");

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");

	/**
	 * The case a player meets: killed by a zombie, cured days later, and still the same people. A
	 * conversion mints a new entity, so the row has to move with the person rather than with the
	 * uuid it was written under.
	 */
	@Test
	void aCuredVillagerIsTheSamePeople() {
		VillagerRaceData races = new VillagerRaceData();
		races.assign(URIST, DWARF);

		assertTrue(VillagerRaceLifecycle.carry(races, URIST, ZOMBIE));
		assertTrue(VillagerRaceLifecycle.carry(races, ZOMBIE, CURED));

		assertEquals(Optional.of(DWARF), races.raceOf(CURED));
	}

	/**
	 * And the round trip leaves one row, not three. Two conversions that each added a row would make
	 * every cured villager a permanent pair of ghosts on a server that sees many of them.
	 */
	@Test
	void carryingLeavesNoRowBehindIt() {
		VillagerRaceData races = new VillagerRaceData();
		races.assign(URIST, DWARF);

		VillagerRaceLifecycle.carry(races, URIST, ZOMBIE);
		VillagerRaceLifecycle.carry(races, ZOMBIE, CURED);

		assertEquals(1, races.size());
		assertFalse(races.isAssigned(URIST));
		assertFalse(races.isAssigned(ZOMBIE));
	}

	/**
	 * Zombification happens inside the villager's death, and the carry runs first: vanilla converts
	 * from {@code killedEntity}, which {@code LivingEntity.die} calls before the point Fabric fires
	 * {@code AFTER_DEATH}. Written as a test rather than a comment because inverting that order
	 * would leave a zombie villager with no people at all, and nothing else would notice.
	 */
	@Test
	void theDeathThatFollowsAZombificationDoesNotUndoTheCarry() {
		VillagerRaceData races = new VillagerRaceData();
		races.assign(URIST, DWARF);

		VillagerRaceLifecycle.carry(races, URIST, ZOMBIE);
		races.forget(URIST);

		assertEquals(Optional.of(DWARF), races.raceOf(ZOMBIE));
		assertEquals(1, races.size());
	}

	/** An ordinary death ends the row; the table does not keep the world's dead. */
	@Test
	void aDeadVillagerLeavesNoRow() {
		VillagerRaceData races = new VillagerRaceData();
		races.assign(URIST, DWARF);

		assertTrue(races.forget(URIST));
		assertEquals(0, races.size());
	}

	/** Most conversions in the world are of mobs the table has never heard of, and cost nothing. */
	@Test
	void convertingAMobWithNoRaceWritesNothing() {
		VillagerRaceData races = new VillagerRaceData();

		assertFalse(VillagerRaceLifecycle.carry(races, URIST, ZOMBIE));
		assertEquals(0, races.size());
	}
}
