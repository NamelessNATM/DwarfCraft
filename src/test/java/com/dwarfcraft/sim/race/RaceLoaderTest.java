package com.dwarfcraft.sim.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class RaceLoaderTest {
	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");

	@Test
	void theShippedPackLoadsThroughTheRealReload() {
		Races races = ShippedRaces.load();

		assertTrue(races.get(DWARF).isPresent(), "the shipped pack has no dwarves in it: " + races);
		assertEquals(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				races.get(DWARF).orElseThrow().language());
	}

	@Test
	void idsAreSortedSoASeededPickReproduces() {
		// A hash-ordered table would give the same seed a different world on a different JVM, which
		// is the one bug class worldgen determinism cannot absorb.
		Races races = Races.of(java.util.Map.of(
				id("zircon"), new Race(id("zircon"), id("tongue")),
				id("aardvark"), new Race(id("aardvark"), id("tongue"))));

		assertEquals(List.of(id("aardvark"), id("zircon")), races.ids());
	}

	@Test
	void aPackWithNoRacesFailsTheReloadRatherThanEmptyingTheWorld(@TempDir Path empty) {
		// Not a world of empty villages: a world whose settlements cannot be populated at all. It
		// would present as regions that generate and produce nobody, three tiers away from the pack
		// that caused it.
		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(empty)));
	}

	@Test
	void anUnknownFieldIsATypoAndFailsTheReload(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\", \"langauge\": \"oops\"}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(List.of(pack)));

		assertTrue(refused.getMessage().contains("langauge"), refused.getMessage());
	}

	@Test
	void aRaceWithNoLanguageFailsRatherThanDefaulting(@TempDir Path pack) throws IOException {
		// Defaulting would name a people in a tongue nobody chose for them, and the names would look
		// exactly like names — there is no downstream symptom to notice.
		write(pack, "elf.json", "{}");

		assertThrows(IllegalStateException.class, () -> ShippedRaces.load(List.of(pack)));
	}

	@Test
	void aPackMayAddAPeopleWithoutTouchingJava(@TempDir Path pack) throws IOException {
		write(pack, "elf.json", "{\"language\": \"dwarfcraft:elvish\"}");

		Races races = ShippedRaces.load(List.of(TestPacks.SHIPPED, pack));

		assertTrue(races.get(DWARF).isPresent());
		assertEquals(Identifier.fromNamespaceAndPath("dwarfcraft", "elvish"),
				races.get(id("elf")).orElseThrow().language());
	}

	private static void write(Path pack, String file, String json) throws IOException {
		Path directory = pack.resolve("data/dwarfcraft/dwarfcraft/race");
		Files.createDirectories(directory);
		Files.writeString(directory.resolve(file), json);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
