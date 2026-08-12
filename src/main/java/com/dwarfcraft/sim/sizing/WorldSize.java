package com.dwarfcraft.sim.sizing;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * How far the civilized world goes (§S7.1b). One of the two knobs the sizing menu offers.
 *
 * <p><b>Boundary, not fullness.</b> This sets the radius of the Skeleton's extent and nothing else:
 * how many settlements stand inside that radius is {@link CivDensity}'s question. The two are
 * orthogonal on purpose, because founding cost scales with site count rather than with area — a
 * small crowded world and a large sparse one can cost the same, and a player who wants a long walk
 * between civilizations should not have to pay for a denser one to get it.
 *
 * <p><b>{@link #LARGE} is derived, not chosen.</b> §S7.1b's reference point is a 200-player
 * configuration at roughly 1,400 sites. At the density anchor vanilla gives us — village spacing of
 * 34 chunks against a 32-chunk region, so a shade under one site per region — that is about 1,400
 * <em>civilized</em> regions, which is not the same as 1,400 regions inside the radius: the frontier
 * thins, and at Normal density it discards a little over half of them. A radius of 31 holds 3,969
 * regions and civilizes 1,409 of them, which is the reference point. (A radius of 20 would hold
 * 1,681 and civilize 617 — the mistake worth writing down, because counting the square and
 * forgetting the thinning is off by a factor of two and looks right.)
 *
 * <p>{@link CivilizedExtent#MAX_RADIUS_REGIONS} is the same 31: the largest world the menu offers is
 * the largest world the extent can encode, so there is no size a player can ask for that the save
 * silently refuses.
 *
 * <p>{@link #SMALL} is §S7.1b's other reference point — the modest world that "founds in seconds and
 * stores a megabyte". At 121 civilized regions and the census population model, it stores almost
 * exactly that.
 */
public enum WorldSize implements StringRepresentable {
	SMALL("small", 8),
	MEDIUM("medium", 20),
	LARGE("large", 31);

	public static final Codec<WorldSize> CODEC = StringRepresentable.fromEnum(WorldSize::values);

	/** The dial's default. Medium is the middle of the ladder and nothing more than that. */
	public static final WorldSize DEFAULT = MEDIUM;

	private final String name;

	private final int radiusRegions;

	WorldSize(String name, int radiusRegions) {
		this.name = name;
		this.radiusRegions = radiusRegions;
	}

	/**
	 * The ordinal as the game rule stores it.
	 *
	 * <p>Game rules in 26.2 are {@code INT} or {@code BOOL} and nothing else, so an enum dial has to
	 * travel as a number. It is written down here rather than at the rule so that both ends of the
	 * conversion are one file apart from each other.
	 */
	public int ruleValue() {
		return ordinal();
	}

	/** The size a game rule value names, clamped rather than refused — the rule is hand-editable. */
	public static WorldSize fromRuleValue(int value) {
		WorldSize[] ladder = values();
		return ladder[Math.clamp(value, 0, ladder.length - 1)];
	}

	/** How far the civilized world reaches from the origin region, in regions. */
	public int radiusRegions() {
		return radiusRegions;
	}

	/** Every region inside the radius, civilized or not. The area density then thins. */
	public int regionsInRadius() {
		int side = 2 * radiusRegions + 1;
		return side * side;
	}

	/** How wide the civilized world is, in blocks — the number the menu shows as dimensions. */
	public int blocksAcross() {
		return (2 * radiusRegions + 1) * RegionPos.SIZE_BLOCKS;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
