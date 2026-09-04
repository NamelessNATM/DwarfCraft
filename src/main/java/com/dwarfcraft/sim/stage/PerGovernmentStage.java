package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.List;

/**
 * A year of each site government's own business (§S3.5), which today is its succession and nothing
 * else — the same body {@link PerCivStage} reaches, over the other kind of entity that declares
 * offices.
 *
 * <p><b>This is F2.4's owed second call, and it is not a second call.</b> What was owed was that a
 * government's offices be stepped as a civilization's are; what would have discharged it badly is a
 * second pass taking a government. The two entities live in different stores and share nothing else,
 * so the one thing they had to agree on is the pass — see {@link com.dwarfcraft.sim.office.Polity}
 * for the shape they agree in, and {@link SuccessionStep} for the body neither of them has a copy
 * of.
 *
 * <p><b>After the per-civ step, and that order says one thing.</b> A monarch crowned at the
 * civilization's step who was already a mayor stays mayor until this runs, because the reach of a
 * resignation is the caller's link walk and a civilization holds no link to the governments it
 * founded (§S3.5.1). So the mayoralty is ended and refilled here, in the same year, rather than in
 * the next one — which is what the ordering buys, and it is all it buys: a stage's stream is
 * addressed by name (§S5.3), so arriving here moves nothing above it.
 *
 * <p><b>It iterates nothing in every shipped world.</b> No store commits a government yet
 * ({@link com.dwarfcraft.sim.site.GovernmentListProducer}), so this is §A4.1's declared-empty slot:
 * it exists now so that a government store, when it arrives, changes no ordering — and therefore no
 * random stream — above it.
 */
public final class PerGovernmentStage implements Stage {
	public static final String NAME = "per_government";

	/** The list this stage steps (§A3). New, so it is registered last and shuffled last (§S7.7). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.GOVERNMENT);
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
		if (!context.lists().has(WorkListKeys.GOVERNMENT)) {
			return;
		}

		SuccessionStep.over(context.lists().get(WorkListKeys.GOVERNMENT).members(), context);
	}
}
