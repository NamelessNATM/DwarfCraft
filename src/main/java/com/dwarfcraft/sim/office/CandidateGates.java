package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The gate list (§6.2): whether one figure may take one seat, in one year.
 *
 * <p>Pure, like {@link com.dwarfcraft.sim.marriage.MarriageGate}, and for the same reason — it has
 * several callers and they must not each carry a copy. <b>The heir arm runs it per candidate, and
 * so does tier 1 (§2.4)</b>; tier 2's pool builder takes the fast path, which never calls a
 * predicate at all (§7.2), so a real world reaches this through the arms and nowhere else. Nothing
 * here draws, reads a roster, or writes.
 *
 * <h2>Four gates run, five are declared absent, and the difference is the point</h2>
 *
 * <p>DF's predicate has nine. <b>Sex requirement, creature list and class list are declared by
 * nothing in vanilla</b> — the census is in the guard beside this one — so building them would be
 * building three branches no world takes. <b>The ghost bit and the active curse have no writer
 * here</b>: there are no ghosts and no curses in this tree, and §10.7's rule is that a gate reads
 * no field that has no producer. All five are listed in succession.md §9 with what re-arms them,
 * so that absent-by-decision and absent-by-oversight stay distinguishable.
 *
 * <p>What is left is four, and each has a producer already writing its input: an age against a
 * people's declared adulthood, a profession the mint wrote, a membership the founding wrote, and a
 * precedence the office template declares.
 *
 * <h2>Liveness is not a gate, here or in DF</h2>
 *
 * <p>The heir arm tests it itself, <em>after</em> stamping the figure so that a dead child is
 * consumed rather than revisited through another path (§6), and the residue tiers draw their pool
 * from the living. A liveness gate here would be a second answer in a third place, and the arm that
 * needs the stamp ordering would still have to keep its own.
 *
 * <h2>The by-position requirement is an argument because only one caller has one</h2>
 *
 * <p>It is absent in the heir arm and in both residue tiers, and the by-position arm is the one
 * thing that passes it (§1.5). That is why there are two entry points rather than a nullable
 * parameter: <b>waived and declared-and-empty are different states and they have opposite
 * outcomes</b>. Waived admits everybody who passed the other four; a source that names no offices
 * admits nobody, which is exactly what an office declaring no by-position token does in DF, in 24
 * of its 30 cases.
 */
public final class CandidateGates {
	private CandidateGates() {
	}

	/** Whether {@code candidate} may take {@code opening}, with the by-position requirement waived. */
	public static boolean admits(Candidate candidate, Opening opening, Races races, Offices offices) {
		return refusal(candidate, opening, races, offices).isEmpty();
	}

	/**
	 * The gate that refused {@code candidate}, or empty if every one of them passed. The
	 * by-position requirement is waived: this is the heir arm's call and both residue tiers' (§1.5).
	 *
	 * <p>Order is DF's, and it is observable — a candidate failing two gates reports the first — but
	 * it is not load-bearing for the answer, because every gate reads facts no other gate reads.
	 * {@link Gate#STRIPPED_RECORD} is the one exception and is therefore first: it is not a gate of
	 * DF's but the state in which none of the others can be asked.
	 *
	 * @throws IllegalStateException if the candidate is of a people {@code races} has no entry for.
	 *         The child gate reads that people's adulthood threshold, and a guessed one crowns
	 *         children — the same refusal {@code MarriageGate} makes, for the same reason
	 */
	public static Optional<Gate> refusal(Candidate candidate, Opening opening, Races races,
			Offices offices) {
		return refusal(candidate, opening, races, offices, Optional.empty());
	}

	/**
	 * The same list with the by-position requirement declared: {@code source} is the offices the
	 * position names, and the candidate must currently hold one of them.
	 *
	 * <p>The by-position arm's entry point (V4.3), and nothing else calls it. <b>An empty
	 * {@code source} admits nobody</b>, and that is the shipped world: no office template names one,
	 * so the arm is built and refuses everybody who reaches it. An arm that was absent rather than
	 * empty would change what happens when the heir search comes up dry (§6).
	 */
	public static Optional<Gate> refusal(Candidate candidate, Opening opening, Races races,
			Offices offices, Set<Identifier> source) {
		return refusal(candidate, opening, races, offices,
				Optional.of(Set.copyOf(Objects.requireNonNull(source, "source"))));
	}

