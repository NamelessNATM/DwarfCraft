package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;

import java.util.Map;

/**
 * The peoples a headless pass runs against.
 *
 * <p>Every test that steps a book of figures needs one: the universal pass reads the age range a
 * people declares (§A7.2), and refuses a figure of a race its scope cannot describe rather than
 * quietly making them immortal. This is the shipped {@code dwarfcraft:dwarf} entry, kept in one
 * place so the numbers a headless world produces move only when the pack does.
 */
public final class TestRaces {
	public static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");

	/** The civ template the dwarves found, as {@code civ_template/mountain.json} names them (T2.4b). */
	public static final Identifier MOUNTAIN = Identifier.fromNamespaceAndPath("dwarfcraft",
			"mountain");

	/** As {@code data/dwarfcraft/dwarfcraft/race/dwarf.json} declares it. */
	public static final Race DWARVES = new Race(DWARF,
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"), 150, 170, 12);

	public static final Races PEOPLES = Races.of(Map.of(DWARF, DWARVES));

	private TestRaces() {
	}
}
