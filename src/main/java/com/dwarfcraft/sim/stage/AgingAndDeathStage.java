package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import java.util.Optional;

/**
 * The universal pass: every figure in scope, every year (§A4 stage 9, §A7).
 *
 * <p><b>This is the cheap half, and it has to stay cheap.</b> §A7 splits the year into an expensive
 * step over the work-lists and a trivial sweep over everyone, and that split is what makes catch-up
 * affordable: three centuries cost {@code actors × years} for the expensive work plus
 * {@code figures × years} for this. §S7's commit filter then throws most of this away, which is
 * acceptable only because it was cheap to produce. So the per-figure body is a subtraction, a
 * digest and two comparisons — and no draw at all.
 *
 * <p><b>Aging derives, and so does the deadline (§A7.1 as amended by §A7.2).</b> Nothing here ages
 * anybody, because age is {@code year - birthYear} and needs no sweep to maintain. What the sweep
 * does is ask, of everyone still alive, whether the year age alone would kill them has arrived —
 * a year {@link NaturalDeath} derives from who they are and what their people declares, never one
 * rolled at mint and never one stored.
 *
 * <p><b>This is the natural-death check, and it is the only reader there is.</b> The derived year
 * is consulted here, for a figure this book still calls living, and nowhere else: nothing writes it
 * back, nothing narrates it, nothing plans against it, and a figure who dies of something else
 * simply stops appearing in {@link FigureBook#living()} and is never asked again. That is what
 * makes the derived year not a ceiling (§A7.2) — the other cause does not override it, it ends the
 * question.
 *
 * <p><b>Beasts are routed out of this branch, not given a long band (§A7.2).</b> A figure standing
 * as {@link ActorCategories#BEAST} in the year being run is skipped before anything is derived
 * about them — the exemption is the {@code continue} below and nothing else. A race declaring
 * {@code 9999} would have been the other shape of this, and it is the wrong one: it makes a beast's
 * immortality a number somebody can tune down by accident, and it leaves the beast inside a branch
 * that will eventually kill them. Skipping asks the question of nobody.
 *
 * <p><b>An unhunted beast is therefore permanent, and that is the decision.</b> §A4's actor step is
 * the only other thing in this tree that kills, and the only death it writes is a hero putting one
 * of these down — so a hero's blade is now a beast's single exit, exactly as DF has it. A beast
 * nothing ever draws stays in the world forever, which is a monster the world failed to deal with
 * rather than a leak.
 *
 * <p><b>A people that declares no lifespan is skipped the same way (§A7.3).</b> Not given a band
 * ending in four digits — that is the same wrong shape as a beast with {@code 9999}, a number
 * somebody can tune down by accident and a figure still standing inside a branch that will
 * eventually kill them. The absence is in the race table, the skip is here, and between them no
 * draw is made for that figure in any year.
 *
 * <p>The standing is read as of the year being run, the same dated read the beast work-list is
 * built from ({@link com.dwarfcraft.sim.actor.ActorListProducer}), so the two branches partition
 * the same figures in the same year: somebody promoted in year 300 aged normally through a
 * year-40 catch-up, because in year 40 they were not a beast (§A2). A figure who leaves the
 * category is asked again from the year they leave it, and if their derived year went by while
 * they were exempt they die at once — nothing was suspended and nothing was owed, they simply
 * stopped being asked and then started being asked again.
 *
 * <p><b>The vacate rides along with the death, and it is the one thing here that is not a
 * subtraction.</b> A dead officeholder leaves their seats in the year they die (§5), so the route
 * runs at the death and not on a sweep of its own — but only for a scope that steps offices at all,
 * and only for a figure who actually died. The cheap half stays cheap because both gates are ahead
 * of the walk, not inside it.
 *
 * <p>The year comes from the pass (§A2). A region catching up runs this at year 40 and asks how old
 * everyone was in year 40 — reading a world clock here would age every figure in an unvisited
 * region to the present the moment somebody walked in.
 */
public final class AgingAndDeathStage implements Stage {
	public static final String NAME = "aging_and_death";

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.UNIVERSAL;
	}

	/**
	 * Annual, and not a candidate for a cadence (§A4.3): a decade skipped is a decade of deadlines
	 * nobody was asked about, and a figure whose year fell inside it would outlive their own people's
	 * range without anything having decided so.
	 */
	@Override
	public StageCadence cadence() {
		return StageCadence.ANNUAL;
	}

	@Override
	public void run(StageContext context) {
		FigureBook book = context.scope().book();
		Races races = context.scope().races();
		ActorRoster actors = context.scope().actors();
		int year = context.year();

		for (FigureBook.Life life : book.living()) {
			int age = life.ageIn(year);

			if (age < 0) {
				// Somebody in scope has not been born yet in the year being run. Loudly, because
				// the alternative is a negative age quietly reading as "very safe" forever.
				throw new IllegalStateException("figure " + life.figure().display() + " is born in "
						+ life.birthYear() + " but is in scope in year " + year);
			}

			if (actors.isIn(life.figure(), ActorCategories.BEAST, year)) {
				// The whole of the beast exemption. Above the race lookup deliberately: the refusal
				// below is about a band the natural-death check needs, and a beast never reaches
				// that check, so a beast of a people this scope cannot describe is not this stage's
				// complaint to make.
				continue;
			}

			Optional<Race> race = races.get(life.race());

			if (race.isEmpty()) {
				// A people this scope cannot describe has no declared range, so nothing can say when
				// age would kill its members — and the quiet version of that is a figure who never
				// dies, discovered three centuries later as a world of immortals.
				throw new IllegalStateException("figure " + life.figure().display() + " is of race "
						+ life.race() + ", which " + context.scope().name() + " has no entry for in "
						+ "year " + year + "; the natural-death check reads that people's declared "
						+ "age range (§A7.2)");
			}

			if (race.get().lifespan().isEmpty()) {
				// A people age does not kill (§A7.3). The draw is not made — not made large, not
				// made and then ignored — so nothing here derives a year for them at all, the same
				// shape the beast skip above has. DF's goblins are this and their permanence is
				// load-bearing: a civilization founded with a ruler seated at founding keeps that
				// ruler, and a band standing in for the absence would quietly turn it into a
				// dynasty.
				continue;
			}

			// At or past, not on: a quota top-up mints somebody who was already alive and already
			// old (§A6.3), and their year may be one this scope never ran. An equality test would
			// make that person immortal for the same reason a skipped cadence would.
			if (year >= NaturalDeath.yearOf(life.figure(), race.get(), life.birthYear())) {
				book.recordDeath(life.figure(), year, DeathCauses.OLD_AGE);

				// §5's first route, synchronously with the death that caused it: every seat this
				// figure was serving is written empty and pushed onto its entity's queue, and none
				// of them is filled. The fill is next year's, at the head of that entity's step —
				// the interregnum is where the two calls sit and nothing else (SuccessionStep).
				SuccessionStep.died(life.figure(), context);
			}
		}
	}
}
