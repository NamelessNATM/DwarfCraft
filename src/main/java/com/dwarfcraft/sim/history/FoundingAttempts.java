package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.random.RandomScope;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Reject and re-roll: a world placed again on a derived attempt until the player's
 * {@link RejectPolicy} accepts what came out, and only then given its years (§S3.2.4).
 *
 * <h2>The seam is the placement, not the founding (T2.6c)</h2>
 *
 * <p>DF rejects a world <em>before its history runs</em>. Civ placement sits at year 1, ahead of the
 * stage dispatch, and a placement that cannot seat the world's civilizations returns a failure the
 * driver discards the whole world on. The three hundred years never happen on a rejected attempt.
 *
 * <p>So an attempt here is two stages and the verdict sits between them: {@link Placing} seats the
 * civilizations, {@link RejectReason#raisedBy} reads what that placement raised, and {@link Years}
 * runs only if the policy kept it. Every one of §S3.2.4's three reasons is knowable the moment the
 * placement loop ends, which is what makes the split possible at all — the verdict is a function of
 * placement alone and needs nothing the years would produce.
 *
 * <p><b>Two defects close on that seam, and they are the same defect.</b> T2.6 put the verdict after
 * a whole founding, where the years had already committed themselves to saved data — so a Reject had
 * nothing it could discard and would have needed an undo nobody has written. And a re-roll at that
 * seam had to reroot the world tier's stream and every region's, which is rooted at the world seed
 * rather than passed down, so {@code founding/attempt:N} never reached the derivations it was meant
 * to move and attempt 1 drew attempt 0's numbers. Placing first fixes both: nothing is written before
 * the verdict, so discarding costs nothing and needs no undo, and the attempt index only has to reach
 * the placement's derivation — one stream, threaded through this loop's own scope.
 *
 * <p><b>"Nothing is written" is a guard rather than a claim</b> (T2.6e). It was documented here and
 * false by one line: a listener behind the founding's minted a datapack into the level directory of a
 * world that had just been abandoned, which is harmless only for as long as the delete that follows
 * succeeds — and that delete is the one step {@code AbandonedCreation} is written to survive failing.
 * What holds the sentence up now is {@code AbandonedFoundingWritesNothingTest}: the verdict outlives
 * the founding ({@link FoundingInProgress#abandoned()}), every write asks it, and an abandoned
 * founding is asserted to leave the directory it abandoned as it found it.
 *
 * <h2>The re-roll is derived, which is what makes Reject portable at all</h2>
 *
 * <p>DF discards the world and generates a fresh one from a fresh seed. A Minecraft seed is a
 * promise — the player typed it and expects that world — so attempt <em>N</em> is derived from
 * {@code (worldSeed, attemptIndex)} instead: each attempt's placement runs under a named child of the
 * world seed's tree ({@code founding/attempt:N}), so one seed always yields one accepted world, and
 * yields it again on a re-created world with the same seed and the same packs. The mechanic and the
 * promise both survive; that is the argument in §S3.8's table.
 *
 * <p><b>The years do not run under that scope</b>, and the attempt's scope is closed before they
 * start. They are the world tier's and each region's, rooted at the world seed as they have always
 * been (§A1) — and they do not need re-rooting, because the attempt that reached them is the only one
 * whose years ever run.
 *
 * <p><b>The attempt index is not stored anywhere</b>, and must not be: it is a position in a
 * derivation, re-walked from zero by anything that re-founds the same seed. A saved "we accepted on
 * attempt 3" would be a second answer able to disagree with the derivation that produced it (§1e).
 *
 * <h2>A rejected attempt costs a placement, not a founding</h2>
 *
 * <p>Which retires the arithmetic T2.6 wrote here. A discarded attempt is a placement loop over a
 * pool of pairs — microseconds — and not the eight seconds of a founding, because the years it would
 * have cost are the years that did not run. Each attempt is still timed and each rejection still logs
 * what it cost, but what the numbers are there to answer has changed: not "can we afford to re-roll"
 * — we can — but "is the loop making progress", which is the question a player watching an unbounded
 * re-roll actually has.
 *
 * <h2>A Reject on a reason the seed does not decide is refused</h2>
 *
 * <p>A reason that is a function of the loaded packs rather than of the seed
 * ({@link RejectReason#rerollable}) is raised identically by every derived attempt, so re-rolling
 * against it would spend the rest of the session placing worlds it will discard. That is not a
 * re-roll, so it throws instead — naming the reason, the toggle that would accept it, and the fact
 * that the data is what has to change. Failing loudly in dev is the house rule.
 *
 * <p><b>Since F1.2 that is every reason there is, so the loop below runs exactly one attempt.</b> The
 * one seed-decided reason was "nowhere to seat a civilization", and it was raisable only because our
 * seat pool was exclusive; DF quarters a crowded region's score rather than excluding anybody, so the
 * state it described no longer exists and the reason went with it ({@link CivSeats}). Everything
 * below the verdict — the discard, the rejected-nanosecond accounting, the watch's discarded call,
 * the derived per-attempt stream — is built, handled, and unreachable, which is the same posture
 * {@link RejectReason#NO_CONTROLLABLE_ENTITY} has as a reason nothing raises. <b>It is not deleted</b>:
 * the machinery is what a seed-decided reason plugs into, and re-deriving it later from a doc is how
 * the T2.6 arithmetic got written wrong the first time.
 *
 * <h2>The re-rollable reason is bounded by the player, and by nothing else</h2>
 *
 * <p>A world whose terrain cannot seat a civilization at any attempt re-rolls without limit, exactly
 * as DF's does. <b>No attempt cap is invented for it, and none should be</b> — a guessed bound is
 * what §S3.2.3 refused for the stall detector, and no caller knows whether one more attempt helps.
 * But T2.6 read DF's mechanic as "unbounded" when it is unbounded <em>and watched</em>: DF's player
 * sees the reject count climb and stops it. That is the bound, and it is a person rather than a
 * number.
 *
 * <p>So both halves are copied. {@link FoundingWatch} carries the attempt out to where somebody can
 * see it, and {@link FoundingAbort} carries their answer back in. The loop asks the abort once per
 * attempt, before that attempt's placement; the years of the accepted attempt ask it at every year
 * boundary through {@link FoundingAbort#checkedEachYear}, which is where the minutes are. Giving up
 * throws {@link FoundingAborted}, which is a decision and not a failure and is a different type from
 * the refusal above for exactly that reason.
 */
public final class FoundingAttempts {
	/** The root of the attempt streams. Changing it re-rolls every world's accepted attempt. */
	static final String ROOT_TAG = "founding";

	private FoundingAttempts() {
	}

	/**
	 * One attempt's placement: what it seated, and which of §S3.2.4's reasons that raised.
	 *
	 * <p>Both, always — a placement that raised a reason still seated something, and whether that
	 * something is kept is the policy's answer and not the placement's. Use
	 * {@link RejectReason#raisedBy} to fill {@code raised} from a placement report rather than
	 * deciding it a second way.
	 */
	public record Placed<P>(P placement, Set<RejectReason> raised) {
		public Placed {
			Objects.requireNonNull(placement, "placement");
			raised = raised == null || raised.isEmpty()
					? EnumSet.noneOf(RejectReason.class)
					: EnumSet.copyOf(raised);
		}

		/** A placement nobody can reject. */
		public static <P> Placed<P> clean(P placement) {
			return new Placed<>(placement, EnumSet.noneOf(RejectReason.class));
		}
	}

	/**
	 * The half of a founding a Reject is decided on: every civilization seated, and nothing written.
	 *
	 * <p>Handed the scope rather than a {@link net.minecraft.util.RandomSource} so that everything
	 * downstream keeps its own named position under it (§A1): two attempts of one seed differ because
	 * their scopes differ, and nothing inside has to know an attempt index exists.
	 *
	 * <p><b>Nothing an implementation does here may outlive the call on a rejected attempt.</b> That
	 * is the whole of what makes a discard free — there is no undo, and the reason there is no undo is
	 * that there is nothing to undo. A placement that commits to saved data has moved the seam back to
	 * where T2.6 had it.
	 */
	@FunctionalInterface
	public interface Placing<P> {
		Placed<P> place(RandomScope stream, int attemptIndex);
	}

	/**
	 * The years of the world that was kept: the expensive half, run once, on an accepted placement.
	 *
	 * <p>Runs outside the attempt's random scope, which is closed before it is called. Its streams are
	 * the world tier's and each region's, rooted at the world seed (§A1) and unaffected by which
	 * attempt reached them — there is only ever one attempt whose years run.
	 *
	 * <p>It takes the attempt index for what a founding says about itself, not for what it draws: the
	 * abort and the progress channel both name the attempt they belong to.
	 */
	@FunctionalInterface
	public interface Years<P, T> {
		T run(P placement, int attemptIndex);

		/**
		 * No years: the accepted placement is the whole of what was founded.
		 *
		 * <p>For exercising the decide half on its own. Nothing in production founds a world this way
		 * — a world with no pre-history is a dial of zero years, which is {@link PreHistory}'s answer
		 * and still runs through the machine (§A9).
		 */
		static <P> Years<P, P> none() {
			return (placement, attemptIndex) -> placement;
		}
	}

	/**
	 * The world that was kept, and what the discarded ones cost.
	 *
	 * @param world what the accepted attempt founded — its placement, given its years
	 * @param attemptIndex which derived attempt it was; {@code 0} on a world accepted first time
	 * @param ignored reasons the accepted world raised and the policy chose to live with — a world
	 *        that starts with fewer civilizations than the readout promised, and knows it
	 * @param acceptedNanos what the kept attempt cost, placement and years together — which is the
	 *        whole of what a founding costs, because the discarded attempts never reached the years
	 * @param rejectedNanos what the discarded attempts cost between them. Placements only (T2.6c), so
	 *        this is the number that says whether the loop is making progress rather than the one
	 *        T2.6 wrote it for
	 */
	public record Founded<T>(T world, int attemptIndex, Set<RejectReason> ignored,
			long acceptedNanos, long rejectedNanos) {
		public Founded {
			Objects.requireNonNull(world, "world");
			ignored = ignored == null || ignored.isEmpty()
					? EnumSet.noneOf(RejectReason.class)
					: EnumSet.copyOf(ignored);
		}

		/** How many worlds were placed in all, the kept one included. */
		public int attempts() {
			return attemptIndex + 1;
		}

		/** Whether the kept world raised a reason the policy chose to live with. */
		public boolean fellShort() {
			return !ignored.isEmpty();
		}

		public long totalNanos() {
			return acceptedNanos + rejectedNanos;
		}

		@Override
		public String toString() {
			return "accepted attempt " + attemptIndex + " of " + attempts() + " in "
					+ millis(totalNanos()) + "ms"
					+ (rejectedNanos > 0 ? " (" + millis(rejectedNanos) + "ms of discarded placements)"
							: "")
					+ (ignored.isEmpty() ? "" : ", ignoring " + ignored);
		}
	}

	/**
	 * Founds {@code worldSeed}'s world, re-placing a derived attempt for as long as {@code policy}
	 * rejects what comes out, and running {@code years} over the one it keeps.
	 *
	 * @param worldSeed the seed the player entered. Every attempt derives from it, so the accepted
	 *        world is a function of this and the loaded packs and of nothing else.
	 * @param policy the three toggles (§S3.2.4). {@link RejectPolicy#DEFAULT} rejects on all three.
	 * @param placing one placement, run once per attempt and discarded whole if rejected
	 * @param years the accepted world's pre-history, run once and never on a rejected attempt
	 * @throws IllegalStateException if a rejected reason is one no attempt could stop raising
	 */
	public static <P, T> Founded<T> found(long worldSeed, RejectPolicy policy, Placing<P> placing,
			Years<P, T> years) {
		return found(worldSeed, policy, FoundingAbort.never(), FoundingWatchLog.toLog(), placing,
				years);
	}

	/**
	 * The same founding, watched and abortable (§S3.2.4).
	 *
	 * <p>This is the whole of the bound on the re-rollable reason: {@code watch} is how a player comes
	 * to know that a fourth world has been thrown away, and {@code abort} is how they say to stop.
	 * There is no cap, and adding one would be the guess §S3.2.3 refused.
	 *
	 * @param abort asked once per attempt, before that attempt's placement runs. Never mid-placement:
	 *        a placement is the unit that can be discarded whole, and it is short enough that waiting
	 *        out the one already running costs nothing. The years — which are the minutes — ask it at
	 *        every year boundary through {@link FoundingAbort#checkedEachYear}.
	 * @param watch told what every attempt cost, whether it was kept or thrown away
	 * @throws FoundingAborted if {@code abort} answers yes — a player deciding, not a failure
	 */
	public static <P, T> Founded<T> found(long worldSeed, RejectPolicy policy, FoundingAbort abort,
			FoundingWatch watch, Placing<P> placing, Years<P, T> years) {
		Objects.requireNonNull(policy, "policy");
		Objects.requireNonNull(abort, "abort");
		Objects.requireNonNull(watch, "watch");
		Objects.requireNonNull(placing, "placing");
		Objects.requireNonNull(years, "years");

		long rejectedNanos = 0;

		try (RandomScope attempts = RandomScope.root(worldSeed, ROOT_TAG)) {
			for (int attemptIndex = 0; ; attemptIndex++) {
				// Asked before the attempt rather than after it, so that the answer costs nothing: a
				// player who has decided at attempt 3 does not then wait out a fourth placement to be
				// told it was thrown away too.
				if (abort.requested()) {
					throw new FoundingAborted(attemptIndex);
				}

				watch.begun(attemptIndex);

				long start = System.nanoTime();
				Placed<P> placed;

				// One scope per attempt, closed before the next opens — and closed before the years of
				// an accepted one begin. A discarded placement's stream is discarded with it, and the
				// next attempt's numbers come from its own name rather than from wherever the last one
				// stopped drawing.
				try (RandomScope stream = attempts.push("attempt:" + attemptIndex)) {
					placed = Objects.requireNonNull(
							placing.place(stream, attemptIndex), "an attempt placed nothing at all");
				}

				Set<RejectReason> rejecting = rejecting(placed.raised(), policy);

				if (!rejecting.isEmpty()) {
					refuseUnrerollable(rejecting, attemptIndex);

					// The discard, and it is the whole of it: the placement went out of scope having
					// written nothing, and the years it would have cost are the years that did not run.
					long discarded = System.nanoTime() - start;

					rejectedNanos += discarded;
					watch.discarded(attemptIndex, rejecting, discarded, rejectedNanos);
					continue;
				}

				// Accepted — and only now is anything committed. Every reject reason was decidable
				// above; nothing below can raise one.
				T world = Objects.requireNonNull(years.run(placed.placement(), attemptIndex),
						"the accepted attempt founded no world");

				long elapsed = System.nanoTime() - start;
				Set<RejectReason> ignored = placed.raised();

				watch.accepted(attemptIndex, ignored, elapsed, rejectedNanos);

				return new Founded<>(world, attemptIndex, ignored, elapsed, rejectedNanos);
			}
		}
	}

	/** Which of the raised reasons the policy answers with Reject. */
	private static Set<RejectReason> rejecting(Set<RejectReason> raised, RejectPolicy policy) {
		Set<RejectReason> rejecting = EnumSet.noneOf(RejectReason.class);

		for (RejectReason reason : raised) {
			if (policy.rejects(reason)) {
				rejecting.add(reason);
			}
		}

		return rejecting;
	}

	/**
	 * Refuses a Reject that no attempt could satisfy, rather than re-rolling against it forever.
	 *
	 * <p>The message is written for whoever has to act on it, and what they have to act on is never
	 * the seed: either the toggle moves to Ignore or the loaded packs change.
	 */
	private static void refuseUnrerollable(Set<RejectReason> rejecting, int attemptIndex) {
		for (RejectReason reason : rejecting) {
			if (!reason.rerollable()) {
				throw new IllegalStateException("attempt " + attemptIndex + " is rejected for "
						+ reason + " — " + reason.description() + " — and every further attempt of "
						+ "this seed raises it identically, because it is decided by the loaded packs "
						+ "and not by the seed. Re-rolling would place worlds to discard until the "
						+ "session ended. Set that reason's toggle to Ignore to accept the world, or "
						+ "load packs that supply what it is missing (§S3.2.4)");
			}
		}
	}

	private static long millis(long nanos) {
		return TimeUnit.NANOSECONDS.toMillis(nanos);
	}
}
