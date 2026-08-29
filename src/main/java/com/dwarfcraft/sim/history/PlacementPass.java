package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.PlacementPool.Placement;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * §S3.2.3's placement, as the resumable state machine §15's D18 says it has to be: <b>every call
 * places at most one civilization and returns</b>, and the countdown it returns with is where the
 * next call starts.
 *
 * <h2>Why this is not a loop, when a loop is the obvious way to write it</h2>
 *
 * <p>A founding runs for minutes and cannot have the server thread for them. The startup path can
 * block — there is a loading screen open and no tick loop doing anything — but the command path runs
 * inside a tick against a watchdog that kills the process at sixty seconds ({@code PreGeneration}),
 * so the founding has to be spent a slice at a time. A loop over civilizations forecloses that: the
 * only place it can yield is between two iterations, and the state that would have to survive the
 * yield is the loop's locals. Turning it into a machine afterwards is a rewrite of everything that
 * reads it, which is why this is the shape now and not later.
 *
 * <p><b>The countdown is the resume cursor, and there is no second one.</b> {@link #left} is what
 * the founding has still to place and it is also the whole of where the founding is: a call that
 * placed nothing leaves it untouched, so the next call retries the same civilization, and
 * <em>retry</em> and <em>resume</em> are one code path rather than two that can disagree. There is
 * no attempt list, no phase flag beside the count and no record of what the last call was doing.
 *
 * <p><b>Nothing here is ever persisted, and the reason is not this class's.</b> A founding is
 * finished exactly when the world has an age, and that is the same fact the startup trigger reads to
 * decide whether to found at all (T0.2). A saved cursor would be a second opinion about that one
 * question, and a save carrying one would restore a founding nobody started. Between runs a founding
 * starts again at year 1 over the same draw; within one run it slices.
 *
 * <h2>Re-entry skips what is finished, by having nothing to redo</h2>
 *
 * <p>The ladder a call climbs is short — deal a cycle, draw a pair, mint, spend the slot — and every
 * rung of it is a question asked of state that outlives the call: whether the pool is empty, whether
 * the countdown is spent, whether the drawn template still has quota. So {@link #phase()} is derived
 * rather than stored (§S3.6.4), and re-entering skips a finished phase because the phase's own
 * evidence is what the next call reads: a cycle already dealt leaves a non-empty pool and is not
 * dealt again, and a spent countdown is completed rather than re-run.
 *
 * <h2>Giving up is a positive act: the cursor is zeroed</h2>
 *
 * <p>{@link #abandon} sets the countdown to zero and stamps the cause, and it does not finish
 * anything — the <em>next</em> call falls through into completion, which is the only exit this
 * machine has and is reachable only at a countdown of zero. That is DF's skip-reject exit and it is
 * worth copying exactly, because it makes a founding that stops short and a founding that seated its
 * dial the same ending with different arithmetic behind it. There is no other way out: a shortfall
 * cannot be produced by falling off the end of anything.
 *
 * <p>Two things zero it. <b>The stall detector</b> — one whole cycle of the pool that placed nothing
 * — is DF's termination rule copied exactly, and the reason to copy it rather than bound the
 * attempts is that it scales with the world instead of with a guessed number: a world of three pairs
 * and a world of thirty both give up after exactly one barren cycle, and neither can spin. The
 * snapshot opens at {@code -1} rather than at the count, because no cycle has been dealt when the
 * first refill happens and a count of zero would otherwise read as a stall before anything was
 * tried. A pool with no candidates at all — no people declares a template, or the pack shipped none
 * — refills empty, and the second pass over that emptiness is a stall like any other rather than a
 * case anybody wrote a branch for (§S3.2.4's second failure reason).
 *
 * <p><b>{@link #RETRIES_PER_CIV} is the other, and it is not the termination rule.</b> The stall
 * detector already ends every founding; what it does not bound is the <em>cost</em> of the ending,
 * because a cycle is as long as the pool and the pool is as long as the loaded packs make it. Fifty
 * failed mints against one slot is a civilization with a real problem rather than bad luck, and
 * fifty is imperceptible. It cuts a founding short that would have ended anyway, one cycle later and
 * having called the mint however many more times the packs happened to allow.
 *
 * <p><b>Giving up is reported, not decided.</b> {@link CivPlacement.Report#cause} carries which of
 * the two worlds this was, because "no pairing was left to draw" and "nobody would stand on this
 * ground" have different fixes and are both unrecoverable from the counts afterwards (D11).
 *
 * <h2>The decrement is in the same block as the mint</h2>
 *
 * <p>A slot is spent on a <em>completed</em> civilization and on nothing else. Every upstream failure
 * — a pair whose template spent its quota mid-cycle, a founder that could find no site — returns with
 * the countdown, the quota and the ordinal all untouched, having consumed only the pair it drew. That
 * is what makes the cursor safe to resume from: there is no state a failed call leaves behind for a
 * later one to be confused by.
 *
 * <p><b>No partial or aborted civilization is representable</b>, and that is a property of the
 * {@link CivPlacement.Founder} signature rather than of any check in here: it hands back a finished
 * {@link Civilization} or it hands back nothing. There is no half-built record for this machine to
 * discard, so there is no path on which one is written, logged, counted, or seen.
 *
 * <h2>The randomness is the refill's, and this adds none</h2>
 *
 * <p>A cycle is shuffled once at {@link PlacementPool#refill}, so a draw is a take from the front and
 * consumes nothing. The only call in here that touches the world's stream is the refill, and the
 * {@link CivPlacement.Founder} is handed no source at all — whatever it draws for is scoped by its
 * own caller (§A1), and the order civilizations are placed in stays a property of the cycle's one
 * shuffle. Which is also what makes slicing free: a call boundary is not a place a random number is
 * drawn, so a founding spread over four hundred ticks is the founding one call would have produced.
 *
 * <h2>Two mechanisms bound the quota, and they are not one rule</h2>
 *
 * <p>DF erases <em>one pair at a time</em>: the draw tests the front pair, and a pair whose template
 * is over quota is deleted and the new front tested, so the several pairs of an over-quota template
 * come out across successive iterations and the template-level effect is emergent from pairwise
 * deletion. T2.4 reaches the same end state from the other side — a refill rebuilds the pool
 * <em>without</em> the spent templates, so those pairs are never dealt in the first place.
 *
 * <p><b>Both are here, and the second does not subsume the first.</b> Refill-time exclusion cannot
 * reach a cycle already dealt: a template that spends its quota halfway through a cycle still has its
 * remaining pairs sitting in the pool, and drawing one is exactly the over-quota placement
 * {@link PlacementPool#placed} refuses. So {@link #step()} discards a pair whose template is spent —
 * DF's erase-and-retest, written as a discard and a return — and the refill exclusion keeps that from
 * being the common path. One end state, two mechanisms, and the reason it is worth writing down is
 * that a reader who assumed the exclusion was the whole rule would read the discard as dead code and
 * delete it.
 *
 * <p>Not thread-safe, and not meant to be: a founding runs on the server thread, one slice per tick.
 */
public final class PlacementPass {
	/**
	 * How many times one slot may be minted for before the founding gives up on the world rather
	 * than on the civilization (§15).
	 *
	 * <p><b>Fifty attempts per civilization, and it is a cost bound rather than a termination
	 * rule</b> — the stall detector is the termination rule. An unbounded retry on the server thread
	 * is a hang, and DF's tolerance for spinning is not ours; fifty is chosen so that a slot failing
	 * that often has a real problem rather than bad luck, and so that fifty is imperceptible.
	 *
	 * <p>Unreachable at the shipped packs, for the same reason {@link PlacementPool#QUOTA} is: three
	 * templates make a cycle of three pairs, so the barren cycle arrives long before the fiftieth
	 * failure. It is reached by a pack that ships more than fifty pairs none of which this world's
	 * ground will take.
	 *
	 * <p><b>What it gives up on is the founding, not the slot.</b> Skipping one civilization and
	 * carrying on would put a gap in the ordinals, and an ordinal is what a {@link
	 * com.dwarfcraft.sim.id.CivId} is derived from — a gap is an id nothing holds. So the cursor is
	 * zeroed and the world proceeds short, which is the only tier of failure handling D19 leaves us.
	 */
	public static final int RETRIES_PER_CIV = 50;

	private final int asked;
	private final PlacementPool pool;
	private final RandomSource random;
	private final CivPlacement.Founder founder;

	/** The civilizations minted so far, in the order they were founded. Grows only with the cursor. */
	private final List<Civilization> placed = new ArrayList<>();

	/**
	 * The countdown, which is the progress counter and the resume cursor and one field for both
	 * (D18). Zero is the completion condition and zeroing it is the only way to give up.
	 */
	private int left;

	private int refills;
	private int unseated;

	/**
	 * The same count over the cycle in progress, and it is what names the cause: the cycle that ends
	 * the founding either dealt no pair at all — nobody left to place — or dealt pairs the founder
	 * could seat nowhere. Reset at each deal, because it is a reading of one cycle and
	 * {@link #unseated} answers a different question.
	 */
	private int unseatedThisCycle;

	/**
	 * Failed mints against the slot now being placed, reset by the placement that fills it. A count
	 * of one civilization's retries rather than the founding's — {@link #unseated} is that.
	 */
	private int retries;

	/** The countdown as it stood at the last deal, so that a cycle that placed nothing is visible. */
	private int snapshot = -1;

	private ShortfallCause cause = ShortfallCause.SEATED_IN_FULL;

	/** Null until the pass has completed, and the one thing that says it has. */
	private CivPlacement.Report report;

	private PlacementPass(int asked, PlacementPool pool, RandomSource random,
			CivPlacement.Founder founder) {
		this.asked = asked;
		this.pool = pool;
		this.random = random;
		this.founder = founder;
		this.left = asked;
	}

	/** Where a call would pick the founding up. Derived from the founding's state, never stored. */
	public enum Phase {
		/** The cycle is spent: the next call deals another one or reads the emptiness as a stall. */
		DEALING,

		/** A pair can be drawn: the next call mints at most one civilization out of it. */
		PLACING,

		/** The countdown is spent: the next call ends the founding and writes the report. */
		COMPLETING,

		/** Over. The report is the whole of what is left of it. */
		FINISHED
	}

	/**
	 * Opens a founding of {@code asked} civilizations out of {@code pool}, placing none of them.
	 *
	 * <p>{@code pool} is drawn down and refilled in place, and comes back holding whatever the last
	 * cycle left; it is the caller's, and its tally is what a later founding of the same world would
	 * have to continue from.
	 *
	 * @param asked the dial (§S3.2.1). Zero founds nothing, touches neither the pool nor the stream,
	 *        and is not a stall — a world the player asked to have no civilizations is a world that
	 *        succeeded at having none. It opens {@link Phase#COMPLETING}, because a founding with
	 *        nothing left to place is finished however much of it has been run
	 * @param random the world's stream, drawn from once per deal and nowhere else
	 */
	public static PlacementPass over(int asked, PlacementPool pool, RandomSource random,
			CivPlacement.Founder founder) {
		Objects.requireNonNull(pool, "pool");
		Objects.requireNonNull(random, "random");
		Objects.requireNonNull(founder, "founder");

		if (asked < 0) {
			throw new IllegalArgumentException("a founding of " + asked + " civilizations; the dial's "
					+ "bottom is zero and that is a count of none, not a debt (§S3.2.1)");
		}

		return new PlacementPass(asked, pool, random, founder);
	}

	/**
	 * Advances the founding by one step: <b>at most one civilization is placed, and then this
	 * returns</b>.
	 *
	 * <p>There is no backward edge in here. A step deals a cycle, discards a spent pair, mints one
	 * civilization, or ends the founding — one of the four, and the caller decides whether there is
	 * time for another. Returning is the ordinary control flow rather than an error exit: the only
	 * difference a failure makes is that the countdown is not spent, so the next step retries the
	 * same slot.
	 *
	 * @return whether the founding is still running. False exactly when {@link #isFinished()}, so a
	 *         driver with no budget of its own is {@code while (pass.step()) {}}
	 */
	public boolean step() {
		if (report != null) {
			return false;
		}

		// The only exit, and it is reachable only at a spent countdown — whether the count was spent
		// on civilizations or zeroed by abandon(). A founding cannot end by falling off anything.
		if (left == 0) {
			complete();
			return false;
		}

		if (pool.isEmpty()) {
			deal();
			return true;
		}

		Placement placement = pool.draw();

		// DF's erase-and-retest, and the step §S3.2.3's pseudocode does not have because its pool is
		// one entry per template. Reachable only within the cycle a template spends its quota in;
		// the next deal drops its pairs outright.
		if (pool.exhausted(placement.template())) {
			return true;
		}

		Optional<Civilization> founded = founder.found(placement, placed.size());

		if (founded.isEmpty()) {
			// Drawn, not placed: the pair is gone from this cycle and nothing else moved. The
			// counters are the only thing it leaves behind, and they are what a shortfall is
			// explained with rather than merely reported.
			unseated++;
			unseatedThisCycle++;

			if (++retries >= RETRIES_PER_CIV) {
				abandon(ShortfallCause.NOWHERE_TO_STAND);
			}

			return true;
		}

		// One block, and it is the whole decrement rule: the civilization exists, so the slot and the
		// quota are spent together and neither can be spent without it. The retry count goes with
		// them — it is this slot's, and the slot is filled.
		placed.add(founded.get());
		pool.placed(placement);
		left--;
		retries = 0;

		return true;
	}

	/**
	 * Runs the founding to its end, one step at a time, for a caller that has the thread and does not
	 * need it back — the startup path behind a loading screen, and every test.
	 *
	 * <p><b>This is the driver, and it is the whole of what a loop over civilizations is allowed to
	 * be.</b> The founding is above it rather than inside it, so a caller that cannot spend minutes
	 * writes its own driver against {@link #step()} without anything here changing.
	 */
	public CivPlacement.Report run() {
		while (step()) {
			// Every iteration is one placement at most, and the machine is what decides when to stop.
		}

		return report;
	}

	/** Whether the founding has ended and {@link #report()} can be read. */
	public boolean isFinished() {
		return report != null;
	}

	/**
	 * What the founding placed and what it fell short by.
	 *
	 * @throws IllegalStateException if the founding is still running. A report of a founding that has
	 *         not ended would be a shortfall read off a countdown that is the reason to re-enter
	 *         (§15) — the mistake this class is shaped to make unavailable
	 */
	public CivPlacement.Report report() {
		if (report == null) {
			throw new IllegalStateException("reading the report of a founding that is still running: "
					+ this + "; an unspent countdown is a resume cursor and not a shortfall (§15)");
		}

		return report;
	}

	/**
	 * How many civilizations are founded so far — the progress counter, which is the resume cursor
	 * read from the other end (D18).
	 */
	public int placedCount() {
		return placed.size();
	}

	/** How many the founding has still to place. Zero is finished, or about to be. */
	public int left() {
		return left;
	}

	/** What the dial asked for (§S3.2.1). */
	public int asked() {
		return asked;
	}

	/** How many cycles have been dealt, the barren last one included. */
	public int refills() {
		return refills;
	}

	/** How many drawn pairs the founder could seat nowhere, over the whole founding. */
	public int unseated() {
		return unseated;
	}

	/** Failed mints against the civilization now being placed, bounded by {@link #RETRIES_PER_CIV}. */
	public int retries() {
		return retries;
	}

	/** Where the next {@link #step()} picks the founding up. */
	public Phase phase() {
		if (report != null) {
			return Phase.FINISHED;
		}

		if (left == 0) {
			return Phase.COMPLETING;
		}

		return pool.isEmpty() ? Phase.DEALING : Phase.PLACING;
	}

	@Override
	public String toString() {
		return "PlacementPass[" + placed.size() + " of " + asked + " placed, " + phase() + ", "
				+ refills + (refills == 1 ? " cycle" : " cycles") + ", " + unseated + " unseated]";
	}

	/**
	 * Deals the next cycle, or reads an empty pool that has already been dealt one as the founding's
	 * end (§S3.2.3).
	 */
	private void deal() {
		if (left == snapshot) {
			// A whole cycle placed nothing, and this is the one line that knows which of the two
			// worlds that was. There is still one test rather than two — the stall is one condition —
			// but the answer it stamps is not one sentence for both, because the packs and the
			// terrain are different things to go and change (D11).
			abandon(unseatedThisCycle > 0
					? ShortfallCause.NOWHERE_TO_STAND
					: ShortfallCause.NO_CANDIDATE_PEOPLES);
			return;
		}

		snapshot = left;
		unseatedThisCycle = 0;
		pool.refill(random);
		refills++;
	}

	/**
	 * Gives up on the rest of the founding by spending its countdown, which converts the next step
	 * into a completion (§15's skip-reject exit).
	 *
	 * <p>The zeroing <em>is</em> the abandonment rather than a side effect of it: nothing else is set,
	 * no flag is raised, and the ending that follows is the one a founding that seated its whole dial
	 * would have taken. What differs is the cause, which is stamped here because it is legible only
	 * from inside the step that decided it (D11).
	 */
	private void abandon(ShortfallCause reason) {
		cause = reason;
		left = 0;
	}

	/** Ends the founding: the report is built once, and the founding is over the instant it exists. */
	private void complete() {
		report = new CivPlacement.Report(placed, asked, refills, unseated, cause);

		if (report.stalled()) {
			// Falling short is §S3.2.4's toggle to act on; falling short silently is the defect this
			// project has recorded twice, so it is said out loud either way. The log is the
			// operator's copy; the player's is written to the save by the founding's commit and read
			// back by /dwarfcraft sizing (D11).
			DwarfCraft.LOGGER.warn("The world seats {} of the {} civilizations it asked for: {}. {} "
					+ "pairs were drawn and could not be seated (§S3.2.4). Pool: {}", placed.size(),
					asked, cause.description(), unseated, pool);
		}
	}
}
