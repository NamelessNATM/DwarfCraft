package com.dwarfcraft.sim.figure;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.region.RegionStorage;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link FigureLedgerData} to the save.
 *
 * <p>Deliberately hung off the overworld rather than off a per-level lookup: there is one ledger
 * for the world, always loaded, so that resolving a figure named by an item in a player's inventory
 * cannot depend on which dimension they happen to be standing in (§S6.2).
 *
 * <p>Separate from the data itself for the same reason as {@code RegionSeedStorage}: touching
 * {@link DataFixTypes} initialises the whole vanilla schema, which the ledger's unit tests should
 * not pay for.
 */
public final class FigureLedgerStorage {
	// LEVEL is the closest vanilla category; FigureLedgerData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<FigureLedgerData> FIGURES = new SavedDataType<>(
			DwarfCraft.id("figures"),
			FigureLedgerData::new,
			FigureLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private static final SavedDataType<TombstoneLedgerData> TOMBSTONES = new SavedDataType<>(
			DwarfCraft.id("tombstones"),
			TombstoneLedgerData::new,
			TombstoneLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private FigureLedgerStorage() {
	}

	/** Both ledgers, for the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(FIGURES, TOMBSTONES);
	}

	/** The full figure records for {@code server}, empty on a world that has minted nobody. */
	public static FigureLedgerData figures(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FIGURES);
	}

	/** The stub ledger for {@code server}. Its own file, and resident once touched. */
	public static TombstoneLedgerData tombstones(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TOMBSTONES);
	}

	/**
	 * The registry for {@code server}. Cheap: it wraps the already-loaded records, so callers may
	 * build one per use rather than holding it across ticks. Server thread only.
	 */
	public static FigureLedger ledger(MinecraftServer server, RegionStorage regions) {
		return new FigureLedger(figures(server), tombstones(server), regions);
	}

	/**
	 * Reads both ledgers into memory at startup so that the first resolve of a session costs a map
	 * probe rather than a disk read. §S6.2 calls these always-loaded; this is where that becomes
	 * true, rather than "loaded whenever someone happens to ask first".
	 */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: {} figures, {} tombstones",
				figures(server).size(), tombstones(server).size());
	}
}
