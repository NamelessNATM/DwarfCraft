package com.dwarfcraft.sim.stage;

/**
 * The five phases of one year (§A4). Declaration order is execution order, and
 * {@link StageMachine} refuses a stage list that runs them out of it.
 *
 * <p>Phases are not a grouping for the sake of documentation. They are the shape of the year: the
 * lists are built before anything reads them, the cast is topped up before it acts, the world acts,
 * everyone ages, and the year closes. A stage inserted into the wrong one would read a list that
 * has not been built yet or act after the year it belongs to has been stamped.
 */
public enum StagePhase {
	/** Work-lists are constructed and shuffled. Nothing reads them yet (§A4 1–3). */
	BUILD,

	/** The cast is brought up to its floors before it acts (§A4 4, §A6). */
	MAINTAIN,

	/** The expensive half: per-civ, per-site, per-religion, and the actor step (§A4 5–8). */
	STEP,

	/** Every figure in scope, cheaply — aging and death (§A4 9, §A7). */
	UNIVERSAL,

	/** Invariants, then the year (§A4 10–11). */
	CLOSE;
}
