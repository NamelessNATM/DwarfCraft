package com.dwarfcraft.sim.recall;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;

/**
 * The shipped event shapes, loaded through the reload the server runs (§S11.1).
 *
 * <p>Lives in the loader's package because {@code reloadFrom} is deliberately package-private:
 * tests drive the exact prepare/apply pair rather than a second parsing path, so a file that would
 * fail on a real reload fails here too.
 */
public final class ShippedEventShapes {
	private ShippedEventShapes() {
	}

	/** The shipped shapes only. */
	public static EventShapes load() {
		return load(List.of(TestPacks.SHIPPED));
	}

	/** The shapes across {@code roots}, later roots overriding earlier ones. */
	public static EventShapes load(List<Path> roots) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			return new EventShapeLoader().reloadFrom(resources);
		}
	}
}
