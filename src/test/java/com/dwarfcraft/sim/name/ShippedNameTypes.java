package com.dwarfcraft.sim.name;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped grammar table, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path.
 */
public final class ShippedNameTypes {
	private ShippedNameTypes() {
	}

	/** The shipped name types only. */
	public static NameGrammar load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The name types across {@code roots}, later roots overriding earlier ones. */
	public static NameGrammar load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new NameGrammarLoader().reloadFrom(resources);
		}
	}
}
