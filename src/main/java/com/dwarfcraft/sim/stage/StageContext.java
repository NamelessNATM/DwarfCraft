package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * Everything one stage is handed, and deliberately nothing else (§A2, §A4).
 *
 * <p><b>The year is here, and it is the only year there is.</b> A stage reads {@link #year()} and
 * has no other way to find out what year it is running: there is no clock on this record, no level,
 * no server, and no path from a scope to one. That is §A2 made structural — a region catching up at
 * year 40 while global history sits at 300 is told 40, and a stage that read a current-year global
 * would silently see 300 and date every record it wrote by two and a half centuries.
 *
 * <p><b>Lists, not ledgers.</b> The stage's access to the world is {@link #lists()}: named
 * work-lists built by the build phase of this same pass (§A3). A stage that wants a new kind of
 * member asks for a new list, which is a producer registration; it does not reach past this into
 * the figure ledger.
 *
 * <p>{@code random} belongs to this stage in this year and to nothing else, and is addressed rather
 * than allocated (§S5.3): a stage that starts drawing one more number cannot re-roll the rest of
 * the year, of the pass, or of the world.
 */
public final class StageContext {
	private final WorkListScope scope;
	private final int year;
	private final YearLists lists;

	/** Swapped by the machine between stages, so each gets its own stream (§S5.3). */
	private RandomSource random;

	private boolean yearAdvanced;

	StageContext(WorkListScope scope, int year, YearLists lists, RandomSource random) {
		this.scope = Objects.requireNonNull(scope, "scope");
		this.year = year;
		this.lists = Objects.requireNonNull(lists, "lists");
		this.random = Objects.requireNonNull(random, "random");
	}

	/** What this pass can see (§A1). Global scope or one region's; stages do not branch on which. */
	public WorkListScope scope() {
		return scope;
	}

	/**
	 * The year this pass is running, and what every stage in it stamps (§A4.2). Not the current
	 * year, not the world's year — this pass's.
	 */
	public int year() {
		return year;
	}

	/** The work-lists of this year (§A3). */
	public YearLists lists() {
		return lists;
	}

	/** This stage's stream in this year. */
	public RandomSource random() {
		return random;
	}

	/**
	 * Closes the year (§A4.2, stage 11). Called by the year-advance stage and by nothing else: the
	 * machine refuses a pass in which it did not happen, because a pass whose last stage was skipped
	 * would leave the scope believing it still owes the year it just ran.
	 */
	public void advanceYear() {
		if (yearAdvanced) {
			throw new IllegalStateException("year " + year + " was advanced twice in one pass; the "
					+ "year increments once, at the end (§A4.2)");
		}

		yearAdvanced = true;
	}

	boolean yearAdvanced() {
		return yearAdvanced;
	}

	/** Hands the next stage its own stream. One context per pass; the stream is what changes. */
	void stream(RandomSource next) {
		this.random = Objects.requireNonNull(next, "next");
	}
}
