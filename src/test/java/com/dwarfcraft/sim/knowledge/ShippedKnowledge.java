package com.dwarfcraft.sim.knowledge;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped knowledge tree, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path — and because the
 * reference tests need a real flag from a package that cannot reach it.
 */
public final class ShippedKnowledge {
	private ShippedKnowledge() {
	}

	/** The shipped flags only. */
	public static KnowledgeFlags load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The flags across {@code roots}, later roots overriding earlier ones. */
	public static KnowledgeFlags load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new KnowledgeLoader().reloadFrom(resources);
		}
	}
}
