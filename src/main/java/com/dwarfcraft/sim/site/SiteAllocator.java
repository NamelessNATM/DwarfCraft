package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.Race;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * The one door a site comes through (§59.4).
 *
 * <h2>Identity from the founder, elaboration from the tile</h2>
 *
 * <p>DF writes the type, the seeds and the name <em>before the site has coordinates at all</em>, and
 * applies everything terrain-conditional afterwards. That ordering is the transferable finding
 * rather than an accident of its layout: <b>a site's type is regenerable from its founder alone</b>,
 * and what the ground contributes is elaboration on top of a thing that is already what it is.
 *
 * <p>So this reads {@link CivTemplate#defaultSiteType} and the founder's tongue first, and
 * {@link FoundingTile} second. Nothing below reaches for terrain that was not handed in, and nothing
 * above reads the tile — which is what keeps the split a property of the code rather than a note
 * about it.
 *
 * <h2>The allocator is reason-agnostic</h2>
 *
 * <p><b>Every caller-specific meaning is stamped after this returns.</b> DF has four callers and
 * they differ in what they do next, not in what they ask for: the depth pair the founding door
 * wants, the links, the territory, the event, and the population — which the year-1 caller
 * overwrites outright. Taking the same seam means a fifth caller costs nothing here, and it means
 * this function has no opinion about <em>why</em> a site is being founded.
 *
 * <p><b>Two of those stampings are guarded rather than merely absent.</b> No entity-site link and no
 * territory is written here, because the natural implementation writes both — it has the founder in
 * hand and the position in hand at exactly the moment it should not use either. See
 * {@code AFreshSiteHasNoAffiliationTest}.
 *
 * <h2>The ladder is the ground's offer and the template's answer (F1.4)</h2>
 *
 * <p>What the tile arm below writes is what the ground <em>allows</em>. DF gates each rung behind a
 * flag on the founder's template as well — flags 18/19 and 51/52 — and F2.1 shipped without them
 * because they were not authored: a gate that is always true is an invented rule. They are authored
 * now, on {@link SiteShaping#farming}, and the gate reads the depth this function has just computed
 * rather than the tile, so "dug in" has one statement rather than two that could disagree.
 *
 * <h2>Randomness</h2>
 *
 * <p>Exactly one draw, and it is the name's. The tile arm below is a branch and not a roll: the same
 * founder on the same tile produces the same site every time, and a site's realisation seeds come
 * off its key when realisation asks rather than out of this stream (D17). Founding shares one
 * stream across the placement pass by design (D2), so the number of draws here being fixed is what
 * keeps a site's name from depending on its ground.
 */
public final class SiteAllocator {
	/**
	 * A hall dug into a mountain: pasture and small crops at half, one level down, and no meadow or
	 * orchard. The depth pair here is the ground's answer and fails the land-holding gate its caller
	 * reads — see {@link Site.Depth}.
	 */
	private static final Site.Farming DUG_IN = new Site.Farming(50, 0, 50, 0);

	private static final Site.Depth ONE_LEVEL = new Site.Depth(1, 1);

	/** A hall founded off a mountain: it farms the surface instead, and reaches nothing below it. */
	private static final Site.Farming ON_THE_SURFACE = new Site.Farming(70, 10, 0, 0);

	private SiteAllocator() {
	}

	/**
	 * Founds a site of {@code template}'s kind, named in {@code people}'s tongue, on {@code tile}.
	 *
	 * <p>Returns a finished record or throws. There is no partial site to hand back and no state
	 * outside the return value to roll back, so a caller that does not publish what it gets has
	 * founded nothing.
	 *
	 * @param maker who built it. Absent is legal — a site with no maker is a site whose builders are
	 *        not a civilization this world records, and every reader has to survive it
	 * @throws IllegalArgumentException if {@code template} declares the held cave type
	 */
	public static Site allocate(SiteId id, CivTemplate template, Race people, Optional<CivId> maker,
			FoundingTile tile, int year, Lexicon lexicon, NameGrammar grammar, RandomSource random) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(template, "template");
		Objects.requireNonNull(people, "people");
		Objects.requireNonNull(maker, "maker");
		Objects.requireNonNull(tile, "tile");
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(grammar, "grammar");
		Objects.requireNonNull(random, "random");

		Identifier type = template.defaultSiteType();

		if (SiteTypes.CAVE.equals(type)) {
			throw new IllegalArgumentException("the template " + template.id() + " founds "
					+ SiteTypes.CAVE + ", and the cave arm is held: it is the kobold and "
					+ "animal-people adoption path, which decides a site's size and hidden flag and "
					+ "is not built. A cave minted through the ordinary door would be a surface "
					+ "settlement wearing a cave's name");
		}

		// Composed before the tile is looked at, in the tongue of the people that founded it. A site
		// takes the bare compound; the descriptive form belongs to whoever holds it (§S10.7). The
		// palette is the general one because DF names sites from the culture's remaining symbols
		// rather than from its site symbols — the per-people selection is the authoring bill's.
		Name name = NameComposer.compose(lexicon, PaletteSet.UNRESTRICTED, people.language(),
				NameTypes.SITE, grammar, random);

		Site.Depth depth = Site.Depth.SURFACE;
		Site.Farming ground = Site.Farming.NONE;

		// The whole of the terrain arm, and it is inside one type. A hall is the only shipped site
		// whose ground changes it, and a hall off a mountain is a different settlement from one dug
		// into it: it farms the surface and reaches nothing below (§59.4).
		if (SiteTypes.MOUNTAIN_HALL.equals(type)) {
			depth = tile.mountain() ? ONE_LEVEL : Site.Depth.SURFACE;
			ground = tile.mountain() ? DUG_IN : ON_THE_SURFACE;
		}

		// The ground offered it; the founder's people decide whether they work it. A rung nobody
		// will work is zero rather than a refusal — a people that does not farm underground still
		// founds its hall, and eats something this build does not model yet.
		Site.Farming farming = template.siteShaping().farming().gate(ground, depth);

		// The region rather than the tile: a site is recorded at the granularity the world tier names
		// places, and the finer position the selector chose is a founding-time fact (see FoundingTile).
		return new Site(id, type, name, tile.region(), maker, year, depth, farming);
	}
}
