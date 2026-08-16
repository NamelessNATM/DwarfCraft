package com.dwarfcraft.sim.figure;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link RelationLedgerData} to the save.
 *
 * <p>Hung off the overworld rather than off a per-level lookup, for the reason the figure ledger is:
 * there is one link store for the world, and a marriage crosses sites by design (§3.2), so who
 * someone is married to cannot depend on which dimension the asker is standing in (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the ledger's unit tests should not pay for.
 */
public final class RelationLedgerStorage {
	// LEVEL is the closest vanilla category; RelationLedgerData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<RelationLedgerData> RELATIONS = new SavedDataType<>(
			DwarfCraft.id("relations"),
			RelationLedgerData::new,
			RelationLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private RelationLedgerStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(RELATIONS);
	}

	/** The link records for {@code server}, empty on a world where nobody is anything to anybody. */
	public static RelationLedgerData relations(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(RELATIONS);
	}

	/**
	 * The ledger for {@code server}. Cheap: it wraps the already-loaded records, so callers may build
	 * one per use rather than holding it across ticks. Server thread only.
	 */
	public static RelationLedger ledger(MinecraftServer server) {
		return new RelationLedger(relations(server));
	}

	/**
	 * Reads the store into memory at startup, so the first ask of a session costs a map probe rather
	 * than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		RelationLedgerData data = relations(server);
		DwarfCraft.LOGGER.info("Ledgers resident: {} relationships over {} figures", data.size(),
				data.linkedFigureCount());
	}
}
