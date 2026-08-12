package com.dwarfcraft.sim.actor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One figure's actor standing: what they are, and the year they became it.
 *
 * <p>The year is not decoration. Region catch-up runs a pass per owed year (§A2), and a rebuild in
 * year 40 must see the world as it was in year 40 — a figure promoted to beast in year 300 is not
 * a beast on a year-40 list, and only a dated standing can say so. It is the same shape as §A8.1's
 * spans, one field short of one: nothing ends a standing, because a figure leaves a category by
 * taking another.
 *
 * <p>Superseded standings are not kept. What a figure used to be is a history question and belongs
 * to the event ledger, which records the promotion as something that happened; the roster answers
 * what they are now, which is the only question the rebuild asks.
 */
public record ActorStanding(ActorCategory category, int sinceYear) {
	/**
	 * A map codec rather than a codec: the standing is written flat beside the figure it belongs to
	 * in the roster's entry list, not as a nested object holding two fields.
	 */
	public static final MapCodec<ActorStanding> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ActorCategories.CODEC.fieldOf("category").forGetter(ActorStanding::category),
			Codec.INT.fieldOf("since").forGetter(ActorStanding::sinceYear))
			.apply(instance, ActorStanding::new));

	public ActorStanding {
		Objects.requireNonNull(category, "category");
	}

	/** Whether this standing had begun by {@code year}. */
	public boolean heldIn(int year) {
		return sinceYear <= year;
	}

	@Override
	public String toString() {
		return category + " since " + sinceYear;
	}
}
