package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * V5.1b's other half: <b>the founding is the only writer of a resident's affiliation.</b>
 *
 * <h2>Why an assertion about call sites is the right shape</h2>
 *
 * <p>What a figure belongs to is read by the member gate and by nothing that could contradict it, so
 * a second writer does not produce a crash or a wrong number — it produces two populations founded
 * on two rules, and the only symptom is that a heir arm's answers stop being explicable. The failure
 * this guards is somebody reaching for {@link RegionOwners#holding} in the play path because a
 * villager recruited in year 305 "should" belong to something too. They should; it is not this
 * task's write, and it does not arrive by copying this one into the driver.
 *
 * <p>The play path therefore commits against {@link RegionOwners#nobody()} deliberately, and the
 * shortfall is stated rather than papered over: a region re-entered after eviction owes years, not a
 * founding (§S7.3), and nobody it recruits belongs to anything. That re-arms with live membership —
 * a person joining or leaving a polity during play — which is a system and not a line.
 *
 * <p>Comments and string literals are stripped by {@link SourceScan}, which is what lets this file
 * and the ones it guards write down why the second writer does not exist without the guard firing on
 * its own rationale.
 */
class TheGroundIsReadOnlyByTheFoundingTest {
	/** The reader that answers with a civilization rather than with nothing. */
	private static final Pattern HOLDING = Pattern.compile("RegionOwners\\s*\\.\\s*holding\\s*\\(");

	/**
	 * The one file that may call it. Its own declaration is unqualified and does not match, which is
	 * what makes this a count of call sites rather than of mentions.
	 */
	private static final Set<String> ALLOWED = Set.of("RegionFounding.java");

	@Test
	void onlyTheFoundingReadsWhoHoldsTheGround() {
		assertEquals(ALLOWED, SourceScan.filesMatching(HOLDING),
				"the ground is read somewhere other than the founding (V5.1b). A resident's "
						+ "affiliation is written once, when the region that holds them is founded; a "
						+ "second writer makes what a person belongs to depend on which path last "
						+ "committed them, and nothing in the world reports the disagreement. Live "
						+ "membership is a system, not a second call to this one");
	}
}
