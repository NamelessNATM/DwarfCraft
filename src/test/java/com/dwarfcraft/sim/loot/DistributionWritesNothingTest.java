package com.dwarfcraft.sim.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §2.4's distribution rules as a build failure: <b>the mod writes no items into chunk data, and
 * placing a book writes nothing at all.</b>
 *
 * <p><b>Neither has a symptom.</b> A realisation that filled a chest with items would look right in
 * every screenshot: the ruin would hold books, the books would resolve, and the defect would surface
 * only as a save that grew with how many ruins a player had walked past, and as a chest that refills
 * itself after its region is dropped and re-derived (§S6.3). A distribution pass that wrote a shelf
 * into the region would fail the same way one drop later. So both are asserted structurally, on the
 * commit that introduces them, in the shape a person reading the diff would see — the same trade
 * {@code CopyIsNotAMintTest} makes for copying.
 */
class DistributionWritesNothingTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path LOOT = MAIN.resolve("com/dwarfcraft/sim/loot");
	private static final Path WORK = MAIN.resolve("com/dwarfcraft/sim/work");

	/** Everything a container's contents travel through, on both halves of §2.4's table. */
	private static final List<Path> DISTRIBUTION = List.of(
			LOOT.resolve("ContainerLoot.java"),
			LOOT.resolve("LootPlacement.java"),
			LOOT.resolve("LootPlacer.java"),
			LOOT.resolve("SiteBooks.java"),
			LOOT.resolve("SiteBookFunction.java"),
			WORK.resolve("SiteLibrary.java"));

	/**
	 * <b>No items into chunk data.</b> Nothing on the path puts an item into a container: the mod
	 * hands a chest a table and a seed, and vanilla rolls it when a player opens it and owns
	 * everything downstream of that (§S6.2).
	 */
	@Test
	void nothingOnThePathPutsAnItemIntoAContainer() {
		for (Path file : DISTRIBUTION) {
			String source = read(file);
			String name = file.getFileName().toString();

			assertFalse(source.contains("setItem("),
				name + " writes an item into a container; a placed chest holds a table reference "
						+ "until somebody opens it (§2.4)");
			assertFalse(source.contains("addItem("),
				name + " adds an item to a container, which is chunk data the mod does not own");
			assertFalse(source.contains(".fill("),
				name + " fills a container from a table; rolling it early is what makes an unopened "
						+ "chest dirty its region (§S6.3)");
		}
	}

	/**
	 * <b>One file touches a block entity, and it sets vanilla's own two fields.</b> The rest of the
	 * path cannot reach a level at all, which is why deriving a placement cannot dirty anything.
	 */
	@Test
	void onlyThePlacerTouchesTheWorld() {
		assertEquals(Set.of("LootPlacer.java"), filesMatching(Pattern.compile("getBlockEntity\\(")),
			"something other than the placer reaches a block entity; deriving what a container "
					+ "holds must not be able to touch the world");

		String placer = read(LOOT.resolve("LootPlacer.java"));

		assertTrue(placer.contains("setLootTable(") && placer.contains("placement.seed()"),
			"the placer no longer sets vanilla's loot-table fields; this scan is looking at the "
					+ "wrong code and would pass however the contents were written");
	}

	/**
	 * <b>Distribution writes nothing global either.</b> A ruin's books are a query: it reads the
	 * content, copy and artifact ledgers and appends to none of them, so realising a place a hundred
	 * times leaves the world exactly as it found it.
	 */
	@Test
	void nothingOnThePathWritesToALedger() {
		for (Path file : DISTRIBUTION) {
			String source = read(file);
			String name = file.getFileName().toString();

			for (String write : List.of(".register(", ".record(", ".install(", "setDirty(")) {
				assertFalse(source.contains(write),
					name + " calls " + write + "; distribution is a fold over records that already "
							+ "exist and mints nothing (§2.4)");
			}
		}
	}

	/**
	 * <b>A container with no site produces no book.</b> The site is read as an optional parameter,
	 * because a context that cannot say which place a chest is in has no history to hand it — and a
	 * required read would instead throw inside a player's chest-open (§S1).
	 */
	@Test
	void theSiteIsOptionalAndItsAbsenceIsSilence() {
		String function = read(LOOT.resolve("SiteBookFunction.java"));

		assertTrue(function.contains("getOptionalParameter(ModRegistries.LOOT_SITE)"),
			"the loot function no longer reads the site as an optional parameter");
		assertFalse(function.contains("getParameter("),
			"the loot function requires the site parameter; vanilla's container-open path supplies "
					+ "only an origin, so this would throw where a player is standing");
		assertTrue(function.contains("return ItemStack.EMPTY;"),
			"the loot function has no path that produces no book; a chest with no site history must "
					+ "hold nothing rather than a blank prop");
	}

	/** Every {@code .java} under {@code src/main/java} whose text matches, by file name. */
	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		try (Stream<Path> sources = Files.walk(MAIN)) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> pattern.matcher(read(path)).find())
					.forEach(path -> matched.add(path.getFileName().toString()));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + MAIN.toAbsolutePath(), failure);
		}

		assertFalse(matched.isEmpty(), "nothing matched " + pattern + "; the scan is looking in the "
				+ "wrong place and would pass however many call sites existed");
		return matched;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
