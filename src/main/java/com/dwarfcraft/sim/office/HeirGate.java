package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.race.Races;

import java.util.Objects;

/**
 * Whether one descendant may take the seat, as the heir arm's walk asks it (§6.2, §1.6).
 *
 * <p>One predicate, held at arm's length for the reason {@link SeatFill} holds the arms: the walk is
 * a shape — seed, stamp, gather, test, exit — and <b>every one of its four properties is a property
 * of the walk rather than of the gates</b>. A dead child is consumed because the stamp precedes the
 * liveness test; a disqualified child's children are examined and a qualifying child's are not
 * because of where the two branches push; children and grandchildren never share a candidate set
 * because of where the exit sits. None of that changes if the gate list gains a fifth gate or loses
 * one, and none of it is observable through a walk driven by the real gates: {@link CandidateGates}
 * refuses a child, a stranger and a priest, so a fixture built on it fails a candidate for reasons
 * the assertion cannot separate from the reason it is testing. A test predicate that refuses a
 * marked figure and nothing else exercises the four properties exactly.
 *
 * <p>{@link #declared} is the production binding and it lives here so there is one of it. The
 * by-position requirement is waived — the heir arm passes none (§1.5) — and liveness is not asked
 * here at all, because the walk tests it itself, after the stamp, which is an ordering the gate list
 * has no way to express.
 */
@FunctionalInterface
public interface HeirGate {
	/** Whether {@code candidate} may take the seat being filled. */
	boolean admits(Candidate candidate);

	/**
	 * The gate list of §6.2, run for {@code opening} with the by-position requirement waived — what
	 * the heir arm is handed in a real pass.
	 *
	 * <p>Bound once per opening rather than per candidate, because the seat, the year and the
	 * entity's mid-pass seat list are the same for every figure the walk reaches: a lineage of forty
	 * people is forty gate runs against one opening, and a seam that took the opening per call would
	 * be forty chances to pass a different one.
	 */
	static HeirGate declared(Opening opening, Races races, Offices offices) {
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(offices, "offices");

		return candidate -> CandidateGates.admits(candidate, opening, races, offices);
	}
}
