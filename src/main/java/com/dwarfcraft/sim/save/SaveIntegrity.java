package com.dwarfcraft.sim.save;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.mixin.SavedDataStorageAccessor;
import com.dwarfcraft.sim.actor.ActorRosterStorage;
import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.claim.ClaimLedgerStorage;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.RelationLedgerStorage;
import com.dwarfcraft.sim.history.FoundingOutcomeStorage;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.journal.JournalStorage;
import com.dwarfcraft.sim.knowledge.KnowledgePoolStorage;
import com.dwarfcraft.sim.birth.ConceptionQueueStorage;
import com.dwarfcraft.sim.birth.PregnancyQueueStorage;
import com.dwarfcraft.sim.marriage.MarriageQueueStorage;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.region.RegionStateStorage;
import com.dwarfcraft.sim.seed.RegionSeedStorage;
import com.dwarfcraft.sim.office.SeatBookStorage;
import com.dwarfcraft.sim.site.SiteStorage;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.territory.TerritoryStorage;
import com.dwarfcraft.sim.race.VillagerRaceStorage;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.CopyLedgerStorage;
import com.dwarfcraft.sim.work.ReadershipStorage;
import com.dwarfcraft.sim.work.SubjectPoolStorage;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Refuses to open a world whose simulation files are on disk but did not load.
 *
 * <p><b>Why this class has to exist.</b> Vanilla's {@code SavedDataStorage.readSavedData} catches
 * every exception, logs one line, and returns null; the caller then constructs a fresh empty
 * instance. For vanilla that is reasonable — a lost scoreboard is a lost scoreboard. For us it is
 * the worst outcome there is: a {@code figures.dat} that fails to parse means the world opens with
 * nobody in it, every reference in every record resolves to an absence, and the next autosave
 * writes the empty ledger over the real one. The save is destroyed by being played, and the only
 * evidence is one line that scrolled past during startup.
 *
 * <p>This runs before anything touches the data and reads each of the mod's files the way vanilla
 * is about to. A file that is absent is fine — that is a world that has not needed it yet. A file
 * that is present and does not parse stops the server, with the codec's own reason rather than
 * "error loading saved data", because the alternative is a player unknowingly overwriting a save
 * that a backup could still have rescued.
 *
 * <p>Loud rather than clever on purpose: nothing here repairs, prunes or partially loads. §S6.5's
 * migration path is a reader per version, which is a decision made in the format; a file no reader
 * understands is not a file to guess at.
 */
public final class SaveIntegrity {
	/** The key vanilla nests a saved-data value under, inside the file's root tag. */
	private static final String DATA_KEY = "data";

	private SaveIntegrity() {
	}

	/**
	 * Every saved-data type the mod persists. Assembled from the storage classes rather than listed
	 * here, so a store cannot be added without its type appearing — and a test fails if one ever is.
	 */
	public static List<SavedDataType<?>> types() {
		List<SavedDataType<?>> types = new ArrayList<>();
		types.addAll(FigureLedgerStorage.types());
		types.addAll(RelationLedgerStorage.types());
		types.addAll(MarriageQueueStorage.types());
		types.addAll(ConceptionQueueStorage.types());
		types.addAll(PregnancyQueueStorage.types());
		types.addAll(PopulationPoolStorage.types());
		types.addAll(SkeletonStorage.types());
		types.addAll(VillagerRaceStorage.types());
		types.addAll(RegionStateStorage.types());
		types.addAll(RegionSeedStorage.types());
		types.addAll(ContentLedgerStorage.types());
		types.addAll(CopyLedgerStorage.types());
		types.addAll(ReadershipStorage.types());
		types.addAll(KnowledgePoolStorage.types());
		types.addAll(SubjectPoolStorage.types());
		types.addAll(JournalStorage.types());
		types.addAll(ArtifactLedgerStorage.types());
		types.addAll(ClaimLedgerStorage.types());
		types.addAll(ActorRosterStorage.types());
		types.addAll(WorldHistoryStorage.types());
		types.addAll(FoundingOutcomeStorage.types());
		types.addAll(TerritoryStorage.types());
		types.addAll(SiteStorage.types());
		types.addAll(SeatBookStorage.types());
		types.addAll(WorldAgeStorage.types());
		return List.copyOf(types);
	}

	/**
	 * Checks every mod file in every loaded dimension. Registered first on server start, before any
	 * other listener can call {@code computeIfAbsent} and cache an empty instance over a file that
	 * failed — after that point the damage is indistinguishable from a world that never had one.
	 */
	public static void verify(MinecraftServer server) {
		DynamicOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		int checked = 0;

		for (ServerLevel level : server.getAllLevels()) {
			SavedDataStorage storage = level.getDataStorage();

			for (SavedDataType<?> type : types()) {
				Path file = ((SavedDataStorageAccessor) storage).dwarfcraft$dataFile(type.id());

				if (!Files.exists(file)) {
					// Never written in this dimension. Normal: the region stores are per level, and
					// the global ones only exist under the overworld.
					continue;
				}

				check(storage, type, file, ops);
				checked++;
			}
		}

		DwarfCraft.LOGGER.info("Save integrity: {} simulation files verified", checked);
	}

	/**
	 * Reads and parses one file the way vanilla is about to, and throws if it cannot.
	 *
	 * <p>The read is deliberately duplicated rather than shared with vanilla's: doing it here means
	 * the check does not depend on whether something else has already loaded — and so cached — the
	 * value, which would make the guarantee depend on listener registration order alone.
	 */
	private static void check(SavedDataStorage storage, SavedDataType<?> type, Path file,
			DynamicOps<Tag> ops) {
		CompoundTag root;

		try {
			root = storage.readTagFromDisk(file, type.dataFixType(),
					SharedConstants.getCurrentVersion().dataVersion().version());
		} catch (IOException | RuntimeException failure) {
			// Deliberately both: a truncated file surfaces as IOException, but malformed NBT comes
			// back as an unchecked ReportedNbtException from deep inside the reader, and a
			// datafixer that cannot upgrade the tag throws its own. Catching only the checked one
			// would let the two most likely kinds of corruption past this message and out as a raw
			// crash — which stops the server, but tells whoever hits it nothing about their save.
			throw new IllegalStateException(refusal(type, file)
					+ "it could not be read: " + failure
					+ ". Restore a backup rather than playing on.", failure);
		}

		Tag data = root.get(DATA_KEY);

		if (data == null) {
			throw new IllegalStateException(refusal(type, file)
					+ "it has no '" + DATA_KEY + "' section, so there is nothing in it to load.");
		}

		DataResult<?> parsed = type.codec().parse(ops, data);

		if (parsed.error().isPresent()) {
			// The codec's own message, which is the thing vanilla's catch throws away: an
			// unreadable dataVersion (§S6.5), a field a newer build writes, a hand-edited value the
			// format refuses. Whoever has to fix this needs to know which.
			throw new IllegalStateException(refusal(type, file)
					+ parsed.error().get().message()
					+ ". Restore a backup rather than playing on: the next save would overwrite it.");
		}
	}

	private static String refusal(SavedDataType<?> type, Path file) {
		return "DwarfCraft refuses to open this world: " + type.id() + " exists at " + file
				+ " but did not load, because ";
	}
}
