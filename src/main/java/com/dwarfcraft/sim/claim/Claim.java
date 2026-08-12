package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimId;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * Something somebody asserts about the world (§S12.1).
 *
 * <p>A claim is recorded separately from the world, and the world does not answer back. It may be
 * correct, stale, secondhand or an outright lie, and <b>nothing here says which</b> — there is no
 * accuracy field, no confidence, no verified flag, and adding one would be the mistake §S12.2 is
 * about. Adjudication is the player's, and it is the mechanic rather than a UI problem to be solved
 * with a truth indicator.
 *
 * <p>It follows that this record has no counterpart. There is no {@code Fact}, no {@code Truth} and
 * no belief/truth pair anywhere: where a system has ground truth, that truth is the ordinary
 * simulation record it already keeps — where a work actually is, who actually did the deed — and a
 * claim is simply a different, unprivileged statement about the same subject.
 *
 * <p><b>{@code asOf} is the year of the believed event, not the year the holder heard of it.</b> A
 * claim dated 300 says the crown was at that spot in 300, whoever is holding the belief and however
 * long the news took to reach them. That is what makes a stale map expressible: the claim is not
 * wrong, it is about an old state of the world, and only the holder's inability to know that makes
 * it interesting.
 *
 * <p>The year the holder acquired it is deliberately absent. Acquisition is a gate — it decides
 * whether a claim is usable yet, which {@link ClaimLedger#hear(Claim, int)} checks and then
 * discards. Storing it would invert the mechanic: two holders who heard the same news a decade apart
 * would hold different-looking beliefs about the same moment, and every reader downstream would have
 * to decide which of the two dates it meant.
 *
 * @param subject what this is about, and which aspect of it
 * @param asserted the answer this claim gives, typed by the subject's aspect
 * @param asOf the simulation year of the state of the world being asserted
 * @param holder who believes it
 */
public record Claim<T>(ClaimSubject<T> subject, T asserted, int asOf, HolderId holder)
		implements Statement {
	public Claim {
		Objects.requireNonNull(subject, "subject");
		Objects.requireNonNull(asserted, "asserted");
		Objects.requireNonNull(holder, "holder");
	}

	/** The aspect being claimed about — shorthand for {@code subject().aspect()}. */
	public ClaimType<T> aspect() {
		return subject.aspect();
	}

	@Override
	public SimId about() {
		return subject.about();
	}

	@Override
	public Identifier aspectId() {
		return subject.aspect().id();
	}

	@Override
	public String toString() {
		return "Claim[" + holder + " says " + subject + " is " + asserted
				+ ", as of year " + asOf + "]";
	}
}
