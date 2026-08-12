package com.dwarfcraft.sim.claim;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link ClaimLedgerData} to the save.
 *
 * <p>Hung off the overworld, like the other global ledgers: a belief held by a book in a player's
 * inventory must resolve wherever that player is standing (§S6.2).
 */
public final class ClaimLedgerStorage {
	// LEVEL is the closest vanilla category; ClaimLedgerData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<ClaimLedgerData> CLAIMS = new SavedDataType<>(
			DwarfCraft.id("claims"),
			ClaimLedgerData::new,
			ClaimLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private ClaimLedgerStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(CLAIMS);
	}

	/** The claim records for {@code server}, empty on a world where nobody has been told anything. */
	public static ClaimLedgerData claims(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(CLAIMS);
	}

	/**
	 * The ledger for {@code server}. Cheap: it wraps the already-loaded records, so callers may
	 * build one per use rather than holding it across ticks. Server thread only.
	 */
	public static ClaimLedger ledger(MinecraftServer server) {
		return new ClaimLedger(claims(server));
	}

	/** Read in at startup so the first belief lookup of a session costs a map probe (§S6.2). */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: {} claims", claims(server).size());
	}
}
