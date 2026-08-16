package com.dwarfcraft.sim.figure;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Every counter a world declares: the names {@link DeedCounts} is allowed to be keyed by (§S8.1).
 *
 * <p>A counter is a denormalized tally on a figure's own record. There is no deed object to look up
 * and no history to walk — "how many beasts did she kill" is a field read, not a query, which is the
 * whole point of storing tallies instead of events per figure.
 *
 * <p><b>Declaring a counter is not the same as producing one.</b> This table says which tallies
 * exist; the systems that call {@link FigureBook#recordDeed} say which ones a world actually
 * accrues. Shipped data declares only counters some live writer increments, and
 * {@code CounterProducerTest} fails the build when that stops being true — a counter nothing writes
 * is a column of zeroes that reads, in a tooltip or a command, as a thing the player failed to do.
 *
 * <p><b>What a counter entry does not carry.</b> No threshold, no honour, no title: nothing grants
 * anything for a tally yet, because no position or title system exists to grant it (§S8.1). The
 * thresholds arrive as fields on these entries when the system that reads them does, and putting
 * them here first would be a number nothing consults.
 *
 * <p>Immutable, and a reload builds a new one. Ids are sorted for the reason every other table in
 * the mod sorts them: a hash-ordered walk would give the same world different output on a different
 * JVM.
 */
public final class Counters {
	private final Set<Identifier> declared;
	private final List<Identifier> ids;

	private Counters(Collection<Identifier> declared) {
		this.declared = Set.copyOf(declared);

		List<Identifier> sorted = new ArrayList<>(this.declared);
		sorted.sort(null);
		this.ids = List.copyOf(sorted);
	}

	/**
	 * The table for {@code declared}.
	 *
	 * @throws IllegalArgumentException if it is empty. A world where nothing can be tallied is not a
	 *         world without heroes — it is every writer in the mod incrementing a name no pack
	 *         declares, which would surface as figures whose deeds never appear rather than as the
	 *         empty pack it is.
	 */
	public static Counters of(Collection<Identifier> declared) {
		Objects.requireNonNull(declared, "declared");

		if (declared.isEmpty()) {
			throw new IllegalArgumentException("no counters loaded; the shipped systems tally deeds "
					+ "unconditionally (§S8.1), so an empty table is writes into names nothing "
					+ "declares rather than a world where nobody does anything");
		}

		return new Counters(declared);
	}

	/**
	 * Whether {@code counter} is a name this world declares.
	 *
	 * <p>A tally read off an old save under a name no pack declares any more is still a number, and
	 * is still returned by {@link DeedCounts#count}: this asks what the loaded packs know about, not
	 * what a record may contain (§S2.1).
	 */
	public boolean isDeclared(Identifier counter) {
		return declared.contains(Objects.requireNonNull(counter, "counter"));
	}

	/** Every declared counter, sorted. Display order, and iteration order. */
	public List<Identifier> ids() {
		return ids;
	}

	public int size() {
		return ids.size();
	}

	@Override
	public String toString() {
		return "Counters" + ids;
	}
}
