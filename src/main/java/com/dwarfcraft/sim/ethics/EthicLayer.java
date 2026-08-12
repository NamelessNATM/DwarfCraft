package com.dwarfcraft.sim.ethics;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What one tier of §E3's chain has an opinion about: trigger to stance, and nothing else.
 *
 * <p>The same class serves all three tiers because §E2 is emphatic that there is no second table —
 * a civilization's law and a figure's conscience are the same kind of statement about the same
 * triggers, and the only difference between them is which entry point reads them. A separate legal
 * layer type would be the structure §E2 spent its argument removing.
 *
 * <p><b>Stances are resolved against {@link Ethics} here, not at query time.</b> §E6 promises
 * resolution never fails, and a layer holding a stance id that no pack declares would be a promise
 * kept only until someone asked. Building a layer is where a bad reference is still attributable to
 * whoever supplied it; resolving is not.
 *
 * <p>{@link EthicTier#complete()} is enforced rather than trusted, and only {@code CIV} claims it.
 * A baseline missing a trigger is the case that would make §E6's walk fall through to
 * {@code NOT_APPLICABLE} for an act the world does have an opinion about — silently, and only for
 * that one act, which is the shape of bug that survives a playtest.
 *
 * <p>Not persisted here. The culture layer that drifts and the personal layer that events write on
 * top of belong to whoever owns those records — culture to History, personal to a claim (§E5) —
 * and a codec on this class would invite a fourth home for the same data.
 */
public final class EthicLayer {
	private final EthicTier tier;
	private final Map<Identifier, EthicStance> stances;

	private EthicLayer(EthicTier tier, Map<Identifier, EthicStance> stances) {
		this.tier = tier;
		this.stances = Map.copyOf(stances);
	}

	/**
	 * A layer over {@code ethics}, where {@code stances} maps trigger id to stance id. Both sides
	 * of every entry must be registered, and a {@code CIV} layer must cover every registered
	 * trigger.
	 */
	public static EthicLayer of(EthicTier tier, Ethics ethics, Map<Identifier, Identifier> stances) {
		Objects.requireNonNull(tier, "tier");
		Objects.requireNonNull(ethics, "ethics");
		Objects.requireNonNull(stances, "stances");

		Map<Identifier, EthicStance> resolved = new LinkedHashMap<>(stances.size());

		for (Identifier trigger : sorted(stances.keySet())) {
			Identifier stance = stances.get(trigger);

			if (ethics.trigger(trigger).isEmpty()) {
				throw new IllegalArgumentException(tier + " layer takes a position on " + trigger
						+ ", which is not a registered ethic trigger");
			}

			resolved.put(trigger, ethics.stance(stance).orElseThrow(() ->
					new IllegalArgumentException(tier + " layer sets " + trigger + " to " + stance
							+ ", which is not a registered stance; §E6's resolution promises never "
							+ "to fail, and it cannot keep that promise over a dangling reference")));
		}

		if (tier.complete()) {
			requireEveryTrigger(tier, ethics, resolved);
		}

		return new EthicLayer(tier, resolved);
	}

	/**
	 * A tier with no opinions — the usual state of {@code CULTURE} and {@code PERSONAL} (§E5).
	 *
	 * @throws IllegalArgumentException for a tier that must be complete. {@link Ethics} refuses an
	 *         empty trigger table, so an empty {@code CIV} layer is always a baseline with holes.
	 */
	public static EthicLayer empty(EthicTier tier) {
		Objects.requireNonNull(tier, "tier");

		if (tier.complete()) {
			throw new IllegalArgumentException(tier + " is complete over every registered trigger "
					+ "(§E3) and cannot be empty");
		}

		return new EthicLayer(tier, Map.of());
	}

	public EthicTier tier() {
		return tier;
	}

	/** This tier's own position on {@code trigger}, if it has one. Never throws. */
	public Optional<EthicStance> stance(Identifier trigger) {
		return Optional.ofNullable(stances.get(trigger));
	}

	public boolean covers(Identifier trigger) {
		return stances.containsKey(trigger);
	}

	/** How many triggers this tier speaks to. Sparseness is real, not nominal (§E5). */
	public int size() {
		return stances.size();
	}

	public boolean isEmpty() {
		return stances.isEmpty();
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof EthicLayer layer && tier == layer.tier && stances.equals(layer.stances);
	}

	@Override
	public int hashCode() {
		return Objects.hash(tier, stances);
	}

	@Override
	public String toString() {
		return "EthicLayer[" + tier + ", " + stances.size() + " stances]";
	}

	private static void requireEveryTrigger(EthicTier tier, Ethics ethics,
			Map<Identifier, EthicStance> stances) {
		List<Identifier> missing = ethics.triggers().stream()
				.filter(trigger -> !stances.containsKey(trigger))
				.toList();

		if (!missing.isEmpty()) {
			throw new IllegalArgumentException(tier + " layer must carry a stance for every "
					+ "registered trigger (§E3) but is missing " + missing.size() + ": " + missing);
		}
	}

	/** Iteration order drives the messages above; a hash order would name a different trigger. */
	private static List<Identifier> sorted(Iterable<Identifier> ids) {
		List<Identifier> list = new ArrayList<>();
		ids.forEach(list::add);
		list.sort(null);
		return list;
	}
}
