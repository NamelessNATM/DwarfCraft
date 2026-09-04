package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The heir arm of the declared-rule function (§60.4, §6, §1.6): the seat goes to a descendant of the
 * person who left it.
 *
 * <p>The first of the two arms, taken when a departing holder exists <em>and</em> the office declares
 * hereditary succession. What it does is a breadth-first walk down the departing holder's line that
 * stops at the first generation with anybody in it — and the walk is the whole of the arm, which is
 * why the walk is a {@link #gather} and the {@link #fill} beside it is only the pick over what it
 * answers with — and, when it answers with nobody, the fall-through into {@link ByPositionArm}.
 *
 * <h2>Generation at a time, and it stops at the first one that answers</h2>
 *
 * <p>Generation 0 is the departing holder alone. Their children are examined; whoever passes the
 * gate list accumulates, whoever fails it contributes their own children to generation 2, and
 * <b>the walk returns the moment a generation produced anybody</b>. So the answer is a set of
 * children, or a set of grandchildren, and never a set holding both — a king's eligible son is not
 * weighed against his ineligible brother's eligible daughter, because the daughter is never reached.
 * The descendants of the children who <em>qualified</em> are never examined at all: only the failures
 * are expanded, which is what makes the search a fall-through down the line rather than a scan of the
 * whole dynasty.
 *
 * <p>That is DF's shape rather than a simplification of it, and the difference it makes is not
 * academic: a full-tree walk would produce a pool of dozens for a founder's line three centuries in,
 * and a uniform draw over that pool is a great-great-grandchild taking a throne past a living son.
 *
 * <h2>The stamp goes on before the liveness test, and that ordering is the finding</h2>
 *
 * <p>Every figure the walk reaches is stamped the instant it is reached — before it is resolved,
 * before it is asked whether it is alive, before the gates run. So <b>a dead child is consumed</b>:
 * it is spent out of the search, and a second path to the same person — the other parent's line, a
 * cousin marriage, any lineage that converges — finds it already stamped and does not reconsider it.
 * Stamping after the liveness test would make the same person reachable again through the second
 * path, and a walk whose answer depends on how many ways down the tree happen to reach somebody is
 * not reproducible in the way §11's parity census needs.
 *
 * <p><b>A dead figure contributes nothing, their own children included.</b> The two dispositions
 * §1.6 records are "passed the gates" and "failed the gates", and a dead child reaches neither: it
 * is skipped where it stands. The line through a predeceased child is therefore cut rather than
 * walked around, which is a real behaviour and a stated reading of the finding rather than an
 * incidental one — it re-arms on a reading of DF that queues the dead's children, and the walk would
 * change in one branch.
 *
 * <p>A figure the world cannot produce at all is skipped the same way: an absence is the drain's own
 * degrade (§S2.3, {@link Candidates#at}), not a person to search from and not a reason to abort an
 * entity's year.
 *
 * <h2>Both seams exist because both are how the walk is testable</h2>
 *
 * <p>{@link Lineage} is the tree and {@link HeirGate} is the predicate, and neither is reached
 * directly here. The gate seam is the load-bearing one: the four properties above are properties of
 * the walk, and a fixture driving them through the real gate list fails candidates for reasons the
 * assertion cannot tell apart from the reason under test (§6.2 refuses a child, a stranger, a priest
 * and an officeholder). {@link HeirGate#declared} is the production binding, and it is one line.
 */
public final class HeirArm {
	private HeirArm() {
	}

	/**
	 * The generation of {@code departing}'s descendants the search stops at: everybody in it that
	 * {@code gate} admits, in the order the lineage stands in.
	 *
	 * <p>Empty when the line runs out, when every generation of it was refused, and when the
	 * departing holder had no children at all — one answer for the three, because they are the same
	 * outcome for the caller: the seat falls through to the by-position arm (§1.6), which is a
	 * fall-through rather than a return to the pass.
	 *
	 * @param departing the holder who left the seat, supplied by the vacate's last-holder field
	 *        (§1.7). Seeded into the frontier and stamped with it, so the search reads their line and
	 *        never offers the seat back to them
	 * @param candidates how an id becomes somebody the gate can be asked about, and where the
	 *        liveness this walk tests is read
	 * @param lineage the child links, read and never written
	 * @param gate the gate list of §6.2 with the by-position requirement waived
	 */
	public static List<FigureId> gather(FigureId departing, Candidates candidates, Lineage lineage,
			HeirGate gate) {
		Objects.requireNonNull(departing, "departing");
		Objects.requireNonNull(candidates, "candidates");
		Objects.requireNonNull(lineage, "lineage");
		Objects.requireNonNull(gate, "gate");

		// The stamp is the whole of the deduplication and it covers the seed: a lineage that loops
		// back to the departing holder is refused where descent is written (Descent#record), and a
		// walk that relied on that refusal for its own termination would be one bound by another
		// file's guard.
		Set<FigureId> stamped = new LinkedHashSet<>();
		stamped.add(departing);

		List<FigureId> frontier = List.of(departing);

		while (!frontier.isEmpty()) {
			List<FigureId> admitted = new ArrayList<>();
			List<FigureId> next = new ArrayList<>();

			for (FigureId parent : frontier) {
				for (FigureId child : lineage.childrenOf(parent)) {
					// Before the resolve, before the liveness test, before the gates. Everything the
					// class doc says about a dead child being consumed is this line being first.
					if (!stamped.add(child)) {
						continue;
					}

					Optional<Candidate> resolved = candidates.at(child);

					if (resolved.isEmpty() || resolved.get().figure().isDead()) {
						continue;
					}

					// The only two dispositions there are: the qualifying are the answer and are
					// never expanded, the refused are expanded and are never the answer.
					(gate.admits(resolved.get()) ? admitted : next).add(child);
				}
			}

			if (!admitted.isEmpty()) {
				return List.copyOf(admitted);
			}

			frontier = next;
		}

		return List.of();
	}

	/**
	 * Who takes {@code opening} by descent, or whoever the by-position arm answers with (§6, §10.1).
	 *
	 * <p>The whole of the arm as a caller sees it: {@link #gather} down the line, then the pick over
	 * the generation it stopped at. <b>The empty gather is not returned.</b> A line that ran out, a
	 * line every generation of which was refused and a holder who had no children at all are one
	 * outcome, and that outcome is the by-position arm rather than an answer to the caller — the
	 * fall-through §1.6 records, which is why {@link ByPositionArm} was built before the pick that
	 * needs it. A {@code fill} that handed the emptiness back would make the choice between the arms
	 * a thing two callers each get to make, and the second one to be written would make it
	 * differently.
	 *
	 * <h2>The pick spends what §10 says and nothing more</h2>
	 *
	 * <p>One candidate is taken deterministically and <b>consumes no draw at all</b>, which is DF's
	 * {@code n <= 1} branch never reaching the generator rather than an optimisation of a uniform
	 * draw over one. More than one is a uniform draw over the whole generation, never a score and
	 * never the eldest: a generation is walked whole before the exit is tested precisely so that two
	 * qualifying grandchildren are two candidates. This is the same rule the by-position arm and the
	 * cascade's tiers are written to, in the third of the three places it applies, because §11's
	 * draw-count parity is one measurement across all of them — a world where every seat has exactly
	 * one candidate must consume no randomness in this pass.
	 *
	 * @param opening the seat being filled, which the pick itself never reads: it is the gate's
	 *        binding (§6.2) and the by-position arm's pool, both of which the caller has already
	 *        settled by handing them in
	 * @param departing the holder who left the seat. Present by argument type rather than optional,
	 *        because the absence of one is not this arm's case at all — a seat nobody ever held and a
	 *        holder the ledger has forgotten are by-position openings, and the bit that says so is
	 *        the caller's (§4.3)
	 * @param candidates how an id becomes somebody the gate can be asked about, shared with the
	 *        fall-through so a figure resolves the same way in both arms
	 * @param lineage the child links, read and never written
	 * @param gate the gate list of §6.2 with the by-position requirement waived — the walk's, and not
	 *        the one the fall-through runs, which declares the requirement instead
	 * @param races what the by-position arm's gate list reads adulthood off
	 * @param offices the office table the by-position source is resolved through
	 * @param random spent on a heir pool of more than one, and otherwise handed to the fall-through
	 *        unspent. One stream across both arms, because the two are one arm from §10's side: the
	 *        seat is filled once and the draws it costs are the seat's
	 * @return the successor, or empty — which is the by-position arm's own empty and leaves the seat
	 *         for the residue cascade in this same pass (§7)
	 */
	public static Optional<FigureId> fill(Opening opening, FigureId departing, Candidates candidates,
			Lineage lineage, HeirGate gate, Races races, Offices offices, RandomSource random) {
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(offices, "offices");
		Objects.requireNonNull(random, "random");

		List<FigureId> heirs = gather(departing, candidates, lineage, gate);

		// Not a return of empty. The dry search is the by-position arm's opening (§1.6), and the
		// stream goes with it unspent.
		if (heirs.isEmpty()) {
			return ByPositionArm.fill(opening, candidates, races, offices, random);
		}

		// §10.1, written the same way it is written in ByPositionArm#fill: a single candidate never
		// reaches the generator, so a world of single candidates measures against zero.
		return Optional
				.of(heirs.size() == 1 ? heirs.getFirst() : heirs.get(random.nextInt(heirs.size())));
	}
}
