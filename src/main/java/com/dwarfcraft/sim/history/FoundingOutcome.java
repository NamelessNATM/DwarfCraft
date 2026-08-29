package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * What this world's founding was asked for, what it seated, and why the rest were never founded
 * (D11).
 *
 * <p><b>Written once, at the founding, and never again.</b> It is the same kind of record as the
 * world's age: an input to creation and its result, kept because neither survives anywhere else.
 * The dial is a game rule, which is a mutable thing a player or an operator can change at any time,
 * so "what this world asked for" stops being answerable the moment somebody turns it; and the cause
 * is a reading the placement loop took of a pool and a terrain that no longer exist by the time
 * anybody asks.
 *
 * <p><b>What is not stored is the count of civilizations.</b> {@link #placed} is here because it is
 * half of a sentence about the founding, and it agrees with the roster by construction — it is the
 * size of the list that was committed in the same call. A world that later gains a civilization
 * (§S3.7's held underworld breach) or loses one does not rewrite this: what a founding placed is a
 * fact about the founding, not a census, and {@code /dwarfcraft civs} is where the census lives.
 *
 * @param asked the dial the founding ran against (§S3.2.1)
 * @param placed how many civilizations that founding seated
 * @param cause why the rest were not, or {@link ShortfallCause#SEATED_IN_FULL} if there was no rest
 */
public record FoundingOutcome(int asked, int placed, ShortfallCause cause) {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<FoundingOutcome> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.INT.fieldOf("asked").forGetter(FoundingOutcome::asked),
			Codec.INT.fieldOf("placed").forGetter(FoundingOutcome::placed),
			ShortfallCause.CODEC.fieldOf("cause").forGetter(FoundingOutcome::cause))
			.apply(instance, FoundingOutcome::new));

	public static final SaveFormat<FoundingOutcome> FORMAT =
			SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<FoundingOutcome> CODEC = FORMAT.codec();

	public FoundingOutcome {
		Objects.requireNonNull(cause, "cause");

		if (asked < 0 || placed < 0 || placed > asked) {
			throw new IllegalArgumentException("a founding of " + placed + " out of " + asked
					+ "; a founding seats between none and all of what it was asked for (§S3.2.1)");
		}

		// The cause and the count are one statement, and a record that could disagree with itself is
		// the thing this whole entry keeps refusing (§S3.6.4). Refused where the record is built, so
		// the write that did it is named.
		if ((cause == ShortfallCause.SEATED_IN_FULL) != (asked == placed)) {
			throw new IllegalArgumentException("a founding of " + placed + " out of " + asked
					+ " with cause " + cause + "; a world is short exactly when it has a reason to "
					+ "be, and the two may not disagree (D11)");
		}
	}

	/** The founding's own reading of itself, taken from the loop that placed it (§S3.2.3). */
	public static FoundingOutcome of(CivPlacement.Report report) {
		Objects.requireNonNull(report, "report");

		return new FoundingOutcome(report.asked(), report.placed().size(), report.cause());
	}

	/** How many of the dial's civilizations this world never got. */
	public int shortfall() {
		return asked - placed;
	}

	/** Whether the world proceeded short (D19). */
	public boolean fellShort() {
		return shortfall() > 0;
	}

	/**
	 * The whole of D11 in one sentence: requested, placed, and — when they differ — why.
	 *
	 * <p>Plain English rather than a translation key, because its readers are commands and commands
	 * in this mod print plain English. It is written to sit after a verb ("its founding seated …").
	 */
	public String describe() {
		String seated = placed + " of the " + asked + " civilization" + (asked == 1 ? "" : "s")
				+ " this world asked for";

		return fellShort()
				? seated + " — " + shortfall() + " short, and " + cause.description()
				: seated;
	}

	@Override
	public String toString() {
		return "FoundingOutcome[" + describe() + "]";
	}
}
