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
 * <p>Every reference here is an id (§S2.1) — the home site may sit in an unloaded region, and that
 * is not this record's problem. <b>Descent is not here at all</b>: who someone was born to is a
 * two-way link and only a link (§5.2), read through {@link Descent}, so that the record and the
 * relationship can never come to disagree about the same lineage. Personality is deliberately
 * absent: it is a deterministic function of identity and re-derived at realisation, never stored
 * (§S8.2). {@link #genes} is the one appearance-shaped fact that is stored, and the reason is on the
 * accessor — it is a function of ancestry rather than of identity, so there is no realisation-time
 * derivation to prefer (§D3).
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
	private final Optional<EntityId> primaryEntity;
	private final DeedCounts deeds;
	private final Genome genes;

	private Figure(FigureDraft draft) {
		this.id = draft.id();
		this.name = draft.name();
		this.race = draft.race();
		this.birthYear = draft.birthYear();
		this.deathYear = draft.deathYear();
		this.deathCause = draft.deathCause();
		this.profession = draft.profession();
		this.homeSite = draft.homeSite();
		this.primaryEntity = draft.primaryEntity();
		this.deeds = draft.deeds();
		this.genes = draft.genes();
	}

	/**
	 * The record for a draft whose population debit has just been taken. Package-private and called
	 * from exactly one place: {@link FigureLedger#mint}, after {@code debitPopulation} returns.
	 */
	static Figure mint(FigureDraft draft) {
		return new Figure(Objects.requireNonNull(draft, "draft"));
	}

	/**
	 * This record with a death written onto it (T4.1b).
	 *
	 * <p><b>The only revision a figure record has.</b> Package-private and reached from exactly one
	 * place — {@link FigureLedger#record(Death)} — so a death arrives here through the same kind of
	 * named door a person arrives through, rather than through a setter anybody can call.
	 *
	 * <p>Built by handing this record's own fields back through {@link FigureDraft#died}, so the
	 * transition has one definition and a record and a draft cannot disagree about what dying twice
	 * means. The draft refuses it; the door above decides what to do about that before calling here.
	 */
	Figure died(int year, Identifier cause) {
		return new Figure(new FigureDraft(id, name, race, birthYear, deathYear, deathCause,
				profession, homeSite, primaryEntity, deeds, genes).died(year, cause));
	}

	/**
	 * A record read back from disk. Not a mint: this person was debited when they were first minted,
	 * possibly in a world session years ago, and charging the pool again here would delete a person
	 * from the statistical layer on every load.
	 */
	static Figure restore(FigureId id, Name name, Identifier race, int birthYear,
			OptionalInt deathYear, Optional<Identifier> deathCause, Identifier profession,
			Optional<SiteId> homeSite, Optional<EntityId> primaryEntity, DeedCounts deeds,
			Genome genes) {
		return new Figure(new FigureDraft(id, name, race, birthYear, deathYear, deathCause,
				profession, homeSite, primaryEntity, deeds, genes));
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

	/**
	 * What this person belongs to: their civilization today, and whatever they are affiliated with
	 * when there is more than one kind of thing to belong to (§E4).
	 *
	 * <p><b>Not named for a civilization, deliberately.</b> This is the tier §E4's chain resolves
	 * through, and a religion or a military unit occupies it on exactly the same terms — DF's own
	 * field holds any entity id, which is what makes that possible there. A {@code civId} would be
	 * wrong the first time somebody was reassigned and would be wrong without failing.
	 *
	 * <p>Empty means unaffiliated, which is a state and not a hole: every figure minted before any
	 * entity exists to belong to genuinely belongs to nothing, and their values resolve from culture
	 * and their own profile alone.
	 *
	 * <p>An id, resolved at use like every other reference here (§S2.1). Nothing caches the profile
	 * behind it — see {@link com.dwarfcraft.sim.value.ValueChains}.
	 */
	public Optional<EntityId> primaryEntity() {
		return primaryEntity;
	}

	/** What they have done, as tallies rather than as a list that grows for life. */
	public DeedCounts deeds() {
		return deeds;
	}

	/**
	 * What they look like, as mixed on the day they were born (§D3).
	 *
	 * <p>The one derived-looking fact on this record that is not derived. Personality, sex,
	 * orientation and the natural-death year are functions of {@link #id} and are re-derived at every
	 * realisation; a gene is a function of ancestry, and re-deriving it would walk a line the
	 * notability cut has holes in. Empty for everyone in a world whose races declare no traits, which
	 * is every shipped race (§D1).
	 */
	public Genome genes() {
		return genes;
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
				&& primaryEntity.equals(figure.primaryEntity)
				&& deeds.equals(figure.deeds)
				&& genes.equals(figure.genes);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, name, race, birthYear, deathYear, deathCause, profession, homeSite,
				primaryEntity, deeds, genes);
	}

	@Override
	public String toString() {
		return "Figure[" + id.display() + ", " + race + " " + profession
				+ ", born " + birthYear
				+ (isDead() ? ", died " + deathYear.getAsInt() + " of " + deathCause.orElseThrow() : "")
				+ "]";
	}
}