	private static Optional<Gate> refusal(Candidate candidate, Opening opening, Races races,
			Offices offices, Optional<Set<Identifier>> source) {
		Objects.requireNonNull(candidate, "candidate");
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(offices, "offices");

		// Exhaustive without a default, which is the sanctioned form of this branch (§S2.3): a third
		// shape must fail to compile here rather than fall through the gates that read a record's
		// fields. An instanceof chain would have let it pass.
		Optional<Figure> known = switch (candidate.figure()) {
			case Figure record -> Optional.of(record);
			case Tombstone stub -> Optional.empty();
		};

		if (known.isEmpty()) {
			return Optional.of(Gate.STRIPPED_RECORD);
		}

		Figure figure = known.get();
		EntityId entity = opening.seat().entity();

		// DF refuses the child and baby professions. We have neither, and childhood is an age
		// against the people's own threshold — the same one the marriage gate reads, so the two
		// cannot come to disagree about the boundary year (ActorDrafts.UNEXPLAINED's note).
		if (!peopleOf(figure, races, opening).isAdult(figure.ageIn(opening.year()))) {
			return Optional.of(Gate.CHILD);
		}

		if (ReligiousProfessions.includes(figure.profession()) && !isReligion(entity)) {
			return Optional.of(Gate.RELIGIOUS_PROFESSION);
		}

		// DF asks for a member link to the parent civilization when the office is hereditary. A
		// government here holds no reference to the civilization it was derived from (§S3.5.1), so
		// the entity asked about is the one whose seat this is — which for a civilization is the
		// same question, and for a site government is the roster the founding actually wrote. The
		// parent walk re-arms on a parent link, and nothing scans for one.
		if (!candidate.belongsTo(entity)) {
			return Optional.of(Gate.MEMBERSHIP);
		}

		if (outranked(candidate, opening, offices)) {
			return Optional.of(Gate.PRECEDENCE);
		}

		if (source.isPresent() && !holdsOneOf(candidate, opening, source.get())) {
			return Optional.of(Gate.BY_POSITION);
		}

		return Optional.empty();
	}

	/**
	 * Whether the candidate already holds an office of this entity that the target does not outrank
	 * — at or above the seat's own precedence, so taking it would not be moving up (§7.4).
	 *
	 * <p>Read off {@link Opening#seats()}, which is this entity's seats <b>as they stand at this
	 * point in the pass</b>: somebody the drain seated three entries ago holds an office now, and a
	 * list captured at the start of the pass would have missed it. An office held in another entity
	 * is not reachable from here and is not reachable from the pass either — a promotee's other seat
	 * is resigned by that entity's own step (V2.3, §5) — so this is the same reach the vacate has
	 * and not a narrower one.
	 *
	 * <p>A seat of an office the table cannot resolve refuses nobody: a dangling id is an absence
	 * and an absence holds no position on precedence (§S3.6.3). It is the degrade the whole tree
	 * makes, stated here because the alternative — treating an unknown office as senior — would
	 * quietly freeze promotion in any world whose pack dropped an office.
	 */
	private static boolean outranked(Candidate candidate, Opening opening, Offices offices) {
		for (Seat seat : opening.seats()) {
			if (!seat.current().map(candidate.id()::equals).orElse(false)) {
				continue;
			}

			Optional<Office> held = offices.get(seat.office());

			if (held.isPresent() && !opening.office().outranks(held.get())) {
				return true;
			}
		}

		return false;
	}

	/** Whether the candidate currently sits in one of the offices the position names (§6). */
	private static boolean holdsOneOf(Candidate candidate, Opening opening, Set<Identifier> source) {
		for (Seat seat : opening.seats()) {
			if (seat.current().map(candidate.id()::equals).orElse(false)
					&& source.contains(seat.office())) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Whether the entity being filled is a religion, which is the exception the profession gate
	 * carries: a priest is refused the offices of a polity and is exactly who a religion's own
	 * offices are for.
	 *
	 * <p><b>A god is what a religion is in this tree.</b> It is the entity a worship link names
	 * (§59.7) and the only kind of entity a figure belongs to that is not a polity. Nothing steps a
	 * deity as a {@link Polity} today, so the branch is unreachable and it is written anyway — an
	 * exception that is absent rather than false is a gate that would refuse every candidate for
	 * every seat a religion ever declares, silently, on the day one does.
	 *
	 * <p><b>Package-private rather than private, because {@link RosterTier} asks the same question
	 * and must not answer it differently.</b> That tier runs no gate list — its fast path never
	 * calls a predicate (§7.2) — but the profession exclusion it does run turns on this exact word,
	 * and two readings of what a religion is would make a priest eligible on one path and refused on
	 * the other for the same seat. The filter is duplicated on purpose; the definition is not.
	 */
	static boolean isReligion(EntityId entity) {
		return entity instanceof DeityId;
	}

	private static Race peopleOf(Figure figure, Races races, Opening opening) {
		return races.get(figure.race()).orElseThrow(() -> new IllegalStateException("candidate "
				+ figure.id().display() + " is of race " + figure.race() + ", which this scope has no "
				+ "entry for in year " + opening.year() + "; the child gate reads that people's "
				+ "adulthood threshold, and guessing it seats children in " + opening.office().id()));
	}
}
