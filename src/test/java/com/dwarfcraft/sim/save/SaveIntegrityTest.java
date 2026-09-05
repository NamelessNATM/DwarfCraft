package com.dwarfcraft.sim.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.history.WorldHistoryData;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.race.VillagerRaceData;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.seed.RegionSeedData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ReadershipData;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What has to be true for the mod's files to be safe to have on disk at all.
 *
 * <p>Vanilla's saved-data loader answers "this file is corrupt" and "this world has never had one"
 * with the same value: null, and then a fresh empty instance. For a scoreboard that is fine. For the
 * figure ledger it means a world opens with nobody in it and the next autosave makes that
 * permanent, so {@link SaveIntegrity} refuses instead — and these are the two halves of that being
 * trustworthy: every format actually rejects what it cannot read, and every file the mod writes is
 * actually checked.
 */
class SaveIntegrityTest {
	private static final Path MAIN = Path.of("src/main/java");

	/** Everywhere the mod declares a file in the world save. */
	private static final Pattern DECLARATION = Pattern.compile(
			"new SavedDataType<>\\(\\s*\\n\\s*DwarfCraft\\.id\\(\"([\\w_]+)\"\\)");

	/**
	 * The refusal only works if the format says no. A save written by a future build carries a
	 * {@code dataVersion} this one has no reader for (§S6.5), and every format must fail on it
	 * rather than parse it into something empty-looking — that is the case that would otherwise turn
	 * "played on an older build once" into "lost the world's history".
	 */
	@Test
	void everyFormatRefusesAFileFromANewerBuild() {
		assertRefusesFutureVersion(FigureLedgerData.CODEC, FigureLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(TombstoneLedgerData.CODEC, TombstoneLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(PopulationPoolData.CODEC, PopulationPoolData.DATA_VERSION);
		assertRefusesFutureVersion(RegionSeedData.CODEC, RegionSeedData.DATA_VERSION);
		assertRefusesFutureVersion(RegionStateData.CODEC, RegionStateData.DATA_VERSION);
		assertRefusesFutureVersion(ContentLedgerData.CODEC, ContentLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(CopyLedgerData.CODEC, CopyLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(ClaimLedgerData.CODEC, ClaimLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(ActorRosterData.CODEC, ActorRosterData.DATA_VERSION);
		assertRefusesFutureVersion(WorldHistoryData.CODEC, WorldHistoryData.DATA_VERSION);
		assertRefusesFutureVersion(ArtifactLedgerData.CODEC, ArtifactLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(ReadershipData.CODEC, ReadershipData.DATA_VERSION);
		assertRefusesFutureVersion(KnowledgePoolData.CODEC, KnowledgePoolData.DATA_VERSION);
		assertRefusesFutureVersion(JournalData.CODEC, JournalData.DATA_VERSION);
		assertRefusesFutureVersion(RelationLedgerData.CODEC, RelationLedgerData.DATA_VERSION);
		assertRefusesFutureVersion(MarriageQueueData.CODEC, MarriageQueueData.DATA_VERSION);
		assertRefusesFutureVersion(ConceptionQueueData.CODEC, ConceptionQueueData.DATA_VERSION);
		assertRefusesFutureVersion(VillagerRaceData.CODEC, VillagerRaceData.DATA_VERSION);
	}

	/** And a file with no version at all is a file from before the format existed, or a broken one. */
	@Test
	void everyFormatRefusesAFileWithNoVersion() {
		for (Codec<?> codec : List.of(FigureLedgerData.CODEC, TombstoneLedgerData.CODEC,
				PopulationPoolData.CODEC, RegionSeedData.CODEC, RegionStateData.CODEC,
				ContentLedgerData.CODEC, CopyLedgerData.CODEC, ClaimLedgerData.CODEC,
				ActorRosterData.CODEC,
				WorldHistoryData.CODEC, ArtifactLedgerData.CODEC,
				ReadershipData.CODEC, KnowledgePoolData.CODEC, JournalData.CODEC,
				RelationLedgerData.CODEC, MarriageQueueData.CODEC, ConceptionQueueData.CODEC,
				VillagerRaceData.CODEC)) {
			assertTrue(codec.parse(NbtOps.INSTANCE, new CompoundTag()).error().isPresent(),
					"a format accepted a file with no " + SaveFormat.VERSION_KEY);
		}
	}

	/**
	 * Nothing the mod writes into a world may go unchecked. The check is assembled from the storage
	 * classes rather than from a list, so this compares what is declared against what is consulted:
	 * add a store and forget to expose it, and the file it writes would be one vanilla could quietly
	 * replace with an empty one.
	 */
	@Test
	void everySavedFileTheModDeclaresIsChecked() {
		Set<String> declaredIn = new TreeSet<>();
		List<String> ids = new ArrayList<>();

		for (Path source : sources()) {
			Matcher declarations = DECLARATION.matcher(read(source));

			while (declarations.find()) {
				declaredIn.add(source.getFileName().toString());
				ids.add(declarations.group(1));
			}
		}

		assertEquals(Set.of("FigureLedgerStorage.java", "PopulationPoolStorage.java",
				"RegionSeedStorage.java", "RegionStateStorage.java", "SkeletonStorage.java",
				"ContentLedgerStorage.java", "CopyLedgerStorage.java", "ClaimLedgerStorage.java",
				"ActorRosterStorage.java",
				"WorldHistoryStorage.java", "WorldAgeStorage.java", "FoundingOutcomeStorage.java",
				"ArtifactLedgerStorage.java",
				"ReadershipStorage.java", "KnowledgePoolStorage.java", "SubjectPoolStorage.java",
				"JournalStorage.java",
				"RelationLedgerStorage.java", "MarriageQueueStorage.java",
				"ConceptionQueueStorage.java", "PregnancyQueueStorage.java",
				"VillagerRaceStorage.java", "TerritoryStorage.java", "SiteStorage.java",
				"SeatBookStorage.java"),
				declaredIn, "a saved-data file is declared somewhere the integrity check does not "
						+ "look; see SaveIntegrity.types()");

		String integrity = read(MAIN.resolve("com/dwarfcraft/sim/save/SaveIntegrity.java"));

		for (String storage : declaredIn) {
			String className = storage.substring(0, storage.length() - ".java".length());

			assertTrue(integrity.contains(className + ".types()"),
					className + " declares a saved-data file that SaveIntegrity never checks");
		}

		// Two stores sharing an id would share a file, and the second to save would win silently.
		assertEquals(ids.size(), Set.copyOf(ids).size(),
				"two saved-data types share an id, and so share a file: " + ids);
	}

	private static void assertRefusesFutureVersion(Codec<?> codec, int currentVersion) {
		CompoundTag fromTheFuture = new CompoundTag();
		fromTheFuture.putInt(SaveFormat.VERSION_KEY, currentVersion + 1);

		DataResult<?> parsed = codec.parse(NbtOps.INSTANCE, fromTheFuture);

		assertTrue(parsed.error().isPresent(),
				"a format read a file written by a newer build as version " + (currentVersion + 1));
		assertTrue(parsed.error().orElseThrow().message().contains(SaveFormat.VERSION_KEY),
				"the refusal does not say which version it could not read, which is the one thing "
						+ "whoever hits it needs to know");
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.walk(MAIN)) {
			return files.filter(path -> path.toString().endsWith(".java")).toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + MAIN.toAbsolutePath(), failure);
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
