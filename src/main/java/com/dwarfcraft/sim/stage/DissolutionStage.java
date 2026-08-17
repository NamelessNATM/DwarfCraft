package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Dissolution;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.Reign;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.List;
import java.util.Optional;

/**
 * Once a year, over the civ list: which civilizations are over (§S3.6.1).
 *
 * <p>The rule is {@link Dissolution}'s and none of it is here — this stage decides who is asked and
 * what the record gains when the answer is yes. The split is the point: the predicate stays a
 * function anybody can recompute from a civilization's own aggregates, and the pass stays the thing
 * that walks a list once a year.
 *
 * <p><b>Once a year and over the list, exactly as DF has it.</b> Not a check on the death path, not
 * a subscription, not a counter maintained by whoever kills somebody. A civilization that lost its
 * last member in the spring is dissolved at the close of that year by a pass that was told nothing —
 * which is the property §S3.6.1 asks to be preserved rather than optimised away.
 *
 * <h2>Where it sits, and why the fall is dated to next year</h2>
 *
 * <p>In the close, after the universal pass has recorded the year's deaths and before
 * {@link ValidateStage} — so the deaths of the year count towards the year's dissolutions, and so
 * the record the validator checks is the one this wrote.
 *
 * <p>{@link com.dwarfcraft.sim.history.Span}'s end is exclusive, so a civilization dissolved in the
 * pass for year {@code Y} falls at {@code Y + 1}: the last year it stood is {@code Y}, which is the
 * year it was on the list, was stepped, and was validated. Dating the fall to {@code Y} itself would
 * say it did not stand in the year it spent standing, and would put a civilization on its own year's
 * civ list that {@link ValidateStage} then refuses (§A8.1).
 *
 * <h2>The fall closes what the civilization was holding open</h2>
 *
 * <p>A reign or a tenure that outlives its civilization is the state §S3.6.1a's gate silently stops
 * reporting, and {@link ValidateStage} refuses a year that ends holding one. So the fall closes the
 * open reign and every open tenure at the same year it is dated to. That is a consequence of the
 * fall rather than a second mechanic: what ends is not the office, it is the thing that had one.
 *
 * <p><b>An open war is not closed, and that is left to fail.</b> Nothing in this build declares a
 * war, so no world can reach it; when one can, a war whose belligerent has dissolved is a question
 * the war system owes an answer to — victory, collapse, or a war that simply stops — and
 * {@link ValidateStage} will ask for it on the commit that first declares one. Inventing an answer
 * here would settle a mechanic by side effect, in a class that has no business holding an opinion
 * about wars.
 *
 * <h2>A region dissolves nothing, structurally</h2>
 *
 * <p>A region's scope declares no {@link Chronicle} (§A8), so its civ list is empty and this stage
 * iterates nothing — a worker holds no world and cannot end one. That is the same absence that keeps
 * a region from resolving a ruler, and it is why this stage needs no scope test of its own. Were the
 * list somehow non-empty there, {@link Chronicle#none()} refuses the write rather than dropping it.
 */
public final class DissolutionStage implements Stage {
	public static final String NAME = "dissolution";

	/** The list this stage steps (§A3). Already built for the close; a second consumer moves nothing. */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.CIV);
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.CLOSE;
	}

	@Override
	public void run(StageContext context) {
		if (!context.lists().has(WorkListKeys.CIV)) {
			return;
		}

		Chronicle chronicle = context.scope().history();
		int year = context.year();

		for (CivId civ : context.lists().get(WorkListKeys.CIV).members()) {
			// Re-read per civilization rather than once: each fall merges into the history, and a
			// snapshot taken before the loop would have the second dissolution of a year write over
			// the first (§A8's reason for the handle being a handle).
			WorldHistory history = chronicle.state();

			if (alreadyFallen(history, civ)) {
				continue;
			}

			if (Dissolution.dissolves(civ, history, context.scope().liveness(),
					context.scope().populations())) {
				dissolve(chronicle, history, civ, year);
			}
		}
	}

	/**
	 * DF's idempotency check, and the one arm of it that is not free here.
	 *
	 * <p>A civilization already carrying a fall date is not dissolved a second time — dead is a
	 * one-way latch with six set sites and zero clear ones (§S3.6.2), and a second fall would be two
	 * accounts of when the same world ended. Most of DF's flag tests are free here because a fallen
	 * civilization leaves the live collection (§S3.6.1a), but this one is not: the civ list holds who
	 * stood <b>in the year being run</b>, so a pass replaying year 21 of a world whose history already
	 * records a fall in 120 is handed it, correctly, as a civilization that stood then.
	 *
	 * <p>The predicate is deliberately not where this lives. "Nobody is alive and nothing is owned" is
	 * true of a fallen civilization too, and it should stay true — what changes is that there is
	 * nothing left to record, which is a fact about the pass and not about the rule.
	 */
	private static boolean alreadyFallen(WorldHistory history, CivId civ) {
		// An absent record answers false rather than true, so a civilization on the list that history
		// has never heard of reaches the throw below instead of being quietly skipped.
		return history.civilization(civ).map(record -> !record.span().isOpen()).orElse(false);
	}

	/**
	 * Records the fall, and the ends of what it was holding open.
	 *
	 * <p>Everything is read out of {@code history} before anything is written, because the dated
	 * queries it reads through are gated on the civilization still standing (§S3.6.1a) — a fall
	 * recorded first would make the pass unable to see what it still had to close.
	 */
	private static void dissolve(Chronicle chronicle, WorldHistory history, CivId civ, int year) {
		Civilization standing = history.civilization(civ).orElseThrow(() -> new IllegalStateException(
				"civilization " + civ.display() + " is on the civ list for year " + year
						+ " but has no record to dissolve; the list is built from the records (§A8.1)"));

		int fall = year + 1;

		// At most one reign and at most one tenure per seat can be open — two of either is the
		// self-referential state WorldHistory refuses at construction (§A8.3) — so the year's ruler and
		// the year's filled offices are the whole of what this civilization is holding open.
		Optional<Reign> reign = history.rulerOf(civ, year);
		List<Incumbency> offices = history.officesOf(civ, year);

		reign.filter(ruled -> ruled.span().isOpen())
				.ifPresent(ruled -> chronicle.record(ruled.ended(fall)));

		for (Incumbency office : offices) {
			if (office.span().isOpen()) {
				chronicle.record(office.ended(fall));
			}
		}

		chronicle.record(standing.fallen(fall));
	}
}
