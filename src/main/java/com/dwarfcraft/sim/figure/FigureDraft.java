package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.EntityId;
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
 * <p>Descent is absent for the reason it is absent from {@link Figure}: a child names its parents
 * through a link and nowhere else (§5.2). A draft that carried one would be the second source the
 * whole of {@link Descent} exists to prevent, and it would be the one the notability cut read.
 *
 * <p>The field list mirrors {@link Figure} rather than trimming it, because §S7.1 mints the
 * long-dead: a catch-up pass commits figures who were born, worked, did things and died centuries
 * before the player arrived, and a draft that could only describe a living newborn could not
 * express them.
 *
 * <p><b>{@code genes} is fixed here and not at the mint, which is the whole of §D3's storage
 * rule.</b> A child born during a region catch-up is mixed from two parents who are drafts in the
 * same scratch buffer and may never become records at all — six in seven are dropped by the
 * notability cut (§S7.4). Deriving genes at the mint would mean looking those parents up in a ledger
 * they are not in yet, and after the cut may never be in, so the child's face would depend on
 * whether its mother happened to be notable. Mixed at the birth, stored on the person, and never
 * asked again.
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
		Optional<EntityId> primaryEntity,
		DeedCounts deeds,
		Genome genes) {
	public FigureDraft {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(deathYear, "deathYear");
		Objects.requireNonNull(deathCause, "deathCause");
		Objects.requireNonNull(profession, "profession");
		Objects.requireNonNull(homeSite, "homeSite");
		Objects.requireNonNull(primaryEntity, "primaryEntity");
		Objects.requireNonNull(deeds, "deeds");
		Objects.requireNonNull(genes, "genes");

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
	 *
	 * <p>Unaffiliated, and not because affiliation was forgotten here: this door mints the people a
	 * region founds, and a region founds nobody into anything. The slot is set by whoever founds the
	 * affiliation, through {@link #withPrimaryEntity} — which since T3.1 is
	 * {@code CivFounder}, seating a founding ruler in the civilization they founded.
	 */
	public static FigureDraft living(FigureId id, Name name, Identifier race, int birthYear,
			Identifier profession, Optional<SiteId> homeSite, Genome genes) {
		return new FigureDraft(id, name, race, birthYear, OptionalInt.empty(), Optional.empty(),
				profession, homeSite, Optional.empty(), DeedCounts.EMPTY, genes);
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
				profession, homeSite, primaryEntity, deeds, genes);
	}

	/** This person with one more {@code deed} to their tally (§S8.1). */
	public FigureDraft withDeed(Identifier deed) {
		return new FigureDraft(id, name, race, birthYear, deathYear, deathCause, profession, homeSite,
				primaryEntity, deeds.plus(deed, 1), genes);
	}

	/**
	 * This person, affiliated with {@code entity} — the one write the slot has (§E4).
	 *
	 * <p>Reassignment, not just assignment: whatever they belonged to before is replaced, and the
	 * values they inherited from it stop resolving on the next query, because nothing anywhere holds
	 * a chain built against the old one. That is the property the slot exists for and the reason
	 * resolution refuses to cache.
	 *
	 * <p>No caller in this build reassigns. A civilization founds its members once, and the entity
	 * kinds that take people away from it — a religion, a military unit — are live-clock kinds that
	 * are not built. What is here is the mechanism, not a use of it.
	 */
	public FigureDraft withPrimaryEntity(EntityId entity) {
		Objects.requireNonNull(entity, "entity");

		return new FigureDraft(id, name, race, birthYear, deathYear, deathCause, profession, homeSite,
				Optional.of(entity), deeds, genes);
	}

	/** Their age in {@code year}, which is a subtraction and never a stored field (§A7.1). */
	public int ageIn(int year) {
		return year - birthYear;
	}

	public boolean isDead() {
		return deathYear.isPresent();
	}
}
