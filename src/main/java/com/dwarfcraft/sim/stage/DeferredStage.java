package com.dwarfcraft.sim.stage;

import java.util.Objects;

/**
 * A declared stage whose system does not exist yet (§A4.1). It occupies its slot and does nothing.
 *
 * <p><b>Declared, not omitted.</b> A stage's position fixes what has run before it and what has
 * not, and its name addresses its random stream. Leaving the slot out until the system arrives
 * would mean that inserting it later shifts every stage after it and re-rolls their streams, which
 * is the same argument §E3 makes for its reserved belief tier: the cost of holding a place is
 * nothing, and the cost of taking one back is every save written in between.
 *
 * <p>{@code pending} says what will fill it. It is not documentation for its own sake — the failure
 * this class invites is somebody deleting an empty stage as dead code, and the field is the answer
 * to "what is this for" at the point where that decision gets made.
 */
public record DeferredStage(String name, StagePhase phase, String pending) implements Stage {
	public DeferredStage {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(phase, "phase");
		Objects.requireNonNull(pending, "pending");

		if (pending.isBlank()) {
			throw new IllegalArgumentException("deferred stage " + name + " does not say what is "
					+ "pending; an empty stage with no reason reads as dead code");
		}
	}

	/**
	 * Nothing, by design. Not a stub and not a to-do: a world with no economy has no economy sweep,
	 * and this is what that looks like from inside the machine.
	 */
	@Override
	public void run(StageContext context) {
	}

	@Override
	public String toString() {
		return "DeferredStage[" + name + ", pending " + pending + "]";
	}
}
