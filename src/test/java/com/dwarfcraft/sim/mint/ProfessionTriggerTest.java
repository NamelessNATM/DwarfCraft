package com.dwarfcraft.sim.mint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.profession.ProfessionChange;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * §S3.2 and §S3.3 as a table: every way a villager's profession can change, and which of them is a
 * workstation claim.
 *
 * <p>The classifier is a pure function precisely so this can exist — driving these transitions
 * through a running game would need a village, a workstation, a zombie and a cure, and would test
 * the scheduler rather than the rule.
 */
class ProfessionTriggerTest {
	private static final Optional<Identifier> JOBLESS = Optional.empty();
	private static final Optional<Identifier> FARMER = profession("farmer");
	private static final Optional<Identifier> LIBRARIAN = profession("librarian");
	private static final Optional<Identifier> NITWIT = profession("nitwit");

	private static final boolean JOB_SITE = true;
	private static final boolean NO_JOB_SITE = false;
	private static final boolean ADULT = true;
	private static final boolean BABY = false;

	/** The one transition that mints, and the only one in this file that does. */
	@Test
	void claimingAWorkstationIsTheTrigger() {
		assertTrue(new ProfessionChange(JOBLESS, FARMER, JOB_SITE, ADULT).isWorkstationClaim());
	}

	/**
	 * Everything else the game does to a villager's profession. Each of these reaches the hook —
	 * they all write villager data — and each is refused.
	 */
	@Test
	void nothingElseThatWritesAProfessionIsATrigger() {
		List<Case> cases = List.of(
				// Trading up a level rewrites the same profession. The trader was minted when they
				// first claimed; contact adds nothing (§S3.3).
				new Case("levelling up from trade",
						new ProfessionChange(FARMER, FARMER, JOB_SITE, ADULT)),

				// A cured zombie villager gets its old job back with no job site behind it. This is
				// the contact-shaped case §S3.3 names outright: a player did this, and a player
				// doing something must not mint.
				new Case("a cured zombie villager recovering its job",
						new ProfessionChange(JOBLESS, LIBRARIAN, NO_JOB_SITE, ADULT)),

				// Structure-spawned villagers arrive with a profession already on them.
				new Case("a villager spawned into a structure with a profession",
						new ProfessionChange(JOBLESS, NITWIT, NO_JOB_SITE, ADULT)),

				// Losing a job site clears the profession. Nothing demotes (§S3.5) and nothing mints.
				new Case("losing a job site",
						new ProfessionChange(FARMER, JOBLESS, NO_JOB_SITE, ADULT)),

				// A newborn is statistical until it grows up, even standing on a claimed workstation
				// (§S3.2).
				new Case("a baby on a workstation",
						new ProfessionChange(JOBLESS, FARMER, JOB_SITE, BABY)),

				// An employed villager being reassigned was already minted; the second event is not
				// a second person.
				new Case("an employed villager changing trade",
						new ProfessionChange(FARMER, LIBRARIAN, JOB_SITE, ADULT)),

				// A profession the registry cannot name is not something a record can say someone
				// has, so it is treated as jobless rather than minted under a blank.
				new Case("an unnameable profession",
						new ProfessionChange(JOBLESS, JOBLESS, JOB_SITE, ADULT)));

		for (Case one : cases) {
			assertFalse(one.change().isWorkstationClaim(), one.description() + " minted a figure");
		}
	}

	/**
	 * The job site is what separates a claim from everything that merely looks like one. Holding it
	 * fixed and flipping only that bit is the difference between a villager who walked up to a
	 * lectern and one who was handed a job by a cure or a structure.
	 */
	@Test
	void theJobSiteIsWhatMakesAClaimAClaim() {
		assertTrue(new ProfessionChange(JOBLESS, LIBRARIAN, JOB_SITE, ADULT).isWorkstationClaim());
		assertFalse(new ProfessionChange(JOBLESS, LIBRARIAN, NO_JOB_SITE, ADULT).isWorkstationClaim());
	}

	/**
	 * Trade, combat, conversation and proximity change no profession at all, so the state the hook
	 * reads before and after them is identical — and an unchanged profession is never a claim,
	 * whatever else is true (§S3.3). A player can stand in a village all day.
	 */
	@Test
	void encounterChangesNothingAndSoTriggersNothing() {
		int claims = 0;

		for (Optional<Identifier> held : List.of(JOBLESS, FARMER, LIBRARIAN)) {
			for (boolean jobSite : List.of(true, false)) {
				for (boolean adult : List.of(true, false)) {
					// An encounter leaves the villager exactly as it found them: previous == taken.
					if (new ProfessionChange(held, held, jobSite, adult).isWorkstationClaim()) {
						claims++;
					}
				}
			}
		}

		assertEquals(0, claims, "an encounter minted a figure; §S3.3 says contact mints nothing");
	}

	private static Optional<Identifier> profession(String path) {
		return Optional.of(Identifier.withDefaultNamespace(path));
	}

	private record Case(String description, ProfessionChange change) {
	}
}
