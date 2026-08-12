package com.dwarfcraft.sim.history;

import net.minecraft.server.level.progress.LevelLoadListener;

import java.util.Objects;

/**
 * Founding progress on the loading screen, through the listener the world is already loading
 * against (§A10).
 *
 * <p><b>{@link LevelLoadListener.Stage#START_SERVER} is the stage this is.</b> 26.2 declares four
 * load stages and reports three of them; {@code START_SERVER} covers the server's own startup work
 * before players arrive, which is exactly when a world is founded, and nothing in vanilla currently
 * starts it. Using it is therefore not a borrowed stage — it is the one that was left for the work
 * that happens there.
 *
 * <p>In singleplayer the listener on the other end of this <em>is</em> the client's own load
 * tracker: {@code Minecraft} hands it to the integrated server at creation, so a call here moves the
 * bar the player is looking at, on the screen they are already on, with no packet, no screen of our
 * own and no client code. On a dedicated server the same calls reach the logging listener instead.
 *
 * <p>Vanilla's progress tracker ignores stages it does not weight, which is why
 * {@code LevelLoadProgressTrackerMixin} exists: without it these calls are correct and invisible.
 *
 * <p><b>The room is claimed before the world starts loading, not when the founding starts.</b>
 * {@link #reserve} runs on {@code SERVER_STARTING}, so the years are in the bar's denominator before
 * the chunk load fills it, and the bar is monotonic from 0 to 100% across both phases. The
 * alternative — opening the stage when the founding does — makes the bar step backwards at the phase
 * boundary and sit there, which at the minutes a large founding takes is indistinguishable from a
 * hang. Every reservation must reach a {@link #release} or an {@link #end}, or the bar stops short
 * of the end.
 */
public final class LevelLoadPreHistoryProgress implements PreHistoryProgress {
	private final LevelLoadListener listener;

	public LevelLoadPreHistoryProgress(LevelLoadListener listener) {
		this.listener = Objects.requireNonNull(listener, "listener");
	}

	/**
	 * Claims room on the load bar for a founding of up to {@code years} that has not begun yet.
	 *
	 * <p>Called before the level exists, which is why it takes the number the dial was left on
	 * rather than the world's captured age: whether this world is about to be founded at all is not
	 * knowable this early, and asking would mean reading saved data before the integrity check has
	 * seen it (§S6.5). A world that turns out to be founded already gives the room back through
	 * {@link #release}, which moves the bar forward rather than backwards.
	 */
	public static void reserve(LevelLoadListener listener, int years) {
		Objects.requireNonNull(listener, "listener");

		if (years > 0) {
			listener.start(LevelLoadListener.Stage.START_SERVER, years);
		}
	}

	/** Gives back room reserved for a founding that is not going to run. */
	public static void release(LevelLoadListener listener) {
		Objects.requireNonNull(listener, "listener");
		listener.finish(LevelLoadListener.Stage.START_SERVER);
	}

	/**
	 * Opens the reserved segment at zero. Not a {@code start}: the years were claimed before the
	 * chunk load, and starting the stage again would claim them twice.
	 */
	@Override
	public void begin(int totalYears) {
		if (totalYears > 0) {
			listener.update(LevelLoadListener.Stage.START_SERVER, 0, totalYears);
		}
	}

	@Override
	public void year(int yearsDone, int totalYears) {
		listener.update(LevelLoadListener.Stage.START_SERVER, yearsDone, totalYears);
	}

	@Override
	public void end(int totalYears, long elapsedNanos) {
		if (totalYears > 0) {
			// Closing a stage that was never started would finalise a segment of somebody else's
			// work, so a world with no pre-history says nothing here rather than saying it is done.
			// Its reservation was never made either, since reserve() ignores a zero-year dial.
			listener.finish(LevelLoadListener.Stage.START_SERVER);
		}
	}
}
