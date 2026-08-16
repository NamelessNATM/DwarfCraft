package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link MarriageQueueData} to the save.
 *
 * <p>Hung off the overworld rather than off a per-level lookup, for the reason the link store is:
 * a match crosses sites by design (§3.2), so which of the two regions is loaded — or which dimension
 * the asker is standing in — cannot decide whether the marriage happens (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the queue's unit tests should not pay for.
 */
public final class MarriageQueueStorage {
	// LEVEL is the closest vanilla category; MarriageQueueData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<MarriageQueueData> BETROTHALS = new SavedDataType<>(
			DwarfCraft.id("betrothals"),
			MarriageQueueData::new,
			MarriageQueueData.CODEC,
			DataFixTypes.LEVEL);

	private MarriageQueueStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(BETROTHALS);
	}

	/** The queue records for {@code server}, empty on a world where nobody has been matched. */
	public static MarriageQueueData pending(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(BETROTHALS);
	}

	/**
	 * The queue for {@code server}. Cheap: it wraps the already-loaded records, so callers may build
	 * one per use rather than holding it across ticks. Server thread only.
	 */
	public static MarriageQueue queue(MinecraftServer server) {
		return new MarriageQueue(pending(server));
	}

	/**
	 * Reads the store into memory at startup, so the first ask of a session costs a map probe rather
	 * than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: {} pending marriages", pending(server).size());
	}
}
