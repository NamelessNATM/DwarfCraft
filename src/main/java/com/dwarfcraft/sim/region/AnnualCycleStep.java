package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;

import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * The region tier's year: the whole annual cycle, run over this region's own scope (§A1).
 *
 * <p><b>This is the join between the Substrate's loop and the Annual Cycle's machine.</b> They were
 * built as two halves of one design — §A1 says a single stage list invoked as {@code runYear(scope,
 * year)} at both tiers — and until now only the global half had a caller, so a region's centuries
 * ran through a pass with no steps in it while the same twelve stages ran over the world. Nothing
 * about either half changes here. The Substrate keeps owning the loop, the scoping and the ordering
 * (§S7.3); the Cycle keeps owning what happens in a year.
 *
 * <p><b>Streams stay addressed.</b> This step is handed its own scope rather than a bare stream and
 * pushes the machine's stages onto it, so a stage's stream is a pure function of
 * {@code region / year / step / stage}. Every property §S5.3 buys survives the extra level: adding a
 * stage re-rolls nothing above it, running years 301..450 draws what a world that never left drew,
 * and one suspect year is reproducible without replaying the centuries in front of it.
 *
 * <p>Stateless and immutable, like every other step: the per-region state it works on lives in the
 * buffer, which is where thread confinement already holds.
 */
public final class AnnualCycleStep implements AnnualStep {
	/**
	 * Frozen forever, like every step name — it addresses a stream (§S5.3). Named for the machine
	 * rather than for what the machine does, because what it does is the machine's to change.
	 */
	public static final String NAME = "annual_cycle";

	private final StageMachine machine;

	public AnnualCycleStep() {
		this(AnnualCycle.machine());
	}

	/** The same step over a machine the caller assembled. What the tests vary. */
	public AnnualCycleStep(StageMachine machine) {
		this.machine = Objects.requireNonNull(machine, "machine");
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public void run(RegionScratch region, RandomScope stream, int year) {
		machine.runYear(region.scope(), year, stream);
	}

	@Override
	public void run(RegionScratch region, RandomSource random, int year) {
		// The machine addresses a stream per stage and cannot be given one stream to share, so the
		// scope-taking form above is the real implementation and this one has no honest answer.
		throw new UnsupportedOperationException(
				"the annual cycle addresses a stream per stage (§S5.3) and needs the step's scope, "
						+ "not one stream drawn from it");
	}

	@Override
	public String toString() {
		return "AnnualCycleStep" + machine;
	}
}
