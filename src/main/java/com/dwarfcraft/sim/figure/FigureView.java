package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.util.StringRepresentable;

import java.util.OptionalInt;

/**
 * What resolving a {@link FigureId} hands back (§S2.3). Resolution always succeeds and may return
 * less: a full {@link Figure} if the record is intact, a {@link Tombstone} if it was stripped to
 * its stub. It never fails, never nulls, and never forces a region load.
 *
 * <p><b>Write callers against this interface, not against {@link Figure}.</b> Anything that
 * downcasts, instanceof-checks or switches to reach a full-record field has re-introduced the
 * dangling-reference class of bug this split exists to delete: a book naming a stripped author
 * must resolve to a name with no story behind it, not to an error path. Where richer data is
 * genuinely optional decoration, ask for it through a method that returns an absence, and render
 * the minimal view when it is absent.
 */
public sealed interface FigureView permits Figure, Tombstone {
	FigureId id();

	/** Stored as meaning, never as text (§S10.1). Present on tombstones too — it is the stub. */
	Name name();

	int birthYear();

	/** Empty while the figure is alive. A tombstone may also be alive: stripping is not death. */
	OptionalInt deathYear();

	Kind kind();

	default boolean isDead() {
		return deathYear().isPresent();
	}

	/**
	 * Their age in {@code year} (§A7.1).
	 *
	 * <p><b>A subtraction, never a field.</b> Age is a pure function of the birth year and the year
	 * being asked about, so storing it would be storing a value that is wrong for every year but the
	 * one it was written in — and the universal pass runs over every figure in scope every year, so
	 * a stored age is a write per figure per year in exchange for nothing.
	 *
	 * <p>Ages a dead figure past their death, because the question "how old would they be now" has
	 * an answer and this record does not know which question is being asked. Use
	 * {@code ageIn(deathYear)} for age at death.
	 */
	default int ageIn(int year) {
		return year - birthYear();
	}

	/**
	 * Whether this is a stub rather than a full record. For display and debug output only — branch
	 * on it to say "little is remembered of them", never to decide whether an operation is legal.
	 */
	default boolean isStripped() {
		return kind() == Kind.TOMBSTONE;
	}

	/** Serialized discriminator for the two shapes. Persisted, so the names are frozen. */
	enum Kind implements StringRepresentable {
		FIGURE("figure"),
		TOMBSTONE("tombstone");

		private final String serializedName;

		Kind(String serializedName) {
			this.serializedName = serializedName;
		}

		@Override
		public String getSerializedName() {
			return serializedName;
		}
	}
}
