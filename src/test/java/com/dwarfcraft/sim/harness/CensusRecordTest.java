package com.dwarfcraft.sim.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.ShippedCounters;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * The guard that is the whole point of the record existing (F2b).
 *
 * <p>A checked-in census is a snapshot, and a snapshot goes stale. What it must not do is go stale
 * <em>quietly</em>, which is exactly what its predecessor — a literal with a javadoc naming its
 * census — did twice. So the record refuses to load against a counter registry that is not the one
 * it was taken under, and this is the test that the refusal is real rather than a comment about
 * one.
 */
class CensusRecordTest {
	@Test
	void theCheckedInRecordLoadsAgainstTheShippedCounters() {
		CensusRecord census = CensusRecord.load();

		assertEquals(ShippedCounters.load().ids().size(), census.traces().size());
		assertTrue(census.figuresRecorded() > 0 && census.figuresRecorded() <= census.figuresSimulated(),
				"a record cannot hold more figures than the founding it counted simulated");
		assertEquals(census.figuresRecorded(), census.recordedCivilized() + census.recordedBeasts(),
				"the two recorded shares must partition the recorded population, not overlap it");
		assertEquals(census.figuresSimulated(), census.figuresCivilized() + census.figuresBeasts(),
				"every figure is a settlement's or the wilds'; a third source would be unaccounted");
	}

	/**
	 * The change F2 made, replayed. Widening the notability cut changed which figures a founding
	 * records, and every count in the record is a count of that population — so a record taken
	 * before it describes a different world, and must say so rather than be quietly multiplied by.
	 */
	@Test
	void arecordTakenUnderDifferentTracesIsRefused() {
		List<Identifier> narrowed = new ArrayList<>(ShippedCounters.load().ids());
		narrowed.removeLast();

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> CensusRecord.load(Counters.of(narrowed)));

		assertTrue(refused.getMessage().contains("re-run the census"),
				() -> "the refusal must say how to fix it: " + refused.getMessage());
	}

	/** The rates the byte-cost fixture multiplies by, checked for the arithmetic they claim. */
	@Test
	void theDerivedRatesAgreeWithTheCountsTheyAreTakenFrom() {
		CensusRecord census = CensusRecord.load();

		assertEquals(census.bonds(), census.socialBonds() + census.parentageBonds(),
				"a link is written through one door or the other; the two must sum to the store");

		double perFigure = census.socialBondsPerRecordedFigure()
				+ census.parentageRowsPerRecordedFigure();
		assertEquals(census.bonds() / (double) census.figuresRecorded(), perFigure, 1e-9);

		assertTrue(census.socialKindsByCount().stream().noneMatch(LinkKind::parental),
				"a parentage kind reached the social mix; the fixture would write it twice");
		assertEquals(census.parentageBonds(),
				census.bondsOfKind(LinkKind.MOTHER) + census.bondsOfKind(LinkKind.FATHER),
				"descent is mothers and fathers; a third parental kind is unaccounted for");
	}
}
