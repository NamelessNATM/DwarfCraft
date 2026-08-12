package com.dwarfcraft.sim.actor;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListProducer;
import com.dwarfcraft.sim.worklist.WorkListScope;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Fills one actor work-list from the roster (§A3): the figures in scope holding one category.
 *
 * <p>This is the whole of "the list is the yearly snapshot of that state within scope". It reads
 * durable standings and the scope's own figures, and holds nothing between calls — so a figure
 * promoted from civilized actor to beast turns up on {@code beast} and is absent from
 * {@code civ_actor} at the next rebuild, with no removal call anywhere, because both lists were
 * derived afresh from the one field that changed.
 *
 * <p><b>The dead are not actors.</b> A standing is durable and nothing revokes it — §A3 is explicit
 * that the way out of the cast is death, which takes a figure out of scope rather than out of the
 * roster. So the filter belongs here, in the yearly snapshot, and it is what stops the actor step
 * from hunting a beast some earlier year already killed. The quota then finds the region short and
 * replaces them (§A6), which is how a cast survives three centuries of mortality.
 *
 * <p>One producer per list rather than one that fills all three. Each is registered against its own
 * key, so a fourth category is a fourth registration and no edit to these — which is the
 * "adding a list touches no existing stage" property being real rather than claimed.
 *
 * <p>Emission order follows the scope's figure order, which is deterministic and biased. §A5's
 * shuffle is what removes the bias; sorting here would only hide it.
 */
public record ActorListProducer(WorkListKey<FigureId> produces, ActorCategory category)
		implements WorkListProducer<FigureId> {
	public ActorListProducer {
		Objects.requireNonNull(produces, "produces");
		Objects.requireNonNull(category, "category");
	}

	/** The three shipped actor lists, bound to the three shipped categories. */
	public static List<ActorListProducer> standard() {
		return List.of(
				new ActorListProducer(WorkListKeys.BEAST, ActorCategories.BEAST),
				new ActorListProducer(WorkListKeys.CIV_ACTOR, ActorCategories.CIV_ACTOR),
				new ActorListProducer(WorkListKeys.PLOTTER, ActorCategories.PLOTTER));
	}

	@Override
	public Collection<FigureId> produce(WorkListScope scope, int year) {
		ActorRoster roster = scope.actors();

		if (roster.isEmpty()) {
			return List.of();
		}

		FigureBook book = scope.book();
		List<FigureId> members = new ArrayList<>();

		// Walks the scope's figures rather than the roster: a standing recorded for someone who is
		// not in scope belongs to another region's pass, and putting them on this list would have a
		// region act on a figure it cannot see (§A1).
		for (FigureId figure : scope.figures()) {
			if (roster.isIn(figure, category, year) && !book.isDead(figure)) {
				members.add(figure);
			}
		}

		return members;
	}

	@Override
	public String toString() {
		return "ActorListProducer[" + category + " -> " + produces + "]";
	}
}
