package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * §2.5's first table, as a build failure: <b>nothing is unlocked. Books grant beliefs, not
 * capabilities.</b>
 *
 * <p>No recipes, no map markers, no quest tracking, no advancements. Written down it is a rule
 * somebody obeys until the afternoon a book that teaches masonry obviously ought to hand over the
 * recipe — it is one line, it feels like a reward, and every other mod does it. What makes it hold
 * is that the line does not compile.
 *
 * <p>The scan covers the reading path whole rather than {@link Reading} alone, because the cheap
 * version of the mistake is not made in the door: it is made in the pool, in the reference, or in
 * the grant, one indirection away from a test that only looked at the entry point.
 *
 * <p>Reading source text is crude on purpose, the way {@code TextIsNotBookAwareTest} is: it sees the
 * dependency the way a person reading the diff would, and an indirection does not satisfy it.
 * Comments are stripped, because the prose in these files says what reading deliberately does not
 * do and a scan over raw text would forbid the explanation along with the thing.
 */
class ReadingUnlocksNothingTest {
	private static final Path MAIN = Path.of("src/main/java");

	/** Everything a reading can reach: the door, the references it walks, and the pool it pays. */
	private static final List<Path> READING_PATH = List.of(
			MAIN.resolve("com/dwarfcraft/sim/work"),
			MAIN.resolve("com/dwarfcraft/sim/knowledge"));

	/**
	 * What a book may not do, and what doing it would look like in a diff. Each entry is the thing
	 * §2.5 forbids and the vanilla surface that would grant it — a name here is not a banned word,
	 * it is a capability that must not be reachable from a page.
	 */
	private static final Map<String, String> FORBIDDEN = Map.ofEntries(
			Map.entry("Recipe", "no recipes: vanilla teaches by doing (§2.5)"),
			Map.entry("RecipeHolder", "no recipes (§2.5)"),
			Map.entry("RecipeManager", "no recipes (§2.5)"),
			Map.entry("awardRecipes", "no recipes (§2.5)"),
			Map.entry("awardRecipesByKey", "no recipes (§2.5)"),
			Map.entry("Advancement", "no advancements: a book is not progression (§2.5)"),
			Map.entry("AdvancementHolder", "no advancements (§2.5)"),
			Map.entry("CriteriaTriggers", "no advancement criteria (§2.5)"),
			Map.entry("MapItemSavedData", "no map markers: a book does not annotate the map (§2.5)"),
			Map.entry("MapDecoration", "no map markers (§2.5)"),
			Map.entry("MapId", "no map markers (§2.5)"),
			Map.entry("Waypoint", "no waypoints, no quest tracking (§2.5)"),
			Map.entry("ServerFunctionManager", "a book runs nothing (§2.5)"));

	/** The rule itself. */
	@Test
	void nothingInTheReadingPathCanReachARecipeMarkerOrAdvancement() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources()) {
			String code = withoutComments(read(source));

			FORBIDDEN.forEach((type, why) -> {
				if (mentions(code, type)) {
					offenders.add(source.getFileName() + " -> " + type + " (" + why + ")");
				}
			});
		}

		assertEquals(List.of(), offenders,
				"reading reached a capability; books grant beliefs, not capabilities (§2.5)");
	}

	/**
	 * The subtler shape of the same thing: a book that opens something without naming the vanilla
	 * type, through a hook or a callback the mod owns. Not exhaustive, and cannot be — it is here
	 * so the obvious spelling of the workaround fails too.
	 */
	@Test
	void nothingInTheReadingPathUnlocksGrantsOrCompletes() {
		List<String> offenders = new ArrayList<>();

		for (Path source : sources()) {
			String code = withoutComments(read(source));

			for (String verb : List.of("unlock", "Unlock")) {
				if (code.contains(verb)) {
					offenders.add(source.getFileName() + " -> " + verb);
				}
			}
		}

		assertEquals(List.of(), offenders, "something in the reading path unlocks (§2.5)");
	}

	/** Green-and-meaningless is worse than red: the scan must see the files and fire when it should. */
	@Test
	void theScanSeesTheFilesItClaimsToAndWouldFire() {
		List<Path> sources = sources();

		assertTrue(sources.stream().anyMatch(path -> path.endsWith("Reading.java")),
				"the reading door is not in the scan: " + sources);
		assertTrue(sources.stream().anyMatch(path -> path.endsWith("KnowledgePool.java")),
				"the pool is not in the scan: " + sources);
		assertTrue(sources.size() >= 30, "the reading path shrank to " + sources.size() + " files");

		assertTrue(mentions("player.awardRecipes(recipes);", "awardRecipes"),
				"the scan would not fire on the line it exists to forbid");
		assertFalse(mentions("int recipes = 0;", "Recipe"), "the scan is case-blind, so it fires on prose");
		assertFalse(mentions("RecipeBookType x;", "Advancement"), "the scan fires on unrelated types");
		assertEquals("  int x;  ", withoutComments("/* Recipe */ int x; // Recipe"),
				"the comment stripper leaves comment text behind, so the scan would fire on prose");
	}

	/** A whole-word match, so {@code Recipe} does not fire on a field called {@code recipes}. */
	private static boolean mentions(String code, String type) {
		return code.matches("(?s).*\\b" + type + "\\b.*");
	}

	private static String withoutComments(String source) {
		return source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\n]*", " ");
	}

	private static List<Path> sources() {
		List<Path> sources = new ArrayList<>();

		for (Path directory : READING_PATH) {
			try (Stream<Path> files = Files.list(directory)) {
				files.filter(path -> path.toString().endsWith(".java")).sorted().forEach(sources::add);
			} catch (IOException failure) {
				throw new UncheckedIOException("cannot list " + directory.toAbsolutePath(), failure);
			}
		}

		return List.copyOf(sources);
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
