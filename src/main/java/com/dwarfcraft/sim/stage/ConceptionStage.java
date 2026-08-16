package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.birth.BirthEnrolment;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.Conceptions;
import com.dwarfcraft.sim.birth.Expectant;
import com.dwarfcraft.sim.birth.Pregnancies;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.worklist.Resident;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A year of honouring what last year's sweep booked (§4.3): the second of the three hops, and the
 * one that takes the father's genes.
 *
 * <p><b>The re-validation is the design, not a safety check on the sweep</b> — the same statement
 * {@link FinalisationStage} makes about a promised marriage, and true here for the same reason. A
 * year is long enough for either party to die, to be widowed, to move, or to marry somebody else,
 * and the booking reserved nobody against any of it (§4.2). So the whole enrolment is run again,
 * from scratch, through the one place it is written: a condition asked at the sweep and forgotten
 * here would be exactly the bug the three-hop shape exists to make impossible.
 *
 * <p><b>Including that she is still married to the man the booking names.</b> A woman who was
 * widowed and remarried inside the year enrols perfectly well — as somebody else's wife. Conceiving
 * her booked child anyway would be the drain trusting the booking over the world, which is the one
 * thing it is here not to do.
 *
 * <p><b>The father's genes are snapshotted here, and this is the only place they are read</b>
 * (§4.3). He is resolvable today; by the birth he may be dead, and the snapshot is what makes that
 * not matter. Taking it at the sweep instead would have been a year too early — most bookings never
 * become conceptions — and taking it at the birth would have made a living father a precondition
 * for his own child.
 *
 * <p><b>Rows are selected by scope, never skipped by failure</b> (§A8.4). The queue is world state
 * and the drain runs from a scope, so a row this scope cannot see both ends of is not this scope's
 * to honour and is left where it is — which is also the whole of the evicted-region answer: the
 * booking outlives the region, and the region meets it in the year it came due when it comes back.
 * <b>Both ends</b>, because the snapshot needs the father's record and a child needs a father who
 * will resolve at the commit stage's ancestry check (§S7.5).
 *
 * <p><b>A booking is spent whether or not it becomes a pregnancy.</b> A selected row is dropped
 * before anything is decided about it, so a booking whose couple has come apart leaves the queue at
 * the re-validation and is never retried — a queue that kept it would be a sweep quietly waiting for
 * the world to change back.
 */
public final class ConceptionStage implements Stage {
	public static final String NAME = "conception";

	/** The list this stage steps, which is what makes it get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.RESIDENT);
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.STEP;
	}

	@Override
	public void run(StageContext context) {
		Conceptions conceptions = context.scope().conceptions();
		List<Conception> owed = conceptions.dueBy(context.year());

		if (owed.isEmpty()) {
			return;
		}

		Set<FigureId> inScope = new HashSet<>(context.scope().figures());
		WorkList<Resident> residents = context.lists().get(WorkListKeys.RESIDENT);

		// One index rather than a search per row, for the reason the sweep groups rather than filters:
		// a drain that walked the list per booking would cost bookings × residents in a pass that runs
		// for three centuries.
		Map<FigureId, Resident> byFigure = new HashMap<>();

		for (Resident resident : residents.members()) {
			byFigure.put(resident.life().figure(), resident);
		}

		Map<FigureId, FigureId> spouses = BirthEnrolment.spouses(context.scope().relations());
		Pregnancies pregnancies = context.scope().pregnancies();
		Races races = context.scope().races();
		int year = context.year();

		for (Conception booking : owed) {
			if (!inScope.contains(booking.mother()) || !inScope.contains(booking.father())) {
				continue;
			}

			conceptions.drop(booking.mother());

			Resident mother = byFigure.get(booking.mother());

			if (mother == null) {
				// Dead, or gone from every settlement in scope — two of the things a year is long
				// enough for, and neither of them an error (§4.3).
				continue;
			}

			Optional<Expectant> enrolled = BirthEnrolment.enrol(mother, spouses, byFigure, races);

			if (enrolled.isEmpty() || !enrolled.get().father().equals(booking.father())) {
				// Widowed, moved apart, or married to somebody else since. The enrolment answers all
				// four of its conditions again; the father check is what makes the answer be about
				// this booking rather than about her being eligible for some child.
				continue;
			}

			// §4.3's snapshot. Empty for a father whose people declares no trait, which is every
			// shipped race today (§D3) — a table with no rows, not a missing one.
			Genome fatherGenes = context.scope().book().genes(booking.father());

			pregnancies.conceive(
					Pregnancy.inTheComingYear(booking.mother(), booking.father(), fatherGenes, year));
		}
	}
}
