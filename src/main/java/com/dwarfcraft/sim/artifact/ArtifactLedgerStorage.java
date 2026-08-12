package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link ArtifactLedgerData} to the save.
 *
 * <p>Hung off the overworld for the reason the content ledger is: there is one ledger for the
 * world, and whether a book is findable cannot depend on which dimension the asker is standing in
 * (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the ledger's unit tests should not pay for.
 */
public final class ArtifactLedgerStorage {
	// LEVEL is the closest vanilla category; ArtifactLedgerData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<ArtifactLedgerData> ARTIFACTS = new SavedDataType<>(
			DwarfCraft.id("artifacts"),
			ArtifactLedgerData::new,
			ArtifactLedgerData.CODEC,
			DataFixTypes.LEVEL);

	private ArtifactLedgerStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(ARTIFACTS);
	}

	/** The artifact records for {@code server}, empty on a world that has proxied nothing. */
	public static ArtifactLedgerData artifacts(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(ARTIFACTS);
	}

	/**
	 * The registry for {@code server}. Cheap: it wraps the already-loaded records, so callers may
	 * build one per use rather than holding it across ticks. Server thread only.
	 */
	public static ArtifactLedger ledger(MinecraftServer server) {
		return new ArtifactLedger(artifacts(server));
	}

	/**
	 * Reads the ledger into memory at startup, so the first ask of a session costs a map probe
	 * rather than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		DwarfCraft.LOGGER.info("Ledgers resident: {} artifacts", artifacts(server).size());
	}
}
