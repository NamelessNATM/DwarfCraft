package com.dwarfcraft.sim.history;

/**
 * A founding the player put down (§S3.2.4).
 *
 * <p><b>Its own type, and not the {@link IllegalStateException} beside it</b>, because the two
 * unwind for opposite reasons and must not be caught together. {@link FoundingAttempts} throws
 * {@code IllegalStateException} when a Reject is set on a reason no attempt could satisfy: that is a
 * defect in the toggles or the packs, it is a bug report, and it should reach a crash log. This is a
 * player deciding they have watched enough attempts — nothing is wrong, nothing is to be fixed, and
 * what it deserves is the world-creation screen back rather than a stack trace.
 *
 * <p>Unchecked because the two places it passes through — a founding's year loop and the attempt
 * loop above it — are written to run a simulation and not to carry a control-flow answer up through
 * every signature between the abort and the caller that handles it.
 */
public final class FoundingAborted extends RuntimeException {
	private static final long serialVersionUID = 1L;

	private final int attemptIndex;

	public FoundingAborted(int attemptIndex) {
		super("the founding was abandoned by the player during attempt " + attemptIndex
				+ " (§S3.2.4)");
		this.attemptIndex = attemptIndex;
	}

	/** Which attempt was running when the player stopped it. {@code 0} on the first. */
	public int attemptIndex() {
		return attemptIndex;
	}
}
