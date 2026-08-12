package com.dwarfcraft.sim.harness;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Real datapacks for tests. Every loader test drives one of these through the loader the server
 * uses, so nothing under test re-implements parsing (§S11.1).
 */
public final class TestPacks {
	/** The mod's own resource root, relative to the Gradle test working directory. */
	public static final Path SHIPPED = Path.of("src/main/resources");

	private TestPacks() {
	}

	/** A resource manager over {@code roots}, later roots overriding earlier ones. */
	public static CloseableResourceManager manager(List<Path> roots) {
		List<PackResources> packs = new ArrayList<>();

		for (int i = 0; i < roots.size(); i++) {
			Path root = roots.get(i);
			PackLocationInfo location = new PackLocationInfo("test/" + i,
					Component.literal(root.toString()), PackSource.BUILT_IN, Optional.empty());
			packs.add(new PathPackResources(location, root));
		}

		return new MultiPackResourceManager(PackType.SERVER_DATA, packs);
	}

	/** A resource manager over the shipped resources alone. */
	public static CloseableResourceManager shipped() {
		return manager(List.of(SHIPPED));
	}
}
