package com.dwarfcraft.sim.stage;

/**
 * One stage of the annual machine (§A4).
 *
 * <p>The same code runs at both scopes (§A1). A stage is not told whether it is stepping global
 * history or a region catching up three centuries, because there is no such distinction to make:
 * scope affects work-list construction and stops there, and a stage that could branch on it would
 * make a caught-up century differ from a lived one in kind.
 *
 * <p>{@link #name()} is a provenance tag as well as a label — it names the stage's random stream
 * inside the year, so it must be stable forever and unique within a machine, both of which
 * {@link StageMachine} checks.
 *
 * <p>A stage whose system does not exist yet is declared and runs as a no-op (§A4.1); see
 * {@link DeferredStage}. It is not omitted, because inserting it later would then change the
 * ordering — and so the streams — of everything above it.
 */
public interface Stage {
	/** This stage's stable stream name. Becomes a scope tag, so it may not contain a slash. */
	String name();

	/** Which phase of the year it belongs to. The machine refuses a list out of phase order. */
	StagePhase phase();

	/** How often it runs (§A4.3). Annual unless a stage says otherwise. */
	default StageCadence cadence() {
		return StageCadence.ANNUAL;
	}

	/** Runs this stage for the year in {@code context}, which is the only year it can see (§A2). */
	void run(StageContext context);
}
