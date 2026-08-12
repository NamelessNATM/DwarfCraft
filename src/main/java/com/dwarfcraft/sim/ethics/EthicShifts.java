package com.dwarfcraft.sim.ethics;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything that ever moved one figure's conscience, in the order it happened (§E5.2).
 *
 * <p><b>Append-only, and that is the whole point.</b> There is no method here that removes, replaces
 * or rewrites an entry: {@link #append} returns a new value with one more record in it and no way to
 * lose the ones already there. A second shift on the same act is a second entry, not an overwrite —
 * a figure hardened on theft in year 212 and hardened again in year 240 has two events behind them,
 * and a store that kept only the latest stance would answer "what happened to this person" with the
 * last thing rather than with the history.
 *
 * <p>Resolution wants only the last word, which {@link #layer} gives it. That is a read over the
 * record, not the shape of the record: the log is what is written, and the layer is what is asked.
 *
 * <p><b>Years never go backwards.</b> Enforced on {@link #append} and on decode, because a ledger
 * whose entries were unordered would make "the last word" a question about file order — and because
 * a backdated shift is the catch-up loop the substrate forbids, arriving disguised as a record.
 *
 * <p>Entries naming a trigger or a stance the loaded pack does not declare are kept and skipped
 * rather than dropped (see {@link EthicShift}). §E6's resolution never fails, so nothing that
 * outlived its pack may reach the chain; §S8's ledgers do not silently lose records, so nothing that
 * outlived its pack may be deleted either. Keeping the row and filtering the view satisfies both.
 */
public final class EthicShifts {
	/** A figure nothing has happened to — nearly everyone, and no bytes (§E5). */
	public static final EthicShifts EMPTY = new EthicShifts(List.of());

	public static final Codec<EthicShifts> CODEC = EthicShift.CODEC.listOf()
			.validate(EthicShifts::requireChronological)
			.xmap(EthicShifts::new, EthicShifts::entries);

	private final List<EthicShift> entries;

	private EthicShifts(List<EthicShift> entries) {
		this.entries = List.copyOf(entries);
	}

	/** Every shift, oldest first. The record itself, unfiltered. */
	public List<EthicShift> entries() {
		return entries;
	}

	/**
	 * This log with {@code shift} on the end.
	 *
	 * @throws IllegalArgumentException if {@code shift} predates the last one recorded. History
	 *         commits forward, so an out-of-order shift is a caller writing a year it did not mean
	 *         rather than a state this record has to represent.
	 */
	public EthicShifts append(EthicShift shift) {
		Objects.requireNonNull(shift, "shift");

		if (!entries.isEmpty() && shift.year() < entries.getLast().year()) {
			throw new IllegalArgumentException("shift on " + shift.trigger() + " is dated year "
					+ shift.year() + ", before the year " + entries.getLast().year() + " shift "
					+ "already recorded; ethical history is appended forward, never backdated (§E5)");
		}

		List<EthicShift> appended = new ArrayList<>(entries.size() + 1);
		appended.addAll(entries);
		appended.add(shift);
		return new EthicShifts(appended);
	}

	/** The most recent shift on {@code trigger}, or empty if this act never moved. */
	public Optional<EthicShift> latest(Identifier trigger) {
		Objects.requireNonNull(trigger, "trigger");

		for (int i = entries.size() - 1; i >= 0; i--) {
			if (entries.get(i).trigger().equals(trigger)) {
				return Optional.of(entries.get(i));
			}
		}

		return Optional.empty();
	}

	/**
	 * Every shift on {@code trigger}, oldest first. What a legibility screen shows when a player
	 * asks why someone feels the way they do about one act (§E8): the answer is a sequence of dated
	 * events, and the earlier ones are still in it.
	 */
	public List<EthicShift> history(Identifier trigger) {
		Objects.requireNonNull(trigger, "trigger");

		List<EthicShift> found = new ArrayList<>();

		for (EthicShift shift : entries) {
			if (shift.trigger().equals(trigger)) {
				found.add(shift);
			}
		}

		return List.copyOf(found);
	}

	/**
	 * The written half of §E3's personal tier: the last stance each act was shifted to, as a layer
	 * §E6 can walk. Never throws — entries whose trigger or stance the loaded table does not declare
	 * are not in it.
	 */
	public EthicLayer layer(Ethics ethics) {
		Objects.requireNonNull(ethics, "ethics");

		Map<Identifier, Identifier> stances = new LinkedHashMap<>();

		for (EthicShift shift : entries) {
			if (ethics.trigger(shift.trigger()).isPresent()
					&& ethics.stance(shift.stance()).isPresent()) {
				// Later entries overwrite earlier ones here and only here: the log keeps both.
				stances.put(shift.trigger(), shift.stance());
			}
		}

		return EthicLayer.of(EthicTier.PERSONAL, ethics, stances);
	}

	/** The year of the last shift. Callers hold a non-empty log; the ledger is the only one. */
	int lastYear() {
		return entries.getLast().year();
	}

	public int size() {
		return entries.size();
	}

	public boolean isEmpty() {
		return entries.isEmpty();
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof EthicShifts shifts && entries.equals(shifts.entries);
	}

	@Override
	public int hashCode() {
		return entries.hashCode();
	}

	@Override
	public String toString() {
		return "EthicShifts[" + entries.size() + "]";
	}

	/**
	 * A refused decode rather than a thrown constructor: a save whose entries are out of order is a
	 * file this build will not read, and saying so through the codec names the field rather than
	 * killing the load with a stack trace from inside a list.
	 */
	private static DataResult<List<EthicShift>> requireChronological(List<EthicShift> entries) {
		for (int i = 1; i < entries.size(); i++) {
			EthicShift earlier = entries.get(i - 1);
			EthicShift later = entries.get(i);

			if (later.year() < earlier.year()) {
				return DataResult.error(() -> "ethic shifts are stored oldest first, but a year "
						+ later.year() + " shift on " + later.trigger() + " follows a year "
						+ earlier.year() + " shift on " + earlier.trigger());
			}
		}

		return DataResult.success(entries);
	}
}
