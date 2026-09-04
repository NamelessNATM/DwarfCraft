package com.dwarfcraft.sim.birth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.gene.Gene;
import com.dwarfcraft.sim.gene.Genes;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.gene.Mixing;
import com.dwarfcraft.sim.gene.Trait;
import com.dwarfcraft.sim.gene.Traits;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.sex.SexOdds;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** §5 as a test: what a birth copies, what it mixes, and what it leaves alone. */
class NewbornTest {
	private static final long SEED = 0x0B12_7A5E_9C31_4DD0L;
	private static final RegionId REGION = RegionId.of(SEED, 2, -5);
	private static final SiteId HOME = SiteId.of(REGION, 0);
	private static final SiteId ELSEWHERE = SiteId.of(REGION, 1);

	private static final Identifier BEARD = id("beard_colour");
	private static final Identifier HUMAN = id("human");

	private static final Race BEARDED = new Race(TestRaces.DWARF, id("dwarvish"), 150, 170, 12,
			false, OrientationOdds.DEFAULT,
			SexOdds.DEFAULT,
			Traits.of(Map.of(BEARD, new Trait(0, 255, Mixing.BLEND))));

	private static final Races PEOPLES = Races.of(Map.of(TestRaces.DWARF, BEARDED));

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int YEAR = 112;

	/** Where the descent goes, because it goes nowhere else (§5.2). */
	private final RelationBook links = new RelationBook();

	/** Race and settlement come from the mother, and the child is hers and his both (§5). */
	@Test
	void theChildIsOfItsMothersPeopleAndItsMothersSettlement() {
		FigureDraft child = born(figure(9), mother(Genome.EMPTY), father(Genome.EMPTY));

		assertEquals(TestRaces.DWARF, child.race());
		assertEquals(Optional.of(HOME), child.homeSite(),
				"a child of this settlement belongs to this settlement — the pool a birth's "
						+ "population id stands for here is keyed by site and race (§S3.4)");
		assertEquals(Optional.of(figure(0)), Descent.mother(links, child.id()));
		assertEquals(Optional.of(figure(1)), Descent.father(links, child.id()),
				"descent is the link and only the link (§5.2)");
		assertEquals(YEAR, child.birthYear());
		assertTrue(!child.isDead());
	}

	/**
	 * The whole of §5's "no intermediate state": what comes back is the same draft shape every
	 * other producer returns, complete, with nothing left for a later pass to fill in.
	 */
	@Test
	void theNewbornIsAFullFigureWithNothingLeftToPromote() {
		FigureDraft child = born(figure(9), mother(Genome.EMPTY), father(Genome.EMPTY));

		assertSame(FigureDraft.class, child.getClass());
		assertEquals(DeedCounts.EMPTY, child.deeds());
		assertEquals(Optional.empty(), child.deathCause());
	}

	/** §6: the mix is against the child's own people's table, and both parents are read. */
	@Test
	void appearanceIsMixedFromBothParents() {
		FigureId child = figure(9);
		FigureDraft born = born(child, mother(gene(100)), father(gene(200)));

		assertEquals(Optional.of(Gene.of(150)), born.genes().get(BEARD));
		assertEquals(Genes.mix(child, BEARDED.traits(), gene(100), gene(200)), born.genes(),
				"the birth mixes something other than what the mixer answers for the same three "
						+ "arguments");
	}

	/**
	 * Siblings of one pair share a face and are otherwise their own people — the emergent half of
	 * §5.1, and the reason nothing needs a shared-draw mechanism.
	 */
	@Test
	void siblingsShareTheirParentsBlendAndNothingElse() {
		FigureDraft first = born(figure(9), mother(gene(40)), father(gene(90)));
		FigureDraft second = born(figure(10), mother(gene(40)), father(gene(90)));

		assertEquals(first.genes(), second.genes());
		assertNotEquals(first.id(), second.id());
	}

