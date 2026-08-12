package com.dwarfcraft.sim.stage;

/**
 * Closes the year (§A4 stage 11, §A4.2). The last stage of every pass.
 *
 * <p><b>DIVERGENCE.</b> DF increments the year at stage 13 of 17, so its last four stages are
 * logically part of the following year while the first twelve belong to the previous one. That
 * split is an artifact of where the increment landed, and it is a standing source of off-by-one
 * stamping: two stages of one pass disagreeing about what year it is.
 *
 * <p>Here the increment is last and the year is a parameter (§A2), so there is no counter to
 * increment at all — closing the year is declaring that this pass's year is finished, and the
 * driver moves to the next one. The stage exists rather than being implied by the loop because
 * {@link StageMachine} refuses a pass that did not reach it: a machine whose close phase was
 * skipped, or assembled without this, would leave the scope owing a year it has already lived.
 */
public final class AdvanceYearStage implements Stage {
	public static final String NAME = "advance_year";

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.CLOSE;
	}

	/**
	 * Annual, and not open to a cadence (§A4.3): a year that closed every tenth pass would leave
	 * nine years' worth of stages stamping a year the scope never finished.
	 */
	@Override
	public StageCadence cadence() {
		return StageCadence.ANNUAL;
	}

	@Override
	public void run(StageContext context) {
		context.advanceYear();
	}
}
