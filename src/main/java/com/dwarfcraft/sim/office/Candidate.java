package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.history.EntityLinkKind;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;

import java.util.List;
import java.util.Objects;

/**
 * Somebody an arm is about to offer a seat to, as {@link CandidateGates} reads them (§6.2).
 *
 * <p>Two things, because the gate list reads two: what the ledger answered with, and what the
 * history says this person is to the entities they are tied to. The links are not on the record —
 * {@link FigureEntityLink} is a separate table read by {@code linksOf} — so a gate list handed only
 * a {@link FigureView} could not ask the membership question at all, and one handed the pair
 * loosely could be handed somebody else's links.
 *
 * <p><b>That mismatch is what the constructor refuses.</b> A candidate assembled out of one
 * figure's record and another's memberships is a stranger who passes the member gate, which is a
 * bug with no line of code to point at: every gate answers correctly, about two different people.
 *
 * @param figure the record or the stub. Resolution never fails and may return less (§S2.3), and
 *        what comes back decides how much of this list can be answered at all —
 *        {@link Gate#STRIPPED_RECORD}
 * @param links every entity tie this figure holds, in the order the history keeps them. The whole
 *        list rather than the memberships, because the kind is what distinguishes belonging to a
 *        polity from worshipping a god and a filter applied before the gate would be the kind read
 *        somewhere the gate could not see it (§59.7)
 */
public record Candidate(FigureView figure, List<FigureEntityLink> links) {
	public Candidate {
		Objects.requireNonNull(figure, "figure");
		links = List.copyOf(Objects.requireNonNull(links, "links"));

		for (FigureEntityLink link : links) {
			if (!link.figure().equals(figure.id())) {
				throw new IllegalArgumentException("candidate " + figure.id().display()
						+ " is assembled with " + link + ", which is somebody else's tie; the gate "
						+ "list would answer the member gate about one person and every other gate "
						+ "about another (§6.2)");
			}
		}
	}

	/** Somebody the history holds no tie for: a stranger, and what the member gate refuses. */
	public static Candidate of(FigureView figure) {
		return new Candidate(figure, List.of());
	}

	public FigureId id() {
		return figure.id();
	}

	/**
	 * Whether they hold a {@link EntityLinkKind#MEMBER} link to {@code entity} — the record that
	 * puts a figure on its roster, and the one the member gate reads.
	 *
	 * <p>The kind is read rather than assumed, for {@code rosterOf}'s reason: a worship link sits in
	 * the same list at its own strength, and a reader that ignored the kind would seat a foreigner
	 * in the offices of a civilization whose gods they happen to pray to.
	 */
	public boolean belongsTo(EntityId entity) {
		Objects.requireNonNull(entity, "entity");

		for (FigureEntityLink link : links) {
			if (link.kind().rosters() && link.entity().equals(entity)) {
				return true;
			}
		}

		return false;
	}

	@Override
	public String toString() {
		return "Candidate[" + figure.id().display() + ", " + links.size() + " ties]";
	}
}
