package com.dwarfcraft.sim.actor;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * What kind of actor a figure is (§A3): a beast, a civilized actor, a plotter.
 *
 * <p>Not what they <em>are</em> — a category is not a race, a profession or a personality. It is the
 * standing that decides which work-list the actor step steps them on, and it changes: DF's
 * night-creature promotion moves a figure out of the civilized actors and into the beasts, and
 * nothing about the person's record changes when it happens.
 *
 * <p>An {@link Identifier} rather than an enum for the same reason race and profession are: the
 * table is a naming site, not a closed set of behaviours, and nothing that reads a category
 * switches on which one it is.
 */
public record ActorCategory(Identifier id) {
	public ActorCategory {
		Objects.requireNonNull(id, "id");
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
