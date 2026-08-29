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
	 * {@code ChunkPos} is a coordinate and is fine: {@link RegionPos} converts through it.
	 *
	 * <p>{@code ChunkGenerator} is the second admission and it is a narrower thing than it looks. It
	 * is not an event and cannot be subscribed to; it is asked what it <em>would</em> put at a column
	 * and it creates, loads and caches nothing when asked. The region survey (F2.10) needs exactly
	 * that — the terrain of thousands of regions at world creation — and the alternative, generating
	 * them to look at them, is the catch-up pass §S7.3 forbids rather than a heavier version of the
	 * same thing. {@link #chunkGenerationIsOnlyEverQueriedFromTheSurveyProbe} is what keeps the
	 * admission from widening.
	 *
	 * <p>Anything else chunk-shaped in an import is a chunk-scoped hook, which the region tier does
	 * not have (§S4.3 — history is not generated at chunk scope at all).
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

		assertEquals(Set.of("ChunkPos", "ChunkGenerator"), chunky,
				"something in the mod hooks chunks; region generation triggers on approach (§S4.2)");
	}

	/**
	 * The generator is admitted for one job, and this is the job.
	 *
	 * <p>Without this the previous test's second admission would be a standing licence to reach for
	 * the generator anywhere, and the difference between querying it and driving it is not visible in
	 * an import list. One file may hold it; that file is the survey's probe, which asks about columns
	 * and never asks for a chunk.
	 */
	@Test
	void chunkGenerationIsOnlyEverQueriedFromTheSurveyProbe() {
		Set<String> holders = new TreeSet<>();

		for (Path source : sources()) {
			if (read(source).contains("ChunkGenerator")) {
				holders.add(source.getFileName().toString());
			}
		}

		assertEquals(Set.of("LevelRegionProbe.java"), holders,
				"the chunk generator is reachable outside the region survey's probe (§S4.2, §S7.3)");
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
