package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.region.RegionPos;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * A settlement as a record: what it is, who built it, where it stands, and what its ground allows
 * (§59.4).
 *
 * <h2>The record cannot exist half-built, and that is the property being copied</h2>
 *
 * <p>DF's allocator is safe by <b>unreachability rather than by ordering</b>: across 920 bytes the
 * pointer never escapes — no store to memory, no callee publishes it, one return with every branch
 * rejoining above the two {@code push_back}s — so the site is published exactly once, at the end,
 * fully formed. That property survives someone adding a step in the middle; a carefully-ordered
 * sequence does not.
 *
 * <p>Java implements it here for free. Every component is required and validated in the constructor,
 * there is no setter, no builder and no second door, so a {@code Site} that exists is a
 * {@code Site} that is finished — and the failure path DF gets wrong (its unwind frees the site,
 * restores neither counter and orphans a registered child) is a constructor that either returns or
 * throws. <b>The caller's single act is the registry write</b>, and it has nothing else it could do
 * with what it is handed.
 *
 * <h2>What is deliberately not here</h2>
 *
 * <p><b>No entity link and no territory.</b> A freshly allocated site has no affiliation whatsoever:
 * DF's four founding functions contain zero stores to the site's link vector, and its 12-call
 * allocator census contains neither the influence disc nor the territory tile — both live in the
 * caller, immediately adjacent, on every founding path (§59.9, §59.11). The natural implementation
 * stamps the founder's link while it has the founder in hand, which is why this is a guard and not
 * a comment.
 *
 * <p><b>No current-owner field.</b> The one scalar a site carries about entities is {@link #maker},
 * which is <em>who built it</em> and not <em>who holds it</em>. Ownership is a predicate over the
 * link list, evaluated every time it is asked, and DF's own current-owner field — wired to nothing,
 * persisted every save — is exactly the field that eventually gets read as truth (D12).
 *
 * <p><b>No seeds (D17).</b> DF rolls two at birth and never re-rolls them. Ours are keyed digests,
 * so a seed is derivable from the site key at any later moment and rolling one here buys nothing.
 * Deriving per-subject sub-seeds — keyed on {@code (site key, subject)} rather than walked off one
 * stream — additionally makes a site's layout stable across content updates, which a stored seed
 * cannot offer to a mod under development. What realisation must store is the <em>output</em> of
 * its first pass — resident count, brood identity — because that came from a roll and is not
 * recomputable. That is realisation's field to add, not this record's.
 *
 * <p><b>No size pair.</b> The only size DF's allocator writes is the cave arm's, and the cave arm is
 * a named hold that {@link SiteAllocator} refuses. A field every founding leaves at zero is a field
 * nothing reads, and it lands with the adoption arm that gives it a value.
 *
 * <p><b>No population.</b> A site's headcount is a scalar with a race tag out of which named figures
 * are withdrawn (D3), and the allocator's own baseline is overwritten by its caller in any case
 * (§59.5). It belongs to the population step, which is a different transaction.
 *
 * @param type what this site is, taken verbatim from the founder's template. Not resolved against a
 *        registry — see {@link SiteTypes}
 * @param name composed in the founder's tongue at {@link com.dwarfcraft.sim.name.NameTypes#SITE},
 *        which is the bare compound: the descriptive form belongs to the polity that holds a site,
 *        never to the settlement (§S10.7)
 * @param maker who built it, and provenance rather than ownership — permanently true, and true of a
 *        site its builders lost centuries ago. <b>Absent is legal and normal</b>: seven of DF's
 *        creators leave it unset, and everything that reads a site has to render without it
 * @param foundedYear the year it was founded. No tick: a founding runs before the world has a
 *        clock, and a tick nothing can date against would be a number with no reader
 */
public record Site(SiteId id, Identifier type, Name name, RegionPos position, Optional<CivId> maker,
		int foundedYear, Depth depth, Farming farming) {
	public static final Codec<Site> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.SITE.fieldOf("id").forGetter(Site::id),
			Identifier.CODEC.fieldOf("type").forGetter(Site::type),
			Name.CODEC.fieldOf("name").forGetter(Site::name),
			RegionPos.CODEC.fieldOf("position").forGetter(Site::position),
			SimIdCodecs.CIV.optionalFieldOf("maker").forGetter(Site::maker),
			Codec.INT.fieldOf("foundedYear").forGetter(Site::foundedYear),
			Depth.CODEC.fieldOf("depth").forGetter(Site::depth),
			Farming.CODEC.fieldOf("farming").forGetter(Site::farming))
			.apply(instance, Site::new));

	/**
	 * This site with {@code stamp} in place of the depth the allocator wrote — <b>the caller's stamp,
	 * and the one thing about a site that its own ground does not decide</b> (§59.9).
	 *
	 * <p>DF's allocator writes the ground's answer and every founding door overwrites it, differently:
	 * year-1 placement stamps {@code (0,1)} on a mountain hall and {@code (0,4)} on a dark fortress,
	 * expansion's door B stamps {@code (0,1)} unconditionally, and its door A stamps nothing at all.
	 * So <em>is this a land-holding site</em> is a fact about which door ran and is not recomputable
	 * from the site's own terrain — the one thing in the founding path that has to be stored rather
	 * than derived, and the reason this is a stamp rather than a query.
	 *
	 * <p>A wither and not a setter: the record stays finished-or-absent, and what a door publishes is
	 * a whole site rather than one it has been mutating. Named apart from {@link SiteLinks#stamp}'s
	 * verb on purpose — the link writer's single-door guard scans for {@code .stamped(}, and a site
	 * and a link stamping under one name would make that scan unable to tell them apart.
	 */
	public Site stampedDepth(Depth stamp) {
		Objects.requireNonNull(stamp, "depth");
		return new Site(id, type, name, position, maker, foundedYear, stamp, farming);
	}

	public Site {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(position, "position");
		Objects.requireNonNull(maker, "maker");
		Objects.requireNonNull(depth, "depth");
		Objects.requireNonNull(farming, "farming");
	}

	/**
	 * How far below the surface a site reaches, as a pair of levels rather than one depth.
	 *
	 * <p><b>The pair is read as a pair, and that is why it is one object.</b> Whether a site is
	 * land-holding for its civilization is the test {@code min == 0 && max > 0} — so {@code (0,0)}
	 * and {@code (1,1)} both fail it and only {@code (0,1)} passes. A single "depth" scalar cannot
	 * express the difference, and every reading that treated it as one got the gate backwards.
	 *
	 * <p><b>The allocator's own value fails the gate its caller reads</b> (§59.9). What the allocator
	 * writes is the ground's answer; the founding door stamps what the civilization's answer is, and
	 * the two doors stamp differently. A test that only checks "depth is set" passes on the broken
	 * case, so the values are asserted per door where those doors are built.
	 */
	public record Depth(int min, int max) {
		/** On the surface, reaching nothing below it. What every site that is not dug in carries. */
		public static final Depth SURFACE = new Depth(0, 0);

		public static final Codec<Depth> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("min").forGetter(Depth::min),
				Codec.INT.fieldOf("max").forGetter(Depth::max))
				.apply(instance, Depth::new));

		/**
		 * Whether a site of this depth is land-holding for the civilization that founded it — DF's
		 * {@code min_depth == 0 && max_depth > 0}, and the gate the year-1 door reads back off the
		 * site it just stamped (§59.9).
		 *
		 * <p><b>Here rather than at the caller, because it is the pair's own predicate and there are
		 * two doors that read it.</b> Written out at each of them it is a two-clause test that looks
		 * like "is the depth set", and every reading that treated it as one got it backwards:
		 * {@link #SURFACE} fails it and so does the allocator's own {@code (1,1)}. Only a site that
		 * starts at the surface and reaches below it passes.
		 */
		public boolean holdsLand() {
			return min == 0 && max > 0;
		}

		public Depth {
			if (min < 0 || max < min) {
				throw new IllegalArgumentException("a site reaching from level " + min + " to " + max
						+ "; depth counts downward from the surface and a site cannot end above "
						+ "where it starts");
			}
		}
	}

	/**
	 * What a site's ground will feed it with, as four levels the ground allows rather than four
	 * crops anyone has planted.
	 *
	 * <p>Written by the allocator from the tile and by nothing else here. <b>DF gates each ladder
	 * behind a flag on the founder's template as well</b>, and F1.4 authored them: what the tile
	 * writes is what the ground allows, and {@link com.dwarfcraft.sim.site.SiteShaping.FarmingGates}
	 * decides which of these four rungs the founder's people will actually work. A rung nobody works
	 * is zero here rather than a refusal.
	 */
	public record Farming(int pasture, int meadow, int smallCrops, int orchard) {
		/** What a site whose type says nothing about its ground carries. */
		public static final Farming NONE = new Farming(0, 0, 0, 0);

		public static final Codec<Farming> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("pasture").forGetter(Farming::pasture),
				Codec.INT.fieldOf("meadow").forGetter(Farming::meadow),
				Codec.INT.fieldOf("smallCrops").forGetter(Farming::smallCrops),
				Codec.INT.fieldOf("orchard").forGetter(Farming::orchard))
				.apply(instance, Farming::new));

		public Farming {
			require(pasture, "pasture");
			require(meadow, "meadow");
			require(smallCrops, "small crops");
			require(orchard, "orchard");
		}

		private static void require(int level, String what) {
			if (level < 0 || level > 100) {
				throw new IllegalArgumentException("a site whose ground supports " + what + " at "
						+ level + "; the ladders are levels out of 100, and a value outside that "
						+ "band is a unit confusion rather than very good soil");
			}
		}
	}
}
