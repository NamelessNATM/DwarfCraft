package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.List;

/**
 * A year of each civilization's own business (§A4 stage 5), which today is its succession and
 * nothing else.
 *
 * <p><b>The succession pass is at the head of it, and that placement is the mechanic.</b> A seat
 * whose holder died last year is drained here, at the top of this entity's year, before anything
 * else in the year has run — which is what makes the vacancy DF has exactly one year long without
 * anything anywhere writing a delay (§5, {@link SuccessionStep}). Moving this call below anything
 * that kills would shorten the interregnum to nothing; moving the deaths above it would do the same.
 *
 * <p><b>The economy sweep is still absent, and it is absent below this rather than instead of it.</b>
 * §A9's trade and stockpile work has no producer in this tree, so the step is one call today. The
 * slot itself is older than the call — this stage replaces the no-op that has held the name since
 * §A4.1 — and the name is what matters: a stage's stream is addressed by name (§S5.3), so the years
 * of an existing world draw exactly what they drew before.
 *
 * <p>Nothing here is civilization-shaped. The body is {@link SuccessionStep#over}, which is over a
 * bare entity, and {@link PerGovernmentStage} reaches the same one — see there for why that is the
 * point rather than a convenience.
 */
public final class PerCivStage implements Stage {
	public static final String NAME = "per_civ";

	/** The list this stage steps (§A3). Already built for the validator; a second consumer moves nothing. */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.CIV);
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
		if (!context.lists().has(WorkListKeys.CIV)) {
			return;
		}

		SuccessionStep.over(context.lists().get(WorkListKeys.CIV).members(), context);
	}
}
