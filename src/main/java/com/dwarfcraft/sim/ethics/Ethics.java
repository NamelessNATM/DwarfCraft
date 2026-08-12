package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Every loaded ethic trigger and stance. Immutable; a reload builds a new one rather than mutating
 * this.
 *
 * <p>Lists are sorted — triggers by id, stances by position — because both are iterated to build
 * player-facing output and to drive the annual pass, and a hash-ordered iteration would make the
 * same world produce a different history on a different JVM.
 *
 * <p>Three things fail construction rather than resolving to a default. An empty table, because
 * §E3's civilization baseline is "always complete: every registered trigger has a stance", and zero
 * triggers makes that vacuously true while silently removing ethics from the game. A missing
 * {@link #NOT_APPLICABLE}, because §E6's resolution bottoms out on it — without it, resolution has
 * no answer for an unstanced trigger and every consumer would need a branch for the missing case.
 * And two stances at one position, because §E2's continuum cannot order them.
 */
public final class Ethics {
	/**
	 * The stance §E6's chain walks down to when no tier has an opinion. Required: resolution
	 * promises never to fail, and this is what that promise is made of.
	 */
	public static final Identifier NOT_APPLICABLE = DwarfCraft.id("not_applicable");

	private final Map<Identifier, EthicTrigger> triggers;
	private final Map<Identifier, EthicStance> stances;
	private final List<Identifier> triggerIds;
	private final List<EthicStance> continuum;
	private final EthicStance notApplicable;

	private Ethics(Map<Identifier, EthicTrigger> triggers, Map<Identifier, EthicStance> stances) {
		this.triggers = Map.copyOf(triggers);
		this.stances = Map.copyOf(stances);

		List<Identifier> ids = new ArrayList<>(this.triggers.keySet());
		ids.sort(null);
		this.triggerIds = List.copyOf(ids);

		List<EthicStance> ordered = new ArrayList<>(this.stances.values());
		ordered.sort(Comparator.comparingInt(EthicStance::position));
		this.continuum = List.copyOf(ordered);

		this.notApplicable = this.stances.get(NOT_APPLICABLE);
	}

	public static Ethics of(Map<Identifier, EthicTrigger> triggers,
			Map<Identifier, EthicStance> stances) {
		Objects.requireNonNull(triggers, "triggers");
		Objects.requireNonNull(stances, "stances");

		if (triggers.isEmpty()) {
			throw new IllegalArgumentException("no ethic triggers loaded; a pack that declares none "
					+ "leaves every consumer resolving to " + NOT_APPLICABLE + " with nothing to say "
					+ "why (§E3)");
		}

		if (!stances.containsKey(NOT_APPLICABLE)) {
			throw new IllegalArgumentException("no " + NOT_APPLICABLE + " stance loaded; §E6's "
					+ "resolution bottoms out on it, so without it a chain with no opinion has no "
					+ "answer. Declared stances: " + sortedIds(stances));
		}

		requireDistinctPositions(stances);

		return new Ethics(triggers, stances);
	}

	public Optional<EthicTrigger> trigger(Identifier id) {
		return Optional.ofNullable(triggers.get(id));
	}

	public Optional<EthicStance> stance(Identifier id) {
		return Optional.ofNullable(stances.get(id));
	}

	/** Every trigger id, sorted. */
	public List<Identifier> triggers() {
		return triggerIds;
	}

	/** Every stance, gentlest first. This is §E2's continuum, in order. */
	public List<EthicStance> continuum() {
		return continuum;
	}

	/** The stance §E6 resolves to when nothing in the chain has one. Never absent. */
	public EthicStance notApplicable() {
		return notApplicable;
	}

	/**
	 * The stances that are the law's rather than the street's — crime's filter (§E2), asked rather
	 * than pattern-matched on id text.
	 */
	public List<EthicStance> formalSanctions() {
		return continuum.stream().filter(EthicStance::formalSanction).toList();
	}

	public int triggerCount() {
		return triggers.size();
	}

	public int stanceCount() {
		return stances.size();
	}

	private static void requireDistinctPositions(Map<Identifier, EthicStance> stances) {
		Map<Integer, Identifier> seen = new HashMap<>(stances.size());

		for (Identifier id : sortedIds(stances)) {
			EthicStance stance = stances.get(id);
			Identifier clash = seen.putIfAbsent(stance.position(), id);

			if (clash != null) {
				throw new IllegalArgumentException("stances " + clash + " and " + id
						+ " both sit at position " + stance.position()
						+ "; §E2's continuum cannot order two responses at one point");
			}
		}
	}

	private static List<Identifier> sortedIds(Map<Identifier, ?> map) {
		List<Identifier> ids = new ArrayList<>(map.keySet());
		ids.sort(null);
		return ids;
	}
}
