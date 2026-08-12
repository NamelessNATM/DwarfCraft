package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped literary forms, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path.
 */
public final class ShippedContentForms {
	private ShippedContentForms() {
	}

	/** The shipped forms only. */
	public static ContentForms load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The forms across {@code roots}, later roots overriding earlier ones. */
	public static ContentForms load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new ContentFormLoader().reloadFrom(resources);
		}
	}
}
