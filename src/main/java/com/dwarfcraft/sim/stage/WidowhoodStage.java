package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;

/**
 * A death ends the marriage and returns the survivor to the pool (§3.4, C5).
 *
 * <p><b>It branches on the death, never on the cause.</b> The amended §A7.2 says downstream
 * processing reads that a death year is set and nothing else, so this asks {@link FigureBook#isDead}
 * and is told nothing about old age, a hero's blade, or whatever kills people in a later version.
 * A widowhood that switched on a cause would need a new case per cause, and the case somebody
 * forgot to add would be a marriage that quietly outlived one of its parties.
 *
 * <p><b>A sweep and not a hook on the death itself.</b> The two places that bury anybody today are
 * the universal pass and the actor step, and a future third would have to remember to widow —
 * whereas a sweep over the links is one rule that cannot be forgotten by a caller that does not
 * exist yet. It costs one walk of the pass's links per year, which is the walk
 * {@link com.dwarfcraft.sim.marriage.SingleListProducer} already makes each year and for the same
 * reason: the scratch tier answers {@code of(figure)} by scanning, so a probe per dead figure would
 * cost figures × links across three centuries. It is also idempotent by construction — a converted
 * row is no longer a spouse row, so it is never looked at again.
 *
 * <p><b>After the aging pass, and that order is load-bearing.</b> This runs in the same phase as the
 * deaths it reads, immediately after them, so somebody who dies of age in year 40 leaves a widow in
 * year 40 rather than in 41. Before it, every widowing in the world would be a year late for no
 * reason anybody could state. Order does not affect randomness — this stage draws nothing at all,
 * and streams are addressed by stage name anyway (§S5.3) — so inserting it re-rolls nothing.
 *
 * <p><b>The survivor is eligible from next year, not from this one.</b> The {@code single} list was
 * built in the build phase (§A3), before the death, so the widow is not in this year's pool and no
 * amount of ordering inside the year would put her there. That is the correct answer rather than a
 * limitation: the year somebody was widowed is not a year they were also available.
 *
 * <p><b>What it does not do.</b> No grudge, no inheritance, no family tree, no re-marriage
 * preference — those are Entry 49's, and §3.4's minimum is exactly this: the link becomes a
 * deceased-spouse link and the survivor is eligible again.
 */
public final class WidowhoodStage implements Stage {
	public static final String NAME = "widowhood";

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.UNIVERSAL;
	}

	/**
	 * Annual, for the reason the aging pass is (§A4.3): a decade skipped is a decade in which the
	 * dead stayed married, and every survivor inside it would have missed the years they were
	 * eligible for without anything having decided so.
	 */
	@Override
	public StageCadence cadence() {
		return StageCadence.ANNUAL;
	}

	@Override
	public void run(StageContext context) {
		FigureBook book = context.scope().book();
		Relations links = context.scope().relations();

		// A copy, which is what makes converting inside the loop legal: all() hands back the rows as
		// they stand, and the conversion below writes to the map they came out of.
		for (Relationship bond : links.all()) {
			if (bond.kind() != LinkKind.SPOUSE) {
				continue;
			}

			if (book.isDead(bond.from()) || book.isDead(bond.to())) {
				// Both, if they died in the same year: one call ends the marriage either way, and the
				// second party's death has nothing left to convert.
				links.widow(bond.from(), bond.to());
			}
		}
	}
}
