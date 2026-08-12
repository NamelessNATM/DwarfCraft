package com.dwarfcraft.sim.language;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * Loads real datapacks through the real {@link LanguageLoader} for tests, the same way
 * {@code ShippedLexicon} does for concepts. Public so the renderer tests, which live in another
 * package, can reach the shipped ciphers without a second parsing path (§S11.1).
 */
public final class ShippedLanguages {
	private ShippedLanguages() {
	}

	/** The shipped languages only. */
	public static Languages load() {
		try (CloseableResourceManager resources = TestPacks.shipped()) {
			return loadFrom(resources);
		}
	}

	/** The languages visible in {@code resources}, loaded through the server's loader. */
	public static Languages loadFrom(ResourceManager resources) {
		return new LanguageLoader().reloadFrom(resources);
	}

	/** The languages across {@code roots}, later roots overriding earlier ones. */
	public static Languages load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return loadFrom(resources);
		}
	}
}
