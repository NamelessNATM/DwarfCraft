package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;

/**
 * World-scale state on disk: who ruled what and when, which wars ran, which civilizations stood
 * (§A8.1).
 *
 * <p>Always resident, and cheap to be: it holds spans over civilizations, reigns and wars, not
 * people or places. §A8.1 calls this "a little storage on a small structure" in exchange for turning
 * an expensive question — replaying dated events forward to reconstruct year-40 state — into a field
 * access.
 *
 * <p>The mutable holder exists because a {@link SavedData} must be no-arg constructible and must be
 * marked dirty on write. Everything it holds is the immutable {@link WorldHistory}, so a worker can
 * be handed {@link #history()} and read it for the length of a catch-up without a lock and without
 * anything changing underneath.
 */
public class WorldHistoryData extends SavedData {
	public static final int DATA_VERSION = 3;

	/**
	 * Frozen (§S6.5). Version 1's civilizations each carried a scalar {@code seat} region; F1.1 made
	 * the seat a flag on the civ-to-site link, and {@link Civilization#V1_CODEC} is where the field
	 * is read and dropped.
	 *
	 * <p><b>A version-1 world loses nothing by being read here.</b> The build that wrote it already
	 * founded through the link book, so its capital bits and the sites they point at are in the
	 * settlement save beside this one — the seat was on disk twice and only the redundant copy goes.
	 * A world older still holds no civilizations at all and reads as the empty history it is.
	 */
	private static final MapCodec<WorldHistoryData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			WorldHistory.V1_CODEC.optionalFieldOf("history", WorldHistory.EMPTY)
					.forGetter(WorldHistoryData::history))
			.apply(instance, WorldHistoryData::new));

	/**
	 * Frozen (§S6.5). Version 2 held no figure-entity links, because nothing minted any: F2.9's
	 * founder cohort is the first pass to put a person on an entity other than by seating them in an
	 * office, and the link list arrived with it.
	 *
	 * <p><b>A version-2 world loses nothing and gains nothing.</b> Its civilizations each have one
	 * named figure, who is on their roster through the reign and the incumbency that were always
	 * there. An empty link list is the true statement about a world founded before the cohort
	 * existed — see {@link WorldHistory#V2_CODEC}.
	 */
	private static final MapCodec<WorldHistoryData> V2 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			WorldHistory.V2_CODEC.optionalFieldOf("history", WorldHistory.EMPTY)
					.forGetter(WorldHistoryData::history))
			.apply(instance, WorldHistoryData::new));

	private static final MapCodec<WorldHistoryData> V3 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			WorldHistory.CODEC.optionalFieldOf("history", WorldHistory.EMPTY)
					.forGetter(WorldHistoryData::history))
			.apply(instance, WorldHistoryData::new));

	public static final SaveFormat<WorldHistoryData> FORMAT = SaveFormat.writing(DATA_VERSION, V3)
			.alsoReading(2, V2)
			.alsoReading(1, V1)
			.build();

	public static final Codec<WorldHistoryData> CODEC = FORMAT.codec();

	private WorldHistory history;

	public WorldHistoryData() {
		this(WorldHistory.EMPTY);
	}

	private WorldHistoryData(WorldHistory history) {
		this.history = Objects.requireNonNull(history, "history");
	}

	/** The world's history as it stands. Immutable; query it by year (§A8.2). */
	public WorldHistory history() {
		return history;
	}

	/** Replaces the history with {@code updated} — the result of one of its {@code with} calls. */
	public WorldHistory update(WorldHistory updated) {
		Objects.requireNonNull(updated, "updated");

		if (!updated.equals(history)) {
			history = updated;
			setDirty();
		}

		return history;
	}

	/**
	 * This record as a scope's handle on it (§A8): reads what stands, writes back and marks dirty.
	 *
	 * <p>Each write merges into {@link #history()} as it is at the moment of the call rather than
	 * into anything the handle captured, so a year that ends a reign and a year that founds a
	 * civilization do not overwrite each other, and the handle stays correct for the length of a
	 * five-hundred-year founding.
	 *
	 * <p><b>Server thread only</b>, because it mutates. A worker takes {@link #history()}.
	 */
	public Chronicle chronicle() {
		return new Chronicle() {
			@Override
			public WorldHistory state() {
				return history();
			}

			@Override
			public void record(Civilization civilization) {
				update(history().with(civilization));
			}

			@Override
			public void record(Reign reign) {
				update(history().with(reign));
			}

			@Override
			public void record(Incumbency incumbency) {
				update(history().with(incumbency));
			}

			@Override
			public void record(War war) {
				update(history().with(war));
			}

			@Override
			public void record(FigureEntityLink link) {
				update(history().with(link));
			}

			@Override
			public String toString() {
				return "Chronicle[world_history]";
			}
		};
	}
}
