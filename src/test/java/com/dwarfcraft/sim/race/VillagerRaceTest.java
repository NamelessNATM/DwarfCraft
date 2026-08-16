package com.dwarfcraft.sim.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** §9.1: a race is mod data keyed to a vanilla villager, in its own storage. */
class VillagerRaceTest {
	private static final UUID URIST = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private static final UUID LOKUM = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier ELF = Identifier.fromNamespaceAndPath("dwarfcraft", "elf");

	/** The done-criterion: race survives a save round-trip. */
	@Test
	void raceSurvivesASaveRoundTrip() {
		VillagerRaceData data = new VillagerRaceData();
		data.assign(URIST, DWARF);
		data.assign(LOKUM, ELF);

		VillagerRaceData loaded = roundTrip(data);

		assertEquals(2, loaded.size());
		assertEquals(Optional.of(DWARF), loaded.raceOf(URIST));
		assertEquals(Optional.of(ELF), loaded.raceOf(LOKUM));
	}

	/**
	 * And it survives it byte-identically, so a world nobody has played does not rewrite the file on
	 * every autosave — the same stability every keyed store here has (§S5.1).
	 */
	@Test
	void anUnchangedTableEncodesToIdenticalBytes() {
		VillagerRaceData first = new VillagerRaceData();
		first.assign(URIST, DWARF);
		first.assign(LOKUM, ELF);

		VillagerRaceData second = new VillagerRaceData();
		second.assign(LOKUM, ELF);
		second.assign(URIST, DWARF);

		assertEquals(encode(first), encode(second));
		assertEquals(encode(first), encode(roundTrip(first)));
	}

	/** A villager the bridge has never reached has no race, and that is an answer rather than a fault. */
	@Test
	void anUnassignedVillagerHasNoRace() {
		VillagerRaceData data = new VillagerRaceData();

		assertEquals(Optional.empty(), data.raceOf(URIST));
		assertFalse(data.isAssigned(URIST));
		assertEquals(0, roundTrip(data).size());
	}

	/** Assigning the race a villager already has is a no-op, not a second row. */
	@Test
	void reassigningTheSameRaceIsIdempotent() {
		VillagerRaceData data = new VillagerRaceData();

		assertTrue(data.assign(URIST, DWARF));
		assertFalse(data.assign(URIST, DWARF));
		assertEquals(1, data.size());
	}

	/** A villager whose people changed under a player is a bug upstream, and says so here. */
	@Test
	void aVillagerCannotBeReseatedIntoAnotherRace() {
		VillagerRaceData data = new VillagerRaceData();
		data.assign(URIST, DWARF);

		assertThrows(IllegalStateException.class, () -> data.assign(URIST, ELF));
		assertEquals(Optional.of(DWARF), data.raceOf(URIST));
	}

	@Test
	void forgettingDropsTheRowAndSaysWhetherThereWasOne() {
		VillagerRaceData data = new VillagerRaceData();
		data.assign(URIST, DWARF);

		assertTrue(data.forget(URIST));
		assertFalse(data.forget(URIST));
		assertEquals(Optional.empty(), roundTrip(data).raceOf(URIST));
	}

	/**
	 * Two rows for one villager are two answers to a question that has one; picking either would
	 * make a villager's people depend on map iteration order.
	 */
	@Test
	void aFileAssigningOneVillagerTwiceIsRefused() {
		Tag entry = VillagerRace.CODEC.encodeStart(NbtOps.INSTANCE, new VillagerRace(URIST, DWARF))
				.getOrThrow();
		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add("dataVersion", NbtOps.INSTANCE.createInt(VillagerRaceData.DATA_VERSION))
				.add("villagers", NbtOps.INSTANCE.createList(Stream.of(entry, entry)))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		assertTrue(VillagerRaceData.CODEC.parse(NbtOps.INSTANCE, file).error().isPresent(),
				"a file assigning one villager two races loaded");
	}

	/**
	 * The structural half of §9.1, asserted the way the other invariants are — as the absence of an
	 * escape hatch. The carrier is the vanilla villager: nothing in the mod extends {@code Villager}
	 * or registers an entity type beside it, because a subclass is not what village mechanics,
	 * structure spawns or curing a zombie villager produce, and a sibling entity type is the bill
	 * §9.1 exists to refuse — trading, profession levelling and job-site claiming all reimplemented.
	 */
	@Test
	void nothingSubclassesOrReplacesTheVillager() {
		for (Path source : sources()) {
			String body = read(source);

			assertFalse(body.contains("extends Villager"),
					source + " subclasses Villager; a race is data keyed to the vanilla entity (§9.1)");
			assertFalse(body.contains("EntityType.Builder") && body.contains("Villager"),
					source + " registers an entity type beside the villager (§9.1)");
		}
	}

	private static VillagerRaceData roundTrip(VillagerRaceData data) {
		return VillagerRaceData.CODEC.parse(NbtOps.INSTANCE, encode(data)).getOrThrow();
	}

	private static Tag encode(VillagerRaceData data) {
		return VillagerRaceData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
			return files.filter(path -> path.toString().endsWith(".java")).toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk the mod sources", failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
