package com.dwarfcraft.sim.knowledge;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link KnowledgePoolData} to the save.
 *
 * <p>Hung off the overworld for the reason the ledgers are: what someone knows cannot depend on
 * which dimension they are standing in, and a reader who learned something in the Nether has
 * learned it (§S6.2).
 *
 * <p>Separate from the data itself because touching {@link DataFixTypes} initialises the whole
 * vanilla schema, which the pool's unit tests should not pay for.
 */
public final class KnowledgePoolStorage {
	// LEVEL is the closest vanilla category; KnowledgePoolData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know. The file is knowledge_pools
	// rather than knowledge because that id is the datapack listener's, and a save file sharing a
	// name with a reload listener is two different things one grep answers for.
	private static final SavedDataType<KnowledgePoolData> KNOWLEDGE = new SavedDataType<>(
			DwarfCraft.id("knowledge_pools"),
			KnowledgePoolData::new,
			KnowledgePoolData.CODEC,
			DataFixTypes.LEVEL);

	private KnowledgePoolStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(KNOWLEDGE);
	}

	/** Who knows what on {@code server}, empty on a world where nobody has read anything. */
	public static KnowledgePoolData pools(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(KNOWLEDGE);
	}

	/**
	 * Reads the pools into memory at startup, so the first question anyone is asked costs a map
	 * probe rather than a disk read (§S6.2).
	 */
	public static void makeResident(MinecraftServer server) {
		KnowledgePoolData pools = pools(server);
		DwarfCraft.LOGGER.info("Ledgers resident: knowledge pools for {} readers", pools.size());
	}
}
