package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped ethics and value tables, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path — and the values chain
 * needs the same tables from a package that cannot reach it.
 */
public final class ShippedRegistries {
	private ShippedRegistries() {
	}

	/** Every table from one reload of the mod's own resources. */
	public static EthicsLoader.Tables load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The same reload over {@code roots}, for tests whose case is a pack rather than a table. */
	public static EthicsLoader.Tables load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new EthicsLoader().reloadFrom(resources);
		}
	}

	public static Ethics ethics() {
		return load().ethics();
	}

	public static Values values() {
		return load().values();
	}
}
