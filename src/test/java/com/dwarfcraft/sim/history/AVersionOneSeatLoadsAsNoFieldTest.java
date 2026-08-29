package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.save.SaveFormat;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * F1.1's migration: a world saved while a civilization carried a scalar {@code seat} region loads,
 * and the field goes (§S6.5, D14).
 *
 * <p><b>Nothing is lost by dropping it, and that is a fact about what else those saves contain
 * rather than an assurance.</b> Every build that ever wrote a civilization to disk also founded
 * through the link book: it secured a site, stamped {@link com.dwarfcraft.sim.site.SiteLinkFlag#CAPITAL}
 * on the civ-to-site link, and committed both to the settlement save. So the seat was on disk twice,
 * in a region field and in a bit, and version 2 keeps the copy a capital move can actually change.
 * The region a civilization was <em>founded</em> in is still answerable from the site record it
 * points at.
 *
 * <p>A world older still — from before anything minted a civilization at all — holds an empty
 * civilization list and reads as the empty history it is under either reader. That case is
 * {@code FoundedWorldSurvivesASaveTest.aSaveFromBeforeTheMintStillOpens}.
 */
class AVersionOneSeatLoadsAsNoFieldTest {
	private static final long SEED = 0x3C1F_0011L;

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Name NAME = new Name(TestRaces.DWARF, NameTypes.CIVILIZATION,
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	/** The region the dropped field held. On disk in the file below and in no field afterwards. */
	private static final RegionPos SEAT = new RegionPos(3, -7);

	@Test
	void aVersionOneWorldLoadsAndItsCivilizationsKeepEverythingElse() {
		WorldHistory loaded = WorldHistoryData.CODEC.parse(NbtOps.INSTANCE, versionOne())
				.getOrThrow()
				.history();

		Civilization back = loaded.civilization(MOUNTAINHOME).orElseThrow(
				() -> new AssertionError("a version 1 civilization did not survive the reader"));

		assertEquals(TestRaces.MOUNTAIN, back.template());
		assertEquals(TestRaces.DWARF, back.race());
		assertEquals(NAME, back.name());
		assertEquals(12, back.span().from());
		assertTrue(back.stoodIn(40), "the span did not survive the layout change");
	}

	/** Playing the world upgrades it: the next save is the current version, and the seat is gone. */
	@Test
	void theNextSaveIsWrittenAtTheCurrentVersionWithoutTheSeat() {
		WorldHistoryData loaded = WorldHistoryData.CODEC.parse(NbtOps.INSTANCE, versionOne())
				.getOrThrow();

		String rewritten = WorldHistoryData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow()
				.toString();

		assertTrue(rewritten.contains(SaveFormat.VERSION_KEY + ":" + WorldHistoryData.DATA_VERSION),
				"the upgraded save was not stamped with the current version: " + rewritten);
		assertFalse(rewritten.contains("seat"),
				"the upgraded save still writes the scalar seat: " + rewritten);
	}

	/**
	 * The version 1 reader is a reader. Encoding through it is refused rather than quietly producing
	 * a seat nobody chose — exactly one layout writes (§S6.5), and it is the current one.
	 */
	@Test
	void theFrozenReaderCannotBeMadeToWrite() {
		Civilization civ = Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF,
				NAME, 12);

		assertThrows(UnsupportedOperationException.class,
				() -> Civilization.V1_CODEC.encodeStart(NbtOps.INSTANCE, civ).getOrThrow(),
				"the version 1 layout produced bytes, so two codecs can write a civilization");
	}

	/**
	 * Every reader is kept, because §S6.5 reads every format ever written.
	 *
	 * <p>Version 3 is F2.9's: the history gained a list of figure-entity links when the founder
	 * cohort arrived, and version 2 reads back with an empty one — which is the true statement about
	 * a world founded before civilizations had members.
	 */
	@Test
	void everyVersionIsStillReadable() {
		assertEquals(List.of(1, 2, 3), WorldHistoryData.FORMAT.readableVersions());
	}

	/** A version 1 file: one civilization, with the {@code seat} field version 2 does not write. */
	private static Tag versionOne() {
		Tag civilization = NbtOps.INSTANCE.mapBuilder()
				.add("id", SimIdCodecs.CIV.encodeStart(NbtOps.INSTANCE, MOUNTAINHOME).getOrThrow())
				.add("template", Identifier.CODEC.encodeStart(NbtOps.INSTANCE, TestRaces.MOUNTAIN)
						.getOrThrow())
				.add("race", Identifier.CODEC.encodeStart(NbtOps.INSTANCE, TestRaces.DWARF)
						.getOrThrow())
				.add("name", Name.CODEC.encodeStart(NbtOps.INSTANCE, NAME).getOrThrow())
				.add("seat", RegionPos.CODEC.encodeStart(NbtOps.INSTANCE, SEAT).getOrThrow())
				.add("from", NbtOps.INSTANCE.createInt(12))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		Tag history = NbtOps.INSTANCE.mapBuilder()
				.add("civilizations", NbtOps.INSTANCE.createList(List.of(civilization).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		return NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(1))
				.add("history", history)
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();
	}
}
