package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.office.Candidate;
import com.dwarfcraft.sim.office.Offices;
import com.dwarfcraft.sim.office.Polity;
import com.dwarfcraft.sim.office.Roster;
import com.dwarfcraft.sim.office.SeatBookData;
import com.dwarfcraft.sim.office.SeatFill;
import com.dwarfcraft.sim.office.Succession;
import com.dwarfcraft.sim.office.SuccessionPass;
import com.dwarfcraft.sim.population.Headcounts;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.vacancy.Holdings;
import com.dwarfcraft.sim.vacancy.MintTier;
import com.dwarfcraft.sim.vacancy.WorldgenFill;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The world tier's succession, assembled out of the stores a founded world already keeps (§60.2,
 * §11).
 *
 * <p><b>This is what "the shipped pre-history runs the cascade" is made of.</b> Until it existed,
 * every scope in the tree inherited {@link Succession#none()}: the per-civ step ran, found no
 * offices, and returned — so V6.1's declared rule and V7.1–V7.4's cascade were built, tested and
 * unreachable from a world anybody could play. Nothing in the pass changed to reach them. What was
 * missing was a scope able to answer six questions at once, and the reason it had to be one object
 * is {@link Succession}'s: a scope that declared the office table without the arms could step
 * entities against a table nothing fills.
 *
 * <h2>Only the seats and the queue come out of a store</h2>
 *
 * <p>Everything else in a {@link Polity} is rebuilt per pass, which is what {@link Succession#at}
 * asks for and what keeps a catch-up honest: the roster is the civilization's template read at use,
 * the year is the year being run rather than the year the row was written, and the headcount is the
 * pools as they stand now. {@link SeatBookData} keeps the pair that cannot be recomputed.
 *
 * <h2>The population is the sum of the settlements the entity holds</h2>
 *
 * <p>§8.2's requirement is a headcount crossed, and the headcount a civilization has is the people
 * in the places it holds — the same link book tier 3 draws its site out of, read through the same
 * {@link Holdings} seam, so the two cannot disagree about what a polity holds. <b>Not
 * {@link com.dwarfcraft.sim.population.CivPopulations}</b>, which is the dissolution predicate's
 * term and answers zero everywhere by construction; feeding that in would leave every office with a
 * threshold above zero permanently inactive, and a seat that is never active is invisible to the
 * whole cascade (§4.2). On the shipped rosters the two thrones declare a threshold of zero and every
 * other office declares five to fifteen, so this is the difference between a world with two live
 * seats per civilization and one with all of them.
 *
 * <h2>A government is absent rather than refused</h2>
 *
 * <p>{@link #at} answers for a {@link CivId} and for nothing else, because a civilization is the
 * only entity kind this world commits a record for: {@code GovernmentMint} derives a site government
 * at founding and no store keeps one (§A4.1). The per-government step therefore steps an empty list
 * and this answers its ids with an absence, which is the ordinary answer {@link Succession#at}
 * documents — a polity that does not exist yet, not an error. The day a government store lands, the
 * branch here is what changes and nothing above it is.
 */
public final class CivSuccession implements Succession {
	private final Chronicle history;
	private final SeatBookData seats;
	private final CivTemplates templates;
	private final Offices offices;
	private final FigureLedger ledger;
	private final Relations relations;
	private final Races races;
	private final Holdings holdings;
	private final Headcounts headcounts;
	private final Lexicon lexicon;
	private final NameGrammar grammar;

	/**
	 * @param history the world's spans — the civilizations, their rosters and the incumbencies a
	 *        candidate is measured against. A handle rather than a value, for the reason the scope
	 *        holds one: a five-hundred-year founding seats rulers after this is built
	 * @param seats the one store, holding what a pass and a vacate leave (§4.3, §5)
	 * @param templates where a civilization's declared offices are read from, in declaration order
	 * @param offices the office table the roster's ids resolve through (§V0.1)
	 * @param ledger how a figure id becomes a record, and the door tier 3 mints through. <b>It must
	 *        be a ledger that can debit</b> — a promotion is a withdrawal in one operation (§S3.4) —
	 *        which is what changed about the world scope when this arrived
	 * @param relations the descent links the heir arm's walk reads, and nothing else about them: the
	 *        walk is handed a read seam over them, which cannot author one
	 * @param races what childhood, adulthood and a minted stranger's age band are read against
	 * @param holdings the settlements an entity holds — tier 3's draw, and this class's headcount
	 * @param headcounts how many anonymous people are left in one of them, now
	 * @param lexicon the words a promoted stranger's name is composed from
	 * @param grammar the shape it is composed in
	 */
	public CivSuccession(Chronicle history, SeatBookData seats, CivTemplates templates,
			Offices offices, FigureLedger ledger, Relations relations, Races races,
			Holdings holdings, Headcounts headcounts, Lexicon lexicon, NameGrammar grammar) {
		this.history = Objects.requireNonNull(history, "history");
		this.seats = Objects.requireNonNull(seats, "seats");
		this.templates = Objects.requireNonNull(templates, "templates");
		this.offices = Objects.requireNonNull(offices, "offices");
		this.ledger = Objects.requireNonNull(ledger, "ledger");
		this.relations = Objects.requireNonNull(relations, "relations");
		this.races = Objects.requireNonNull(races, "races");
		this.holdings = Objects.requireNonNull(holdings, "holdings");
		this.headcounts = Objects.requireNonNull(headcounts, "headcounts");
		this.lexicon = Objects.requireNonNull(lexicon, "lexicon");
		this.grammar = Objects.requireNonNull(grammar, "grammar");
	}

	/**
	 * Whether this world holds a civilization at all.
	 *
	 * <p>A list probe on an always-resident record, because the death route asks it per death (§5)
	 * and the universal pass is the cheap half of the year. A world before its first founding
	 * answers yes to nothing and pays a boolean for saying so.
	 */
	@Override
	public boolean isEmpty() {
		return history.state().civilizations().isEmpty();
	}

	@Override
	public Optional<Polity> at(EntityId entity, int year) {
		Objects.requireNonNull(entity, "entity");

		if (!(entity instanceof CivId civ)) {
			return Optional.empty();
		}

		Optional<Civilization> standing = history.state().civilization(civ);

		if (standing.isEmpty()) {
			return Optional.empty();
		}

		// Deliberately not gated on the civilization still standing. A dissolution ends every tenure
		// under it through the same vacate (§5, TenureEnd#byDissolution) and those entries are
		// written to a polity nothing will step again — suppressing them here would be a second way
		// for a seat to be written empty, which is the one thing the single vacate rules out.
		SeatBookData.Standing book = seats.of(civ);

		return Optional.of(new Polity(civ, year, positions(standing.get()), book.seats(),
				population(civ), Set.of(), book.queue()));
	}

	@Override
	public void store(Polity polity) {
		Objects.requireNonNull(polity, "polity");
		seats.put(polity.id(), polity.seats(), polity.queue());
	}

	@Override
	public Offices offices() {
		return offices;
	}

	@Override
	public SuccessionPass.Figures figures() {
		return ledger::resolve;
	}

	@Override
	public SeatFill arms(RandomSource random) {
		Objects.requireNonNull(random, "random");

		Roster roster = this::rosterOf;

		return new WorldgenFill(offices, this::candidate, this::childrenOf, races, roster,
				new MintTier(history, ledger, roster, holdings, headcounts, races, lexicon, grammar),
				random);
	}

	/**
	 * The offices {@code civilization}'s template declares, in declaration order.
	 *
	 * <p>An absent template is an empty roster rather than a failure, for the reason an unknown
	 * office id is an absence (§S3.6.3): a world whose datapack has since dropped a template holds
	 * civilizations that declare nothing, and a pass over one materialises no seat — which is the
	 * same state a template with an empty roster would produce, and a load that throws here would
	 * take the whole year with it.
	 */
	private List<Identifier> positions(Civilization civilization) {
		return civilization.template(templates).map(CivTemplate::positions).orElse(List.of());
	}

	/** Everybody on the entity's roster, living and dead, in the order the history keeps them. */
	private List<FigureId> rosterOf(EntityId entity) {
		return entity instanceof CivId civ ? history.state().rosterOf(civ) : List.of();
	}

	/**
	 * Somebody an arm can put through the gates: the ledger's answer and this figure's own entity
	 * ties, assembled together (§6.2).
	 *
	 * <p>An unresolvable id is an absence, which is the degrade the drain already makes (§S2.3) — a
	 * seat can name a holder the ledger has stopped remembering, and an arm that threw over one would
	 * abort a civilization's whole year.
	 */
	private Optional<Candidate> candidate(FigureId figure) {
		return ledger.resolve(figure)
				.map(record -> new Candidate(record, history.state().linksOf(figure)));
	}

	/** Whose children are whose, read off the links the children themselves stored (§5.2). */
	private List<FigureId> childrenOf(FigureId figure) {
		return Descent.children(relations, figure);
	}

	/**
	 * The headcount §8.2's requirement is read against: the people still standing in every settlement
	 * this entity holds.
	 *
	 * <p>Summed on every ask rather than kept, because a threshold crossed is a fact about the pools
	 * as they stand in the year being run — and because a settlement tier 3 has just drawn a stranger
	 * out of holds one fewer person, which the next pass has to see.
	 */
	private int population(EntityId entity) {
		int people = 0;

		for (SiteId site : holdings.of(entity)) {
			people += headcounts.at(site);
		}

		return people;
	}

	@Override
	public String toString() {
		return "CivSuccession[" + history.state().civilizations().size() + " civilizations, "
				+ seats.size() + " stepped]";
	}
}
