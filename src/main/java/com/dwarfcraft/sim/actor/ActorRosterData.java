package com.dwarfcraft.sim.actor;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;
import java.util.Optional;

/**
 * The world's actor roster on disk: who is a beast, a civilized actor or a plotter, and since when.
 *
 * <p>Persisted rather than derived, by §S6.1's rule — a promotion is something that happened, and
 * the whole point of §A3 is that the category is not recomputable from the figure's other fields.
 * Global rather than region-scoped, and always resident, for the same reason the figure ledger is:
 * a standing must resolve without loading the region its holder came from, and it is sparse enough
 * to cost nothing (see {@link ActorRoster}).
 *
 * <p>Not on the {@code Figure} record, which does not change after mint. This is the same division
 * {@code EthicShiftLedger} makes for a conscience: what a figure <em>is</em> is written once, what
 * has <em>happened</em> to them lives in a store keyed by their id.
 *
 * <p><b>Both tiers write it, and that is checked rather than stated</b> (T0.3). The world tier
 * writes through {@code LedgerActorMint} and through civilization founding; the region tier writes
 * through the commit stage, which installs the roster its pass accumulated in the scratch buffer.
 * The region half used to be missing, and this paragraph used to say nothing wrote the store at
 * all — an asserted absence, green in exactly the world it was meant to rule out, while every
 * civilized region promoted actors at founding and lost every one of them at the freeze. What says
 * so now is {@code ActorRosterCommitTest}, which asserts a category survives a region being
 * dropped and its work-lists rebuilt: an assertion about a fact surviving cannot pass in a world
 * where the fact was never written.
 */
public class ActorRosterData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<ActorRosterData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			ActorRoster.CODEC.optionalFieldOf("actors", ActorRoster.EMPTY)
					.forGetter(ActorRosterData::roster))
			.apply(instance, ActorRosterData::new));

	public static final SaveFormat<ActorRosterData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<ActorRosterData> CODEC = FORMAT.codec();

	private ActorRoster roster;

	public ActorRosterData() {
		this(ActorRoster.EMPTY);
	}

	private ActorRosterData(ActorRoster roster) {
		this.roster = Objects.requireNonNull(roster, "roster");
	}

	/** The roster as it stands. Immutable, so a caller may hold it across a rebuild safely. */
	public ActorRoster roster() {
		return roster;
	}

	public Optional<ActorStanding> standing(FigureId figure) {
		return roster.standing(figure);
	}

	/**
	 * Records that {@code figure} has stood as {@code category} since {@code year}, replacing
	 * whatever they were, and returns the roster afterwards.
	 *
	 * <p>There is no counterpart that takes them off a list, and there is nothing to take them off:
	 * the work-lists are rebuilt from this every year (§A3).
	 */
	public ActorRoster assign(FigureId figure, ActorCategory category, int year) {
		ActorRoster updated = roster.with(figure, category, year);

		if (updated != roster) {
			roster = updated;
			setDirty();
		}

		return roster;
	}

	public int size() {
		return roster.size();
	}
}
