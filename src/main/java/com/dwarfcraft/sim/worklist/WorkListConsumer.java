package com.dwarfcraft.sim.worklist;

import java.util.List;
import java.util.Objects;

/**
 * What reads one or more named lists (§A3) — a stage, or a validation pass.
 *
 * <p>Registering as a consumer is not bookkeeping. It buys two things:
 *
 * <ul>
 * <li>A list nobody reads is never built. Rebuilding is per year per scope and catch-up runs it
 * three hundred times in a row, so a producer walking a region's figures for a stage that does not
 * exist yet is a cost paid every year for nothing.
 * <li>A consumer whose list has no producer is a wiring error, and {@link WorkListRegistry} refuses
 * to build rather than handing the stage an empty list for the rest of the world's life.
 * </ul>
 */
public interface WorkListConsumer {
	/** What this is, for the error message when one of its lists has no producer. */
	String name();

	/**
	 * The lists it reads. Declared, not inferred — nothing scans a stage for what it touches.
	 *
	 * <p><b>A list and not a set, because the order is load-bearing (§S7.7).</b> Registration order
	 * is build order, build order is the order the shuffle walks, and the shuffle draws every list
	 * from one stream — so which permutation the actors get depends on how many lists were shuffled
	 * before them. A {@code Set} here was an unordered iteration in the middle of that chain: the
	 * immutable sets iterate in an order salted per JVM run, so one seed founded a different web of
	 * relationships in every process it was founded in.
	 */
	List<WorkListKey<?>> consumes();

	/** A consumer that is nothing but a declaration. For tests, and for a stage that is a no-op. */
	static WorkListConsumer of(String name, WorkListKey<?>... keys) {
		Objects.requireNonNull(name, "name");
		List<WorkListKey<?>> consumed = List.of(keys);

		return new WorkListConsumer() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public List<WorkListKey<?>> consumes() {
				return consumed;
			}

			@Override
			public String toString() {
				return "WorkListConsumer[" + name + "]";
			}
		};
	}
}
