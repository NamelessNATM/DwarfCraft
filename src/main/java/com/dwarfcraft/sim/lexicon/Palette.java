package com.dwarfcraft.sim.lexicon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A culture's filter over the lexicon for one name slot (§S10.3). Three stages, applied in order:
 *
 * <ul>
 *   <li>{@code select} — the symbol groups the slot draws from. Unspecified means the whole
 *       lexicon, which is the widening fallback of §S10.4 rather than a special case.
 *   <li>{@code subselect} — narrows the selection to concepts that are <em>also</em> in one of
 *       these groups. This is the intersection that gives a culture its flavour: select
 *       {@code war}, subselect {@code earth}, and you get the martial words a mountain people
 *       would use without a bespoke generator.
 *   <li>{@code cull} — removes concepts in these groups from what survived.
 * </ul>
 *
 * <p>Composition logic never branches on culture. A culture is exactly this data, which is what
 * makes "one algorithm, N cultures" true rather than aspirational.
 *
 * <h2>Why this cannot return nothing</h2>
 * §S10.4 calls an empty candidate table a defect. It is enforced here rather than trusted: each
 * stage that would empty the table is skipped and recorded as a {@link Widening}. Since
 * {@link Lexicon} refuses to be empty, the result is non-empty for every palette over every
 * lexicon — including palettes naming groups that do not exist, and culls that swallow everything
 * they were applied to.
 *
 * <p>Widening is recovery, not approval. A palette that reports one is misconfigured — it names a
 * group nothing is in, or culls its own selection away — and the {@link Resolution} carries that
 * out so a load-time check or a debug command can say so. The alternative, throwing, would let a
 * typo in a datapack take out name generation for the whole world.
 */
public record Palette(List<Identifier> select, List<Identifier> subselect, List<Identifier> cull) {
	/** Draws from the entire lexicon. What an unspecified slot resolves to (§S10.4). */
	public static final Palette UNRESTRICTED = new Palette(List.of(), List.of(), List.of());

	public static final Codec<Palette> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			groups("select").forGetter(Palette::select),
			groups("subselect").forGetter(Palette::subselect),
			groups("cull").forGetter(Palette::cull))
			.apply(instance, Palette::new));

	public Palette {
		select = List.copyOf(select);
		subselect = List.copyOf(subselect);
		cull = List.copyOf(cull);
	}

	/** The concepts this palette admits, sorted, never empty. */
	public List<Identifier> candidates(Lexicon lexicon) {
		return resolve(lexicon).candidates();
	}

	/** The candidates plus whichever stages had to be skipped to keep the table non-empty. */
	public Resolution resolve(Lexicon lexicon) {
		Set<Widening> widenings = EnumSet.noneOf(Widening.class);

		// An unspecified selection is not a widening: drawing from everything is the documented
		// meaning of "no palette", not a recovery from a broken one.
		List<Identifier> candidates = lexicon.concepts();

		if (!select.isEmpty()) {
			List<Identifier> selected = union(lexicon, select);

			if (selected.isEmpty()) {
				widenings.add(Widening.SELECT);
			} else {
				candidates = selected;
			}
		}

		if (!subselect.isEmpty()) {
			Set<Identifier> keep = new HashSet<>(union(lexicon, subselect));
			List<Identifier> narrowed = retain(candidates, keep, true);

			if (narrowed.isEmpty()) {
				widenings.add(Widening.SUBSELECT);
			} else {
				candidates = narrowed;
			}
		}

		if (!cull.isEmpty()) {
			Set<Identifier> drop = new HashSet<>(union(lexicon, cull));
			List<Identifier> kept = retain(candidates, drop, false);

			if (kept.isEmpty()) {
				widenings.add(Widening.CULL);
			} else {
				candidates = kept;
			}
		}

		return new Resolution(candidates, Set.copyOf(widenings));
	}

	/** A stage skipped because applying it would have left nothing to pick from. */
	public enum Widening {
		/** Every named selection group was empty or unknown. Fell back to the whole lexicon. */
		SELECT,
		/** The subselection shared no concept with the selection. Kept the selection. */
		SUBSELECT,
		/** The cull removed everything that survived selection. Kept the selection. */
		CULL
	}

	/**
	 * @param candidates sorted, non-empty
	 * @param widenings  empty for a well-formed palette; anything here is a datapack defect that
	 *                   was recovered from rather than propagated
	 */
	public record Resolution(List<Identifier> candidates, Set<Widening> widenings) {
		public Resolution {
			candidates = List.copyOf(candidates);
			widenings = Set.copyOf(widenings);

			if (candidates.isEmpty()) {
				throw new IllegalStateException("palette resolved to an empty candidate table; "
						+ "the widening in Palette#resolve failed to hold (§S10.4)");
			}
		}

		public boolean widened() {
			return !widenings.isEmpty();
		}
	}

	private static MapCodec<List<Identifier>> groups(String field) {
		return Identifier.CODEC.listOf().optionalFieldOf(field, List.of());
	}

	/** Sorted so a seeded pick over the result reproduces across JVMs. */
	private static List<Identifier> union(Lexicon lexicon, List<Identifier> groups) {
		Set<Identifier> merged = new TreeSet<>();

		for (Identifier group : groups) {
			merged.addAll(lexicon.symbolGroup(group));
		}

		return List.copyOf(merged);
	}

	private static List<Identifier> retain(List<Identifier> candidates, Set<Identifier> filter,
			boolean keepMatches) {
		List<Identifier> result = new ArrayList<>(candidates.size());

		for (Identifier candidate : candidates) {
			if (filter.contains(candidate) == keepMatches) {
				result.add(candidate);
			}
		}

		return result;
	}
}
