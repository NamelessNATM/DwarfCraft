package com.dwarfcraft.sim.sizing;

import java.util.Objects;

/**
 * A number the sizing model refused to give, and why.
 *
 * <p>A cap exists so that a clamp is never silent. Asking for a world for a thousand players and
 * quietly receiving the same world as someone who asked for two hundred is the failure mode this
 * record exists to prevent: the menu shows the cap beside the derived numbers, so the player learns
 * that the dial stopped moving and what stopped it, rather than concluding the estimate is broken.
 *
 * <p>Carried as data rather than logged, because the audience is a player reading a screen and not
 * an operator reading a console.
 */
public record SizingCap(String knob, String asked, String used, String reason) {
	public SizingCap {
		Objects.requireNonNull(knob, "knob");
		Objects.requireNonNull(asked, "asked");
		Objects.requireNonNull(used, "used");
		Objects.requireNonNull(reason, "reason");
	}

	/** One line, as the menu and {@code /dwarfcraft sizing} both print it. */
	public String describe() {
		return knob + ": asked for " + asked + ", using " + used + " — " + reason;
	}
}
