package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.id.FigureId;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a conception waits between the pass that made it and the pass that delivers it (§4.3).
 *
 * <p>The second of the two stores the three hops need, and the same shape as {@link Conceptions}
 * next to it — because the reason is the same one. <b>A pregnancy is world state, not figure
 * state.</b> Regions are evictable, and a couple can be evicted between the conception and the
 * birth; the birth still fires because nothing about the pregnancy was ever written on either of
 * them. Nothing here is a field on the mother.
 *
 * <p>Two implementations, exactly as the booking store has: {@link PregnancyBook} is what a region's
 * pass conceives into, and {@link PregnancyQueue} is what the commit stage installs it into.
 */
public interface Pregnancies {
	/**
	 * Records a conception. Idempotent per mother: a pass run twice over the same year conceives one
	 * child, and the earlier record survives — a second write claiming a later due year would push a
	 * birth back by being retried.
	 */
	void conceive(Pregnancy pregnancy);

	/** Every pregnancy waiting, in the order they were conceived. */
	List<Pregnancy> all();

	/**
	 * Forgets {@code mother}'s pregnancy, and answers whether there was one.
	 *
	 * <p>The birth drain's half of §4.3, and the only removal there is. A pregnancy is spent by the
	 * pass it was owed to whether or not it becomes a child: one whose mother has died or left every
	 * settlement in scope is not retried next year, because a queue that kept it would be a birth
	 * waiting for the world to change back.
	 */
	boolean drop(FigureId mother);

	/**
	 * Every pregnancy owed by {@code year} — due in it, or in a year the asking scope has already
	 * run.
	 *
	 * <p><b>{@code year} is the asking scope's, never the world's</b> (§A2), and <b>owed by rather
	 * than owed in</b>, both for the reasons {@link Conceptions#dueBy} states: a scope drains in its
	 * own order and nothing here expires a row, because the re-validation is what disposes of one the
	 * world has moved past and it can only do that if the row reaches it.
	 */
	default List<Pregnancy> dueBy(int year) {
		List<Pregnancy> owed = new ArrayList<>();

		for (Pregnancy pregnancy : all()) {
			if (pregnancy.dueIn() <= year) {
				owed.add(pregnancy);
			}
		}

		return List.copyOf(owed);
	}

	/** A scope where nobody is expecting. What a tier with no store answers, rather than a null. */
	static Pregnancies none() {
		return new Pregnancies() {
			@Override
			public void conceive(Pregnancy pregnancy) {
			}

			@Override
			public List<Pregnancy> all() {
				return List.of();
			}

			@Override
			public boolean drop(FigureId mother) {
				return false;
			}
		};
	}
}
