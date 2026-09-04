package com.dwarfcraft.sim.vacancy;

import com.dwarfcraft.sim.deity.Deity;
import com.dwarfcraft.sim.deity.Pantheon;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.population.Headcounts;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.AdultBand;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * DF's universal vacancy pass, and the arm of it that has no counterpart in our tree: when nobody
 * already named can take a seat, one of the settlement's anonymous residents is given a name and
 * takes it (§59.6, D4).
 *
 * <h2>Why this is the piece that matters</h2>
 *
 * <p>It is the world's <b>continuous supply of unrelated people</b>, and without it the marriage
 * pool closes over the founding families however large the cohort was. §59.7's ten strangers are a
 * near-complete marriage graph in year 1 and a single closed lineage by generation 3, at which point
 * a correct incest filter — ours is already exactly DF's, parent↔child and siblings — rejects every
 * pair in the settlement. <b>The gate is working; the pool is empty.</b> A founding cohort is one
 * injection of strangers; this is the one that keeps working at year 200, because it draws from a
 * layer of ninety anonymous people that the founding barely touched.
 *
 * <p>So the promotion arm is not a fallback in the sense of a defensive clause. It is the mechanism,
 * and the local-candidate arm above it is what decides how often it runs.
 *
 * <h2>The two arms, and what makes a candidate</h2>
 *
 * <p>A local candidate is a living, adult member of the civilization holding no office in the year
 * being run. That is a deliberately shallow test and it is ours rather than DF's: DF scores
 * candidates against a position's own requirements — standing, land, kinship, the site the office is
 * exercised at — and we have none of those to read. What we do have is the property that makes the
 * fallback reachable at all, which is that a civilization's named population is small and its
 * offices are not: a polity that has buried its founders and seated the survivors has nobody left to
 * qualify, and the next seat that falls empty is filled by a stranger.
 *
 * <p>Roster order decides between qualifying candidates, and it is not a draw. The roster is
 * rebuilt in a defined order from the stored record ({@link WorldHistory#rosterOf}), so two runs of
 * the same year seat the same person — and a draw here would be a random number spent on a choice
 * nothing in the design distinguishes.
 *
 * <h2>A promotion is a withdrawal, in one operation</h2>
 *
 * <p>The mint debits the site's headcount and records the figure in the same call
 * ({@link FigureLedger#mint(Promotion)}), which is what makes the decrement and the named agent
 * inseparable (§S3.4, D16). This class cannot express the mistake: it holds no route to the pool
 * except through that door.
 *
 * <p><b>It asks first, through {@link Headcounts}</b>, and refuses to promote out of a settlement
 * that holds nobody. That is the same ruling {@link ActorDrafts} makes — answering with a draft the
 * site cannot pay for would push the failure into the mint, where an ordinary outcome (nobody left
 * to promote) arrives as a thrown debit.
 *
 * <p><b>A seat that stays vacant is a legal state and is the third outcome.</b> A drained settlement
 * with no candidates fills nothing, and nothing is written — no incumbency, no figure, no debit. DF
 * leaves offices empty too, and an implementation that invented somebody rather than return an
 * absence would be creating people out of a place that has none.
 *
 * <h2>What a promoted figure is</h2>
 *
 * <p>An ordinary adult of the settlement's people: a name from their language, an age in the
 * {@link AdultBand}, a home at the site that paid for them, {@link ActorDrafts#UNEXPLAINED} for a
 * profession nobody claimed, one {@code MEMBER} link to the civilization and one god. That is a
 * founder's block (§59.7) less the second membership, and the difference is not an omission: a
 * founding creates two entities and enrols its people in both, while a promotion creates none and
 * writes the one tie it has — the polity whose seat was empty.
 *
 * <p><b>The membership is what puts them on the roster</b>, and it is not optional decoration. F2.9
 * found that a figure with no membership is invisible to {@link WorldHistory#rosterOf}, to
 * dissolution and to the ageing pass; a promoted officeholder would be visible through their
 * incumbency alone, so the day this pass promotes somebody into a seat that is later ended, they
 * would vanish from the world that named them.
 *
 * <p><b>Their id continues the founding cohort's sequence</b> — {@link FigureId#ofCivilization} at
 * the size of the roster they are about to join. That is monotone and gap-free by construction: a
 * roster is cumulative and keeps its dead (§S3.6.1), so no ordinal is ever handed out twice, and the
 * count is derived from the committed record rather than from a counter somebody has to store and
 * keep in step.
 *
 * <h2>Nothing calls this yet</h2>
 *
 * <p>Which vacancies exist in a year, and when a pass looks for them, is the annual cycle's question
 * and not this class's: a seat falls empty when its holder dies or is deposed, and ending an
 * incumbency is the succession pass's write, not this one's. This is the door that pass will use.
 */
public final class VacancyPass {
	private final Chronicle history;
	private final FigureLedger ledger;
	private final Races races;
	private final Headcounts headcounts;
	private final Lexicon lexicon;
	private final NameGrammar grammar;

	public VacancyPass(Chronicle history, FigureLedger ledger, Races races, Headcounts headcounts,
			Lexicon lexicon, NameGrammar grammar) {
		this.history = Objects.requireNonNull(history, "history");
		this.ledger = Objects.requireNonNull(ledger, "ledger");
		this.races = Objects.requireNonNull(races, "races");
		this.headcounts = Objects.requireNonNull(headcounts, "headcounts");
		this.lexicon = Objects.requireNonNull(lexicon, "lexicon");
		this.grammar = Objects.requireNonNull(grammar, "grammar");
	}

	/**
	 * Fills {@code vacancy}: with a member of the civilization if one qualifies, otherwise with a
	 * stranger drawn out of the settlement's headcount, otherwise not at all.
	 *
	 * <p>Everything the fill writes is written here — the incumbency, and for a promotion the figure,
	 * the debit, the membership and the god. An empty answer writes nothing at all.
	 *
	 * @return who took the seat and whether they were promoted to take it, or an absence if the
	 *         civilization has nobody left and its settlement holds nobody either
	 * @throws IllegalStateException if the seat already has a holder in that year, which is not a
	 *         vacancy, or if the civilization is one this world has no record of
	 */
	public Optional<Filled> fill(Vacancy vacancy, RandomSource random) {
		Objects.requireNonNull(vacancy, "vacancy");
		Objects.requireNonNull(random, "random");

		WorldHistory state = history.state();
		Civilization civilization = state.civilization(vacancy.civ()).orElseThrow(
				() -> new IllegalStateException("a seat of " + vacancy.civ().display() + " fell "
						+ "vacant in a world that has no record of that civilization"));

		Optional<Incumbency> held =
				state.holderOf(vacancy.civ(), vacancy.position(), vacancy.year());

		if (held.isPresent()) {
			// A seat with a holder is not a vacancy, and filling one would put two incumbencies on
			// one office — which WorldHistory refuses at its own writer, one layer too late to say
			// which pass thought the seat was empty. The caller derives its vacancies from the same
			// record this reads, so arriving here means the two disagree about the year.
			throw new IllegalStateException(vacancy.position() + " of " + vacancy.civ().display()
					+ " is held by " + held.get().holder().display() + " in year " + vacancy.year()
					+ "; a vacancy is a seat nobody holds (§S3.2)");
		}

		if (!civilization.stoodIn(vacancy.year())) {
			// A fallen civilization's offices stay empty, and this gate is the whole of why.
			// ~~Its roster is dead by definition — that is what dissolved it (§S3.6.1) — so the
			// candidate arm would find nobody in any case; what this stops is the promotion arm
			// naming a stranger into a polity that no longer exists.~~ Corrected by succession.md
			// §2.8: liveness is not what empties a seat. Dissolution is one of six routes that end
			// tenures with the roster alive (§1.7), the fall is what ends them
			// (TenureEnd.byDissolution), and a live member of a fallen polity is exactly what the
			// candidate arm below would seat. The dead-roster reading was true of our dissolution
			// predicate rather than of dissolution, so both arms are gated here, not one.
			return Optional.empty();
		}

		Race people = civilization.people(races).orElseThrow(
				() -> new IllegalStateException("civilization " + vacancy.civ().display() + " is of "
						+ "race " + civilization.race() + ", which this pass has no entry for; a "
						+ "candidate's adulthood and a promoted stranger's age and language are all "
						+ "read from that people"));

		Optional<FigureId> local = candidate(state, civilization, people, vacancy.year());
		FigureId holder;

		if (local.isPresent()) {
			holder = local.get();
		} else {
			Optional<FigureId> promoted = promote(state, civilization, people, vacancy, random);

			if (promoted.isEmpty()) {
				return Optional.empty();
			}

			holder = promoted.get();
		}

		history.record(Incumbency.took(vacancy.civ(), vacancy.position(), holder,
				Incumbency.MAXIMUM, vacancy.year()));

		return Optional.of(new Filled(holder, local.isEmpty()));
	}

	/**
	 * The first member of {@code civilization} who could take a seat in {@code year}: alive, adult,
	 * and holding no office already.
	 *
	 * <p><b>Adulthood is read off the civilization's people rather than off the figure's record</b>,
	 * and that is what keeps a stripped candidate askable. A tombstone carries a birth year but no
	 * race (§S2.3), so a test that resolved the race per figure would have to branch on how much of
	 * a record survived — which is the exact reading {@link FigureView} forbids. Every member of a
	 * civilization is of its people at founding and nothing here changes that.
	 *
	 * <p><b>One office each, and it is not a rule about ambition.</b> It is what makes the pass run
	 * out of candidates and therefore what makes the promotion arm reachable: a polity of ten with
	 * three seats would otherwise seat the same person three times and never name a stranger.
	 */
	private Optional<FigureId> candidate(WorldHistory state, Civilization civilization, Race people,
			int year) {
		for (FigureId member : state.rosterOf(civilization.id())) {
			Optional<FigureView> record = ledger.resolve(member);

			if (record.isEmpty() || record.get().isDead()) {
				continue;
			}

			if (!people.isAdult(record.get().ageIn(year))) {
				continue;
			}

			if (!state.officesHeldBy(member, year).isEmpty()) {
				continue;
			}

			return Optional.of(member);
		}

		return Optional.empty();
	}

	/**
	 * The terminal fallback: one of the settlement's anonymous residents, named and enrolled.
	 *
	 * <p>The order is the mechanism. The id is derived from the roster <em>before</em> the mint, so
	 * it names a place in the sequence nobody has taken; the mint is what debits, so nothing is
	 * written anywhere if the settlement cannot pay; and the membership is recorded after the figure
	 * exists, because a roster entry for somebody the ledger has no record of is a reference the
	 * world cannot resolve.
	 */
	private Optional<FigureId> promote(WorldHistory state, Civilization civilization, Race people,
			Vacancy vacancy, RandomSource random) {
		if (headcounts.at(vacancy.site()) <= 0) {
			// Nobody left to be the person. An ordinary outcome (§59.6): the settlement has been
			// drained of everyone who was ever in it, and the seat stays empty until one is credited
			// back — which is the migration this world does not model yet.
			return Optional.empty();
		}

		List<FigureId> roster = state.rosterOf(civilization.id());
		FigureId id = FigureId.ofCivilization(civilization.id(), roster.size());

		FigureDraft draft = FigureDraft.living(id,
				NameComposer.person(lexicon, people.language(), grammar, random),
				civilization.race(), vacancy.year() - AdultBand.draw(people, random),
				ActorDrafts.UNEXPLAINED, Optional.of(vacancy.site()), Genome.EMPTY)
				.withPrimaryEntity(civilization.id());

		// The one operation D4 asks for: the headcount goes down by one and a named figure exists,
		// and there is no arrangement of this class in which one happens without the other.
		ledger.mint(Promotion.of(draft, vacancy.site()));

		history.record(FigureEntityLink.member(id, civilization.id()));

		// Drawn per figure for the reason a founder's is (§59.7): a stranger who arrives in year 200
		// believes what they believe, not what the civilization decided once.
		Deity god = Pantheon.of(civilization.id(), people.language(), lexicon, grammar).draw(random);
		history.record(FigureEntityLink.worship(id, god.id(),
				random.nextInt(FigureEntityLink.WORSHIP_STRENGTHS) + 1));

		return Optional.of(id);
	}

	/**
	 * Who took the seat, and whether the world had to make them to fill it.
	 *
	 * <p>The flag is not decoration: a promotion is a person the world did not have a minute ago and
	 * a settlement that is one person lighter, and a caller counting either — a legends screen, a
	 * census, the migration budget this feeds — cannot recover it from the incumbency afterwards.
	 */
	public record Filled(FigureId holder, boolean promoted) {
		public Filled {
			Objects.requireNonNull(holder, "holder");
		}
	}
}
