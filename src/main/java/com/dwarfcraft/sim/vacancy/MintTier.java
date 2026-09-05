package com.dwarfcraft.sim.vacancy;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.office.Opening;
import com.dwarfcraft.sim.office.Roster;
import com.dwarfcraft.sim.population.Headcounts;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.AdultBand;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Tier 3 of the residue cascade (§60.5, §7.3, §1.4): nobody the world has already named can take the
 * seat, so one of an entity's settlements is drawn and pays for somebody new.
 *
 * <p>This is the door D4 calls the world's continuous supply of unrelated people, reached from the
 * cascade instead of from F3.2's pass. The founding cohort injects ten strangers once and is one
 * closed lineage by generation 3; this keeps injecting them for as long as the entity holds a
 * settlement with anonymous residents left in it, which is what stops a correct incest filter
 * closing over a marriage pool that has nothing left in it.
 *
 * <h2>One draw, and the seat is abandoned rather than retried</h2>
 *
 * <p>The tier collects the entity's sites, draws <b>one</b> uniformly, and asks that site whether it
 * can pay. If it cannot, the seat is left vacant for this pass and retried next year (§10.3, §7.5).
 * <b>It is not "try the next site", and the absence of the retry is the mechanism rather than a
 * simplification of it</b>: a tier that walked on to the next site would make the fill a function of
 * site-list order — whichever place happens to be enumerated first among those that can pay — and
 * the draw would then decide nothing at all in every world where one settlement is drained. One draw
 * is what makes the site the draw's answer.
 *
 * <p>The corollary is that the collection is of the entity's sites and not of its <em>payable</em>
 * sites, which is why {@link Holdings} is not allowed to filter: a seam that answered only with
 * places holding somebody would hide the retry one layer down, where no test of this tier could see
 * it, and every draw would be a guaranteed mint.
 *
 * <p>A single site is taken deterministically with the stream untouched, the same {@code n <= 1}
 * rule §10.1 states for the heir arm and the tiers, and for its reason: §11's parity census measures
 * a world where every pick has one answer and expects the pass to consume no randomness reaching it.
 * The mint that follows spends its own draws, but only once there is somebody to spend them on.
 *
 * <h2>The debit and the name are one operation</h2>
 *
 * <p>The settlement's headcount goes down by one and a named figure exists, in the same call
 * ({@link FigureLedger#mint(Promotion)}, §S3.4, D16). The population count is the same scalar: DF
 * debits the count at index 0 of a per-race vector, ours is one number carrying a race tag, so index
 * 0 is the only count there is and the two agree <b>arithmetically</b> — recorded as an agreement
 * rather than as an identity, because the day a settlement holds two peoples they stop agreeing and
 * this is the sentence that says which of them §7.3 meant.
 *
 * <p><b>It asks first</b>, through {@link Headcounts}, and that is not defensive coding: an
 * exhausted settlement is an ordinary outcome of the sim, and discovering it inside the mint would
 * deliver it as a thrown debit — a defect report about accounting for a world that is merely empty.
 *
 * <h2>What a promoted stranger is</h2>
 *
 * <p>An ordinary adult of the settlement that paid for them: <b>their race is the settlement's</b>
 * rather than the entity's, which is also what makes the debit legal, since the pool refuses a debit
 * against a people it does not hold. A name from that people's language, an age drawn across the
 * whole {@link AdultBand} with no seniority bonus — that narrower draw is a founding ruler's, who
 * has an office to outlive by a reign rather than by a year, and this person does not have one yet —
 * a birth year stamped against the year the seat actually fell empty, a home at the site, and
 * {@link ActorDrafts#UNEXPLAINED} for a profession nobody claimed. Their sex is not written at all:
 * it is derived from the id wherever it is asked for, as everywhere else in this tree.
 *
 * <p><b>The membership is written, and it is not decoration.</b> A figure with no entity link is
 * invisible to the roster, to dissolution and to the ageing pass; V5.1b established that a minted
 * figure is one of the few people who reliably belongs to anything, and a promoted officeholder
 * visible through their incumbency alone would vanish from the world that named them on the day that
 * tenure ended. It is written to the entity whose seat was empty — which may be a site government
 * rather than a civilization, because that is what the cascade is typed on.
 *
 * <p><b>No god, declared absent.</b> F3.2's pass drew one from the civilization's pantheon; a
 * pantheon is derived from a civilization and this tier is handed an entity, so the tier would have
 * to decide what a site government's gods are in order to write one. §7.3 enumerates what the mint
 * writes and a worship link is not on it. Re-arms on a pantheon reachable from an {@link EntityId}.
 *
 * <p>Their id continues the entity's own sequence — {@link FigureId#ofEntity} at the size of the
 * roster they are about to join — which is monotone and gap-free by construction, because a roster
 * is cumulative and keeps its dead, and needs no counter stored anywhere for a promotion in year 200
 * to derive.
 *
 * <h2>Who calls it</h2>
 *
 * <p>{@link WorldgenFill}, which is the cascade bound to {@code SeatFill#byCascade} (V7.4): tier 2
 * first, this second, and tier 4 — nothing — when this answers with nobody. That binding is in this
 * package rather than beside the pass for the reason {@code SeatFill} names: membership of {@code
 * com.dwarfcraft.sim.vacancy} is minting rights, and the pass that decides <em>when</em> a seat is
 * filled has no business being able to mint the person who fills it.
 *
 * <p><b>A shipped world runs it (V7.5).</b> {@code CivSuccession} is the world tier's succession and
 * its {@code arms} answer with {@code WorldgenFill}, so a founded world's pre-history draws a site
 * and names a stranger out of it in the ordinary course of a year. The scope that hands the pass a
 * ledger, a chronicle and the year's stream is {@code PreHistory#worldScope}.
 */
public final class MintTier {
	private final Chronicle history;
	private final FigureLedger ledger;
	private final Roster roster;
	private final Holdings holdings;
	private final Headcounts headcounts;
	private final Races races;
	private final Lexicon lexicon;
	private final NameGrammar grammar;

	public MintTier(Chronicle history, FigureLedger ledger, Roster roster, Holdings holdings,
			Headcounts headcounts, Races races, Lexicon lexicon, NameGrammar grammar) {
		this.history = Objects.requireNonNull(history, "history");
		this.ledger = Objects.requireNonNull(ledger, "ledger");
		this.roster = Objects.requireNonNull(roster, "roster");
		this.holdings = Objects.requireNonNull(holdings, "holdings");
		this.headcounts = Objects.requireNonNull(headcounts, "headcounts");
		this.races = Objects.requireNonNull(races, "races");
		this.lexicon = Objects.requireNonNull(lexicon, "lexicon");
		this.grammar = Objects.requireNonNull(grammar, "grammar");
	}

	/**
	 * Who takes {@code opening} out of one of the entity's settlements, or nobody — which advances to
	 * tier 4 (§7.5) and leaves the seat for next year's pass, unparked and unflagged.
	 *
	 * <p>Three ways to answer with nobody, and all three are outcomes rather than failures: the
	 * entity holds no sites at all, the site the draw named holds nobody, and the site the draw named
	 * is one this scope cannot describe. The middle one is the case §7.3 is about, and it is
	 * <em>reachable with other sites still holding people</em> — that is the no-retry rule, not a
	 * gap in it.
	 *
	 * @param random spent on the site only when the entity holds more than one (§10.1), and on the
	 *        stranger's name and age only once there is a settlement that can pay for them
	 */
	public Optional<FigureId> fill(Opening opening, RandomSource random) {
		Objects.requireNonNull(opening, "opening");
		Objects.requireNonNull(random, "random");

		EntityId entity = opening.seat().entity();
		List<SiteId> sites = sites(entity);

		if (sites.isEmpty()) {
			return Optional.empty();
		}

		// §10.1 and §10.3 in one expression: one site is taken without touching the stream, several
		// are one uniform draw, and there is no second draw anywhere below this line.
		SiteId site = sites.size() == 1 ? sites.getFirst() : sites.get(random.nextInt(sites.size()));

		if (headcounts.at(site) <= 0) {
			// The seat is abandoned for this pass. Deliberately not a walk to the next site: see the
			// class note — a retry here makes the fill a function of site-list order and the draw
			// above decides nothing in exactly the worlds where a settlement has been drained.
			return Optional.empty();
		}

		Optional<Identifier> people = holdings.peopleOf(site);

		if (people.isEmpty()) {
			// A place this scope cannot describe. The same outcome as a drained one, because the
			// mint's debit is made against a people and would throw rather than answer.
			return Optional.empty();
		}

		return Optional.of(promote(entity, site, people.get(), opening.year(), random));
	}

	/**
	 * Names one of {@code site}'s anonymous residents into {@code entity}.
	 *
	 * <p>The order is the mechanism, and it is F3.2's. The id is derived from the roster
	 * <em>before</em> the mint, so it names a place in the sequence nobody has taken; the mint is
	 * what debits, so nothing is written anywhere if the settlement turns out not to be able to pay;
	 * and the membership is recorded after the figure exists, because a roster entry for somebody the
	 * ledger has no record of is a reference the world cannot resolve.
	 */
	private FigureId promote(EntityId entity, SiteId site, Identifier people, int year,
			RandomSource random) {
		Race race = races.get(people).orElseThrow(() -> new IllegalStateException("site "
				+ site.display() + " is a settlement of " + people + ", which this scope has no entry "
				+ "for; a promoted stranger's language, adulthood and age are all read from that "
				+ "people, and guessing them mints somebody who is not of the place that paid"));

		FigureId id = FigureId.ofEntity(entity, roster.membersOf(entity).size());

		FigureDraft draft = FigureDraft.living(id,
				NameComposer.person(lexicon, race.language(), grammar, random), people,
				year - AdultBand.draw(race, random), ActorDrafts.UNEXPLAINED, Optional.of(site),
				Genome.EMPTY)
				.withPrimaryEntity(entity);

		// The one operation D4 asks for: the headcount goes down by one and a named figure exists,
		// and there is no arrangement of this class in which one happens without the other.
		ledger.mint(Promotion.of(draft, site));

		history.record(FigureEntityLink.member(id, entity));

		return id;
	}

	/**
	 * The entity's places, deduplicated in the order the holder names them.
	 *
	 * <p>A holder naming one site twice is one settlement, and a draw over the list as given would be
	 * a draw that is not uniform over places — the same reason tier 2 refuses to put a roster member
	 * in its pool twice. Nothing is filtered: a site that cannot pay is a legal outcome of the draw
	 * and removing it here is the retry §7.3 rules out.
	 */
	private List<SiteId> sites(EntityId entity) {
		return List.copyOf(new LinkedHashSet<>(
				new ArrayList<>(Objects.requireNonNull(holdings.of(entity), "an entity's sites"))));
	}
}
