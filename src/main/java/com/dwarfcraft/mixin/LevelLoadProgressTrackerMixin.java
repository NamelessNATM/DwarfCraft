package com.dwarfcraft.mixin;

import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.server.level.progress.LevelLoadProgressTracker;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes {@link LevelLoadListener.Stage#START_SERVER} a weighted segment of the load bar, so the
 * years of a world's founding show up on it (§A10). If this silently stops applying, founding still
 * runs and still logs; the loading screen simply sits at whatever percentage the chunk load left it
 * at — which is the frozen screen this exists to prevent, so every injection is {@code require = 1}.
 *
 * <p><b>Why a mixin</b> (mixins.md's three questions). There is no Fabric API for level-load
 * progress. An {@code @Accessor} cannot help: the tracker's arithmetic is the behaviour, not a field
 * to read. And it cannot live in our own class, because the number the client renders is this
 * object's — a parallel tracker of ours would be a second progress bar nothing displays.
 *
 * <p><b>What vanilla does here.</b> {@code tracksStage} returns true only for
 * {@code LOAD_INITIAL_CHUNKS} and {@code LOAD_PLAYER_CHUNKS}, so {@code start}, {@code update} and
 * {@code finish} return immediately for every other stage — {@code START_SERVER} is declared,
 * reportable, and weighted at zero, and nothing anywhere in 26.2 reports it. Progress is
 * {@code (finalizedWeight + segmentWeight × segmentFraction) / totalWeight}, and {@code totalWeight}
 * is <em>assigned</em> once, by {@code start(LOAD_INITIAL_CHUNKS, chunks)}.
 *
 * <p><b>The founding is reserved before the chunk load, not appended after it.</b> That is what
 * makes the bar monotonic from 0 to 100% across both phases. The reservation is
 * {@code start(START_SERVER, years)}, which happens on {@code SERVER_STARTING} — before the level
 * exists, so before anything can be loading — and it only claims room in the denominator; no segment
 * opens and the bar does not move. Because vanilla then <em>assigns</em> {@code totalWeight}, the
 * reservation is added back on the way out of that call, which is the second injection below.
 *
 * <p>Appending instead — the shape this replaced — moved finished chunk-load work to a smaller
 * fraction of a larger whole the moment founding opened, so the bar stepped down at the phase
 * boundary and then climbed. At 35 ms that was one frame nobody saw. At the minutes a large
 * configuration takes it is the standard hang signature, on a wait the player explicitly asked for.
 *
 * <p>The four injections:
 *
 * <ul>
 * <li>{@code start(START_SERVER, years)} reserves the years in {@code totalWeight} and opens
 * nothing. The bar keeps whatever it had, over a larger whole.
 * <li>{@code start(LOAD_INITIAL_CHUNKS, chunks)}, on return, adds the reservation back to the
 * {@code totalWeight} vanilla just assigned. Injected at {@code RETURN} with an explicit stage
 * guard rather than at {@code TAIL}, because the method returns early for stages it does not track.
 * <li>{@code update(START_SERVER, done, years)} opens the reserved segment on its first call and
 * sets the fraction, exactly as the tracked stages do.
 * <li>{@code finish(START_SERVER)} ends the founding, whatever it did. If the segment was opened it
 * is finalised, so the bar keeps the ground it gained. If it never opened — a world that turned out
 * to be founded already — the reservation is given back, which moves the bar <em>forward</em> onto a
 * smaller whole. Both cases are monotonic; a reservation that was never released is the one that
 * would leave the bar short of the end.
 * </ul>
 *
 * <p>HEAD with {@code cancellable}, rather than TAIL, for the three {@code START_SERVER} handlers:
 * vanilla's body is a no-op for this stage today, and cancelling means a future version that starts
 * weighting {@code START_SERVER} itself cannot double-count it — it would conflict loudly here
 * instead of drifting past 100% in the field.
 */
@Mixin(LevelLoadProgressTracker.class)
abstract class LevelLoadProgressTrackerMixin {
	@Shadow
	private int totalWeight;

	@Shadow
	private int finalizedWeight;

	@Shadow
	private int segmentWeight;

	@Shadow
	private float segmentFraction;

	@Shadow
	private native void updateProgress();

	/** Years claimed in the denominator but not yet being run. Zero when nothing is reserved. */
	@Unique
	private int dwarfcraft$foundingWeight;

	/** Whether those years are the segment currently advancing. */
	@Unique
	private boolean dwarfcraft$foundingOpen;

	@Inject(method = "start", at = @At("HEAD"), cancellable = true, require = 1)
	private void dwarfcraft$reserveFounding(LevelLoadListener.Stage stage, int years,
			CallbackInfo callback) {
		if (stage != LevelLoadListener.Stage.START_SERVER) {
			return;
		}

		dwarfcraft$foundingWeight = years;
		totalWeight += years;
		updateProgress();
		callback.cancel();
	}

	@Inject(method = "start", at = @At("RETURN"), require = 1)
	private void dwarfcraft$keepReservationAcrossTheChunkLoad(LevelLoadListener.Stage stage,
			int chunks, CallbackInfo callback) {
		if (stage != LevelLoadListener.Stage.LOAD_INITIAL_CHUNKS
				|| dwarfcraft$foundingWeight == 0) {
			return;
		}

		// This call assigned totalWeight rather than adding to it, so the reservation made before
		// the world started loading is no longer in the denominator. Without this the bar would run
		// to 100% on chunks alone and then have to be pushed back down for the founding.
		totalWeight += dwarfcraft$foundingWeight;
		updateProgress();
	}

	@Inject(method = "update", at = @At("HEAD"), cancellable = true, require = 1)
	private void dwarfcraft$advanceFounding(LevelLoadListener.Stage stage, int done, int total,
			CallbackInfo callback) {
		if (stage != LevelLoadListener.Stage.START_SERVER) {
			return;
		}

		if (!dwarfcraft$foundingOpen) {
			// The chunk load's own segment has been finalised by now, so this claims the slot
			// rather than sharing it: one segment is open at a time, which is vanilla's rule.
			segmentWeight = dwarfcraft$foundingWeight;
			dwarfcraft$foundingOpen = true;
		}

		segmentFraction = total == 0 ? 0.0F : (float) done / (float) total;
		updateProgress();
		callback.cancel();
	}

	@Inject(method = "finish", at = @At("HEAD"), cancellable = true, require = 1)
	private void dwarfcraft$finishFounding(LevelLoadListener.Stage stage, CallbackInfo callback) {
		if (stage != LevelLoadListener.Stage.START_SERVER) {
			return;
		}

		if (dwarfcraft$foundingOpen) {
			finalizedWeight += segmentWeight;
			segmentWeight = 0;
			segmentFraction = 0.0F;
			dwarfcraft$foundingOpen = false;
		} else {
			// Reserved and never run. Giving the room back is what lets an already-founded world
			// still reach the end of the bar.
			totalWeight -= dwarfcraft$foundingWeight;
		}

		dwarfcraft$foundingWeight = 0;
		updateProgress();
		callback.cancel();
	}
}
