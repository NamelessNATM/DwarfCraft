package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.quota.ActorDrafts;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

import org.junit.jupiter.api.Test;

import java.util.Set;

/**
 * What the succession pass's religious-profession gate reads (succession.md §6.2).
 *
 * <p>The set is written as an id rather than as a reference to {@code VillagerProfession.CLERIC},
 * because that type reaches trade sets, points of interest and sound events on the way in, and the
 * gate is a pure predicate run by tests and tools that never boot a game. <b>This is where the
 * shortcut is checked</b>, in the one place that does touch the type: a vanilla rename fails here
 * rather than silently emptying the set, and an empty set is a gate that runs, admits everybody and
 * looks built.
 *
 * <p><b>It boots nothing to do it.</b> A {@code Bootstrap.bootStrap()} here passed on its own and
 * exhausted the heap when the suite ran it beside everything else — the registries it loads stay
 * resident in the shared test JVM for the rest of the run. Reading the key alone costs a class
 * initialisation, which is what this guard is worth.
 */
class TheClericIsTheOneReligiousProfessionTest {
	@Test
	void theIdIsTheOneVanillaRegistersTheClericUnder() {
		assertEquals(VillagerProfession.CLERIC.identifier(), ReligiousProfessions.CLERIC,
				"the profession id the gate reads is not the one the workstation hook writes, so a "
						+ "villager who claimed a brewing stand would pass a gate written to refuse "
						+ "them");
	}

	@Test
	void theSetIsNotEmptyAndHoldsNothingWorldgenWrites() {
		assertEquals(Set.of(ReligiousProfessions.CLERIC), ReligiousProfessions.ids());
		assertTrue(ReligiousProfessions.includes(ReligiousProfessions.CLERIC));
		assertFalse(ReligiousProfessions.includes(ActorDrafts.UNEXPLAINED),
				"the marker worldgen writes for everybody it mints reads as a religious profession, "
						+ "so the gate would refuse every candidate the founding ever produced");
		assertFalse(ReligiousProfessions.includes(
				Identifier.withDefaultNamespace("weaponsmith")));
	}
}
