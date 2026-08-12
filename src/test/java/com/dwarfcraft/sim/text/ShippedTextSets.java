package com.dwarfcraft.sim.text;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.server.packs.resources.CloseableResourceManager;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Drives real datapacks through the real {@link TextSetLoader}, the way {@code ShippedLanguages}
 * does for tongues (§S11.1).
 *
 * <p>Sets are read lazily, so unlike the other harnesses this one hands the result to a callback
 * rather than returning it: the packs must still be open when a set is first resolved.
 */
public final class ShippedTextSets {
	private ShippedTextSets() {
	}

	/** The shipped sets only. */
	public static void withShipped(Consumer<TextSets> body) {
		with(List.of(TestPacks.SHIPPED), body);
	}

	/** The sets across {@code roots}, later roots overriding earlier ones. */
	public static void with(List<Path> roots, Consumer<TextSets> body) {
		try (CloseableResourceManager resources = TestPacks.manager(roots)) {
			body.accept(new TextSetLoader().reloadFrom(resources));
		}
	}
}
