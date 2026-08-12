package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimId;

import java.util.Objects;

/**
 * What a claim is about: a thing, and one aspect of it.
 *
 * <p>The thing is an id (§S2.1) and may be anything the world can name — a figure, an artifact's
 * work, a site. Whether it still exists is not this record's problem: a rumour about a person who
 * died two centuries ago is an ordinary claim, and the subject resolving to a stub or to nothing is
 * exactly the case the ledgers already answer without failing.
 *
 * <p>Generic in the asserted type so that a claim and its subject cannot disagree about what kind
 * of answer is being given. "Where is X" and "who is X" are different subjects even for the same
 * X, which is what lets one holder be right about one and wrong about the other.
 */
public record ClaimSubject<T>(SimId about, ClaimType<T> aspect) {
	public ClaimSubject {
		Objects.requireNonNull(about, "about");
		Objects.requireNonNull(aspect, "aspect");
	}

	@Override
	public String toString() {
		return aspect.id() + " of " + about.display();
	}
}
