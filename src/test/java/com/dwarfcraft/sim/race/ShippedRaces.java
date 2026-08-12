package com.dwarfcraft.sim.race;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped peoples, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private —
 * tests drive the exact prepare/apply pair rather than a second parsing path. Public because region
 * generation tests, in another package, need a real race table to populate a world with.
 */
public final class ShippedRaces {
	private ShippedRaces() {
	}

	/** The shipped races only. */
	public static Races load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The races across {@code roots}, later roots overriding earlier ones. */
	public static Races load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new RaceLoader().reloadFrom(resources);
		}
	}
}
