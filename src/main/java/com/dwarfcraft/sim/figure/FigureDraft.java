package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Everything a person would be, before anyone has paid for them.
 *
 * <p>This is what callers build and hand to {@link FigureLedger#mint}. It exists so that
 * {@link Figure} does not have to be constructible: a draft is free, carries no identity in the
 * ledger's sense, and nothing anywhere may hold one and treat it as a record. Building one is not a
 * mint, promises no mint, and debits nothing — which is exactly why it is safe to make public
 * (§S3.4).
 *
 * <p>The field list mirrors {@link Figure} rather than trimming it, because §S7.1 mints the
 * long-dead: a catch-up pass commits figures who were born, worked, did things and died centuries
 * before the player arrived, and a draft that could only describe a living newborn could not
 * express them.
 */
public record FigureDraft(
		FigureId id,
		Name name,
		Identifier race,
		int birthYear,
		OptionalInt deathYear,
		Optional<Identifier> deathCause,
		Identifier profession,
		Optional<SiteId> homeSite,
		Optional<Figure.Parentage> parentage,
		DeedCounts deeds) {
	public FigureDraft {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(deathYear, "deathYear");
		Objects.requireNonNull(deathCause, "deathCause");
		Objects.requireNonNull(profession, "profession");
		Objects.requireNonNull(homeSite, "homeSite");
		Objects.requireNonNull(parentage, "parentage");
		Objects.requireNonNull(deeds, "deeds");

		if (deathYear.isPresent() && deathYear.getAsInt() < birthYear) {
			throw new IllegalArgumentException("figure " + id.display() + " died in "
					+ deathYear.getAsInt() + ", before being born in " + birthYear);
		}

		if (deathCause.isPresent() != deathYear.isPresent()) {
			// A cause without a year is a death nobody can date, and a death with no cause is one
			// the record cannot explain — §A7.1 decides both in the same year, from the same state.
			throw new IllegalArgumentException("figure " + id.display() + " has deathYear "
					+ deathYear + " and cause " + deathCause + "; a death carries both or neither");
		}
	}

	/**
	 * A living person with nothing recorded against them yet — the ordinary case (§S3.2): a villager
	 * who has just claimed a workstation and is being minted for it.
	 */
	public static FigureDraft living(FigureId id, Name name, Identifier race, int birthYear,
			Identifier profession, Optional<SiteId> homeSite, Optional<Figure.Parentage> parentage) {
		return new FigureDraft(id, name, race, birthYear, OptionalInt.empty(), Optional.empty(),
				profession, homeSite, parentage, DeedCounts.EMPTY);
	}

	/**
	 * This person, dead in {@code year} of {@code cause} (§A7.1).
	 *
	 * <p>The universal pass revises a draft rather than writing a second one: a life is one record
	 * whose latest state is what commit installs. Nothing here was decided at mint — the year is the
	 * year the pass was running and the cause is what killed them in it, so the same person under a
	 * different history dies differently or not at all.
	 *
	 * @throws IllegalStateException if they are already dead; dying twice means the pass stepped a
	 *         figure it had already buried
	 */
	public FigureDraft died(int year, Identifier cause) {
		Objects.requireNonNull(cause, "cause");

		if (deathYear.isPresent()) {
			throw new IllegalStateException("figure " + id.display() + " already died in "
					+ deathYear.getAsInt() + " and cannot die again in " + year);
		}

		return new FigureDraft(id, name, race, birthYear, OptionalInt.of(year), Optional.of(cause),
				profession, homeSite, parentage, deeds);
	}

	/** This person with one more {@code deed} to their tally (§S8.1). */
	public FigureDraft withDeed(Identifier deed) {
		return new FigureDraft(id, name, race, birthYear, deathYear, deathCause, profession, homeSite,
				parentage, deeds.plus(deed, 1));
	}

	/** Their age in {@code year}, which is a subtraction and never a stored field (§A7.1). */
	public int ageIn(int year) {
		return year - birthYear;
	}

	public boolean isDead() {
		return deathYear.isPresent();
	}
}
