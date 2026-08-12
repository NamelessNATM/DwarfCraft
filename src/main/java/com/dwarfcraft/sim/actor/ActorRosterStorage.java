package com.dwarfcraft.sim.actor;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link ActorRosterData} to the save.
 *
 * <p>Hung off the overworld, like the other global stores: an actor's standing is read wherever the
 * pass that needs it is running, and global history does not wait on a region (§A1).
 */
public final class ActorRosterStorage {
	// LEVEL is the closest vanilla category; ActorRosterData.DATA_VERSION does the real migration
	// work, and vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<ActorRosterData> ACTORS = new SavedDataType<>(
			DwarfCraft.id("actors"),
			ActorRosterData::new,
			ActorRosterData.CODEC,
			DataFixTypes.LEVEL);

	private ActorRosterStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(ACTORS);
	}

	/** The roster for {@code server}, empty on a world whose history has promoted nobody. */
	public static ActorRosterData actors(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(ACTORS);
	}
}
