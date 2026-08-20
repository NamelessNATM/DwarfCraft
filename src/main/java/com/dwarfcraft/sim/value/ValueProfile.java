package com.dwarfcraft.sim.value;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * What one tier of §E4's chain cares about: value type to strength, and nothing else.
 *
 * <p>The same class serves all three tiers. A belief system's 64-slot profile (§E4) is the same
 * statement about the same types as a civilization's or a figure's, differing only in who holds it
 * — so religion, when it arrives, needs a generator and an entity to be, not a profile type and not
 * a tier of its own.
 *
 * <p><b>Types and strengths are checked here, not at query time.</b> §E6 promises resolution never
 * fails, and a profile holding a type no pack declares or a strength off the scale would be a
 * promise kept only until someone asked. Building a profile is where a bad entry is still
 * attributable to whoever supplied it; resolving is not.
 *
 * <p>Every tier is sparse and no tier is complete — see {@link ValueTier}. A profile that states
 * {@link ValueStrength#NEUTRAL} explicitly is kept as an entry rather than dropped: "this culture
 * has deliberately no position on martial prowess" and "this culture has never considered it"
 * resolve to the same strength but answer from different tiers, and the tier is what legibility
 * renders.
 *
 * <p><b>Persisted only where a profile was inherited rather than held.</b> A drifting culture's
 * profile belongs to History and a figure's derives from {@code (id, race, worldSeed)} (§E5), so
 * neither goes through {@link #codec}: writing either down would be the second home this class was
 * originally written to refuse. A site government's block is the one case that has no other home —
 * it is a snapshot of its parent civilization's worldview taken at derivation (§S3.5.1), and a
 * civ's block is a function of the <em>civ's</em> id, so a government deriving one from its own id
 * would roll a fresh character rather than inherit one. That is what makes the copy a stored field
 * and not a computation, and it is why the codec is a factory: the registry is needed to validate,
 * and it is not available where a static {@code CODEC} would be initialised.
 */
public final class ValueProfile {
	private final ValueTier tier;
	private final Map<Identifier, Integer> strengths;

	private ValueProfile(ValueTier tier, Map<Identifier, Integer> strengths) {
		this.tier = tier;
		this.strengths = Map.copyOf(strengths);
	}

	/**
	 * A profile at {@code tier} over {@code values}, where {@code strengths} maps value type id to a
	 * strength on {@link ValueStrength}'s scale. Every type must be registered.
	 */
	public static ValueProfile of(ValueTier tier, Values values, Map<Identifier, Integer> strengths) {
		Objects.requireNonNull(tier, "tier");
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(strengths, "strengths");

		Map<Identifier, Integer> resolved = new LinkedHashMap<>(strengths.size());

		for (Identifier type : sorted(strengths.keySet())) {
			if (values.type(type).isEmpty()) {
				throw new IllegalArgumentException(tier + " profile holds a strength for " + type
						+ ", which is not a registered value type; §E6's resolution promises never to "
						+ "fail, and it cannot keep that promise over a dangling reference");
			}

			resolved.put(type, ValueStrength.require(strengths.get(type), tier + " profile's " + type));
		}

		return new ValueProfile(tier, resolved);
	}

	/**
	 * A tier that cares about nothing — the usual state of every tier but the baseline, and the
	 * state of {@link ValueTier#ENTITY} for anybody who belongs to nothing (§E4).
	 */
	public static ValueProfile empty(ValueTier tier) {
		return new ValueProfile(Objects.requireNonNull(tier, "tier"), Map.of());
	}

	/**
	 * A codec for profiles at {@code tier}, validated against {@code values} on the way in.
	 *
	 * <p>A factory rather than a constant for the reason {@link com.dwarfcraft.sim.race.CivTemplate}'s
	 * is: the registry is a reload listener and a decode that could not see it would have to either
	 * skip the check {@link #of} exists to make or invent a second, weaker one. A type the pack has
	 * since dropped is a load failure rather than a silent drop, which is §S6.5's posture — a save
	 * naming a value nothing registers is a pack mismatch, and guessing past it produces a world
	 * whose entities care about fewer things than the file says.
	 */
	public static Codec<ValueProfile> codec(ValueTier tier, Values values) {
		Objects.requireNonNull(tier, "tier");
		Objects.requireNonNull(values, "values");

		return Codec.unboundedMap(Identifier.CODEC, Codec.INT)
				.xmap(strengths -> of(tier, values, strengths), profile -> profile.strengths);
	}

	public ValueTier tier() {
		return tier;
	}

	/** This tier's own strength for {@code type}, if it holds one. Never throws. */
	public OptionalInt strength(Identifier type) {
		Integer held = strengths.get(type);
		return held == null ? OptionalInt.empty() : OptionalInt.of(held);
	}

	public boolean covers(Identifier type) {
		return strengths.containsKey(type);
	}

	/** How many types this tier holds a position on. Sparseness is real, not nominal (§E5). */
	public int size() {
		return strengths.size();
	}

	public boolean isEmpty() {
		return strengths.isEmpty();
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof ValueProfile profile
				&& tier == profile.tier
				&& strengths.equals(profile.strengths);
	}

	@Override
	public int hashCode() {
		return Objects.hash(tier, strengths);
	}

	@Override
	public String toString() {
		return "ValueProfile[" + tier + ", " + strengths.size() + " strengths]";
	}

	/** Iteration order drives the messages above; a hash order would name a different type. */
	private static List<Identifier> sorted(Iterable<Identifier> ids) {
		List<Identifier> list = new ArrayList<>();
		ids.forEach(list::add);
		list.sort(null);
		return list;
	}
}
