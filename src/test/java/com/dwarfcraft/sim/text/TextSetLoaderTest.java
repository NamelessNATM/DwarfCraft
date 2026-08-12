package com.dwarfcraft.sim.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * A text set is a datapack file like any other. These cases drive real packs through
 * {@link TextSetLoader}; none of them read a {@code .txt} down a side path (§S11.1).
 */
class TextSetLoaderTest {
	@Test
	void shippedSetsResolveByTokenName() {
		ShippedTextSets.withShipped(sets -> {
			TextSet art = sets.get(id("dwarfcraft:book_art")).orElseThrow();
			TextSet instruction = sets.get(id("dwarfcraft:book_instruction")).orElseThrow();

			assertTrue(art.lines().contains("[NAME]"), "shipped art lines: " + art.lines());
			assertTrue(instruction.lines().contains("A Treatise on [NAME]"),
					"shipped instruction lines: " + instruction.lines());
		});
	}

	@Test
	void commentsAndBlankLinesAreNotEntries() {
		ShippedTextSets.withShipped(sets -> {
			TextSet art = sets.get(id("dwarfcraft:book_art")).orElseThrow();

			assertTrue(art.lines().stream().noneMatch(line -> line.isEmpty() || line.startsWith("#")),
					"comment or blank leaked in as a title: " + art.lines());
		});
	}

	/** The point of A1: a pack adds a set with no Java at all, and the loader never names one. */
	@Test
	void aPackAddsASetWithoutCode(@TempDir Path pack) throws IOException {
		writeSet(pack, "example", "tavern_sign", "The [ADJ] [NOUN]\nThe Sign of [NAME]\n");

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, pack), sets -> {
			TextSet tavern = sets.get(id("example:tavern_sign")).orElseThrow();

			assertEquals(List.of("The [ADJ] [NOUN]", "The Sign of [NAME]"), tavern.lines());
			assertTrue(sets.contains(id("dwarfcraft:book_art")), "shipped set displaced");
		});
	}

	/** Titles are stored as set plus line, so a pack rewriting a set retitles what points at it. */
	@Test
	void aLaterPackReplacesASetRatherThanAddingToIt(@TempDir Path pack) throws IOException {
		writeSet(pack, "dwarfcraft", "book_art", "The Only Title\n");

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, pack), sets ->
				assertEquals(List.of("The Only Title"),
						sets.get(id("dwarfcraft:book_art")).orElseThrow().lines()));
	}

	/** A form matching no set gets no text (§2.2) — absence must not throw. */
	@Test
	void anUnknownSetResolvesEmpty() {
		ShippedTextSets.withShipped(sets ->
				assertEquals(Optional.empty(), sets.get(id("dwarfcraft:no_such_set"))));
	}

	@Test
	void resolvingTwiceReturnsTheSameCachedSet() {
		ShippedTextSets.withShipped(sets -> assertTrue(
				sets.get(id("dwarfcraft:book_art")).orElseThrow()
						== sets.get(id("dwarfcraft:book_art")).orElseThrow(),
				"set re-parsed on second resolve"));
	}

	@Test
	void aSetWithNoLinesIsRejected(@TempDir Path pack) throws IOException {
		writeSet(pack, "example", "empty", "# nothing but a comment\n\n");

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, pack), sets ->
				assertThrows(IllegalStateException.class, () -> sets.get(id("example:empty"))));
	}

	/**
	 * A stored pick names a line by key, so two lines a key cannot tell apart are a broken file —
	 * loud at load, where the author can still reword one, rather than one line silently answering
	 * to the other's references. {@code Aa} and {@code BB} are the classic colliding pair.
	 */
	@Test
	void twoLinesAStoredPickCannotTellApartAreRejected(@TempDir Path pack) throws IOException {
		writeSet(pack, "example", "collides", "Aa\nBB\n");

		ShippedTextSets.with(List.of(TestPacks.SHIPPED, pack), sets ->
				assertThrows(IllegalStateException.class, () -> sets.get(id("example:collides"))));
	}

	/** The same line twice is one line offered twice, not a collision. */
	@Test
	void aRepeatedLineIsNotACollision() throws IOException {
		TextSet set = parse("The Only Title\nThe Only Title\n");

		assertEquals("The Only Title", set.byKey(TextSet.keyOf("The Only Title")).orElseThrow());
	}

	@Test
	void namesAreSortedSoASeededPickReproduces() {
		ShippedTextSets.withShipped(sets ->
				assertEquals(sets.names().stream().sorted().toList(), sets.names()));
	}

	@Test
	void pickIsUniformOverTheLines() throws IOException {
		TextSet set = parse("a\nb\nc\n");
		int[] hits = new int[3];
		RandomSource random = RandomSource.create(1234L);

		for (int i = 0; i < 30_000; i++) {
			hits[set.lines().indexOf(set.pick(random))]++;
		}

		for (int hit : hits) {
			assertTrue(hit > 8_500 && hit < 11_500, "pick is not uniform: " + hits[0] + "/"
					+ hits[1] + "/" + hits[2]);
		}
	}

	/** Nothing in the loader knows what a token means; a set of prose loads exactly like a title. */
	@Test
	void theLoaderIsNotBookAware() throws IOException {
		TextSet prose = parse("The rain came, and stayed.\n[NAME] said nothing.\n");

		assertEquals(2, prose.size());
		assertFalse(prose.lines().getFirst().contains("["), "no token needed for a set to load");
	}

	private static TextSet parse(String body) throws IOException {
		try (BufferedReader reader = new BufferedReader(new StringReader(body))) {
			return TextSet.parse(id("example:scratch"), reader);
		}
	}

	private static void writeSet(Path pack, String namespace, String name, String body) {
		try {
			Path dir = pack.resolve("data").resolve(namespace).resolve("dwarfcraft").resolve("text");
			Files.createDirectories(dir);
			Files.writeString(dir.resolve(name + ".txt"), body);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Identifier id(String value) {
		return Identifier.parse(value);
	}
}
