package com.dwarfcraft.sim.value;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The answer to "how much does this person care about this abstraction" (§E4, §E6).
 *
 * <p>{@link #ORDER} is §E6's walk written once: personal, culture, entity, then
 * {@link ValueStrength#NEUTRAL}. The entity tier is one step rather than one per kind of thing to
 * belong to, so the day religion arrives nothing in this class changes — a religion's profile is
 * read by the same step that reads a civilization's, because it arrives in the same slot.
 *
 * <p><b>Nothing here loads and nothing here throws</b> (§E6). Resolution takes a chain and a type
 * id: there is no site, no region and no ledger in the signature, so there is nothing for a later
 * "just load it and ask" fallback to attach to. An unregistered type, an unheld one, and a chain
 * whose tiers are all empty all answer — with NEUTRAL. Null arguments are the one exception, and
 * they are a caller bug rather than a state resolution has to represent.
 *
 * <p>No consumer may read this to infer an ethical stance, or an ethical stance to infer this
 * (§E1). Conversation reads strength thresholds into prose templates (§E8); values gate nothing
 * mechanical until DF's behaviour there is confirmed (§E4).
 *
 * <p>Pure, so a per-pass memo keyed on {@code (chain, type)} is available to catch-up if profiling
 * ever asks for one — discarded with the pass, never stored (§E6).
 */
public record ValueResolution(Identifier type, int strength, Optional<ValueTier> tier) {
	/** §E6's order for values. Public because it is the claim the chain's shape rests on. */
	public static final List<ValueTier> ORDER =
			List.of(ValueTier.PERSONAL, ValueTier.CULTURE, ValueTier.ENTITY);

	public ValueResolution {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(tier, "tier");
		ValueStrength.require(strength, tier.map(Object::toString).orElse("the neutral default"));
	}

	/**
	 * What this figure cares about {@code type} at: personal, then culture, then whatever they
	 * belong to, then neutral.
	 */
	public static ValueResolution of(ValueChain chain, Identifier type) {
		Objects.requireNonNull(chain, "chain");
		Objects.requireNonNull(type, "type");

		for (ValueTier tier : ORDER) {
			OptionalInt strength = chain.profile(tier).strength(type);

			if (strength.isPresent()) {
				return new ValueResolution(type, strength.getAsInt(), Optional.of(tier));
			}
		}

		return new ValueResolution(type, ValueStrength.NEUTRAL, Optional.empty());
	}

	/**
	 * Which tier answered, or empty when the chain fell through to neutral. Legibility: "you hold
	 * this dear" and "your people do" are different sentences, and the difference is the only reason
	 * resolution reports the tier at all. Which entity answered is not here — the tier says the
	 * answer came from what they belong to, and the caller knows what that is because it supplied
	 * it.
	 */
	@Override
	public Optional<ValueTier> tier() {
		return tier;
	}

	/** Whether no tier held a position and the neutral default answered instead. */
	public boolean isDefault() {
		return tier.isEmpty();
	}

	@Override
	public String toString() {
		return "ValueResolution[" + type + " -> " + strength
				+ (tier.isEmpty() ? " (neutral default)" : " from " + tier.get()) + "]";
	}
}
