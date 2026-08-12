package com.dwarfcraft.command;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.IdKind;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.region.RegionPos;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Reading a {@link FigureId} back: from what an admin typed, and — as far as it is possible at all —
 * back to the region and ordinal it was derived from.
 *
 * <p><b>Derivation is a hash, so this is a search, not a decode.</b> An id is
 * {@code SHA-256(scheme, kind, regionId, ordinal)}, which cannot be inverted; the only way to say
 * which region owns an id is to derive candidates and look for a match. That is why {@link #locate}
 * takes the candidate regions from the caller and why it returns an absence rather than a guess:
 * outside the searched space the honest answer is "not found here", and printing a region the
 * search never checked would be worse than printing nothing.
 *
 * <p>The search is deliberately bounded and deliberately slow-but-finite: it runs on the server
 * thread and costs one digest per candidate pair. <b>Measured</b> at 107 ms for a complete miss over
 * a 131-region skeleton — two ticks' worth of the 50 ms budget, on a command an admin types and
 * waits for. That is why nothing but the command calls it, and why {@link #ORDINALS_SEARCHED} is a
 * bound rather than a loop that runs until it finds something.
 */
public final class FigureIds {
	/**
	 * Ordinals checked per candidate region. Region-local ordinals count from zero and a region's
	 * figure count is bounded by its job sites (§S3.6), so a low ordinal is overwhelmingly likely —
	 * but nothing caps it, which is exactly why the miss is reported with this number attached
	 * rather than as "no such figure".
	 */
	public static final int ORDINALS_SEARCHED = 4096;

	private FigureIds() {
	}

	/**
	 * The id an admin typed, accepting both the raw uuid and the {@code FIG:} display form logs and
	 * tooltips print. An absence means the text is not an id at all — which is a typo, and a
	 * different fact from an id that nothing is recorded under.
	 */
	public static Optional<FigureId> parse(String text) {
		Objects.requireNonNull(text, "text");
		String trimmed = text.trim();
		String prefix = IdKind.FIGURE.prefix().toLowerCase(Locale.ROOT) + ":";

		if (trimmed.toLowerCase(Locale.ROOT).startsWith(prefix)) {
			trimmed = trimmed.substring(prefix.length()).trim();
		}

		try {
			return Optional.of(FigureId.fromUuid(UUID.fromString(trimmed)));
		} catch (IllegalArgumentException notAUuid) {
			return Optional.empty();
		}
	}

	/**
	 * The {@code (region, ordinal)} pair {@code id} was derived from, if it is among the candidates
	 * and within {@link #ORDINALS_SEARCHED}. Pure: it reads no store and loads no region.
	 */
	public static Optional<Origin> locate(FigureId id, long worldSeed, List<RegionPos> candidates) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(candidates, "candidates");

		for (RegionPos pos : candidates) {
			// Derived once per region rather than once per ordinal: the region id is the expensive
			// half of the inner loop's input and does not change across it.
			RegionId region = RegionId.of(worldSeed, pos.x(), pos.z());

			for (long ordinal = 0; ordinal < ORDINALS_SEARCHED; ordinal++) {
				if (FigureId.of(region, ordinal).equals(id)) {
					return Optional.of(new Origin(pos, ordinal));
				}
			}
		}

		return Optional.empty();
	}

	/** Which region minted a figure, and which of its own figures they were. */
	public record Origin(RegionPos region, long ordinal) {
		public Origin {
			Objects.requireNonNull(region, "region");

			if (ordinal < 0) {
				throw new IllegalArgumentException("local ordinal must be non-negative, got " + ordinal);
			}
		}
	}
}
