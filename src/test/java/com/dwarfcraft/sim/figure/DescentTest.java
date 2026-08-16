package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.region.RegionPos;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * §5.2: descent is a two-way link, and the three sentences come out of the link type at read time.
 *
 * <p>One record per parent, read from both ends. Nothing here stores a child link, nothing stores a
 * sentence, and there is no event anywhere in it.
 */
class DescentTest {
	private static final RegionId REGION = new RegionPos(0, 0).id(0x1234_5678_9ABC_DEF0L);

	private static final FigureId CHILD = FigureId.of(REGION, 0);
	private static final FigureId MOTHER = FigureId.of(REGION, 1);
	private static final FigureId FATHER = FigureId.of(REGION, 2);
	private static final FigureId SIBLING = FigureId.of(REGION, 3);

	private static final int BORN = 112;

	private final RelationBook links = new RelationBook();

	@Test
	void aBirthIsTwoLinksAndNothingElse() {
		Descent.record(links, CHILD, MOTHER, FATHER, BORN);

		assertEquals(2, links.size(), "a birth wrote something besides the two parent links");
		assertEquals(Set.of(LinkKind.MOTHER, LinkKind.FATHER),
				Set.of(links.all().get(0).kind(), links.all().get(1).kind()));

		for (Relationship link : links.all()) {
			assertEquals(CHILD, link.from(), "descent is stored on the child, naming the parent");
			assertEquals(BORN, link.since());
		}
	}

	@Test
	void theSameBirthTwiceIsStillOneLineage() {
		Descent.record(links, CHILD, MOTHER, FATHER, BORN);
		Descent.record(links, CHILD, MOTHER, FATHER, BORN + 40);

		assertEquals(2, links.size());
		assertEquals(BORN, links.all().getFirst().since(), "a replayed pass moved the birth");
	}

	@Test
	void bothEndsReadOffTheOneRecord() {
		Descent.record(links, CHILD, MOTHER, FATHER, BORN);
		Descent.record(links, SIBLING, MOTHER, FATHER, BORN + 3);

		assertEquals(Optional.of(MOTHER), Descent.mother(links, CHILD));
		assertEquals(Optional.of(FATHER), Descent.father(links, CHILD));
		assertEquals(List.of(MOTHER, FATHER), Descent.parents(links, CHILD));

		// The mother's children come out of the links her children stored. No second write exists.
		assertEquals(List.of(CHILD, SIBLING), Descent.children(links, MOTHER));
		assertEquals(List.of(CHILD, SIBLING), Descent.children(links, FATHER));
		assertEquals(List.of(), Descent.children(links, CHILD));
	}

	/** The done criterion: three sentences, and the link type is the whole of what decides which. */
	@Test
	void theThreeSentencesRenderFromTheLinkTypeAlone() {
		Descent.record(links, CHILD, MOTHER, FATHER, BORN);

		Relationship maternal = links.all().getFirst();
		Relationship paternal = links.all().get(1);

		assertEquals(LinkKind.MOTHER, maternal.kind());
		assertEquals("gave birth to", Descent.phrase(maternal, MOTHER));
		assertEquals("sired", Descent.phrase(paternal, FATHER));
		assertEquals("was born to", Descent.phrase(maternal, CHILD));
		assertEquals("was born to", Descent.phrase(paternal, CHILD));
	}

	@Test
	void aLinkThatIsNotDescentHasNoBirthToRender() {
		links.relate(MOTHER, LinkKind.SPOUSE, FATHER, BORN - 2);

		assertThrows(IllegalArgumentException.class,
				() -> Descent.phrase(links.all().getFirst(), MOTHER));
	}

	@Test
	void aFigureOutsideTheLinkCannotSpeakIt() {
		Descent.record(links, CHILD, MOTHER, FATHER, BORN);

		assertThrows(IllegalArgumentException.class,
				() -> Descent.phrase(links.all().getFirst(), SIBLING));
	}

	@Test
	void aLineageThatLoopsIsRefusedRatherThanWritten() {
		assertThrows(IllegalArgumentException.class,
				() -> Descent.record(links, CHILD, MOTHER, MOTHER, BORN));
		assertThrows(IllegalArgumentException.class,
				() -> Descent.record(links, CHILD, CHILD, FATHER, BORN));
		assertEquals(0, links.size(), "a refused birth left half a lineage behind");
	}

	/** What the notability closure reads: parents by child, out of a whole region's web. */
	@Test
	void theByChildIndexSeesDescentAndNothingElse() {
		Descent.record(links, CHILD, MOTHER, FATHER, BORN);
		links.relate(MOTHER, LinkKind.SPOUSE, FATHER, BORN - 2);
		links.relate(CHILD, LinkKind.FRIEND, SIBLING, BORN + 20);

		assertEquals(Set.of(CHILD), Descent.byChild(links.all()).keySet());
		assertEquals(List.of(MOTHER, FATHER), Descent.byChild(links.all()).get(CHILD));
	}

	@Test
	void nobodyHasAnyOfThisUntilSomethingWritesIt() {
		assertEquals(Optional.empty(), Descent.mother(links, CHILD));
		assertEquals(List.of(), Descent.parents(links, CHILD));
		assertTrue(Descent.byChild(List.of()).isEmpty());
	}
}