	/** A people that declares no traits — every shipped one (§D1) — births an empty genome. */
	@Test
	void aPeopleWithNoTraitsBirthsNoGenes() {
		FigureDraft child = Newborn.of(figure(9), NAME,
				new Newborn.Mother(figure(0), TestRaces.DWARF, Optional.of(HOME), Optional.empty(),
						Genome.EMPTY),
				new Newborn.Father(figure(1), Genome.EMPTY), TestRaces.PEOPLES, links, YEAR);

		assertEquals(Genome.EMPTY, child.genes());
	}

	/**
	 * The mix reads the mother's declared table and not the father's, which is what "the child's
	 * own people" means when the two parents are of different peoples (§6).
	 */
	@Test
	void theTraitTableIsTheMothersAndNotTheFathers() {
		Races mixed = Races.of(Map.of(TestRaces.DWARF, BEARDED,
				HUMAN, new Race(HUMAN, id("human_tongue"), 70, 90, 16)));

		FigureDraft child = Newborn.of(figure(9), NAME,
				new Newborn.Mother(figure(0), HUMAN, Optional.of(HOME), Optional.empty(), gene(100)),
				new Newborn.Father(figure(1), gene(200)), mixed, links, YEAR);

		assertEquals(HUMAN, child.race());
		assertEquals(Genome.EMPTY, child.genes(),
				"the child was mixed against a table its own people does not declare");
	}

	/** A birth into a scope that cannot describe the mother's people fails loudly, never guesses. */
	@Test
	void aMotherOfAnUnloadedPeopleRefusesTheBirth() {
		assertThrows(IllegalStateException.class, () -> Newborn.of(figure(9), NAME,
				new Newborn.Mother(figure(0), HUMAN, Optional.of(HOME), Optional.empty(),
						Genome.EMPTY),
				new Newborn.Father(figure(1), Genome.EMPTY), PEOPLES, links, YEAR));
	}

	/** An id allocated off a parent's rather than against the region is a defect, said loudly. */
	@Test
	void aChildCannotBeItsOwnParent() {
		assertThrows(IllegalArgumentException.class,
				() -> born(figure(0), mother(Genome.EMPTY), father(Genome.EMPTY)));
		assertThrows(IllegalArgumentException.class,
				() -> born(figure(1), mother(Genome.EMPTY), father(Genome.EMPTY)));
	}

	/** And two ends of one person is a spouse link the enrolment should never have produced. */
	@Test
	void oneFigureCannotBeBothParents() {
		assertThrows(IllegalArgumentException.class, () -> Newborn.of(figure(9), NAME,
				mother(Genome.EMPTY), new Newborn.Father(figure(0), Genome.EMPTY), PEOPLES, links, YEAR));
	}

	/**
	 * A mother who lives nowhere births a child who lives nowhere, rather than a child placed
	 * somewhere the birth invented. Beasts are the live case (§A6.5), and the sweep never enrols
	 * one — but the procedure is what would have to invent the site, so it is what refuses to.
	 */
	@Test
	void aChildOfNoSettlementIsPlacedNowhere() {
		FigureDraft child = Newborn.of(figure(9), NAME,
				new Newborn.Mother(figure(0), TestRaces.DWARF, Optional.empty(), Optional.empty(),
						Genome.EMPTY),
				new Newborn.Father(figure(1), Genome.EMPTY), PEOPLES, links, YEAR);

		assertEquals(Optional.empty(), child.homeSite());
		assertNotEquals(Optional.of(ELSEWHERE), child.homeSite());
	}

	private FigureDraft born(FigureId child, Newborn.Mother mother, Newborn.Father father) {
		return Newborn.of(child, NAME, mother, father, PEOPLES, links, YEAR);
	}

	private static Newborn.Mother mother(Genome genes) {
		return new Newborn.Mother(figure(0), TestRaces.DWARF, Optional.of(HOME), Optional.empty(),
				genes);
	}

	private static Newborn.Father father(Genome genes) {
		return new Newborn.Father(figure(1), genes);
	}

	private static Genome gene(int value) {
		return Genome.of(Map.of(BEARD, Gene.of(value)));
	}

	private static FigureId figure(int ordinal) {
		return FigureId.of(REGION, ordinal);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
