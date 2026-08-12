package com.dwarfcraft.sim.figure;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The full record of a named person (§S3.1): the view plus everything a stripped stub would lose.
 *
 * <p><b>A figure cannot be constructed.</b> There is no public constructor and no public factory,
 * so the only way any other package can obtain one is {@link FigureLedger#mint}, which debits the
 * population pool that person left in the same call (§S3.4). That is what makes the transfer
 * impossible to forget rather than merely documented: forgetting it is not something a caller can
 * express. A class, not a record, for exactly this reason — a record's canonical constructor must
 * be as accessible as the record itself, so a public record is a public constructor.
 *
 * <p>Two producers exist inside this package, and both are the transfer or its replay:
 * {@link #mint} is called by {@link FigureLedger#mint} immediately after the debit, and
 * {@link #restore} rebuilds records already on disk. Loading is not minting — the debit happened
 * once, when the person first left the headcount, and re-charging it on every world load would be
 * the double-count §S3.4 exists to prevent.
 *
 * <p>Every reference here is an id (§S2.1) — the parents may be tombstoned, the home site may sit
 * in an unloaded region, and neither case is this record's problem. Personality is deliberately
 * absent: it is a deterministic function of identity and re-derived at realisation, never stored
 * (§S8.2).
 *
 * <p>{@code race} is stored rather than passed beside the figure because pools are keyed by race,
 * and a race supplied independently of the record could name a pool the person never belonged to.
 * Both it and {@code profession} are {@link Identifier}s rather than enums: a datapack adds either
 * without a code change, and nothing here reads what they mean.
 */
public final class Figure implements FigureView {
	private final FigureId id;
	private final Name name;
	private final Identifier race;
	private final int birthYear;
	private final OptionalInt deathYear;
	private final Optional<Identifier> deathCause;
	private final Identifier profession;
	private final Optional<SiteId> homeSite;
	private final Optional<Figure.Parentage> parentage;
	private final DeedCounts deeds;

	private Figure(FigureDraft draft) {
		this.id = draft.id();
		this.name = draft.name();
		this.race = draft.race();
		this.birthYear = draft.birthYear();
		this.deathYear = draft.deathYear();
		this.deathCause = draft.deathCause();
		this.profession = draft.profession();
		this.homeSite = draft.homeSite();
		this.parentage = draft.parentage();
		this.deeds = draft.deeds();
	}

	/**
	 * The record for a draft whose population debit has just been taken. Package-private and called
	 * from exactly one place: {@link FigureLedger#mint}, after {@code debitPopulation} returns.
	 */
	static Figure mint(FigureDraft draft) {
		return new Figure(Objects.requireNonNull(draft, "draft"));
	}

	/**
	 * A record read back from disk. Not a mint: this person was debited when they were first minted,
	 * possibly in a world session years ago, and charging the pool again here would delete a person
	 * from the statistical layer on every load.
	 */
	static Figure restore(FigureId id, Name name, Identifier race, int birthYear,
			OptionalInt deathYear, Optional<Identifier> deathCause, Identifier profession,
			Optional<SiteId> homeSite, Optional<Figure.Parentage> parentage, DeedCounts deeds) {
		return new Figure(new FigureDraft(id, name, race, birthYear, deathYear, deathCause,
				profession, homeSite, parentage, deeds));
	}

	@Override
	public FigureId id() {
		return id;
	}

	@Override
	public Name name() {
		return name;
	}

	public Identifier race() {
		return race;
	}

	@Override
	public int birthYear() {
		return birthYear;
	}

	@Override
	public OptionalInt deathYear() {
		return deathYear;
	}

	/**
	 * What killed them, and empty while they live (§A7.1). Decided in the year they died from the
	 * state they were in then — never a span rolled at mint, because most figures die of causes
	 * nobody could know about at birth.
	 */
	public Optional<Identifier> deathCause() {
		return deathCause;
	}

	public Identifier profession() {
		return profession;
	}

	public Optional<SiteId> homeSite() {
		return homeSite;
	}

	/** Empty unless both parents were themselves figures (§S3.2). */
	public Optional<Figure.Parentage> parentage() {
		return parentage;
	}

	/** What they have done, as tallies rather than as a list that grows for life. */
	public DeedCounts deeds() {
		return deeds;
	}

	@Override
	public Kind kind() {
		return Kind.FIGURE;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Figure figure
				&& id.equals(figure.id)
				&& name.equals(figure.name)
				&& race.equals(figure.race)
				&& birthYear == figure.birthYear
				&& deathYear.equals(figure.deathYear)
				&& deathCause.equals(figure.deathCause)
				&& profession.equals(figure.profession)
				&& homeSite.equals(figure.homeSite)
				&& parentage.equals(figure.parentage)
				&& deeds.equals(figure.deeds);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, name, race, birthYear, deathYear, deathCause, profession, homeSite,
				parentage, deeds);
	}

	@Override
	public String toString() {
		return "Figure[" + id.display() + ", " + race + " " + profession
				+ ", born " + birthYear
				+ (isDead() ? ", died " + deathYear.getAsInt() + " of " + deathCause.orElseThrow() : "")
				+ "]";
	}

	/**
	 * A figure carries a lineage only when both parents were themselves figures (§S3.2); one
	 * statistical parent means no recorded descent at all, not a half-filled record.
	 */
	public record Parentage(FigureId mother, FigureId father) {
		public Parentage {
			Objects.requireNonNull(mother, "mother");
			Objects.requireNonNull(father, "father");

			if (mother.equals(father)) {
				throw new IllegalArgumentException("figure " + mother.display() + " is its own co-parent");
			}
		}
	}
}
