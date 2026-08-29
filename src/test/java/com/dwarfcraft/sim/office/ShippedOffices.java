package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped offices, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path.
 */
public final class ShippedOffices {
	private ShippedOffices() {
	}

	/** The shipped offices only. */
	public static Offices load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The offices across {@code roots}, later roots overriding earlier ones. */
	public static Offices load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new OfficeLoader().reloadFrom(resources);
		}
	}
}
