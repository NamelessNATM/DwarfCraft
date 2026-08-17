package com.dwarfcraft.sim.territory;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.Objects;
import java.util.Set;

/**
 * The world's claims on disk (§S3.4).
 *
 * <p>Always resident, and cheap to be: one entry per civilization holding a bounded list of region
 * coordinates, which is the same trade {@link com.dwarfcraft.sim.skeleton.CivilizedExtent} makes and
 * for the same reason — "which civilization claims where I am standing" must be answerable without a
 * disk read or a region load.
 *
 * <p>The mutable holder exists because a {@link SavedData} must be no-arg constructible and must be
 * marked dirty on write. Everything it holds is the immutable {@link Territory}.
 */
public class TerritoryData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<TerritoryData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Territory.CODEC.optionalFieldOf("territory", Territory.EMPTY)
					.forGetter(TerritoryData::territory))
			.apply(instance, TerritoryData::new));

	public static final SaveFormat<TerritoryData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<TerritoryData> CODEC = FORMAT.codec();

	private Territory territory;

	public TerritoryData() {
		this(Territory.EMPTY);
	}

	private TerritoryData(Territory territory) {
		this.territory = Objects.requireNonNull(territory, "territory");
	}

	/** The claims as they stand. Immutable, so a caller may hold it across a pass. */
	public Territory territory() {
		return territory;
	}

	/**
	 * Adds {@code regions} to what {@code civ} claims and marks the save dirty.
	 *
	 * <p>Server thread only. The union is taken against the record as it stands at the moment of the
	 * call rather than against anything a caller captured, so two civilizations stamped in one
	 * founding cannot overwrite each other.
	 *
	 * <p>Named for what it does rather than for §S3.4's verb: {@code stamp} is the artifact ledger's
	 * belief writer, and {@code OneCensusTest} holds that name to one caller by scanning for it.
	 */
	public Territory claim(CivId civ, Set<RegionPos> regions) {
		Territory updated = territory.with(civ, regions);

		if (!updated.equals(territory)) {
			territory = updated;
			setDirty();
		}

		return territory;
	}
}
