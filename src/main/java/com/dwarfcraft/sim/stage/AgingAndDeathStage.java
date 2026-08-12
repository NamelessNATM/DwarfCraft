package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.FigureBook;

import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * The universal pass: every figure in scope, every year (§A4 stage 9, §A7).
 *
 * <p><b>This is the cheap half, and it has to stay cheap.</b> §A7 splits the year into an expensive
 * step over the work-lists and a trivial sweep over everyone, and that split is what makes catch-up
 * affordable: three centuries cost {@code actors × years} for the expensive work plus
 * {@code figures × years} for this. §S7's commit filter then throws most of this away, which is
 * acceptable only because it was cheap to produce. So the per-figure body is a subtraction, a
 * comparison, and — for the minority who are old enough to be at risk — one roll.
 *
 * <p><b>Aging derives; death is rolled (§A7.1).</b> Nothing here ages anybody, because age is
 * {@code year - birthYear} and needs no sweep to maintain. What the sweep is for is the roll, and
 * the roll is made from the figure's state in the year being run: their age this year against the
 * curve, not against a span decided when they were born.
 *
 * <p>The year comes from the pass (§A2). A region catching up runs this at year 40 and asks how old
 * everyone was in year 40 — reading a world clock here would age every figure in an unvisited
 * region to the present the moment somebody walked in.
 */
public final class AgingAndDeathStage implements Stage {
	public static final String NAME = "aging_and_death";

	private final Mortality mortality;

	public AgingAndDeathStage() {
		this(Mortality.DEFAULT);
	}

	public AgingAndDeathStage(Mortality mortality) {
		this.mortality = Objects.requireNonNull(mortality, "mortality");
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.UNIVERSAL;
	}

	/**
	 * Annual, and not a candidate for a cadence (§A4.3): a decade skipped is a decade in which
	 * nobody aged into the curve, and the population that comes out the other side is one no
	 * mortality rule produced.
	 */
	@Override
	public StageCadence cadence() {
		return StageCadence.ANNUAL;
	}

	/** The curve this pass rolls against. */
	public Mortality mortality() {
		return mortality;
	}

	@Override
	public void run(StageContext context) {
		FigureBook book = context.scope().book();
		int year = context.year();
		RandomSource random = context.random();

		for (FigureBook.Life life : book.living()) {
			int age = life.ageIn(year);

			if (age < 0) {
				// Somebody in scope has not been born yet in the year being run. Loudly, because
				// the alternative is a negative age quietly reading as "very safe" forever.
				throw new IllegalStateException("figure " + life.figure().display() + " is born in "
						+ life.birthYear() + " but is in scope in year " + year);
			}

			if (mortality.dies(age, random)) {
				book.recordDeath(life.figure(), year, DeathCauses.OLD_AGE);
			}
		}
	}
}
