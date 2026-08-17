package com.dwarfcraft.sim.history;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.TimeUnit;

/**
 * The founding that is running right now, for whoever is waiting on it (§S3.2.4).
 *
 * <h2>Why this is static, when nothing else in the project is</h2>
 *
 * <p>A world is founded on the server thread from {@code SERVER_STARTED}, and the thread that has to
 * see it is the client thread, blocked inside {@code Minecraft.doWorldLoad} waiting for that server
 * to become ready. At that moment neither holds a handle on the other's work: the client can reach
 * the {@code IntegratedServer} object, but a server object is not a founding, and the founding is a
 * call stack rather than a thing that can be looked up. There is no world to hang state off either —
 * the level exists, but a founding in progress is precisely the interval during which its saved data
 * is not yet the answer to anything.
 *
 * <p>So this is a noticeboard, not a store. <b>It holds no world state and nothing here is ever
 * persisted</b> — one attempt index, two timestamps, a set of reasons and a flag, all of it thrown
 * away by {@link #clear()} the moment the founding ends. Nothing reads it to decide a simulation
 * outcome; the only reader is a screen, and the only thing it writes back is a player's decision to
 * stop waiting. The standing rule against static mutable state is about world data outliving the
 * world it belongs to, and this outlives nothing.
 *
 * <p><b>One founding at a time is not a simplification.</b> A JVM founds one world at a time by
 * construction: single-player has one integrated server, and a dedicated server founds from
 * {@code /dwarfcraft pregen} on the server thread. If that ever stops being true, {@link #begin} is
 * where it will fail loudly rather than where two foundings will quietly overwrite each other.
 */
public final class FoundingInProgress {
	private static volatile Attempt current;

	private static final AtomicBoolean abortRequested = new AtomicBoolean();

	/**
	 * Whether the founding this server started was abandoned: the verdict, which outlives the board.
	 *
	 * <p><b>A third fact, not a spelling of the other two.</b> {@link #current} says a founding is
	 * running and {@link #abortRequested} says a player asked one to stop; this says one <em>has</em>
	 * stopped, and it is the only one of the three still true at the moment it matters. That moment is
	 * after the founding has unwound and the board has been closed, when the rest of {@code
	 * SERVER_STARTED} is about to write into a level directory that is on its way to being deleted
	 * (§S3.2.4). Asking the other two there gets "nothing is founding", which is also what a finished
	 * founding looks like.
	 *
	 * <p>Belongs to one server start, and is forgotten at the top of the next one
	 * ({@link #clearVerdict()}) — otherwise a player who abandons one world and then opens an old one
	 * carries the refusal into a world nobody abandoned.
	 */
	private static final AtomicBoolean abandoned = new AtomicBoolean();

	private FoundingInProgress() {
	}

	/**
	 * What the founding is doing, as much of it as a player waiting on one needs.
	 *
	 * @param index which derived attempt is running; {@code 0} on the first
	 * @param begunNanos when it started, so {@link #elapsedNanos()} is live rather than a snapshot
	 * @param lastDiscarded why the previous attempt was thrown away, empty on the first — the fact
	 *        that turns "attempt 4" from a number into a reason to lower the dial
	 * @param rejectedNanos what the discarded attempts have cost between them
	 */
	public record Attempt(int index, long begunNanos, Set<RejectReason> lastDiscarded,
			long rejectedNanos) {
		public Attempt {
			lastDiscarded = lastDiscarded == null || lastDiscarded.isEmpty()
					? EnumSet.noneOf(RejectReason.class)
					: EnumSet.copyOf(lastDiscarded);
		}

		/** How long this attempt has been running. Read now, not when the record was made. */
		public long elapsedNanos() {
			return System.nanoTime() - begunNanos;
		}

		public long elapsedMillis() {
			return TimeUnit.NANOSECONDS.toMillis(elapsedNanos());
		}

		public long rejectedMillis() {
			return TimeUnit.NANOSECONDS.toMillis(rejectedNanos);
		}

		/** Whether anything has been thrown away yet, which is what makes the re-roll visible. */
		public boolean hasDiscarded() {
			return index > 0;
		}
	}

