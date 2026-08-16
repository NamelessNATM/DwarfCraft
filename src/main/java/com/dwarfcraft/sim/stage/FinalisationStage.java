package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.marriage.MarriageGate;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.marriage.Suitor;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A year of honouring what last year promised (§3.1): the second phase of marriage, and the one
 * that writes the link.
 *
 * <p><b>The re-validation is the design, not a safety check on the scheduler.</b> Every condition
 * the proposal asked is asked again here, from scratch, in the year the match came due — and a year
 * is long enough for either party to die, to move, or to marry somebody else. DF chose to let that
 * happen rather than to reserve the pairing, and a pending match therefore reserves nobody: two
 * sites may promise the same person in one year, and the second promise loses here. A finalisation
 * that trusted the proposal would have deleted the case the whole two-phase shape exists for.
 *
 * <p><b>Which is why it re-reads the pool rather than re-checking a list of conditions.</b> The
 * {@code single} list is built this year by the producer the proposal drew from (§A3), and its
 * membership rule <em>is</em> the caller-side half of the gate: alive, resident at a site this scope
 * can see, and holding no spouse. A pair absent from it is a pair one of those has stopped being
 * true of. Re-stating the three conditions here as three checks would be the same rule written
 * twice, in two places that can drift, and the drift would be silent — a condition the proposal
 * filtered on and the finalisation forgot is exactly the bug this stage is shaped to make
 * impossible.
 *
 * <p>What the list cannot answer, this asks directly: the two must still live in the <em>same</em>
 * settlement (§3.1a — the proposal drew both out of one site's slice, and a cross-site marriage
 * would be a barren one under §4.2), and the gate itself is re-run.
 *
 * <p><b>Rows are selected by scope, never skipped by failure.</b> The queue is world state and the
 * drain runs from a scope, so a finalisation that wrote a link for a pair it cannot see both ends of
 * would be refused by {@link ValidateStage} — with §A8.4's marriage exemption withdrawn, correctly.
 * The fix is to read only the rows belonging to the draining scope: filtering on read is a
 * selection, and catching the throw would be a scope violation being tolerated. A row this scope
 * cannot see both ends of is not this scope's to honour and is left where it is.
 *
 * <p><b>Due means due in this scope's year</b> (§A2). A region at year 40 finalises the matches it
 * proposed in year 39, whatever year the world has reached — which is also the whole of the
 * evicted-region answer: a region that comes back late runs its owed years in order and meets its
 * backlog in the years those rows came due. Nothing expires, and no row is orphaned.
 *
 * <p><b>A promise is spent whether or not it becomes a marriage.</b> A selected row is dropped
 * before anything is decided about it, so a match whose people are both dead leaves the queue at
 * the re-validation — which is where it belongs — and no failure is ever retried next year. A queue
 * that kept a failed match would be a scheduler waiting for the world to change back.
 */
public final class FinalisationStage implements Stage {
	public static final String NAME = "finalisation";

	/** The list this stage steps, which is what makes it get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.SINGLE);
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
		Betrothals betrothals = context.scope().betrothals();
		List<PendingMarriage> owed = betrothals.dueBy(context.year());

		if (owed.isEmpty()) {
			return;
		}

		// Both ends, because one end in scope is the half-a-web case §A8.4 refuses (§A1). A row this
		// scope cannot see all of belongs to the scope that can, and is left for it.
		Set<FigureId> inScope = new HashSet<>(context.scope().figures());
		Map<FigureId, Suitor> single = eligible(context);

		// Who this drain has itself married. The single list was built before this stage ran, so it
		// cannot know about a link written three rows ago — and two rows naming one person is the
		// case §3.1 exists to let happen, not one to hope does not.
		Set<FigureId> justMarried = new HashSet<>();

		Relations links = context.scope().relations();
		Races races = context.scope().races();
		int year = context.year();

		for (PendingMarriage match : owed) {
			if (!inScope.contains(match.one()) || !inScope.contains(match.other())) {
				continue;
			}

			betrothals.drop(match.pair());

			Suitor one = single.get(match.one());
			Suitor other = single.get(match.other());

			if (one == null || other == null) {
				// Dead, gone from every settlement in scope, or married since — the three things a
				// year is long enough for, and none of them an error (§3.1).
				continue;
			}

			if (justMarried.contains(match.one()) || justMarried.contains(match.other())) {
				continue;
			}

			if (!one.home().equals(other.home())) {
				continue;
			}

			if (!MarriageGate.allows(one.life(), other.life(), races, links, year)) {
				continue;
			}

			links.relate(match.one(), LinkKind.SPOUSE, match.other(), year);
			justMarried.add(match.one());
			justMarried.add(match.other());
		}
	}

	/**
	 * This year's pool, by figure: everyone the proposal could draw today.
	 *
	 * <p>One index rather than a search per row, for the reason the proposal groups rather than
	 * filters — a drain that walked the list per match would cost matches × singles in a pass that
	 * runs for three centuries.
	 */
	private static Map<FigureId, Suitor> eligible(StageContext context) {
		WorkList<Suitor> singles = context.lists().get(WorkListKeys.SINGLE);
		Map<FigureId, Suitor> byFigure = new HashMap<>();

		for (Suitor single : singles.members()) {
			byFigure.put(single.life().figure(), single);
		}

		return byFigure;
	}
}
