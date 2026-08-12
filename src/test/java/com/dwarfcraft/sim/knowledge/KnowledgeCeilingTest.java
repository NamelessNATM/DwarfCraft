package com.dwarfcraft.sim.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * The one hard cap in a mod whose registries are otherwise open: a branch of the knowledge tree
 * holds {@link KnowledgeCategory#CAPACITY} flags and no more.
 *
 * <p>A cap on a data-driven registry cuts against every other table here, so a pack <em>will</em>
 * meet it — and what it meets has to be a refusal that names the branch and the fix. The failure
 * this test exists to prevent is not the cap; it is a 33rd flag being dropped, or renumbering its
 * neighbours, or surfacing as "two flags claim bit 7" while the real answer is "this branch is
 * full, split it".
 *
 * <p>Driven through the loader the server runs, with the overfull branch written as a datapack: a
 * check that only fires when a test calls a constructor is not a check the load performs.
 */
class KnowledgeCeilingTest {
	/** The stated width, asserted so that widening it is a decision rather than a typo. */
	@Test
	void aBranchIsThirtyTwoFlagsWide() {
		assertEquals(32, KnowledgeCategory.CAPACITY,
				"the ceiling moved; every saved mask is that many bits wide (§2.5)");
	}

	/** The bit itself is bounded, and the message says where to go rather than what went wrong. */
	@Test
	void aBitOutsideTheMaskIsRefusedByName() {
		Identifier id = Identifier.parse("dwarfcraft:medicine/surgery/trephination");

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> new KnowledgeFlag(id, KnowledgeCategory.CAPACITY));

		assertTrue(thrown.getMessage().contains("0.." + (KnowledgeCategory.CAPACITY - 1)),
				thrown.getMessage());
		assertTrue(thrown.getMessage().contains("Split the branch"), thrown.getMessage());
		assertThrows(IllegalArgumentException.class, () -> new KnowledgeFlag(id, -1));
	}

	/** Exactly full is legal, and loads whole. The cap is where it says it is. */
	@Test
	void aFullBranchLoads(@TempDir Path pack) throws IOException {
		writeBranch(pack, KnowledgeCategory.CAPACITY);

		KnowledgeFlags flags = ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack));

		assertEquals(KnowledgeCategory.CAPACITY, flags.in(category()).size());
	}

	/**
	 * The 33rd. It must collide with some bit — that is what full means — and the message must be
	 * about the branch being full rather than about the collision, because a pack author sent
	 * looking for a duplicate bit will find one, renumber it, and hit this again.
	 */
	@Test
	void anOverfullBranchFailsTheLoadNamingTheBranchAndTheFix(@TempDir Path pack) throws IOException {
		writeBranch(pack, KnowledgeCategory.CAPACITY);
		// Bit 0 twice: the only thing a 33rd flag can do, since there are no bits left.
		write(pack, "one_too_many", 0);

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack)));

		assertTrue(thrown.getMessage().contains(category().token()), thrown.getMessage());
		assertTrue(thrown.getMessage().contains(String.valueOf(KnowledgeCategory.CAPACITY + 1)),
				"the refusal does not say how many were declared: " + thrown.getMessage());
		assertTrue(thrown.getMessage().contains("split the branch"),
				"the refusal does not say what to do about it: " + thrown.getMessage());
	}

	/**
	 * And it fails rather than truncating. Loud is the whole point: a dropped flag is a fact that
	 * silently stopped existing and every book teaching it silently teaching nothing, which is the
	 * defect §2.4 asks to be asserted against.
	 */
	@Test
	void anOverfullBranchIsNeverSilentlyTruncated(@TempDir Path pack) throws IOException {
		writeBranch(pack, KnowledgeCategory.CAPACITY);
		write(pack, "one_too_many", 0);

		assertThrows(IllegalArgumentException.class,
				() -> ShippedKnowledge.load(List.of(TestPacks.SHIPPED, pack)),
				"the load returned a table instead of refusing, so some flag was dropped");
	}

	/** The branch the test packs write into. Under the mod's namespace, as a real pack's would be. */
	private static KnowledgeCategory category() {
		return new KnowledgeCategory(Identifier.parse("dwarfcraft:ceiling/branch"));
	}

	private static void writeBranch(Path pack, int flags) throws IOException {
		for (int bit = 0; bit < flags; bit++) {
			write(pack, "flag_" + bit, bit);
		}
	}

	private static void write(Path pack, String name, int bit) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/knowledge/ceiling/branch")
				.resolve(name + ".json");

		Files.createDirectories(file.getParent());
		Files.writeString(file, "{\"bit\": " + bit + "}");
	}
}
