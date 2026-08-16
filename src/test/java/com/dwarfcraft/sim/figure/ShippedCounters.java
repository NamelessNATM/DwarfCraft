package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped counters, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path.
 */
public final class ShippedCounters {
	private ShippedCounters() {
	}

	/** The shipped counters only. */
	public static Counters load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The counters across {@code roots}, later roots overriding earlier ones. */
	public static Counters load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new CounterLoader().reloadFrom(resources);
		}
	}
}
