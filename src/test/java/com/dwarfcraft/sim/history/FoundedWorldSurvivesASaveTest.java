package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionSurvey;
import com.dwarfcraft.sim.region.TestGround;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * T5.2: the civilization record, written by the shipped mint and read by the shipped reader.
 *
 * <p><b>Why this test exists rather than the comment that used to stand for it.</b> T2.4b added
 * {@code template} to {@link Civilization} as a required field and did not move
 * {@link WorldHistoryData#DATA_VERSION}, on the argument that no save could be missing it because
 * nothing minted a civilization — every history on disk held an empty list. That argument was
 * correct, and it was recorded as a paragraph at {@link Civilization#founded} asserting a fact about
 * another file's state. T2.5 and T3.1 expired it: both founding paths now write civilizations to
 * disk. A comment cannot notice that, so this asserts it instead — either the world a shipped
 * founding produces survives the shipped reader, or the version has to move.
 *
 * <p>Both halves of the no-migration claim are here: what this build writes reads back, and what
 * earlier builds wrote — a history with no civilization list at all — still parses.
 *
 * <p>Drives {@link CivFounding#place}, the serverless seam, for the reason {@code CivFoundingTest}
 * gives: the records are what is being persisted, and a commit would need a server to reach a store
 * this test does not read.
 */
class FoundedWorldSurvivesASaveTest {
	private static final long SEED = 0x3C1F_0002L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	/**
	 * A world founded by the shipped mint, saved and reopened: every civilization, reign and office
	 * comes back the same, and the ruler of each is still resolvable by the query a reopened world
	 * asks.
	 */
	@Test
	void aFoundedWorldComesBackTheSameWorld() {
		WorldHistory founded = found();

		assertEquals(CivilizationCount.CAP, founded.civilizations().size(),
				"the founding this test saves seated nothing");

		WorldHistoryData data = new WorldHistoryData();
		data.update(founded);

		WorldHistory loaded = roundTrip(data).history();

		assertEquals(founded, loaded, "a founded world did not survive the shipped reader");

		for (Civilization civ : founded.civilizations()) {
			Civilization back = loaded.civilization(civ.id()).orElseThrow(
					() -> new AssertionError(civ.id().display() + " was not read back"));

			assertEquals(civ, back);

			// The two fields a founding fills that no earlier save could have carried: the template
			// reference T2.4b added and the composed name. The seat was a third of them until F1.1
			// moved it onto the link — where it survives a save is SiteData, and
			// TheSeatIsALinkFlagTest is what asserts it does.
			assertTrue(TEMPLATES.get(back.template()).isPresent(),
					back.template() + " did not survive as a template this pack ships");
			assertFalse(back.name().parts().isEmpty(), "a civilization came back nameless");

			assertEquals(founded.rulerOf(civ.id(), CivFounding.FOUNDING_YEAR).map(Reign::ruler),
					loaded.rulerOf(civ.id(), CivFounding.FOUNDING_YEAR).map(Reign::ruler),
					"the ruler of " + civ.id().display() + " did not survive the save");
			assertEquals(founded.officesOf(civ.id(), CivFounding.FOUNDING_YEAR),
					loaded.officesOf(civ.id(), CivFounding.FOUNDING_YEAR));
		}
	}

	/** What is written is the current version, and nothing about a founded world needs another. */
	@Test
	void theVersionStampedIsTheOneThisBuildWrites() {
		WorldHistoryData data = new WorldHistoryData();
		data.update(found());

		CompoundTag written = (CompoundTag) WorldHistoryData.CODEC
				.encodeStart(NbtOps.INSTANCE, data).getOrThrow();

		assertEquals(WorldHistoryData.DATA_VERSION,
				written.getIntOr(SaveFormat.VERSION_KEY, -1),
				"a founded world was stamped with a version this build does not write");
	}

	/**
	 * The other half of T2.4b's argument, asserted rather than reasoned about: a save from before
	 * anything minted a civilization carries no civilization list, and still opens.
	 */
	@Test
	void aSaveFromBeforeTheMintStillOpens() {
		CompoundTag old = new CompoundTag();
		old.putInt(SaveFormat.VERSION_KEY, WorldHistoryData.DATA_VERSION);

		WorldHistoryData loaded = WorldHistoryData.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();

		assertEquals(WorldHistory.EMPTY, loaded.history(),
				"a history with no civilization list did not read as a world with no civilizations");
	}

	// ---- fixtures ----

	/** One founding of the shipped default, as world history rather than as a roster. */
	private static WorldHistory found() {
		CivFounding.Roster roster;

		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			roster = CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), RegionSurvey.UNSURVEYED, TestGround.EVERYWHERE, stream).placement();
		}

		WorldHistory history = WorldHistory.EMPTY;

		// The same three records commit writes into the chronicle, in the same order.
		for (CivFounder.Founding founding : roster.founded()) {
			history = history.with(founding.civilization())
					.with(founding.reign())
					.with(founding.office());
		}

		return history;
	}

	private static WorldHistoryData roundTrip(WorldHistoryData data) {
		Tag encoded = WorldHistoryData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		return WorldHistoryData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
	}

	/** A square civilized world of the given radius in regions, every region inside it civilized. */
	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}
}
