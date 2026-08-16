package com.dwarfcraft.sim.name;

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
 * N4's done-criterion: the grammar table of §S10.7 is data, it resolves §S10.7's objects to their
 * classes, and malformed hard-fails the load.
 *
 * <p><b>The partition is asserted, not the rule.</b> A test reading "artifact is a third each way"
 * off a row that says {@code 2/3, 2/3} would be restating §S10.7 in a second place, and the two would
 * then have to be kept in step by hand. What is asserted instead is that the three outcomes tile —
 * they are non-negative and sum to 1 — and that the authored rates come back out of them as
 * marginals. Those hold for every row a pack can write, so they check the derivation rather than the
 * five numbers we happened to author.
 *
 * <p>Driven through the loader the server runs, with the failure cases written as datapacks: a check
 * that only fires when a test calls a constructor is not a check the load performs.
 */
class NameGrammarLoaderTest {
	private static final double EPSILON = 1.0e-9;

	@Test
	void theShippedTableLoads() {
		NameGrammar grammar = ShippedNameTypes.load();

		assertEquals(List.of(NameTypes.ARTIFACT, NameTypes.CIVILIZATION, NameTypes.PERSON,
				NameTypes.REGION, NameTypes.SITE), grammar.types(),
				"sorted, so the same world reads the same on any JVM");
	}

	/**
	 * The three outcomes tile the space for every declared row: none is negative, and together they
	 * are certainty. This is the property {@code P(neither) = 0} buys, and it is what makes a single
	 * weighted draw over the three a correct implementation of the two rates (§S10.14).
	 */
	@Test
	void everyShippedRowPartitionsTheOutcomes() {
		NameGrammar grammar = ShippedNameTypes.load();

		for (Identifier type : grammar.types()) {
			NameType row = grammar.of(type);

			assertTrue(row.compoundOnly() >= 0, type + " compound-only " + row.compoundOnly());
			assertTrue(row.both() >= 0, type + " both " + row.both());
			assertTrue(row.fullFormOnly() >= 0, type + " full-form-only " + row.fullFormOnly());

			assertEquals(1, row.compoundOnly() + row.both() + row.fullFormOnly(), EPSILON,
					type + " does not partition the outcomes");
		}
	}

	/**
	 * And the partition carries the row: summing the outcomes a shape appears in gives back the rate
	 * that was authored. The two booleans are the architecture, so a derivation that tiled but lost
	 * the rates would be a different table that happened to add up.
	 */
	@Test
	void theAuthoredRatesAreTheMarginalsOfThePartition() {
		NameGrammar grammar = ShippedNameTypes.load();

		for (Identifier type : grammar.types()) {
			NameType row = grammar.of(type);

			assertEquals(row.compound(), row.compoundOnly() + row.both(), EPSILON,
					type + " compound rate is not the marginal");
			assertEquals(row.fullForm(), row.fullFormOnly() + row.both(), EPSILON,
					type + " full form rate is not the marginal");
		}
	}

	/** Class A: a figure and a settlement both take the bare compound, always (§S10.7). */
	@Test
	void figuresAndSitesTakeTheBareCompound() {
		NameGrammar grammar = ShippedNameTypes.load();

		for (Identifier type : List.of(NameTypes.PERSON, NameTypes.SITE)) {
			assertEquals(1, grammar.of(type).compoundOnly(), EPSILON, type.toString());
			assertEquals(0, grammar.of(type).both(), EPSILON, type.toString());
			assertEquals(0, grammar.of(type).fullFormOnly(), EPSILON,
					type + " must never take the descriptive form; The Lost Black Door is what owns "
							+ "a settlement, not what a settlement is called (§S10.7)");
		}
	}

	/** Class C: the polities and the land take the full descriptive form, always. */
	@Test
	void regionsAndCivilizationsTakeTheFullForm() {
		NameGrammar grammar = ShippedNameTypes.load();

		for (Identifier type : List.of(NameTypes.REGION, NameTypes.CIVILIZATION)) {
			assertEquals(1, grammar.of(type).fullFormOnly(), EPSILON, type.toString());
			assertEquals(0, grammar.of(type).both(), EPSILON, type.toString());
			assertEquals(0, grammar.of(type).compoundOnly(), EPSILON, type.toString());
		}
	}

