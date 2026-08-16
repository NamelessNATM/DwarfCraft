package com.dwarfcraft.sim.gene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

class GenesTest {
	private static final long SEED = 0x0D_1CE_5EEDL;
	private static final RegionId REGION = RegionId.of(SEED, 4, -7);

	private static final Identifier BEARD = id("beard_colour");
	private static final Identifier HAIR = id("hair_colour");

	/** Enough figures that a distribution is visible and few enough that the test stays instant. */
	private static final int FIGURES = 4000;

	@Test
	void aBlendedChildSitsBetweenItsParents() {
		Trait trait = new Trait(0, 255, Mixing.BLEND);

		assertEquals(Gene.of(150), Genes.derive(figure(0), BEARD, trait, Gene.of(100), Gene.of(200)));
		assertEquals(Gene.of(150), Genes.derive(figure(0), BEARD, trait, Gene.of(200), Gene.of(100)),
				"blending is an average, so which parent is named first cannot matter");
	}

	/**
	 * A blend is a pure function of the two parents and not of the child, which is the visible half
	 * of §5.1: siblings of the same pair share a face.
	 */
	@Test
	void everyChildOfOnePairBlendsIdentically() {
		Trait trait = new Trait(0, 255, Mixing.BLEND);
		Gene expected = Genes.derive(figure(0), BEARD, trait, Gene.of(40), Gene.of(90));

		for (int i = 1; i < FIGURES; i++) {
			assertEquals(expected, Genes.derive(figure(i), BEARD, trait, Gene.of(40), Gene.of(90)));
		}
	}

	@Test
	void aBlendShowsEverythingItCarries() {
		Trait trait = new Trait(0, 255, Mixing.BLEND);
		Gene child = Genes.derive(figure(3), BEARD, trait, Gene.of(11), Gene.of(99));

		assertEquals(child.expressed(), child.carried(),
				"a blending trait has no recessive half to hide a value in");
	}

	/**
	 * The allele model's whole point: the child's pair is one value from each parent, so the value
	 * that is not on show is still passed on and can resurface (§6.0a).
	 */
	@Test
	void anAlleleChildTakesOneValueFromEachParent() {
		Trait trait = new Trait(0, 255, Mixing.ALLELE);
		Gene mother = new Gene(10, 20);
		Gene father = new Gene(30, 40);
		Set<Integer> maternal = Set.of(10, 20);
		Set<Integer> paternal = Set.of(30, 40);

		for (int i = 0; i < FIGURES; i++) {
			Gene child = Genes.derive(figure(i), BEARD, trait, mother, father);
			boolean motherFirst = maternal.contains(child.expressed());

			assertTrue(motherFirst ? paternal.contains(child.carried())
					: paternal.contains(child.expressed()) && maternal.contains(child.carried()),
					() -> "allele child " + child + " of " + mother + " and " + father
							+ " carries a value neither parent had");
		}
	}

	/** Without the ordering draw, an allele trait would render as maternal inheritance only. */
	@Test
	void anAlleleTraitExpressesBothLines() {
		Trait trait = new Trait(0, 255, Mixing.ALLELE);
		Set<Integer> expressed = new HashSet<>();

		for (int i = 0; i < FIGURES; i++) {
			expressed.add(Genes.derive(figure(i), BEARD, trait, new Gene(10, 20), new Gene(30, 40))
					.expressed());
		}

		assertEquals(Set.of(10, 20, 30, 40), expressed,
				"some slot of some parent is never inherited: " + expressed);
	}

	/** The parentless case, and the D2 done-criterion for it. */
	@Test
	void aFigureWithNoParentsRollsInsideItsPeoplesBand() {
		Trait trait = new Trait(60, 69, Mixing.BLEND);
		int[] counts = new int[trait.width()];

		for (int i = 0; i < FIGURES; i++) {
			Gene gene = Genes.derive(figure(i), BEARD, trait);

			assertTrue(gene.within(trait),
					() -> "parentless roll " + gene + " outside the declared band " + trait);
			counts[gene.expressed() - trait.min()]++;
		}

		int even = FIGURES / trait.width();

		for (int value = 0; value < counts.length; value++) {
			int count = counts[value];

			assertTrue(count > even / 2 && count < even * 2,
					"value " + trait.at(value) + " came up " + count + " times in " + FIGURES
							+ "; a uniform roll across " + trait + " would give about " + even);
		}
	}

