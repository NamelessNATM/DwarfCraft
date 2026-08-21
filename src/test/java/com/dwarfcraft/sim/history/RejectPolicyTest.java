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
				Map.of(RejectReason.NO_CONTROLLABLE_ENTITY, Response.IGNORE));

		assertEquals(RejectReason.values().length, partial.responses().size(),
				"a policy that does not answer for every reason has a reason with no answer");
		assertEquals(Response.IGNORE, partial.response(RejectReason.NO_CONTROLLABLE_ENTITY));
		assertEquals(Response.REJECT, partial.response(RejectReason.NO_ENTITY_DEFINITIONS));
		assertEquals(RejectPolicy.DEFAULT, new RejectPolicy(Map.of()),
				"the empty map is the shipped default and should be equal to it");
	}

	@Test
	void turningOneToggleLeavesTheOthers() {
		RejectPolicy policy = RejectPolicy.ignoring(RejectReason.NO_ENTITY_DEFINITIONS);

		assertFalse(policy.rejects(RejectReason.NO_ENTITY_DEFINITIONS));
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
	 *
	 * <p><b>None of them, since F1.2, and that is the assertion.</b> The only re-rollable reason was
	 * {@code NO_PLACEMENT_LOCATIONS}, and it was raisable only because our seat pool was exclusive;
	 * DF crowds a region rather than excluding anybody, so the state it described no longer exists and
	 * the reason was deleted with it ({@link CivSeats}). What is left is the packs' answer twice over,
	 * identical on every attempt from the first to the ten-thousandth.
	 *
	 * <p>So the re-roll loop is built, handled and unreachable — {@link FoundingAttempts} refuses a
	 * Reject on every reason there is. That is the same posture
	 * {@link RejectReason#NO_CONTROLLABLE_ENTITY} has as a reason nothing raises, and this test is
	 * what will notice when a seed-decided reason arrives to make it live again.
	 */
	@Test
	void noReasonIsWorthAnotherAttemptAnyMore() {
		for (RejectReason reason : RejectReason.values()) {
			assertFalse(reason.rerollable(), reason + " is re-rollable, so a Reject on it re-rolls; "
					+ "if that is deliberate, FoundingAttempts' unreachable-loop note is now wrong");
		}

		assertFalse(RejectReason.NO_ENTITY_DEFINITIONS.rerollable(),
				"which templates and peoples ship is the packs' answer and is the same every attempt");
	}
}
