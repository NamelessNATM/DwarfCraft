package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.random.RandomScope;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Reject and re-roll: a founding run again on a derived attempt until the player's
 * {@link RejectPolicy} accepts what came out (§S3.2.4).
 *
 * <h2>The re-roll is derived, which is what makes Reject portable at all</h2>
 *
 * <p>DF discards the world and generates a fresh one from a fresh seed. A Minecraft seed is a
 * promise — the player typed it and expects that world — so attempt <em>N</em> is derived from
 * {@code (worldSeed, attemptIndex)} instead: the stream of each attempt is a named child of the
 * world seed's tree ({@code founding/attempt:N}), so one seed always yields one accepted world, and
 * yields it again on a re-created world with the same seed and the same packs. The mechanic and the
 * promise both survive; that is the argument in §S3.8's table.
 *
 * <p><b>The attempt index is not stored anywhere</b>, and must not be: it is a position in a
 * derivation, re-walked from zero by anything that re-founds the same seed. A saved "we accepted on
 * attempt 3" would be a second answer able to disagree with the derivation that produced it (§1e).
 *
 * <h2>The cost of a rejected attempt is measured, not assumed</h2>
 *
 * <p>Every rejected attempt is a whole founding thrown away, and founding costs about eight seconds
 * of the loading screen. So each attempt is timed and each rejection logs what it cost and what the
 * rejections have cost in total — an operator watching a world take a minute to create is owed the
 * arithmetic, and "a handful of attempts is seconds" is a claim that has to be checkable against a
 * log rather than believed.
 *
 * <h2>A Reject on a reason the seed does not decide is refused</h2>
 *
 * <p>Two of the three reasons are functions of the loaded packs and not of the seed
 * ({@link RejectReason#rerollable}), so every derived attempt raises them identically and the loop
 * would spend the rest of the session founding worlds it will discard. That is not a re-roll, it is
 * a hang with a progress bar, so it throws instead — naming the reason, the toggle that would accept
 * it, and the fact that the data is what has to change. Failing loudly in dev is the house rule; a
 * loading screen that never ends is the alternative.
 *
 * <p><b>What is not bounded here is the re-rollable reason.</b> A world whose terrain cannot seat a
 * civilization at any attempt re-rolls without limit, exactly as DF does, and DF's player has an
 * abort button where ours has a loading screen. No attempt cap is invented for it — a guessed bound
 * is what §S3.2.3 refused for the stall detector, and the caller that will know whether more attempts
 * can help is §S3.3's, which does not exist yet. Until then every attempt announces its cost, which
 * is the part that makes the gap visible rather than silent.
 */
public final class FoundingAttempts {
	/** The root of the attempt streams. Changing it re-rolls every world's accepted attempt. */
	static final String ROOT_TAG = "founding";

	private FoundingAttempts() {
	}

	/**
	 * One attempt's outcome: what it founded, and which of §S3.2.4's reasons it raised.
	 *
	 * <p>Both, always — a world that raised a reason still produced something, and whether that
	 * something is kept is the policy's answer and not the attempt's. Use
	 * {@link RejectReason#raisedBy} to fill {@code raised} from a placement report rather than
	 * deciding it a second way.
	 */
	public record Attempt<T>(T world, Set<RejectReason> raised) {
		public Attempt {
			Objects.requireNonNull(world, "world");
			raised = raised == null || raised.isEmpty()
					? EnumSet.noneOf(RejectReason.class)
					: EnumSet.copyOf(raised);
		}

		/** An attempt nobody can reject. */
		public static <T> Attempt<T> clean(T world) {
			return new Attempt<>(world, EnumSet.noneOf(RejectReason.class));
		}
	}

	/**
	 * A founding, run over the stream its attempt was given.
	 *
	 * <p>Handed the scope rather than a {@link net.minecraft.util.RandomSource} so that everything
	 * downstream keeps its own named position under it (§A1): two attempts of one seed differ because
	 * their scopes differ, and nothing inside has to know an attempt index exists.
	 */
	@FunctionalInterface
	public interface Founding<T> {
		Attempt<T> found(RandomScope stream, int attemptIndex);
	}

	/**
	 * The world that was kept, and what the discarded ones cost.
	 *
	 * @param world what the accepted attempt founded
	 * @param attemptIndex which derived attempt it was; {@code 0} on a world accepted first time
	 * @param ignored reasons the accepted world raised and the policy chose to live with — a world
	 *        that starts with fewer civilizations than the readout promised, and knows it
	 * @param acceptedNanos what the kept attempt cost
	 * @param rejectedNanos what the discarded attempts cost between them, which is the number the
	 *        design's "founding is ~8s, so a handful of attempts is seconds" has to be checked against
	 */
	public record Founded<T>(T world, int attemptIndex, Set<RejectReason> ignored,
			long acceptedNanos, long rejectedNanos) {
		public Founded {
			Objects.requireNonNull(world, "world");
			ignored = ignored == null || ignored.isEmpty()
					? EnumSet.noneOf(RejectReason.class)
					: EnumSet.copyOf(ignored);
		}

		/** How many worlds were founded in all, the kept one included. */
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
					+ (rejectedNanos > 0 ? " (" + millis(rejectedNanos) + "ms discarded)" : "")
					+ (ignored.isEmpty() ? "" : ", ignoring " + ignored);
		}
	}

	/**
	 * Founds {@code worldSeed}'s world, re-rolling a derived attempt for as long as {@code policy}
	 * rejects what comes out.
	 *
	 * @param worldSeed the seed the player entered. Every attempt derives from it, so the accepted
	 *        world is a function of this and the loaded packs and of nothing else.
	 * @param policy the three toggles (§S3.2.4). {@link RejectPolicy#DEFAULT} rejects on all three.
	 * @param founding one whole founding, run once per attempt and discarded whole if rejected
	 * @throws IllegalStateException if a rejected reason is one no attempt could stop raising
	 */
	public static <T> Founded<T> found(long worldSeed, RejectPolicy policy, Founding<T> founding) {
		Objects.requireNonNull(policy, "policy");
		Objects.requireNonNull(founding, "founding");

		long rejectedNanos = 0;

		try (RandomScope attempts = RandomScope.root(worldSeed, ROOT_TAG)) {
			for (int attemptIndex = 0; ; attemptIndex++) {
				long start = System.nanoTime();
				Attempt<T> attempt;

				// One scope per attempt, closed before the next opens: a discarded world's stream is
				// discarded with it, and the next attempt's numbers come from its own name rather
				// than from wherever the last one stopped drawing.
				try (RandomScope stream = attempts.push("attempt:" + attemptIndex)) {
					attempt = Objects.requireNonNull(
							founding.found(stream, attemptIndex), "founding produced no attempt");
				}

				long elapsed = System.nanoTime() - start;
				Set<RejectReason> rejecting = rejecting(attempt.raised(), policy);

				if (rejecting.isEmpty()) {
					Set<RejectReason> ignored = attempt.raised();
					Founded<T> founded =
							new Founded<>(attempt.world(), attemptIndex, ignored, elapsed, rejectedNanos);

					announce(founded);
					return founded;
				}

				refuseUnrerollable(rejecting, attemptIndex);

				rejectedNanos += elapsed;

				// The measurement, at the only place that has it. A rejected attempt is a whole
				// founding thrown away, and the design's estimate of what that costs is checkable
				// here and nowhere else.
				DwarfCraft.LOGGER.warn("Attempt {} is discarded and the world re-rolled: {}. "
						+ "That attempt cost {}ms; {}ms has now been spent on worlds nobody will see "
						+ "(§S3.2.4)", attemptIndex, describe(rejecting), millis(elapsed),
						millis(rejectedNanos));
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
						+ "and not by the seed. Re-rolling would found worlds to discard until the "
						+ "session ended. Set that reason's toggle to Ignore to accept the world, or "
						+ "load packs that supply what it is missing (§S3.2.4)");
			}
		}
	}

	/** Says what was kept, and what the Ignore toggle cost the world that was kept. */
	private static <T> void announce(Founded<T> founded) {
		if (founded.attemptIndex() > 0) {
			DwarfCraft.LOGGER.info("The world is founded on derived attempt {} of {}; the {} discarded "
					+ "before it cost {}ms", founded.attemptIndex(), founded.attempts(),
					founded.attemptIndex(), millis(founded.rejectedNanos()));
		}

		for (RejectReason reason : founded.ignored()) {
			// §S3.8: DF's Ignore branch is silent, and the silence is the one thing not copied. This
			// line changes no simulation outcome — the world is accepted either way — so it is
			// observability rather than a divergence, and a founding that quietly seats fewer
			// civilizations than the readout promised is the failure this project has recorded twice.
			DwarfCraft.LOGGER.warn("This world is kept short: {} ({}), and that reason's toggle says "
					+ "Ignore. History starts with fewer civilizations than the dial asked for "
					+ "(§S3.2.4)", reason, reason.description());
		}
	}

	private static String describe(Set<RejectReason> reasons) {
		StringBuilder text = new StringBuilder();

		for (RejectReason reason : reasons) {
			text.append(text.isEmpty() ? "" : "; ").append(reason).append(" (")
					.append(reason.description()).append(')');
		}

		return text.toString();
	}

	private static long millis(long nanos) {
		return TimeUnit.NANOSECONDS.toMillis(nanos);
	}
}
