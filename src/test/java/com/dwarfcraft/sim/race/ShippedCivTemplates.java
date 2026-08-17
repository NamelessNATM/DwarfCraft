package com.dwarfcraft.sim.race;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped civilization templates, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package for the reason {@link ShippedRaces} does: {@code reloadFrom} is
 * deliberately package-private, so tests drive the exact prepare/apply pair rather than a second
 * parsing path.
 */
public final class ShippedCivTemplates {
	private ShippedCivTemplates() {
	}

	/** The shipped templates only. */
	public static CivTemplates load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The templates across {@code roots}, later roots overriding earlier ones. */
	public static CivTemplates load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new CivTemplateLoader().reloadFrom(resources);
		}
	}
}
