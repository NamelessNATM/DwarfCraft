package com.dwarfcraft.sim.language.gen;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.FoundingInProgress;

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
 *
 * <p><b>Behind the founding's verdict</b> (§S3.2.4, T2.6e). This runs from {@code SERVER_STARTED}
 * after {@code WorldFounding}, so it also runs after a founding the player abandoned — and an
 * abandoned world is one the creating client is deleting, not one that is starting. Minting into it
 * is worse than pointless: {@link #load} opens the pack repository on files inside a level directory
 * whose removal is already in flight, and a delete that fails leaves the husk directory §S3.2.4 says
 * must not exist. So {@link #mintInto} asks first.
 */
public final class WorldLanguages {
	private WorldLanguages() {
	}

	/** Registered on server start. Server thread only. */
	public static void mintOnce(MinecraftServer server) {
		Path packRoot = server.getWorldPath(LevelResource.DATAPACK_DIR)
				.resolve(LanguageMint.PACK_DIRECTORY);

		List<Identifier> minted = mintInto(packRoot,
				server.overworld().getSeed(),
				DwarfCraft.languageGeneratorLoader().generators(),
				DwarfCraft.lexiconLoader().lexicon().concepts());

		if (minted.isEmpty()) {
			return;
		}

		load(server);
	}

	/**
	 * Mints into {@code packRoot} unless the founding was abandoned, and says what it minted.
	 *
	 * <p>The refusal is here rather than in {@link #mintOnce} so that what an abandoned founding does
	 * to the disk can be asserted against a real directory, which is what makes T2.6c's claim — that
	 * a discarded world needs no undo because nothing was written for it — a test rather than a
	 * sentence. The only caller in the mod is {@code mintOnce}; the parameters are what a server would
	 * have supplied.
	 */
	public static List<Identifier> mintInto(Path packRoot, long worldSeed,
			LanguageGenerators generators, List<Identifier> concepts) {
		if (FoundingInProgress.abandoned()) {
			DwarfCraft.LOGGER.info("The founding was abandoned, so no generated languages are minted "
					+ "into {}: that level directory is being deleted, not started (§S3.2.4)", packRoot);
			return List.of();
		}

		List<Identifier> minted = LanguageMint.mint(packRoot, worldSeed, generators, concepts);

		if (!minted.isEmpty()) {
			DwarfCraft.LOGGER.info("Minted {} generated languages into {}", minted.size(), packRoot);
		}

		return minted;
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
