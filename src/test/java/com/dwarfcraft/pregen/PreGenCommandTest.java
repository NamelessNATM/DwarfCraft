package com.dwarfcraft.pregen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.WorldSize;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * §A13: the one command that founds a world, and the properties that keep it from being anywhere
 * else.
 *
 * <p>Read as source text, the way {@code ReadOnlyCommandTest} reads the reports package. The
 * command needs a running dedicated server to execute and the thing worth pinning does not: that
 * founding lives outside the package whose whole guarantee is that it never writes, that it is
 * gated above the reports, and that it offers every dial the sizing model has rather than a list
 * that goes stale the next time the ladder grows.
 */
class PreGenCommandTest {
	private static final Path PREGEN = Path.of("src/main/java/com/dwarfcraft/pregen");

	private static final Path REPORTS = Path.of("src/main/java/com/dwarfcraft/command");

	/**
	 * The founding is not in the read-only package. {@code ReadOnlyCommandTest} proves nothing about
	 * a mutation that was simply moved next door and re-registered onto the same root, so this is
	 * the half of that guarantee which has to be asserted from this side.
	 */
	@Test
	void theReadOnlyPackageDoesNotFoundAnything() {
		for (Path source : sourcesIn(REPORTS)) {
			String text = read(source);

			assertFalse(text.contains("literal(\"pregen\""),
				source.getFileName() + " registers the founding command in the read-only package");
			assertFalse(text.contains("PreGeneration.start(") || text.contains("captureOnce("),
				source.getFileName() + " founds a world from the read-only package");
		}
	}

	/**
	 * Founding is owner-level. The reports are gamemaster-level because reading state cannot break a
	 * save; this decides, once and permanently, what the world is.
	 */
	@Test
	void foundingIsGatedAboveTheReports() {
		String source = read(PREGEN.resolve("PreGenCommand.java"));

		assertTrue(source.contains("Commands.hasPermission(Commands.LEVEL_OWNERS)"),
			"the founding command is not gated at owner level");
		assertFalse(source.contains("LEVEL_GAMEMASTERS"),
			"the founding command is gated at the level the read-only reports use");
	}

	/**
	 * Nothing founds without {@code confirm}, and the confirmation sits behind all three dials — so
	 * the line in the console history that founded a world says what it founded.
	 */
	@Test
	void foundingIsBehindAConfirmationThatRepeatsTheDials() {
		String source = read(PREGEN.resolve("PreGenCommand.java"));
		int confirm = source.indexOf("Commands.literal(\"confirm\")");

		assertTrue(confirm > 0, "there is no confirmation step");

		for (String dial : List.of("\"size\"", "\"density\"", "\"years\"")) {
			int argument = source.indexOf("Commands.argument(" + dial);
			assertTrue(argument > 0 && argument < confirm,
				"the confirmation does not sit behind the " + dial + " argument");
		}

		assertEquals(1, count(source, "PreGeneration.start("),
			"a world can be founded from more than one place in the command");
	}

	/**
	 * The ladders are read off the enums rather than written out. A fourth world size is a one-line
	 * change that would otherwise be un-typeable at the console and absent from the suggestions,
	 * with nothing failing to say so.
	 */
	@Test
	void everyLadderStepIsOfferedAndParseable() {
		String source = read(PREGEN.resolve("PreGenCommand.java"));

		assertTrue(source.contains("WorldSize.values()") && source.contains("CivDensity.values()"),
			"the command does not derive its ladders from the sizing model");

		for (WorldSize size : WorldSize.values()) {
			assertFalse(source.contains('"' + size.getSerializedName() + '"'),
				"world size '" + size.getSerializedName() + "' is written out in the command");
		}

		for (CivDensity density : CivDensity.values()) {
			assertFalse(source.contains('"' + density.getSerializedName() + '"'),
				"density '" + density.getSerializedName() + "' is written out in the command");
		}
	}

	/**
	 * The world's age is written by a founding that finished and by nothing else (§A13). An age
	 * captured before the regions have run is the "captured but never run" state — a calendar
	 * starting at five hundred over a history that stopped at two hundred — and {@code /stop}
	 * between two slices is exactly how it would happen.
	 */
	@Test
	void theWorldsAgeIsWrittenOnlyWhenTheFoundingFinishes() {
		String source = read(PREGEN.resolve("PreGeneration.java"));

		assertEquals(1, count(source, "captureOnce("),
			"the world's age is captured in more than one place in a founding that can be interrupted");
		assertTrue(source.indexOf("captureOnce(") > source.indexOf("private void finish("),
			"the world's age is captured before the founding finishes");
	}

	/** Nobody is in a world that has not been founded — that is what "ahead of play" means. */
	@Test
	void anUnfoundedWorldRefusesLogins() {
		String source = read(PREGEN.resolve("PreGenGate.java"));

		assertTrue(source.contains("ServerLoginConnectionEvents.QUERY_START"),
			"nothing stops a player joining a world that has not been founded");
		assertTrue(source.contains("handler.disconnect("), source);
		assertTrue(source.contains("/dwarfcraft pregen"),
			"the refusal does not name the command that would fix it");
	}

	private static int count(String source, String needle) {
		int found = 0;

		for (int at = source.indexOf(needle); at >= 0; at = source.indexOf(needle, at + 1)) {
			found++;
		}

		return found;
	}

	private static List<Path> sourcesIn(Path directory) {
		try (Stream<Path> files = Files.list(directory)) {
			return files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + directory.toAbsolutePath(), failure);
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
