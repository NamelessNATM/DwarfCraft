package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * The declared-rule function (§60.4, §6): two arms, one bit.
 *
 * <p>{@link HeirArm} is taken when a departing holder exists <em>and</em> the office declares
 * hereditary succession. Everything else — no departing holder, or an office that does not declare
 * it — goes to {@link ByPositionArm}. That is the whole of this file, and it is a file because the
 * choice is one place or it is several: the heir arm already falls through into the by-position arm
 * when its search comes up dry (§1.6), so a second site making the same choice differently would be
 * two answers to "which arm is this seat's" with nothing saying which one ran.
 *
 * <h2>The bit is static and the arm is not</h2>
 *
 * <p>{@link Office#hereditary()} is a declaration on the file and nothing ever writes it (§2.5): DF
 * has no appointed-to-hereditary transition, and its landholder titles carry both tokens at once. So
 * a hereditary office whose seat nobody has ever held is filled by the by-position arm this year and
 * by descent the year after its first holder dies, and neither is a special case — the bit did not
 * move, the departing holder appeared.
 *
 * <h2>The departing holder is the queue entry's, and it is not read off the seat</h2>
 *
 * <p>The argument is the one {@link SuccessionPass}'s drain resolved out of the entry pushed at
 * vacate time, and the one {@link SuccessionPass}'s recursion hands down directly for a seat a
 * promotion resigned. <b>{@link Seat#lastHolder()} is not consulted here and must not be.</b> The
 * two disagree in exactly the case the switch exists to get right: a seat can name a last holder the
 * ledger can no longer produce, and a figure nothing can resolve is not somebody to gather child
 * links from — the drain degrades that to an absence (§S2.3), and an absence is a by-position
 * opening. An arm chosen off the seat's field would take the heir arm on that seat, walk a lineage
 * belonging to nobody, find it empty, and fall through to the same answer a year's worth of seats at
 * a time — the right result by accident, for a reason nothing could be pointed at the day the walk
 * stopped being empty.
 *
 * <p>Which is also why the whole switch is the argument's presence rather than
 * {@code opening.seat().wasEverHeld()}. A seat nobody ever sat in and a holder the world has
 * forgotten are one input to this function on purpose (§4.3), and the two readings are the same only
 * as long as nothing forgets anybody.
 *
 * <h2>It chooses, and it does nothing else</h2>
 *
 * <p>No draw is spent here, no pool is built and no gate is asked: the stream is handed to whichever
 * arm the bit picked, unspent, and a seat that costs nothing costs nothing through this file too
 * (§10.1, §11). The gate binding is built here rather than passed in for {@link HeirGate}'s reason —
 * one opening, however many figures the lineage reaches — and it is the waived list, because the
 * by-position requirement is the other arm's (§1.5).
 */
public final class DeclaredRule {
	private DeclaredRule() {
	}

	/**
	 * Who takes {@code opening} by the office's declared rule, or nobody.
	 *
	 * <p>Nobody is an outcome and not a failure: it is what every shipped office's by-position arm
	 * answers (§1.2), and it leaves the seat for the residue cascade in this same pass (§7).
	 *
	 * @param opening the seat being filled, whose office carries the bit
	 * @param departing who left the seat, resolved — <b>the drain's, off the queue entry</b>. Empty
	 *        on a seat nobody has ever held and empty on a figure the record can no longer produce,
	 *        and the two are deliberately one input: both are by-position openings (§4.3)
	 * @param candidates how an id becomes somebody the gates can be asked about, shared by both arms
	 *        so a figure resolves the same way whichever one ran
	 * @param lineage the child links, read and never written, and read only by the heir arm
	 * @param races what the gate lists read adulthood off
	 * @param offices the office table the precedence gate and the by-position source resolve through
	 * @param random spent by whichever arm the bit picked, and only where §10 says
	 * @return the successor, or empty
	 */
	public static Optional<FigureId> fill(Opening opening, Optional<FigureView> departing,
			Candidates candidates, Lineage lineage, Races races, Offices offices,
			RandomSource random) {
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(departing, "departing");
		Objects.requireNonNull(candidates, "candidates");
		Objects.requireNonNull(lineage, "lineage");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(offices, "offices");
		Objects.requireNonNull(random, "random");

		// The one bit, and both halves of it are read here rather than inside an arm: an arm that
		// tested whether it was the right arm would be an arm that could decline for two reasons.
		if (departing.isEmpty() || !opening.office().hereditary()) {
			return ByPositionArm.fill(opening, candidates, races, offices, random);
		}

		return HeirArm.fill(opening, departing.get().id(), candidates, lineage,
				HeirGate.declared(opening, races, offices), races, offices, random);
	}
}
