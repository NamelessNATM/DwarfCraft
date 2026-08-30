package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * V1.1's done-criteria: a roster of three offices of known precedence is walked <b>least senior
 * first</b>, and the roster itself comes out of the pass exactly as it went in (§4.1).
 *
 * <p>Both halves are guards against a change nothing else would catch. The direction is
 * counterintuitive — lower precedence is more senior, so the sort runs descending and the throne is
 * filled last — and getting it backwards moves every draw the pass spends without changing any
 * count, so no census and no total in this tree would come out red (see {@link OfficeOrder}). The
 * copy is the other half: declaration order decides which office a civilization's first ruler is
 * seated in, so a sort that ran in place would change who founded the world from inside a pass that
 * is documented as writing nothing.
 */
class PassAWalksLeastSeniorFirstTest {
	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier CAPTAIN = dwarfcraft("captain");
	private static final Identifier CLERK = dwarfcraft("clerk");

	/**
	 * Three known ranks, declared in an order that is <b>neither</b> the answer nor its reverse, so
	 * that a pass which sorted the wrong way and a pass which did not sort at all both fail.
	 */
	private static final Offices TABLE = table(
			new Office(THRONE, Office.MOST_SENIOR, 0),
			new Office(CAPTAIN, 40, 10),
			new Office(CLERK, 80, 5));

	private static final List<Identifier> ROSTER = List.of(CAPTAIN, THRONE, CLERK);

	/**
	 * <b>The criterion.</b> Clerk (80), captain (40), throne (1): the seat the pass fills first is
	 * the least senior one, and the monarch's is filled last.
	 */
	@Test
	void threeOfficesOfKnownPrecedenceAreVisitedLeastSeniorFirst() {
		assertEquals(List.of(CLERK, CAPTAIN, THRONE), ids(OfficeOrder.leastSeniorFirst(ROSTER, TABLE)));
	}

	/**
	 * <b>The second criterion.</b> Handed a mutable list, because that is the only shape in which the
	 * mistake is writable: an in-place {@code declared.sort(...)} is one character from the
	 * implementation and reordering a roster silently changes which office is the law-making one.
	 */
	@Test
	void theRosterItselfIsUnmodified() {
		List<Identifier> declared = new ArrayList<>(ROSTER);

		OfficeOrder.leastSeniorFirst(declared, TABLE);

		assertEquals(ROSTER, declared);
		assertEquals(CLERK, declared.getLast(), "the last entry is the law-making office (§S3.1)");
	}

	/** And Pass A's own answer is not something a later step can reorder either. */
	@Test
	void theOrderComesOutImmutable() {
		List<Office> order = OfficeOrder.leastSeniorFirst(ROSTER, TABLE);

		assertThrows(UnsupportedOperationException.class, () -> order.sort(null));
	}

	/**
	 * Two offices at one precedence are equally senior and precedence has nothing left to say, so
	 * declaration order is what decides — the same order on every JVM, which an unspecified
	 * tie-break would not be.
	 */
	@Test
	void officesAtOnePrecedenceKeepDeclarationOrder() {
		Identifier first = dwarfcraft("first_scribe");
		Identifier second = dwarfcraft("second_scribe");

		Offices tied = table(new Office(THRONE, Office.MOST_SENIOR, 0), new Office(first, 40, 0),
				new Office(second, 40, 0));

		assertEquals(List.of(first, second, THRONE),
				ids(OfficeOrder.leastSeniorFirst(List.of(first, THRONE, second), tied)));
		assertEquals(List.of(second, first, THRONE),
				ids(OfficeOrder.leastSeniorFirst(List.of(second, THRONE, first), tied)));
	}

	/**
	 * A roster naming an office no pack ships dereferences to an absence (§S3.6.3), and an absence
	 * has no precedence to be sorted on — so it is ordered nowhere rather than ordered first or last.
	 * The rest of the roster is unaffected, which is what makes a curated-out office a shortfall
	 * rather than a broken pass.
	 */
	@Test
	void anOfficeTheTableDoesNotKnowIsOrderedNowhere() {
		List<Identifier> declared = List.of(CAPTAIN, dwarfcraft("ghost_writer"), THRONE);

		assertEquals(List.of(CAPTAIN, THRONE), ids(OfficeOrder.leastSeniorFirst(declared, TABLE)));
		assertTrue(OfficeOrder.leastSeniorFirst(declared, Offices.EMPTY).isEmpty());
	}

	/**
	 * The shipped mountain roster, through the loaders the server runs: declared general, diplomat,
	 * broker, hammerer, monarch, and walked diplomat (80), broker (60), hammerer (40), general (20),
	 * monarch (1). Declaration order and precedence order disagree on every position, so this is the
	 * fixture's claim restated over the data a real world runs on.
	 */
	@Test
	void theShippedMountainRosterIsWalkedFromTheDiplomatToTheThrone() {
		CivTemplates templates = ShippedCivTemplates.load();
		Offices offices = ShippedOffices.load();

		CivTemplate mountain = templates.get(dwarfcraft("mountain")).orElseThrow();
		List<Office> order = OfficeOrder.leastSeniorFirst(mountain.positions(), offices);

		assertEquals(List.of(dwarfcraft("diplomat"), dwarfcraft("broker"), dwarfcraft("hammerer"),
				dwarfcraft("general"), dwarfcraft("monarch")), ids(order));

		assertEquals(mountain.lawMakingOffice(), order.getLast().id(),
				"the office the founder is seated in is the last seat the pass fills");
	}

	private static List<Identifier> ids(List<Office> order) {
		return order.stream().map(Office::id).toList();
	}

	private static Offices table(Office... entries) {
		Map<Identifier, Office> byId = new LinkedHashMap<>();

		for (Office entry : entries) {
			byId.put(entry.id(), entry);
		}

		return Offices.of(byId);
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
