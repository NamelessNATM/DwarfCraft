package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.FigureId;

import java.util.Optional;

/**
 * How a {@link FigureId} becomes somebody the gate list can be asked about (§6.2).
 *
 * <p>{@link SuccessionPass.Figures} answers the pass's question — what is known about this id — and
 * this answers an arm's, which is a strictly larger one: a {@link Candidate} is a record
 * <em>and</em> the ties the membership gate reads, and the two come out of different tables. An arm
 * handed the resolver alone could not ask the member gate at all, and an arm handed the two loosely
 * could assemble one figure's record with another's links, which {@link Candidate} refuses because
 * every gate would then answer correctly about two different people.
 *
 * <p>Satisfied in production by the figure ledger and {@code WorldHistory#linksOf} together. It is
 * one seam rather than two so that a caller cannot supply half of it, and so that the arms that
 * follow (§6, §7) read a candidate the same way this one does.
 */
@FunctionalInterface
public interface Candidates {
	/**
	 * Whoever {@code figure} is, ties included, or an absence if the world cannot produce them at
	 * all.
	 *
	 * <p><b>An absence is the degrade, not a failure</b> — the drain's own, one table over (§S2.3).
	 * A seat can name a holder the ledger has stopped remembering, and an arm that threw over it
	 * would abort an entity's whole year for one forgotten figure. A record that survives as a stub
	 * comes back <em>present</em> and is refused by name ({@link Gate#STRIPPED_RECORD}); the two
	 * are different answers on purpose.
	 */
	Optional<Candidate> at(FigureId figure);
}
