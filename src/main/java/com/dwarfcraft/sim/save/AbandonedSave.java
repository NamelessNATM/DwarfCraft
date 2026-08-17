package com.dwarfcraft.sim.save;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.FoundingInProgress;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

/**
 * Withholds the simulation's share of a save when the world being saved was abandoned (§S3.2.4,
 * T2.6j).
 *
 * <h2>What this is for</h2>
 *
 * <p>An abandoned founding ends with the client stopping the server and deleting the level. The
 * stop goes through {@code MinecraftServer.stopServer}, which saves the level on its way down
 * whatever happened during its start — and what it saves is, almost entirely, ours: T2.6f measured
 * 87 MB of {@code data/dwarfcraft} written after twelve seconds of a medium founding, then a
 * directory deleted a second later. The whole of that minute is ledgers being encoded, gzipped and
 * written for a world that will not exist when the write finishes. Marking the storages clean
 * leaves vanilla's save with nothing of ours to write, and the minute goes with it.
 *
 * <p>It also closes the limit T2.6e recorded and could not reach. That test pins "an abandoned
 * founding adds nothing of DwarfCraft's" over the writes the mod makes directly, and had to exempt
 * vanilla's own shutdown save because the mod did not control it. It does now: a husk left behind by
 * a failed delete holds no simulation data at all rather than merely no generated datapack.
 *
 * <h2>Why this asks the verdict and nothing else</h2>
 *
 * <p>The failure mode is T2.6g's shape. Marking storages clean on a founding that was <em>not</em>
 * abandoned discards a founded world's history, silently, at the moment it would otherwise have
 * been written down — worse than the cost either task exists to avoid. So the gate is
 * {@link FoundingInProgress#abandoned()}, the verdict raised where the abort is caught, and never an
 * inference from "nothing is founding", which is also what a world that founded perfectly well looks
 * like by the time a save runs.
 *
 * <p>The verdict belongs to one server start and is dropped at the top of the next
 * ({@code WorldFounding.foundOnce}), so the only window in which this does anything is between the
 * abort and the shutdown of the server that raised it.
 *
 * <h2>Why {@code get} and not the cache</h2>
 *
 * <p>{@link SavedDataStorage#get} returns the resident instance or reads the file if there is one,
 * and — unlike {@code computeIfAbsent} — never constructs an empty instance for a type this world
 * has never had. So this cannot bring a store into existence in order to mark it clean, which on
 * this path would mean writing a file the abandonment is meant to prevent.
 */
public final class AbandonedSave {
	private AbandonedSave() {
	}

	/**
	 * Registered on {@code BEFORE_SAVE}, which fires at the head of every {@code saveAllChunks} —
	 * including the one {@code stopServer} runs on the way down, which is the only save an abandoned
	 * world ever reaches. Marking clean here also covers the {@code saveAndJoin} each
	 * {@link SavedDataStorage} performs when its level closes: nothing of ours re-dirties in between.
	 *
	 * <p>A no-op on every save of every world nobody abandoned, which is all of them but one.
	 */
	public static void withholdOnAbandon(MinecraftServer server, boolean flush, boolean force) {
		// The same question the per-level call asks, asked once here so that an ordinary save — every
		// save of every world but one — neither walks the dimensions nor writes a log line.
		if (!FoundingInProgress.abandoned()) {
			return;
		}

		int withheld = 0;

		for (ServerLevel level : server.getAllLevels()) {
			withheld += withholdOnAbandon(level.getDataStorage());
		}

		DwarfCraft.LOGGER.warn("This world's founding was abandoned, so its save writes nothing of "
				+ "DwarfCraft's: {} simulation stores marked clean for a level directory the client "
				+ "is deleting (§S3.2.4)", withheld);
	}

	/**
	 * One level's share: marks every one of the mod's stores in {@code storage} clean if the founding
	 * was abandoned, and answers how many were dirty. Zero, and nothing touched, if it was not.
	 *
	 * <p>The set is {@link SaveIntegrity#types()} rather than a list of its own, for the reason that
	 * list exists: it is assembled from the storage classes, so a store cannot be added without
	 * appearing here too — and a store that appeared here late would be the one file an abandoned
	 * world still wrote.
	 */
	public static int withholdOnAbandon(SavedDataStorage storage) {
		if (!FoundingInProgress.abandoned()) {
			return 0;
		}

		int withheld = 0;

		for (SavedDataType<?> type : SaveIntegrity.types()) {
			SavedData data = storage.get(type);

			if (data == null || !data.isDirty()) {
				continue;
			}

			data.setDirty(false);
			withheld++;
		}

		return withheld;
	}
}
