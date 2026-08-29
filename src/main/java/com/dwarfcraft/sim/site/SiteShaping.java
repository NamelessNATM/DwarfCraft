package com.dwarfcraft.sim.site;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Everything a civilization template says about the settlements it can have: where they may stand,
 * what they are worth standing on, which of them it will take from somebody else, and what its
 * ground is allowed to feed it with (§59.2, §59.4).
 *
 * <h2>On the template, and on nothing else (F1.4)</h2>
 *
 * <p><b>Every list here is a statement about a civilization, never about a people.</b> DF holds all
 * of them on the entity raws and none on the creature, and this project has already made the
 * opposite mistake once in the same neighbourhood: the civ template was a field on {@link
 * com.dwarfcraft.sim.race.Race} until T2.4b, which made a template something one people owned. A
 * biome list on a race would be the same error with a longer fuse — one template can be founded by
 * several peoples, so two of them could disagree about where their shared civilization may be
 * founded and nothing would resolve the disagreement.
 *
 * <p>{@link com.dwarfcraft.sim.race.RaceLoader}'s field whitelist is what enforces the other half:
 * a race file that writes {@code start_biome} fails the reload naming the field, rather than
 * carrying a list nothing reads.
 *
 * <h2>Empty and unspecified are opposite, and that is why every field is required</h2>
 *
 * <p>DF's biome and site arrays default all-zero and the tokens only ever turn bits <em>on</em>, so
 * a raws file that mentions none of them describes a civilization that <b>may found nowhere and
 * will live nowhere</b>. That is a real, sayable state — and it is the exact state a pack author
 * gets by forgetting a line. So <b>none of these fields has a codec default</b>: a template that
 * omits one fails the reload, and a template that writes {@code []} has said the restrictive thing
 * on purpose.
 *
 * <p>{@link #support} is the one member that does not work that way, and it is a different kind of
 * field — a weight rather than a filter. An empty weight table is neutral. See {@link
 * BiomeSupport}, which is a class of its own precisely so the two can never be swapped.
 *
 * <h2>What reads which, and what does not read anything yet</h2>
 *
 * <p>{@link #farming} is read now, by {@link SiteAllocator}: it is DF's template flags 18/19 and
 * 51/52, and F2.1 shipped the terrain arm without them because they were not authored. They are
 * authored here and the gate is real — the goblin template closes all four, the elven one closes
 * the indoor pair.
 *
 * <p><b>{@link #foundBiomes}, {@link #settleBiomes} and {@link #support} have one reader between
 * them and it is not built: the tile selector.</b> Their trigger is named rather than invented —
 * §59.2's weight-then-filter scan and {@code CivSeats}' biome term both read exactly these three,
 * and there is no terrain query anywhere in this tree for either of them to ask. <b>Do not add a
 * consumer to justify the fields</b>, because a scoring rule invented backwards from a table is
 * terrain nobody generated. F2.2 is what that looks like done the other way round: it built DF's
 * region score whole and handed the terrain in as a value, so the rule landed without anything
 * having to invent what the world looks like.
 *
 * <p><b>{@link #likedSites} and {@link #toleratedSites} are held on conquest and migration</b>, for
 * the same reason. What a civilization takes over is conquest's question and where its members will
 * stay is migration's, and neither door exists.
 *
 * <p>The values are crude and are meant to be. §59's open question is whether to author a full
 * per-biome table up front or a rough mapping refined against a running world, and this is the
 * second: what is being fixed here is the structure, and a weight cannot be judged before a world
 * uses it.
 *
 * @param support what each biome is worth to this template, a weight and never a filter
 * @param foundBiomes where a civilization of this template may found its <em>first</em> site. DF's
 *        {@code start_biome}, and empty means nowhere
 * @param settleBiomes where every later site may stand. DF's {@code settlement_biome}. Vanilla DF
 *        distinguishes the two exactly once and it is the dwarves — found in mountains, expand into
 *        forest and grassland — which is the whole "dwarves come from the mountains but you meet
 *        them everywhere" texture, and it is reproduced here
 * @param likedSites the site types this template's civilizations will take from somebody else
 * @param toleratedSites the site types their members will live in. Always includes what they build:
 *        see the constructor
 * @param farming which of the ground's ladders this people is willing to work
 */
public record SiteShaping(BiomeSupport support, Set<Identifier> foundBiomes,
		Set<Identifier> settleBiomes, Set<Identifier> likedSites, Set<Identifier> toleratedSites,
		FarmingGates farming) {
	/**
	 * The fields as one template file writes them, flat rather than nested under a {@code
	 * site_shaping} key: DF's raws are flat tokens on the entity, and grouping them in Java is this
	 * project's convenience rather than a fact about the data. A {@link MapCodec} so
	 * {@link com.dwarfcraft.sim.race.CivTemplate}'s own codec can inline it.
	 *
	 * <p><b>Not one of these is optional.</b> See the class note: the default would be the
	 * restrictive answer and it would be reached by forgetting a line.
	 */
	public static final MapCodec<SiteShaping> CODEC = RecordCodecBuilder.mapCodec(
			instance -> instance.group(
					BiomeSupport.CODEC.fieldOf("biome_support").forGetter(SiteShaping::support),
					list("start_biome").forGetter(shaping -> List.copyOf(shaping.foundBiomes())),
					list("settlement_biome").forGetter(shaping -> List.copyOf(shaping.settleBiomes())),
					list("likes_site").forGetter(shaping -> List.copyOf(shaping.likedSites())),
					list("tolerates_site").forGetter(shaping -> List.copyOf(shaping.toleratedSites())),
					FarmingGates.CODEC.fieldOf("farming").forGetter(SiteShaping::farming))
					.apply(instance, SiteShaping::of));

	public SiteShaping {
		Objects.requireNonNull(support, "biome_support");
		Objects.requireNonNull(farming, "farming");
		foundBiomes = immutable(foundBiomes, "start_biome");
		settleBiomes = immutable(settleBiomes, "settlement_biome");
		likedSites = immutable(likedSites, "likes_site");
		toleratedSites = immutable(toleratedSites, "tolerates_site");
	}

	/**
	 * The shaping a file declares, with each list read in the order it was written and a repeat
	 * refused.
	 *
	 * <p>Refused rather than folded, for the reason a duplicated office is: these are DF's bool
	 * arrays, so a biome named twice is one bit set twice — the file says something it cannot mean,
	 * and the likeliest cause is a copied line whose other half was meant to be edited.
	 */
	public static SiteShaping of(BiomeSupport support, List<Identifier> foundBiomes,
			List<Identifier> settleBiomes, List<Identifier> likedSites,
			List<Identifier> toleratedSites, FarmingGates farming) {
		return new SiteShaping(support, distinct(foundBiomes, "start_biome"),
				distinct(settleBiomes, "settlement_biome"), distinct(likedSites, "likes_site"),
				distinct(toleratedSites, "tolerates_site"), farming);
	}

	/**
	 * Whether a civilization of this template may found its first site in {@code biome} — DF's
	 * {@code start_biome} hard reject, the second-cheapest of the four and the only one that reads
	 * the founder rather than the tile.
	 *
	 * <p><b>A list naming nothing says no to everything.</b> That is the whole point of the field
	 * being required: the answer a forgotten line produces is this one.
	 */
	public boolean canFoundIn(Identifier biome) {
		return foundBiomes.contains(Objects.requireNonNull(biome, "biome"));
	}

	/**
	 * Whether a later site of this template may stand in {@code biome} — DF's
	 * {@code settlement_biome}, which expansion and migration read and founding does not.
	 */
	public boolean canSettleIn(Identifier biome) {
		return settleBiomes.contains(Objects.requireNonNull(biome, "biome"));
	}

	/** Whether this template's civilizations want a site of {@code type} that somebody else holds. */
	public boolean likes(Identifier type) {
		return likedSites.contains(Objects.requireNonNull(type, "type"));
	}

	/** Whether this template's members will live in a site of {@code type}. */
	public boolean tolerates(Identifier type) {
		return toleratedSites.contains(Objects.requireNonNull(type, "type"));
	}

	@Override
	public String toString() {
		return "SiteShaping[" + foundBiomes.size() + " found, " + settleBiomes.size() + " settled, "
				+ support.size() + " weighted, " + farming + "]";
	}

	private static Set<Identifier> immutable(Set<Identifier> entries, String what) {
		return Collections.unmodifiableSet(
				new LinkedHashSet<>(Objects.requireNonNull(entries, what)));
	}

	private static Set<Identifier> distinct(List<Identifier> entries, String what) {
		Set<Identifier> seen = new LinkedHashSet<>(Objects.requireNonNull(entries, what).size());

		for (Identifier entry : entries) {
			if (!seen.add(Objects.requireNonNull(entry, what))) {
				throw new IllegalArgumentException("a civ template names " + entry + " twice in '"
						+ what + "'; the list is a set of bits and one of them is already set, so "
						+ "the second line changes nothing and is a line somebody meant to edit");
			}
		}

		return Collections.unmodifiableSet(seen);
	}

	private static MapCodec<List<Identifier>> list(String field) {
		return Identifier.CODEC.listOf().fieldOf(field);
	}

	/**
	 * Which of a site's four farming ladders its founder's people will actually work: DF's template
	 * flags 18/19 and 51/52, transcribed as the indoor and outdoor halves of a crop pair and an
	 * orchard pair (§59.4).
	 *
	 * <p><b>This is the half F2.1 left open, and it left it open deliberately.</b> The allocator
	 * writes a ladder off the tile; DF gates each rung behind a flag on the founder's template as
	 * well, and until the flags were authored a gate here would have been one that was always true —
	 * an invented rule wearing a transcription's clothes. They are authored now, so the gate is the
	 * data's.
	 *
	 * <p><b>Indoor or outdoor is decided by the site's own depth, not by the tile.</b> A site that
	 * reaches below the surface is farming indoors; one that does not is farming outdoors. Reading
	 * it off the depth the allocator has just computed rather than off {@link FoundingTile#mountain}
	 * keeps one statement of what "dug in" means — a second test against the ground could disagree
	 * with the depth pair, and the pair is what everything downstream reads.
	 *
	 * <p><b>Two pairs for four rungs, and the split is DF's rather than ours.</b> Pasture, meadow
	 * and small crops all ride the crop flag; only the orchard has its own. Grazing is not
	 * separately flagged in DF and a third pair invented for it would be a template field no
	 * transcription asked for.
	 *
	 * @param indoorFarming whether this people works crops and pasture in a site that reaches below
	 *        the surface
	 * @param outdoorFarming whether it works them in a site that does not
	 * @param indoorOrchards whether it grows trees below the surface
	 * @param outdoorOrchards whether it grows them above it
	 */
	public record FarmingGates(boolean indoorFarming, boolean outdoorFarming, boolean indoorOrchards,
			boolean outdoorOrchards) {
		/** A people that will not work any ground at all: what the goblins declare. */
		public static final FarmingGates NONE = new FarmingGates(false, false, false, false);

		public static final Codec<FarmingGates> CODEC = RecordCodecBuilder.create(
				instance -> instance.group(
						Codec.BOOL.fieldOf("indoor_farming").forGetter(FarmingGates::indoorFarming),
						Codec.BOOL.fieldOf("outdoor_farming").forGetter(FarmingGates::outdoorFarming),
						Codec.BOOL.fieldOf("indoor_orchards").forGetter(FarmingGates::indoorOrchards),
						Codec.BOOL.fieldOf("outdoor_orchards").forGetter(FarmingGates::outdoorOrchards))
						.apply(instance, FarmingGates::new));

		/**
		 * {@code ladder} with every rung this people will not work set to zero, given a site of
		 * {@code depth}.
		 *
		 * <p>Zeroed rather than refused: a ladder is what the ground <em>allows</em>, and a people
		 * that does not farm underground founding a hall in a mountain is an ordinary settlement
		 * that eats something else. The refusal would be a founding that throws on a legal pack.
		 */
		public Site.Farming gate(Site.Farming ladder, Site.Depth depth) {
			Objects.requireNonNull(ladder, "ladder");
			boolean indoors = Objects.requireNonNull(depth, "depth").max() > 0;
			boolean crops = indoors ? indoorFarming : outdoorFarming;
			boolean trees = indoors ? indoorOrchards : outdoorOrchards;

			return new Site.Farming(crops ? ladder.pasture() : 0, crops ? ladder.meadow() : 0,
					crops ? ladder.smallCrops() : 0, trees ? ladder.orchard() : 0);
		}

		@Override
		public String toString() {
			return "farms" + (indoorFarming ? " in" : "") + (outdoorFarming ? " out" : "")
					+ (indoorOrchards || outdoorOrchards ? ", orchards" : "")
					+ (indoorOrchards ? " in" : "") + (outdoorOrchards ? " out" : "");
		}
	}
}
