package com.dwarfcraft.sim.work;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link ContentLedgerData} to the save.
 *
 * <p>Hung off the overworld rather than off a per-level lookup, for the same reason the figure
 * ledger is: there is one ledger for the world, so resolving the book in a player's inventory
 * cannot depend on which dimension they are standing in (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the ledger's unit tests should not pay for.
 */
public final class ContentLedgerStorage {
	// LEVEL is the closest vanilla category; ContentLedgerData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	//
	// Deliberately not the retired "works" id: that file's v1 header belongs to a layout this build
	// no longer writes, and reusing the id would put a second, contradictory v1 in the version table
	// the format class exists to keep honest.
	private static final SavedDataType<ContentLedgerData> CONTENT = new SavedDataType<>(
			DwarfCraft.id("content"),
			ContentLedgerData::new,
			ContentLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private ContentLedgerStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(CONTENT);
	}

	/** The content records for {@code server}, empty on a world that has written nothing down. */
	public static ContentLedgerData content(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(CONTENT);
	}

	/**
	 * The registry for {@code server}. Cheap: it wraps the already-loaded records, so callers may
	 * build one per use rather than holding it across ticks. Server thread only.
	 */
	public static ContentLedger ledger(MinecraftServer server) {
		return new ContentLedger(content(server));
	}

	/**
	 * Reads the ledger into memory at startup, so the first resolve of a session costs a map probe
	 * rather than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: {} works", content(server).size());
	}
}
