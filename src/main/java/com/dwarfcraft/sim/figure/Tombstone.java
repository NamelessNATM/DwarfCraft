package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A figure stripped to its stub (§S8.3): identity, name, birth year, death year, death location —
 * roughly 64–128 bytes, and nothing that anything can no longer answer for.
 *
 * <p>The shape exists; the stripper does not. Nothing in this build produces a tombstone on its
 * own, and §S8.4 fixes the eventual trigger as incoming references reaching zero, never age.
 * Because holders reference by id (§S2.1), adding that stripper later breaks nothing and needs no
 * save migration (§S8.5).
 *
 * <p>Tombstones live in the global always-loaded ledger (§S6.2): resolving a sword's "belonged to
 * King X" must never force-load X's home region.
 */
public record Tombstone(
		FigureId id,
		Name name,
		int birthYear,
		OptionalInt deathYear,
		Optional<DeathPlace> deathLocation) implements FigureView {
	public Tombstone {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(deathYear, "deathYear");
		Objects.requireNonNull(deathLocation, "deathLocation");

		if (deathLocation.isPresent() && deathYear.isEmpty()) {
			throw new IllegalArgumentException(
					"tombstone " + id.display() + " has a death location but no death year");
		}

		if (deathYear.isPresent() && deathYear.getAsInt() < birthYear) {
			throw new IllegalArgumentException(
					"tombstone " + id.display() + " died in " + deathYear.getAsInt()
							+ ", before being born in " + birthYear);
		}
	}

	/**
	 * The stub {@code figure} would strip to. Constructing one is not stripping: nothing is
	 * removed from any ledger here, and no caller's reference changes. This is the shape of §S8.3,
	 * available for tests and for whatever eventually implements §S8.4.
	 */
	public static Tombstone of(Figure figure, Optional<DeathPlace> deathLocation) {
		return new Tombstone(figure.id(), figure.name(), figure.birthYear(), figure.deathYear(),
				deathLocation);
	}

	@Override
	public Kind kind() {
		return Kind.TOMBSTONE;
	}

	/**
	 * Where someone died, as a dimension id and a block position.
	 *
	 * <p>Deliberately not {@code GlobalPos}: touching that type initialises {@code Level}, which
	 * drags in the whole registry bootstrap, and simulation records are exercised by tests and
	 * tools that never boot a game. Callers holding a level convert at use time.
	 */
	public record DeathPlace(Identifier dimension, BlockPos pos) {
		public DeathPlace {
			Objects.requireNonNull(dimension, "dimension");
			Objects.requireNonNull(pos, "pos");
			pos = pos.immutable();
		}
	}
}
