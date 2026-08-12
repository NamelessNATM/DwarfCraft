package com.dwarfcraft.sim.lexicon;

import com.dwarfcraft.sim.harness.TestPacks;

import java.nio.file.Path;
import java.util.List;

import net.minecraft.server.packs.resources.CloseableResourceManager;

/**
 * Loads real datapacks through the real {@link LexiconLoader} for tests. Nothing here re-implements
 * parsing: a test that asserts against the shipped lexicon asserts against what the game loads.
 *
 * <p>Public because {@link LexiconLoader#reloadFrom} is package-private on purpose, and tests in
 * other packages — the renderers, which need a lexicon and a language together — still need the
 * shipped table.
 */
public final class ShippedLexicon {
	/** The mod's own resource root, relative to the Gradle test working directory. */
	public static final Path ROOT = TestPacks.SHIPPED;

	private ShippedLexicon() {
	}

	/** The shipped concepts only. */
	public static Lexicon load() {
		try (CloseableResourceManager resources = manager(List.of(ROOT))) {
			return new LexiconLoader().reloadFrom(resources);
		}
	}

	/** A resource manager over {@code roots}, later roots overriding earlier ones. */
	public static CloseableResourceManager manager(List<Path> roots) {
		return TestPacks.manager(roots);
	}
}
