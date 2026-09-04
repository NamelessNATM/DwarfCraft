package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.FigureId;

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
 * why V4.1 is a gather and not a fill. {@link ByPositionArm} is where a dry search lands (§6); the
 * pick over what comes back is §10.1's and lands here beside this.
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
}
