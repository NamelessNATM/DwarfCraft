package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EventId;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * {@link Cultures} over the shipped ethics table: drift picks a trigger and moves it somewhere else
 * on the continuum.
 *
 * <p><b>The drift is one step, not a re-roll.</b> A culture that abhors murder does not wake up
 * indifferent to it; it moves to a neighbouring stance, and three centuries of small steps are what
 * make one culture end up somewhere another did not. Re-rolling would make cultural identity a
 * random walk with no memory, which reads as noise rather than as history.
 *
 * <p>Built on {@link EthicShifts}, the same dated log §E5.2 uses for a person's conscience. That is
 * the primitive being reused rather than a second mechanism: a culture's stance is the latest shift
 * for a trigger, its history is the log, and the layer the chain reads is
 * {@link EthicShifts#layer(Ethics)}.
 */
public final class CultureBook implements Cultures {
	private final Ethics ethics;

	/** Where every culture starts: the civ baseline it drifts away from (§E3). */
	private final EthicLayer baseline;

	private final Events events;
	private final Map<CivId, EthicShifts> byCiv = new LinkedHashMap<>();

	public CultureBook(Ethics ethics, EthicLayer baseline, Events events) {
		this.ethics = Objects.requireNonNull(ethics, "ethics");
		this.baseline = Objects.requireNonNull(baseline, "baseline");
		this.events = Objects.requireNonNull(events, "events");

		if (baseline.tier() != EthicTier.CIV) {
			throw new IllegalArgumentException("a culture drifts from the civ baseline, not from a "
					+ baseline.tier() + " layer (§E3)");
		}
	}

	/** Restores a book from what was written down. */
	public CultureBook(Ethics ethics, EthicLayer baseline, Events events,
			Map<CivId, EthicShifts> existing) {
		this(ethics, baseline, events);
		byCiv.putAll(existing);
	}

	@Override
	public Set<CivId> drifted() {
		return Set.copyOf(byCiv.keySet());
	}

	/**
	 * The cultural layer: the latest stance this culture drifted to for each trigger, and nothing
	 * for the ones it never moved on. Sparse, as §E3 requires — an undrifted culture is an empty
	 * layer and resolves straight through to the civ baseline.
	 */
	@Override
	public EthicLayer layer(CivId civ) {
		EthicShifts shifts = byCiv.get(Objects.requireNonNull(civ, "civ"));

		if (shifts == null || shifts.isEmpty()) {
			return EthicLayer.empty(EthicTier.CULTURE);
		}

		Map<Identifier, Identifier> stances = new LinkedHashMap<>();

		for (Identifier trigger : ethics.triggers()) {
			shifts.latest(trigger).ifPresent(shift -> stances.put(trigger, shift.stance()));
		}

		return EthicLayer.of(EthicTier.CULTURE, ethics, stances);
	}

	@Override
	public List<EthicShift> shifts(CivId civ) {
		EthicShifts shifts = byCiv.get(Objects.requireNonNull(civ, "civ"));
		return shifts == null ? List.of() : shifts.entries();
	}

	@Override
	public boolean drift(CivId civ, int year, RandomSource random) {
		Objects.requireNonNull(civ, "civ");

		List<Identifier> triggers = ethics.triggers();

		if (triggers.isEmpty() || ethics.continuum().isEmpty()) {
			// No table to drift against. A world with no ethics data has no cultures to differ.
			return false;
		}

		Identifier trigger = triggers.get(random.nextInt(triggers.size()));
		EthicShifts held = byCiv.getOrDefault(civ, EthicShifts.EMPTY);
		Identifier from = held.latest(trigger).map(EthicShift::stance)
				.orElseGet(() -> baseline(trigger));

		Optional<Identifier> moved = step(from, random);

		if (moved.isEmpty() || moved.get().equals(from)) {
			return false;
		}

		Optional<EventId> cause = events.next();

		if (cause.isEmpty()) {
			// Nothing to attribute the shift to. §E5.2 records shifts dated and attributed or not at
			// all — an unattributed one is a belief with no story behind it.
			return false;
		}

		byCiv.put(civ, held.append(new EthicShift(trigger, moved.get(), year, cause.get())));
		return true;
	}

	/** Every culture's log, for persisting. */
	public Map<CivId, EthicShifts> logs() {
		return Map.copyOf(byCiv);
	}

	/** The civ baseline's stance for {@code trigger} — where a culture starts before it drifts. */
	private Identifier baseline(Identifier trigger) {
		return baseline.stance(trigger).map(EthicStance::id)
				.orElseGet(() -> ethics.continuum().getFirst().id());
	}

	/** One step along the continuum, in whichever direction there is room for. */
	private Optional<Identifier> step(Identifier from, RandomSource random) {
		List<EthicStance> continuum = ethics.continuum();
		int at = -1;

		for (int i = 0; i < continuum.size(); i++) {
			if (continuum.get(i).id().equals(from)) {
				at = i;
				break;
			}
		}

		if (at < 0) {
			// A stance this build does not know: a datapack dropped it after a save was written
			// (§E5's forward-compatibility case). Leave the culture where it is rather than guessing.
			return Optional.empty();
		}

		boolean up = random.nextBoolean();
		int moved = up ? at + 1 : at - 1;

		if (moved < 0 || moved >= continuum.size()) {
			moved = up ? at - 1 : at + 1;
		}

		if (moved < 0 || moved >= continuum.size()) {
			return Optional.empty();
		}

		return Optional.of(continuum.get(moved).id());
	}

	/** Allocates the event a shift is attributed to (§E5.2). A region's scratch buffer is one. */
	@FunctionalInterface
	public interface Events {
		Optional<EventId> next();
	}
}