	/**
	 * Opens the board for a founding about to start, and clears any abort left over from a previous
	 * one.
	 *
	 * <p>The flag is reset here rather than in {@link #clear()} so that an abort requested in the
	 * instant between a founding ending and the screen closing cannot be inherited by the next world
	 * the player creates.
	 */
	public static void begin() {
		abortRequested.set(false);
		clearVerdict();
		current = new Attempt(0, System.nanoTime(), Set.of(), 0L);
	}

	/**
	 * The founding stopped because the player stopped waiting: this world is not going to exist.
	 *
	 * <p>Recorded where {@link FoundingAborted} is caught, and read by everything that would otherwise
	 * write into the abandoned world's own directory afterwards.
	 */
	public static void abandon() {
		abandoned.set(true);
	}

	/**
	 * Whether the founding of the world this server started was abandoned.
	 *
	 * <p><b>The question every write into the level directory has to ask after the founding.</b> A
	 * world that raised an abort is a world the creating client is in the middle of deleting, and
	 * anything written into it between those two moments is at best a file inside a directory that is
	 * about to vanish. At worst it is the reason the delete fails: minting opens the pack repository
	 * on files inside the level, and an open handle in a directory being removed is exactly the
	 * failure {@code AbandonedCreation} survives by leaving a husk behind.
	 */
	public static boolean abandoned() {
		return abandoned.get();
	}

	/**
	 * Forgets the previous founding's verdict, because this is a different one.
	 *
	 * <p>Called at the top of every founding decision rather than beside {@link #clear()}: the flag has
	 * to survive the founding it belongs to — that is the whole of its job — so the only safe place to
	 * drop it is before the next world is asked about.
	 */
	public static void clearVerdict() {
		abandoned.set(false);
	}

	/** Closes the board. Nothing is founding, and the screen has nothing to show. */
	public static void clear() {
		current = null;
	}

	/** The founding in progress, or {@code null} if no world is being founded in this JVM. */
	public static Attempt current() {
		return current;
	}

	/** Whether a world is being founded at all — the one question the loading screen asks first. */
	public static boolean founding() {
		return current != null;
	}

	/**
	 * The player has stopped waiting.
	 *
	 * <p>Called from whichever thread the player's decision arrived on. It does not stop anything by
	 * itself: the founding notices at its next year or attempt boundary and throws
	 * {@link FoundingAborted} there.
	 */
	public static void requestAbort() {
		abortRequested.set(true);
	}

	/** Whether {@link #requestAbort()} has been called for the founding now running. */
	public static boolean abortRequested() {
		return abortRequested.get();
	}

	/** The board's abort, for handing to a founding. */
	public static FoundingAbort abort() {
		return FoundingInProgress::abortRequested;
	}

	/**
	 * The board's watch, for handing to {@link FoundingAttempts}.
	 *
	 * <p>Writes are from the founding thread only, and every field a reader touches is behind one
	 * volatile write of {@link #current}, so a screen never sees an attempt index from one attempt
	 * beside a start time from another.
	 */
	public static FoundingWatch watch() {
		return new FoundingWatch() {
			@Override
			public void begun(int attemptIndex) {
				Attempt previous = current;

				current = new Attempt(attemptIndex, System.nanoTime(),
						previous == null ? Set.of() : previous.lastDiscarded(),
						previous == null ? 0L : previous.rejectedNanos());
			}

			@Override
			public void discarded(int attemptIndex, Set<RejectReason> reasons, long attemptNanos,
					long rejectedNanos) {
				Attempt discarded = current;

				// The discard is written onto the attempt that is ending, so that the reason is on
				// screen for the instant between this attempt being thrown away and the next one
				// announcing itself. begun() carries it forward from here.
				current = new Attempt(attemptIndex,
						discarded == null ? System.nanoTime() : discarded.begunNanos(),
						reasons, rejectedNanos);
			}

			@Override
			public void accepted(int attemptIndex, Set<RejectReason> ignored, long acceptedNanos,
					long rejectedNanos) {
				clear();
			}
		};
	}

	/** The reasons in the words a screen needs, joined. Empty when nothing has been discarded. */
	public static String describe(Set<RejectReason> reasons) {
		Objects.requireNonNull(reasons, "reasons");

		StringBuilder text = new StringBuilder();

		for (RejectReason reason : reasons) {
			text.append(text.isEmpty() ? "" : "; ").append(reason.description());
		}

		return text.toString();
	}
}