	/**
	 * Class B, the case the other two are degenerate corners of: the outcomes overlap, so "both" is
	 * a real third of them rather than an impossible fourth corner.
	 */
	@Test
	void artifactsTakeEitherShapeOrBothInEqualThirds() {
		NameType artifact = ShippedNameTypes.load().of(NameTypes.ARTIFACT);

		assertEquals(artifact.compoundOnly(), artifact.both(), EPSILON, "uniform three-way (§S10.7)");
		assertEquals(artifact.both(), artifact.fullFormOnly(), EPSILON, "uniform three-way (§S10.7)");
		assertTrue(artifact.both() > 0, "the middle class's outcomes overlap; both is reachable");
	}

	/**
	 * No row for beasts or deities: §S10.7 routes them through the epithet path, which is §5.
	 *
	 * <p><b>The beast half is now load-bearing rather than a note about DF's roster.</b> Beasts have
	 * a name type ({@link NameTypes#BEAST}) and are named through {@link Epithets}, which draws their
	 * compound first and then layers or wipes it. A row here would answer the same question a second
	 * time, and the two would agree only until one of them was retuned.
	 */
	@Test
	void theRosterIsOurObjectsAndNotDwarfFortressS() {
		NameGrammar grammar = ShippedNameTypes.load();

		assertFalse(grammar.defines(NameTypes.BEAST));
		assertFalse(grammar.defines(Identifier.parse("dwarfcraft:monument")));
	}

	/**
	 * An undeclared type throws rather than defaulting. The quiet answer — fall back to class A —
	 * composes bare compounds for every region in the world with no symptom anywhere.
	 */
	@Test
	void anUndeclaredTypeThrowsRatherThanWidening() {
		Identifier absent = Identifier.parse("dwarfcraft:beast");

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> ShippedNameTypes.load().of(absent));

		assertTrue(thrown.getMessage().contains("beast"), thrown.getMessage());
	}

	/**
	 * Rates that do not reach 1 between them leave names with neither shape. The row looks
	 * well-formed and reads as tuning; what it describes is a name that is not a name.
	 */
	@Test
	void ratesThatLeaveNeitherShapeFailTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "beast", "{\"compound\": 0.5, \"full_form\": 0.4}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("name_type/beast.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("neither shape"), thrown.getMessage());
	}

	/** A rate outside 0..1, quoted back with the field that carried it. */
	@Test
	void aRateOutsideZeroToOneFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "beast", "{\"compound\": 1.5, \"full_form\": 0.0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("name_type/beast.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("compound is 1.5"), thrown.getMessage());
	}

	/** A missing rate is not defaulted: neither has a defensible default. */
	@Test
	void aMissingRateFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "beast", "{\"compound\": 1.0}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("name_type/beast.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("full_form"), thrown.getMessage());
	}

	/**
	 * A category on a name type row fails. The two ids are independent (§S10.7) — a category selects
	 * word tables and never a probability — so a row that names one is authoring that reads as
	 * configuration and takes effect nowhere.
	 */
	@Test
	void aCategoryOnARowFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "beast", "{\"compound\": 1.0, \"full_form\": 0.0, \"category\": \"dwarfcraft:craft\"}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("name_type/beast.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("category"), thrown.getMessage());
	}

	/** And a body that is not an object at all. */
	@Test
	void aNonObjectFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "beast", "[]");

		IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("not a JSON object"), thrown.getMessage());
	}

	/** A pack adds a name type by adding a file, which is the whole point of the table being data. */
	@Test
	void aPackAddsANameTypeByAddingAFile(@TempDir Path pack) throws IOException {
		write(pack, "beast", "{\"compound\": 0.25, \"full_form\": 0.9}");

		NameGrammar grammar = ShippedNameTypes.load(List.of(TestPacks.SHIPPED, pack));
		NameType beast = grammar.of(Identifier.parse("dwarfcraft:beast"));

		assertEquals(ShippedNameTypes.load().size() + 1, grammar.size());
		assertEquals(1, beast.compoundOnly() + beast.both() + beast.fullFormOnly(), EPSILON,
				"an authored row partitions like the shipped ones or the derivation is ours alone");
	}

	/**
	 * A pack with no name types fails rather than loading an empty table. Every figure is minted
	 * with a name, so an empty grammar table is a world that can name nobody.
	 */
	@Test
	void aPackWithNoNameTypesFailsTheLoad(@TempDir Path pack) throws IOException {
		Files.createDirectories(pack);

		IllegalArgumentException thrown =
				assertThrows(IllegalArgumentException.class, () -> load(pack));

		assertTrue(thrown.getMessage().contains("no name types loaded"), thrown.getMessage());
	}

	private static NameGrammar load(Path pack) {
		return ShippedNameTypes.load(List.of(pack));
	}

	private static void write(Path pack, String nameType, String json) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/name_type/" + nameType + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}
}
