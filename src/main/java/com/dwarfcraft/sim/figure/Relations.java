package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Who knows whom (§A4 stage 8). The actor step's write surface for relationships.
 *
 * <p>Recording is idempotent per pair: two actors who meet again in a later year do not acquire a
 * second relationship, they keep the one they have. That is what makes a three-century pass produce
 * a web of bonds rather than a list of every year anybody stood next to anybody.
 */
public interface Relations {
	/**
	 * Records that {@code one} and {@code other} are {@code kind} to each other, from {@code year}.
	 * Does nothing if they already know each other — the first meeting is the one that counts.
	 */
	void relate(FigureId one, FigureId other, Identifier kind, int year);

	/** Every relationship recorded, oldest first. */
	List<Relationship> all();

	/** Everyone {@code figure} knows. */
	List<Relationship> of(FigureId figure);

	/** A scope where nobody meets anybody. */
	static Relations none() {
		return new Relations() {
			@Override
			public void relate(FigureId one, FigureId other, Identifier kind, int year) {
			}

			@Override
			public List<Relationship> all() {
				return List.of();
			}

			@Override
			public List<Relationship> of(FigureId figure) {
				return List.of();
			}
		};
	}
}
