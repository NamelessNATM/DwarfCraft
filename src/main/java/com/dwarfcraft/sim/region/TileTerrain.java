package com.dwarfcraft.sim.region;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * What one tile is like to the thing choosing a place to found on: the ground, and which biome it is
 * (§59.2).
 *
 * <h2>Composed rather than widened, and the difference is a seam</h2>
 *
 * <p>{@link TerrainClass} says a fifth term cannot appear in the survey without a field appearing on
 * it first, and that rule is still in force — this record does not break it, it sits above it. The
 * region survey counts the four terms and never learns a biome id; tile selection is handed the same
 * four <em>and</em> the id, because the id is not a fact about the ground at all. <b>It is the key
 * the founder's own tables are read with</b>, and the founder is exactly what region selection is
 * not allowed to consult (§59.1: a region is the same region whoever is looking at it).
 *
 * <p>So the two readers are told apart by their type rather than by a comment: anything holding a
 * {@link TerrainClass} cannot reach a biome, and the only thing holding one of these is the selector.
 *
 * <p><b>The biome is read twice at that selector and for opposite purposes</b> — as a weight through
 * {@code BiomeSupport} and as a filter through {@code SiteShaping.canFoundIn} — which is DF's trap
 * and is closed on the table side by the two being different types. This record supplies the key to
 * both and takes no view on either.
 *
 * @param biome the biome at the tile's centre column, at the surface. Never resolved against a
 *        registry here: it is a key into the founder's authored tables, the same shape a datapack
 *        wrote them in
 * @param ground the four terms the region survey counts, unchanged and unextended
 */
public record TileTerrain(Identifier biome, TerrainClass ground) {
	public TileTerrain {
		Objects.requireNonNull(biome, "biome");
		Objects.requireNonNull(ground, "ground");
	}

	/** Whether anybody could live here. False for open water. */
	public boolean land() {
		return ground.land();
	}

	/**
	 * Whether this tile is highland — DF's {@code region type == 3} asked of one tile.
	 *
	 * <p><b>This is what a founded site's mountain flag now reads.</b> It used to be the whole
	 * region's majority answer, which made a hall on the one meadow in a range a hall dug into rock.
	 */
	public boolean mountainous() {
		return ground.mountainous();
	}

	/**
	 * DF's savagery, still standing in as a bit rather than a band.
	 *
	 * <p>§59.2's cutoff is {@code savagery >= 66} and it zeroes a tile's base term outright. Ours
	 * zeroes it on the tag, which is the same act taken on a coarser field: what is missing is a
	 * per-tile 0–100 producer, and there is none in Minecraft to read. The <em>consequence</em> — that
	 * savage ground is worth nothing rather than worth less — is the half that carries the mechanic,
	 * and it is reproduced exactly.
	 */
	public boolean savage() {
		return ground.savage();
	}

	@Override
	public String toString() {
		return "TileTerrain[" + biome + (mountainous() ? ", mountain" : "")
				+ (savage() ? ", savage" : "") + (land() ? "" : ", water") + "]";
	}
}
