package com.dwarfcraft.sim.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * D1's done-criterion: the flag tree is data, and what would make a mask ambiguous hard-fails.
 *
 * <p>Driven through the loader the server runs, with every failure case written as a datapack — a
 * check that only fires when a test calls a constructor is not a check the load performs.
 */
class KnowledgeLoaderTest {
	/** The shipped tree. A pack curates it by adding and deleting files (§2.5). */
	private static final int SHIPPED_FLAGS = 113;
	private static final int SHIPPED_CATEGORIES = 25;

	@Test
	void theShippedTreeLoads() {
		KnowledgeFlags flags = ShippedKnowledge.load();

		assertEquals(SHIPPED_FLAGS, flags.size());
		assertEquals(SHIPPED_CATEGORIES, flags.categories().size());
		assertTrue(flags.flag(id("dwarfcraft:philosophy/metaphysics/causation")).isPresent());
	}

	/** §2.5's own example, down to the dotted token it is written in. */
	@Test
	void aFlagKnowsItsBranchFromWhereItSits() {
		KnowledgeFlag theorem = ShippedKnowledge.load()
				.flag(id("dwarfcraft:mathematics/geometry/geometric_mean_theorem")).orElseThrow();

		assertEquals("mathematics.geometry.geometric_mean_theorem", theorem.token());
		assertEquals(new KnowledgeCategory(id("dwarfcraft:mathematics/geometry")), theorem.category());
		assertEquals("mathematics.geometry", theorem.category().token());
	}

	/** No branch is allowed to outgrow the mask that carries it. */
	@Test
	void everyShippedCategoryFitsInOneMask() {
		KnowledgeFlags flags = ShippedKnowledge.load();

		for (KnowledgeCategory category : flags.categories()) {
			assertTrue(flags.in(category).size() <= KnowledgeCategory.CAPACITY, category.toString());
		}
	}

	/** A pack extends a branch by dropping a file in it. Nothing declares the tree. */
	@Test
	void aPackAddsToABranchByAddingAFile(@TempDir Path pack) throws IOException {
		write(pack, "mathematics/geometry/parallel_postulate", "{\"bit\": 6}");

		KnowledgeFlags flags = ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_FLAGS + 1, flags.size());
		assertEquals(SHIPPED_CATEGORIES, flags.categories().size(), "the branch already existed");
	}

	/** And opens a new one the same way — a category is where its flags are, not a declaration. */
	@Test
	void aPackOpensABranchTheSameWay(@TempDir Path pack) throws IOException {
		write(pack, "music/theory/interval", "{\"bit\": 0}");

		KnowledgeFlags flags = ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_CATEGORIES + 1, flags.categories().size());
		assertEquals(List.of(flags.flag(id("dwarfcraft:music/theory/interval")).orElseThrow()),
				flags.in(new KnowledgeCategory(id("dwarfcraft:music/theory"))));
	}

	/**
	 * The dangerous case, and the reason the bit is authored: two flags on one bit make that bit
	 * mean two facts, and every reader who holds one holds the other.
	 */
	@Test
	void twoFlagsOnOneBitFailTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "philosophy/logic/modus_tollens", "{\"bit\": 0}");

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack)));

		assertTrue(thrown.getMessage().contains("modus_tollens"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("deduction"), thrown.getMessage());
	}

	/** The same bit in a different branch is a different fact, and is fine. */
	@Test
	void theSameBitInAnotherBranchIsNotAClash(@TempDir Path pack) throws IOException {
		write(pack, "music/theory/interval", "{\"bit\": 0}");

		assertTrue(ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack))
				.flag(id("dwarfcraft:music/theory/interval")).isPresent());
	}

	/** A bit past the width of the mask is a branch that needs splitting, not a wider payload. */
	@Test
	void aBitPastTheMaskFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "music/theory/interval", "{\"bit\": 32}");

		assertTrue(assertThrows(IllegalArgumentException.class, () -> load(pack))
				.getMessage().contains("bit 32"));
	}

	/** A flag at the root has no category to be granted in. */
	@Test
	void aFlagWithNoBranchFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "causation", "{\"bit\": 0}");

		assertTrue(assertThrows(IllegalArgumentException.class, () -> load(pack))
				.getMessage().contains("root of the tree"));
	}

	/** And a flag where a category is would be one token naming both a fact and a branch. */
	@Test
	void aFlagStandingWhereACategoryIsFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "music/theory", "{\"bit\": 0}");
		write(pack, "music/theory/interval", "{\"bit\": 1}");

		assertTrue(assertThrows(IllegalArgumentException.class, () -> load(pack))
				.getMessage().contains("both a flag and the category"));
	}

	/** A missing bit is not a default: nothing downstream could tell bit 0 from an omission. */
	@Test
	void aFlagWithNoBitFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "music/theory/interval", "{}");

		assertTrue(assertThrows(IllegalStateException.class, () -> load(pack))
				.getMessage().contains("music/theory/interval.json"));
	}

	/** A misspelt field would leave the bit to the same silence. */
	@Test
	void anUnknownFieldFailsTheLoadNamingFileAndToken(@TempDir Path pack) throws IOException {
		write(pack, "music/theory/interval", "{\"bits\": 0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("music/theory/interval.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("bits"), thrown.getMessage());
	}

	/**
	 * A work points at a flag, a value and an act as one kind of token (§2.1), so an id that is two
	 * of them is a book nothing can tell the subject of. The shipped value type {@code knowledge} is
	 * the collision a pack would plausibly walk into.
	 */
	@Test
	void aFlagCollidingWithAValueTypeFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "knowledge", "{\"bit\": 0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack)));

		assertTrue(thrown.getMessage().contains("dwarfcraft:knowledge"), thrown.getMessage());
	}

	/** A pack with no flags fails rather than loading a tree that silently teaches nothing. */
	@Test
	void aPackWithNoFlagsFailsTheLoad(@TempDir Path pack) throws IOException {
		Files.createDirectories(pack);

		assertTrue(assertThrows(IllegalArgumentException.class, () -> load(pack))
				.getMessage().contains("no knowledge flags loaded"));
	}

	/** A pack overriding a shipped flag is an override, not a duplicate. */
	@Test
	void overridingAShippedFlagIsNotADuplicate(@TempDir Path pack) throws IOException {
		write(pack, "philosophy/logic/deduction", "{\"bit\": 31}");

		KnowledgeFlags flags = ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(SHIPPED_FLAGS, flags.size());
		assertEquals(31,
				flags.flag(id("dwarfcraft:philosophy/logic/deduction")).orElseThrow().bit());
	}

	/** A flag a pack removed resolves to an absence, as an unresolvable reference does (§2.1). */
	@Test
	void aFlagNoPackShipsIsAnAbsenceRatherThanAFailure() {
		assertFalse(ShippedKnowledge.load().flag(id("dwarfcraft:music/theory/interval")).isPresent());
	}

	private static KnowledgeFlags load(Path pack) {
		return ShippedKnowledge.load(List.of(pack));
	}

	private static void write(Path pack, String flag, String json) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/knowledge/" + flag + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	private static Identifier id(String id) {
		return Identifier.parse(id);
	}
}
