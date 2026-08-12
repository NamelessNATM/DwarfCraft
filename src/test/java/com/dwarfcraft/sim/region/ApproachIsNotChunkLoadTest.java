package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The second half of §S4.2, which no unit test can express: not merely that approach triggers
 * generation, but that nothing else does.
 *
 * <p>Chunk load is the tempting hook — it is already an event, it already fires near the player, and
 * it is wrong. It fires hundreds of times inside one region, and it fires for things that are not a
 * player approaching anything: a portal opening, spawn chunks, a forced chunk, a teleport. Wiring
 * history to it would make generation cost track terrain streaming, and the mistake would look like
 * it worked.
 *
 * <p>So this reads the imports of the whole mod. A chunk-load hook cannot be written without
 * importing something to hook, and the day someone adds that import, this says so.
 */
class ApproachIsNotChunkLoadTest {
	private static final Path MAIN = Path.of("src/main/java");

	private static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?([\\w.$]+);",
			Pattern.MULTILINE);

	/**
	 * {@code ChunkPos} is a coordinate and is fine: {@link RegionPos} converts through it. Anything
	 * else chunk-shaped in an import is a chunk-scoped hook, which the region tier does not have
	 * (§S4.3 — history is not generated at chunk scope at all).
	 */
	@Test
	void nothingInTheModImportsAChunkHook() {
		Set<String> chunky = new TreeSet<>();

		for (Path source : sources()) {
			Matcher imports = IMPORT.matcher(read(source));

			while (imports.find()) {
				String imported = imports.group(1);
				String simpleName = imported.substring(imported.lastIndexOf('.') + 1);

				if (simpleName.contains("Chunk")) {
					chunky.add(simpleName);
				}
			}
		}

		assertEquals(Set.of("ChunkPos"), chunky,
				"something in the mod hooks chunks; region generation triggers on approach (§S4.2)");
	}

	/** And the trigger that does exist hangs off a tick, reading where players are. */
	@Test
	void theApproachTriggerHangsOffTheServerTick() {
		String source = read(MAIN.resolve("com/dwarfcraft/sim/region/RegionApproachTrigger.java"));

		assertTrue(source.contains("ServerTickEvents.END_SERVER_TICK.register"),
				"the approach trigger no longer runs on the server tick");
	}

	private static Iterable<Path> sources() {
		try (Stream<Path> files = Files.walk(MAIN)) {
			return files.filter(path -> path.toString().endsWith(".java")).toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + MAIN.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
