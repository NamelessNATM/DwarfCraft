package com.dwarfcraft.sim.language.gen;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Mints a world's generated languages the first time it starts, before any history runs (§S11.2).
 *
 * <p>The write happens into {@code <world>/datapacks/}, which is a folder the game already knows
 * how to load, so nothing here teaches the server about generated content. The one wrinkle is
 * timing: the pack repository scanned that folder before we wrote to it, so a world that just
 * minted asks for one datapack reload. Later starts find the pack already there and do nothing.
 */
public final class WorldLanguages {
	private WorldLanguages() {
	}

	/** Registered on server start. Server thread only. */
	public static void mintOnce(MinecraftServer server) {
		Path packRoot = server.getWorldPath(LevelResource.DATAPACK_DIR)
				.resolve(LanguageMint.PACK_DIRECTORY);

		List<Identifier> minted = LanguageMint.mint(packRoot,
				server.overworld().getSeed(),
				DwarfCraft.languageGeneratorLoader().generators(),
				DwarfCraft.lexiconLoader().lexicon().concepts());

		if (minted.isEmpty()) {
			return;
		}

		DwarfCraft.LOGGER.info("Minted {} generated languages into {}", minted.size(), packRoot);
		load(server);
	}

	/**
	 * Brings the freshly written pack into the running server. Deliberately not waited on: the
	 * reload finishes on the server thread, so blocking here would deadlock the thread that has to
	 * run it. Nothing reads a language before the world ticks.
	 */
	private static void load(MinecraftServer server) {
		PackRepository packs = server.getPackRepository();
		packs.reload();

		String packId = packs.getAvailableIds().stream()
				.filter(id -> id.equals(LanguageMint.PACK_DIRECTORY)
						|| id.endsWith("/" + LanguageMint.PACK_DIRECTORY))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("the generated pack was written but the "
						+ "repository does not see it; generated languages would silently not load"));

		List<String> selected = new ArrayList<>(packs.getSelectedIds());

		if (!selected.contains(packId)) {
			selected.add(packId);
		}

		server.reloadResources(selected).whenComplete((ignored, failure) -> {
			if (failure != null) {
				DwarfCraft.LOGGER.error("Reload after minting generated languages failed", failure);
			} else {
				DwarfCraft.LOGGER.info("Generated language pack {} loaded", packId);
			}
		});
	}
}