	@Test
	void aParentlessAlleleFigureCarriesARecessiveFromTheStart() {
		Trait trait = new Trait(0, 255, Mixing.ALLELE);
		int split = 0;

		for (int i = 0; i < FIGURES; i++) {
			Gene gene = Genes.derive(figure(i), BEARD, trait);

			if (gene.expressed() != gene.carried()) {
				split++;
			}
		}

		assertTrue(split > FIGURES / 2, "founders are nearly all homozygous (" + split + " of "
				+ FIGURES + " carry a second value); an allele line would have nothing to resurface");
	}

	@Test
	void aBandOfZeroWidthGivesTheOneValueItDeclares() {
		Trait fixed = new Trait(7, 7, Mixing.ALLELE);

		for (int i = 0; i < 100; i++) {
			assertEquals(Gene.of(7), Genes.derive(figure(i), BEARD, fixed));
		}
	}

	/**
	 * The mixer is a function, and stays one even though its answer is now written down (§D3): two
	 * machines mixing the same birth from the same parents must produce the same child, because a
	 * region generated on one and loaded on the other has to agree about who was born.
	 */
	@Test
	void theSameFigureAndTraitAlwaysGiveTheSameGene() {
		Trait trait = new Trait(0, 255, Mixing.ALLELE);

		for (int i = 0; i < 100; i++) {
			assertEquals(Genes.derive(figure(i), BEARD, trait), Genes.derive(figure(i), BEARD, trait));
			assertEquals(Genes.derive(figure(i), BEARD, trait, new Gene(1, 2), new Gene(3, 4)),
					Genes.derive(figure(i), BEARD, trait, new Gene(1, 2), new Gene(3, 4)));
		}
	}

	/** A pack appending a trait must not re-roll the traits a race already declared. */
	@Test
	void traitsAreDrawnIndependentlyOfEachOther() {
		Trait trait = new Trait(0, 255, Mixing.BLEND);
		List<Gene> beards = new ArrayList<>();
		List<Gene> hair = new ArrayList<>();

		for (int i = 0; i < 200; i++) {
			beards.add(Genes.derive(figure(i), BEARD, trait));
			hair.add(Genes.derive(figure(i), HAIR, trait));
		}

		assertNotEquals(beards, hair);
	}

	@Test
	void twoFiguresAreNotTheSameFigure() {
		Trait trait = new Trait(0, 255, Mixing.BLEND);
		Set<Gene> distinct = new HashSet<>();

		for (int i = 0; i < FIGURES; i++) {
			distinct.add(Genes.derive(figure(i), BEARD, trait));
		}

		assertTrue(distinct.size() > 200, "only " + distinct.size() + " genes across " + FIGURES
				+ " figures; a band 256 wide should fill most of itself");
	}

	/**
	 * Only reachable across peoples whose bands differ. A birth does not fail over an appearance,
	 * so the value folds to the nearest end the child's people actually carries.
	 */
	@Test
	void aParentFromAnotherPeopleIsFoldedIntoTheChildsBand() {
		Trait narrow = new Trait(100, 120, Mixing.BLEND);

		assertEquals(Gene.of(100), Genes.derive(figure(0), BEARD, narrow, Gene.of(0), Gene.of(10)));
		assertEquals(Gene.of(120), Genes.derive(figure(0), BEARD, narrow, Gene.of(250), Gene.of(255)));

		Trait alleles = new Trait(100, 120, Mixing.ALLELE);

		for (int i = 0; i < 200; i++) {
			Gene child = Genes.derive(figure(i), BEARD, alleles, new Gene(0, 255), new Gene(110, 200));

			assertTrue(child.within(alleles), () -> child + " outside " + alleles);
		}
	}

	@Test
	void aGeneOutsideAByteIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new Gene(-1, 0));
		assertThrows(IllegalArgumentException.class, () -> new Gene(0, 256));
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
