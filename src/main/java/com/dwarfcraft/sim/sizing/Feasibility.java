package com.dwarfcraft.sim.sizing;

import java.util.Objects;
import java.util.Optional;

/**
 * Whether this machine can comfortably hold the world being asked for.
 *
 * <p><b>It warns; it never blocks.</b> There is no sizing the menu refuses to create. A player on a
 * laptop who wants a Large crowded thousand-year world is allowed to have one — told, in the
 * clearest terms the detection supports, that it is above what their machine is recommended for and
 * what the largest comfortable world would be instead. Refusing would be guessing on their behalf
 * with a detection that cannot see how much else they are running.
 *
 * <p><b>It judges the estimate, and the estimate is now a measured number rather than the top of a
 * band</b> ({@link SizingConstants#FIGURES_PER_SITE_YEAR}, §E6). What is left pessimistic is the
 * heap model, deliberately: warning early is free, and warning late is a player who lost an
 * afternoon to a world that would not open.
 */
public final class Feasibility {
	/** Above this share of the heap, the world is tight. Below it, comfortable. */
	private static final double HEAP_COMFORTABLE = 0.35;

	/** Above this share of the heap, the world is above what this machine is recommended for. */
	private static final double HEAP_LIMIT = 0.70;

	/** Above this share of free disk, tight. Disk is judged more loosely: it is easier to free. */
	private static final double DISK_COMFORTABLE = 0.25;

	private static final double DISK_LIMIT = 0.60;

	private Feasibility() {
	}

	/** Which of the three things to tell a player. */
	public enum Band {
		/** This machine will not notice. */
		COMFORTABLE("comfortable"),

		/** It will fit, with less room to spare than is pleasant. */
		TIGHT("tight"),

		/** Above what this machine is recommended for. Allowed anyway; see the class note. */
		ABOVE_RECOMMENDED("above recommended");

		private final String description;

		Band(String description) {
			this.description = description;
		}

		public String description() {
			return description;
		}
	}

	/**
	 * A band, the reason for it, and — when the band is not comfortable — the largest world this
	 * machine is recommended for at the same pre-history length.
	 *
	 * <p>The recommendation holds the year dial where the player left it, because that dial is the
	 * one they are least likely to think of as a size (§S7.1c) and the one most likely to be the
	 * actual cause. Being told "your machine is fine for Medium/Normal at the 800 years you asked
	 * for" is a more useful sentence than being told to turn something unspecified down.
	 */
	public record Assessment(Band band, String reason, Optional<WorldSizing> recommendedMaximum) {
		public Assessment {
			Objects.requireNonNull(band, "band");
			Objects.requireNonNull(reason, "reason");
			Objects.requireNonNull(recommendedMaximum, "recommendedMaximum");
		}

		public boolean isComfortable() {
			return band == Band.COMFORTABLE;
		}
	}

	/** How {@code estimate} sits on {@code hardware}. */
	public static Assessment assess(SizingEstimate estimate, Hardware hardware) {
		Objects.requireNonNull(estimate, "estimate");
		Objects.requireNonNull(hardware, "hardware");

		Band heap = heapBand(estimate, hardware);
		Band disk = diskBand(estimate, hardware);
		Band band = heap.compareTo(disk) >= 0 ? heap : disk;

		String reason = heap.compareTo(disk) >= 0
				? "about " + SizingEstimate.bytesToString(estimate.heapBytes()) + " of "
						+ SizingEstimate.bytesToString(hardware.maxHeapBytes()) + " heap"
				: "about " + SizingEstimate.bytesToString(estimate.bytes()) + " of "
						+ SizingEstimate.bytesToString(hardware.usableDiskBytes()) + " free disk";

		return new Assessment(band, reason,
				band == Band.COMFORTABLE ? Optional.empty() : largestComfortable(estimate, hardware));
	}

	private static Band heapBand(SizingEstimate estimate, Hardware hardware) {
		double share = (double) estimate.heapBytes() / hardware.maxHeapBytes();
		return band(share, HEAP_COMFORTABLE, HEAP_LIMIT);
	}

	/** Unknown disk is not judged: a sandbox that will not answer is not evidence of a full one. */
	private static Band diskBand(SizingEstimate estimate, Hardware hardware) {
		if (!hardware.knowsDisk() || hardware.usableDiskBytes() == 0) {
			return Band.COMFORTABLE;
		}

		double share = (double) estimate.bytes() / hardware.usableDiskBytes();
		return band(share, DISK_COMFORTABLE, DISK_LIMIT);
	}

	private static Band band(double share, double comfortable, double limit) {
		if (share <= comfortable) {
			return Band.COMFORTABLE;
		}

		return share <= limit ? Band.TIGHT : Band.ABOVE_RECOMMENDED;
	}

	/**
	 * The biggest world on the size/density ladder that this machine is comfortable with, at the
	 * pre-history length already chosen.
	 *
	 * <p>Ordered by <em>recorded</em> population rather than by either dial, because that is what the
	 * machine actually pays for: a Small crowded world and a Large sparse one can be the same load,
	 * and the recommendation should name whichever of them is bigger and still fits. By simulated
	 * population it would sometimes name the wrong one — a sparse world simulates far more figures
	 * per byte than a crowded one, since nearly all of them are beasts and fewer than a third of
	 * those are ever written down (F2b). Empty means nothing on the ladder is comfortable — which
	 * the menu says plainly rather than dressing up as a suggestion.
	 */
	private static Optional<WorldSizing> largestComfortable(SizingEstimate asked, Hardware hardware) {
		WorldSizing best = null;
		long bestFigures = -1;

		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				// The civilization dial is carried across rather than derived per candidate: this
				// walks the ladder for the largest world that still fits, and a count the player
				// asked for is a fact about their request, not a property of the rung being tried.
				// It costs nothing either way — no term of the feasibility model reads it.
				WorldSizing candidate = new WorldSizing(size, density,
						asked.sizing().preHistoryYears(), asked.sizing().civilizations());
				SizingEstimate estimate = candidate.estimate();

				if (heapBand(estimate, hardware) != Band.COMFORTABLE
						|| diskBand(estimate, hardware) != Band.COMFORTABLE) {
					continue;
				}

				if (estimate.recordedFigures() > bestFigures) {
					best = candidate;
					bestFigures = estimate.recordedFigures();
				}
			}
		}

		return Optional.ofNullable(best);
	}
}
