package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.orientation.Attraction;
import com.dwarfcraft.sim.orientation.Orientations;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.sex.Sex;
import com.dwarfcraft.sim.sex.Sexes;

import java.util.Objects;
import java.util.Optional;

/**
 * Whether two figures may marry (§C2). Five conditions in execution order, any failure rejecting.
 *
 * <p>Pure: it reads the pair, their people's declared data and the link store, and writes nothing.
 * Two callers ask it — the proposal, which schedules a match up to a year out, and the finalisation,
 * which re-runs it from scratch on the day. That re-validation is the design rather than a safety
 * check bolted on (§3.1), which is why this is one function both call and not a check inlined at
 * either end.
 *
 * <h2>What it deliberately does not check</h2>
 *
 * <p><b>Whether either is already married.</b> DF's callers do that, not its gate, and the split is
 * kept: the proposal filters its candidate pools on the spouse link and the finalisation re-tests
 * it, so both carry the check and neither inherits it from here.
 *
 * <p><b>Whether either is alive.</b> Same reason — the pools are drawn from the living, and
 * finalisation re-tests it.
 *
 * <p><b>Location, of any kind.</b> No site, no region, no entity — DF's gate compares none either.
 * It does not have to: the scheduler draws both candidates from one site's pool (§3.1a), so a pair
 * that reaches this function is co-located before it is asked anything. A location check here would
 * be a second answer to a question the caller has already settled.
 *
 * <p><b>Ghosts, captives and slaves.</b> DF's gate tests all three. Nothing here writes their
 * inputs — there is no ghost flag, no crime system and no slavery — so they are absent rather than
 * present and inert. Invariant §10.7: this gate reads no field that has no writer.
 */
public final class MarriageGate {
	private MarriageGate() {
	}

	/** Whether {@code one} and {@code other} may marry in {@code year}. */
	public static boolean allows(FigureBook.Life one, FigureBook.Life other, Races races,
			Relations links, int year) {
		return refusal(one, other, races, links, year).isEmpty();
	}

	/**
	 * Why the pair may not marry, or empty if they may.
	 *
	 * <p>Order is DF's, and it is observable: a pair failing two conditions reports the first. It is
	 * not load-bearing for the answer — every condition is independent of every other — so a caller
	 * may read the reason for prose and must not read it as the only thing wrong with the pair.
	 *
	 * @throws IllegalArgumentException if both arguments name the same figure. Not a rejection: a
	 *     figure offered themselves is a scheduler that drew one person twice out of one pool, and
	 *     answering "no, they are too closely related" would leave that bug to be found by whoever
	 *     wondered why a site never grew
	 * @throws IllegalStateException if either figure is of a people {@code races} has no entry for.
	 *     The gate reads that people's adulthood threshold and both of its distributions; guessing
	 *     any of them would marry off children or invent an orientation for a race a pack removed
	 */
	public static Optional<Ineligibility> refusal(FigureBook.Life one, FigureBook.Life other,
			Races races, Relations links, int year) {
		Objects.requireNonNull(one, "one");
		Objects.requireNonNull(other, "other");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(links, "links");

		if (one.figure().equals(other.figure())) {
			throw new IllegalArgumentException("figure " + one.figure().display() + " was offered to "
					+ "itself as a match in year " + year);
		}

		Race oneRace = raceOf(one, races, year);
		Race otherRace = raceOf(other, races, year);

		// Orientation, cross-checked both ways. The axis is a property of the pair — two figures
		// either share a sex or they do not — but each reads their own flags on it, from their own
		// people's distribution, and both have to say yes. Interest is not assumed mutual.
		Sex oneSex = Sexes.derive(one.figure(), oneRace.sex());
		Sex otherSex = Sexes.derive(other.figure(), otherRace.sex());
		Attraction axis = oneSex == otherSex ? Attraction.SAME_SEX : Attraction.OTHER_SEX;

		if (!Orientations.derive(one.figure(), oneRace.orientation(), axis).marries()
				|| !Orientations.derive(other.figure(), otherRace.orientation(), axis).marries()) {
			return Optional.of(Ineligibility.ORIENTATION);
		}

		if (!one.race().equals(other.race())) {
			return Optional.of(Ineligibility.RACE);
		}

		// DF rejects the child and baby professions here. We have no caste and no profession that
		// means either, so the question is asked of the race's adulthood threshold instead — the
		// same threshold anything else asking "is this a child" reads, so nothing can disagree about
		// the boundary year. Past this point the two races are the same one.
		if (!oneRace.isAdult(one.ageIn(year)) || !otherRace.isAdult(other.ageIn(year))) {
			return Optional.of(Ineligibility.CHILD);
		}

		if (related(one.figure(), other.figure(), links)) {
			return Optional.of(Ineligibility.KIN);
		}

		// tolerance = max(10, younger figure's age / 2), and the gap has to be strictly inside it.
		// Young figures need close matching; a sixty-year-old gets thirty years of room. The gap is
		// a difference of birth years, which is the same number as the difference of their ages —
		// stated as birth years because that is the field, and because it needs no year to compute.
		int tolerance = Math.max(10, Math.min(one.ageIn(year), other.ageIn(year)) / 2);

		if (Math.abs(one.birthYear() - other.birthYear()) >= tolerance) {
			return Optional.of(Ineligibility.AGE_GAP);
		}

		return Optional.empty();
	}

	/**
	 * Whether either is the other's parent, or they share a parent.
	 *
	 * <p>One generation deep plus full and half siblings, and nothing wider: grandparents, aunts,
	 * nieces and cousins are not checked, in DF or here. It reads exactly the links §5.2 creates —
	 * through {@link Descent}, the one place that knows how descent is stored — so it is a no-op
	 * until births run and becomes real the moment they do.
	 */
	private static boolean related(FigureId one, FigureId other, Relations links) {
		Optional<FigureId> oneMother = Descent.mother(links, one);
		Optional<FigureId> oneFather = Descent.father(links, one);
		Optional<FigureId> otherMother = Descent.mother(links, other);
		Optional<FigureId> otherFather = Descent.father(links, other);

		return names(oneMother, other) || names(oneFather, other)
				|| names(otherMother, one) || names(otherFather, one)
				|| shared(oneMother, otherMother) || shared(oneFather, otherFather);
	}

	private static boolean names(Optional<FigureId> parent, FigureId figure) {
		return parent.isPresent() && parent.get().equals(figure);
	}

	/** Two parent links that are the same person. Two absences are not a shared parent. */
	private static boolean shared(Optional<FigureId> mine, Optional<FigureId> theirs) {
		return mine.isPresent() && mine.equals(theirs);
	}

	private static Race raceOf(FigureBook.Life life, Races races, int year) {
		return races.get(life.race()).orElseThrow(() -> new IllegalStateException("figure "
				+ life.figure().display() + " is of race " + life.race() + ", which this scope has "
				+ "no entry for in year " + year + "; the marriage gate reads that people's "
				+ "adulthood threshold and both of its distributions (§C2)"));
	}
}
