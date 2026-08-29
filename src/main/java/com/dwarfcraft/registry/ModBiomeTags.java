package com.dwarfcraft.registry;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

/**
 * The biome tags the region survey reads, in one place (§59.1).
 *
 * <p><b>Every one of these is a claim rather than a lookup, and that is why they are tags.</b> The
 * survey needs four things about a column and Minecraft volunteers only two of them: whether it is
 * ocean, and whether it is highland. The other two — savagery and alignment — are DF fields with no
 * counterpart anywhere in Minecraft's generator, so the mod has to decide them. A tag is the honest
 * home for a decision of that kind: it sits in data, it ships with an argued default, a datapack can
 * disagree with it without touching code, and nobody reading the scoring rule can mistake it for
 * something the world reported.
 *
 * <p>Contrast {@code CivTemplate}'s biome lists, which are the same shape and a different thing:
 * those say what one <em>people</em> wants, and they belong to the template because two peoples
 * disagree. These say what the <em>land</em> is, and no template gets a vote — a region is the same
 * region whoever is looking at it, which is what keeps region alignment a property of the world and
 * not a mirror of whoever is being founded.
 */
public final class ModBiomeTags {
	/**
	 * Land nobody lives in: what does not count toward a region's habitable area.
	 *
	 * <p>Ocean and nothing else. Rivers, beaches and deserts are counted — DF counts its equivalents
	 * too, and a coastline is the single most attractive thing a region can have under the mountain
	 * arm, so excluding what mountains meet would delete the term.
	 */
	public static final TagKey<Biome> UNINHABITABLE = of("uninhabitable");

	/**
	 * DF's {@code region type == 3}, asked of a Minecraft biome.
	 *
	 * <p>Ships as vanilla's {@code is_mountain} <em>and</em> {@code is_hill}. Vanilla splits the
	 * highland band across two tags for reasons about where biomes are placed rather than about
	 * relief — {@code is_mountain} holds the peaks and, oddly, meadow and cherry grove, while the
	 * windswept hills sit in {@code is_hill} — and DF's mountain region type is one band covering
	 * both. The mod's own mountain template already treats windswept hills as founding country, so
	 * taking only vanilla's narrower tag would have region selection and site shaping disagree about
	 * where the mountains are.
	 */
	public static final TagKey<Biome> MOUNTAINOUS = of("mountainous");

	/**
	 * DF's savagery band, standing in.
	 *
	 * <p><b>The least translatable of the four and the one to be most careful about.</b> DF savagery
	 * is a continuous 0-100 field generated independently of biome and laid over the map, and its
	 * effect is wildlife that makes a place hard to settle. Minecraft generates nothing of the kind:
	 * there is no per-position hostility, and every overworld biome shares essentially one monster
	 * list. So this is not the field translated, it is the field's <em>consequence</em> named — the
	 * country a settler would call wild — and it ships as the biomes that read that way: the jungles,
	 * the badlands, the swamps, the pale garden, the ice, the desert and the bare peaks.
	 *
	 * <p>Two properties of DF's field survive and they are the ones that matter to the score. It
	 * varies across the map, so it spreads regions rather than shifting them all equally; and it is
	 * subtracted outright rather than weighted, so savage ground is worth nothing rather than worth
	 * less. What does not survive is the continuity — ours is a bit, DF's is a band — which is why
	 * nothing here reproduces DF's {@code savagery >= 66} threshold. That belongs to tile selection,
	 * where a per-tile number would have somewhere to come from.
	 */
	public static final TagKey<Biome> SAVAGE = of("savage");

	/**
	 * Evil country: the goblins', and the one alignment a shipped template can match.
	 *
	 * <p>Narrow on purpose. DF's generator makes evil regions deliberately and can be relied on to
	 * produce them; Minecraft's makes none, so this is three biomes the game itself treats as
	 * sinister — the pale garden, the dark forest and the deep dark. Widening it would not make the
	 * override fire harder, it would make it fire everywhere, and an override that applies to a third
	 * of the world is a base term with extra steps.
	 */
	public static final TagKey<Biome> EVIL_LAND = of("evil_land");

	/**
	 * Good country.
	 *
	 * <p><b>Reachable from a region and, today, from nobody's template.</b> DF's good regions are
	 * matched by entity flag bits 31/32 and nothing shipped declares them — {@code CivTemplate.evil}
	 * is the only alignment flag a file can write. So a good region is generated, named, and earns
	 * the override for no one; it scores on its area like any other. That is an authoring line
	 * outstanding, not a mechanism outstanding, and it is left outstanding here because writing the
	 * flag is F2.10's business only if F2.10 is allowed to grow a second head.
	 */
	public static final TagKey<Biome> GOOD_LAND = of("good_land");

	private ModBiomeTags() {
	}

	private static TagKey<Biome> of(String path) {
		return TagKey.create(Registries.BIOME, DwarfCraft.id(path));
	}
}
