package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link CopyLedgerData} to the save.
 *
 * <p>Hung off the overworld for the reason the content ledger is: there is one log for the world,
 * and how many copies of a book exist cannot depend on which dimension the asker is standing in
 * (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the ledger's unit tests should not pay for.
 */
public final class CopyLedgerStorage {
	// LEVEL is the closest vanilla category; CopyLedgerData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<CopyLedgerData> COPIES = new SavedDataType<>(
			DwarfCraft.id("copies"),
			CopyLedgerData::new,
			CopyLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private CopyLedgerStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(COPIES);
	}

	/** The copy log for {@code server}, empty on a world where nobody has copied anything. */
	public static CopyLedgerData copies(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(COPIES);
	}

	/**
	 * The ledger for {@code server}. Cheap: it wraps the already-loaded events, so callers may build
	 * one per use rather than holding it across ticks. Server thread only.
	 */
	public static CopyLedger ledger(MinecraftServer server) {
		return new CopyLedger(ContentLedgerStorage.ledger(server), copies(server));
	}

	/**
	 * Reads the log into memory at startup, so the first count of a session costs a map probe rather
	 * than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		CopyLedgerData log = copies(server);
		DwarfCraft.LOGGER.info("Ledgers resident: {} copy events over {} works", log.size(),
				log.workCount());
	}
}
