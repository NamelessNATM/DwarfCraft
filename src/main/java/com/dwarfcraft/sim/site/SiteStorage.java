package com.dwarfcraft.sim.site;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.List;

/**
 * Binds {@link SiteData} to the save.
 *
 * <p>Hung off the overworld beside world history and the territory record, and created implicitly:
 * an empty book is the correct reading of a world with no settlements — one founded with the
 * civilization dial at zero, or one founded before this store existed. A site is a world-tier object
 * whatever region it stands in, so there is one book and not one per level.
 */
public final class SiteStorage {
	// LEVEL is the closest vanilla category; SiteData.DATA_VERSION does the real migration work, and
	// vanilla fixers never touch a compound they do not know.
	private static final SavedDataType<SiteData> SITES = new SavedDataType<>(
			DwarfCraft.id("sites"),
			SiteData::new,
			SiteData.CODEC,
			DataFixTypes.LEVEL);

	private SiteStorage() {
	}

	/** For the load-time integrity check (§S6.5). */
	public static List<SavedDataType<?>> types() {
		return List.of(SITES);
	}

	/** The settlement book for {@code server}, empty on a world that has founded none. */
	public static SiteData sites(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(SITES);
	}
}
