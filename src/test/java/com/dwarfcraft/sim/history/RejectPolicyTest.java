package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.RejectPolicy.Response;

import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * T2.6: §S3.2.4's three toggles — Reject or Ignore per failure reason, defaulting to Reject.
 *
 * <p>The default is tested as a property of the record rather than of a constant, because that is
 * what makes a policy total: a reason nobody answered is Reject, whether it was left out of a menu,
 * out of a save written before it existed, or out of a test.
 */
class RejectPolicyTest {
	@Test
	void everyReasonDefaultsToReject() {
		for (RejectReason reason : RejectReason.values()) {
			assertEquals(Response.REJECT, RejectPolicy.DEFAULT.response(reason), reason + " defaults "
					+ "to something other than Reject (§S3.2.4)");
			assertTrue(RejectPolicy.DEFAULT.rejects(reason));
		}
	}

	/** A policy is total: an unanswered reason is filled in at construction, not at lookup. */
	@Test
	void aReasonLeftOutIsAnsweredAnyway() {
		RejectPolicy partial = new RejectPolicy(
				Map.of(RejectReason.NO_PLACEMENT_LOCATIONS, Response.IGNORE));

		assertEquals(RejectReason.values().length, partial.responses().size(),
				"a policy that does not answer for every reason has a reason with no answer");
		assertEquals(Response.IGNORE, partial.response(RejectReason.NO_PLACEMENT_LOCATIONS));
		assertEquals(Response.REJECT, partial.response(RejectReason.NO_ENTITY_DEFINITIONS));
		assertEquals(RejectPolicy.DEFAULT, new RejectPolicy(Map.of()),
				"the empty map is the shipped default and should be equal to it");
	}

	@Test
	void turningOneToggleLeavesTheOthers() {
		RejectPolicy policy = RejectPolicy.ignoring(RejectReason.NO_ENTITY_DEFINITIONS);

		assertFalse(policy.rejects(RejectReason.NO_ENTITY_DEFINITIONS));
		assertTrue(policy.rejects(RejectReason.NO_PLACEMENT_LOCATIONS));
		assertTrue(policy.rejects(RejectReason.NO_CONTROLLABLE_ENTITY));
		assertTrue(RejectPolicy.DEFAULT.rejects(RejectReason.NO_ENTITY_DEFINITIONS),
				"with() mutated the policy it was called on");
	}

	@Test
	void aPolicyIsNotAskedAboutNothing() {
		assertThrows(NullPointerException.class, () -> RejectPolicy.DEFAULT.response(null));
	}

	/**
	 * Which reasons another attempt could change the answer to. Reject means <em>regenerate</em>, so
	 * this is what separates a re-roll from a loop that founds worlds until the session ends.
	 */
	@Test
	void onlyTheTerrainReasonIsWorthAnotherAttempt() {
		assertTrue(RejectReason.NO_PLACEMENT_LOCATIONS.rerollable(),
				"sites are the seed's, so another attempt is a different answer");
		assertFalse(RejectReason.NO_ENTITY_DEFINITIONS.rerollable(),
				"which templates and peoples ship is the packs' answer and is the same every attempt");
		assertFalse(RejectReason.NO_CONTROLLABLE_ENTITY.rerollable());
	}
}
