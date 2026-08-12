package com.dwarfcraft.sim.seed;

import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

/**
 * The region seed override map: the saved half of seed derivation.
 *
 * <p>Every region's seed is derived on demand from {@link RegionSeeds}, so the common case stores
 * nothing at all. A region only appears here once it has been explicitly <em>pinned</em> to a
 * chosen seed, and only pinned regions are written. A world where nobody pinned anything never
 * writes this file: {@link SavedData} is only flushed once it is dirty, and nothing here marks it
 * dirty except {@link #pin} and {@link #unpin}.
 *
 * <p>Unpinning removes the entry outright rather than tombstoning it. The map is operator
 * configuration, not a ledger of things that happened in the world — an unpinned region simply
 * returns to its derived seed, and no historical query reads this.
 */
public class RegionSeedData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final Codec<List<Pin>> PINS_CODEC = Pin.CODEC.listOf().validate(RegionSeedData::rejectDuplicates);

	private static final MapCodec<RegionSeedData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			PINS_CODEC.optionalFieldOf("overrides", List.of()).forGetter(RegionSeedData::pins))
			.apply(instance, RegionSeedData::new));

	public static final SaveFormat<RegionSeedData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<RegionSeedData> CODEC = FORMAT.codec();

	/** Packed region position to pinned seed. Iteration order is never observed; encoding sorts. */
	private final Map<Long, Long> overrides = new HashMap<>();

	public RegionSeedData() {
	}

	private RegionSeedData(List<Pin> pins) {
		for (Pin pin : pins) {
			overrides.put(key(pin.x(), pin.z()), pin.seed());
		}
	}

	/**
	 * The seed to simulate the region at {@code (regionX, regionZ)} with: the pinned seed if the
	 * region has one, otherwise the derived seed.
	 */
	public long seedFor(long worldSeed, int regionX, int regionZ) {
		Long pinned = overrides.get(key(regionX, regionZ));
		return pinned != null ? pinned : RegionSeeds.derive(worldSeed, regionX, regionZ);
	}

	/** The pinned seed for a region, or empty if it derives its seed. */
	public OptionalLong pinnedSeed(int regionX, int regionZ) {
		Long pinned = overrides.get(key(regionX, regionZ));
		return pinned != null ? OptionalLong.of(pinned) : OptionalLong.empty();
	}

	public boolean isPinned(int regionX, int regionZ) {
		return overrides.containsKey(key(regionX, regionZ));
	}

	/** Pins a region to {@code seed}, replacing any existing pin. */
	public void pin(int regionX, int regionZ, long seed) {
		Long previous = overrides.put(key(regionX, regionZ), seed);

		if (previous == null || previous != seed) {
			setDirty();
		}
	}

	/** Returns whether the region had been pinned. */
	public boolean unpin(int regionX, int regionZ) {
		if (overrides.remove(key(regionX, regionZ)) == null) {
			return false;
		}

		setDirty();
		return true;
	}

	public int pinCount() {
		return overrides.size();
	}

	/** Every pin, ordered by position so an unchanged map always encodes to identical bytes. */
	public List<Pin> pins() {
		List<Pin> pins = new ArrayList<>(overrides.size());

		for (Map.Entry<Long, Long> entry : overrides.entrySet()) {
			long packed = entry.getKey();
			pins.add(new Pin((int) (packed >> 32), (int) packed, entry.getValue()));
		}

		pins.sort(Comparator.comparingInt(Pin::x).thenComparingInt(Pin::z));
		return pins;
	}

	/**
	 * A save holding two pins for one region is ambiguous — whichever loaded last would win, and
	 * which that is depends on file order. Refuse it instead of picking silently.
	 */
	private static DataResult<List<Pin>> rejectDuplicates(List<Pin> pins) {
		Set<Long> seen = new HashSet<>(pins.size());

		for (Pin pin : pins) {
			if (!seen.add(key(pin.x(), pin.z()))) {
				return DataResult.error(() -> "duplicate region seed override at "
						+ pin.x() + ", " + pin.z());
			}
		}

		return DataResult.success(pins);
	}

	private static long key(int regionX, int regionZ) {
		return ((long) regionX << 32) | (regionZ & 0xFFFF_FFFFL);
	}

	/** One override entry. Positions are region coordinates, not chunk or block coordinates. */
	public record Pin(int x, int z, long seed) {
		static final Codec<Pin> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("x").forGetter(Pin::x),
				Codec.INT.fieldOf("z").forGetter(Pin::z),
				Codec.LONG.fieldOf("seed").forGetter(Pin::seed))
				.apply(instance, Pin::new));
	}
}
