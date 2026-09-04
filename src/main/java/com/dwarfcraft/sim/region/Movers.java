package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.artifact.ArtifactRecord;
import com.dwarfcraft.sim.artifact.Displacement;
import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.artifact.Whereabouts;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * What moved the pass's objects, and what it wrote down about each move (Artifacts §5.4).
 *
 * <p><b>Three of §5.4's five, and the two that are missing are missing for a stated reason.</b>
 * Repatriation wants a civilization and a place to haul something home <em>to</em>, and nothing a
 * worker can reach attaches a {@code CivId} to a site or to a figure — {@code RegionScope} says so
 * of its own accord, and a worker holds no history to ask in the first place. V5.1b puts an
 * affiliation on a committed resident, which is one tier below this and a freeze too late: by the
 * time the ground has been read, the book these movers run over is gone. Sacking wants a conquest to
 * have happened and a destruction event to record, and neither exists. Both are absences with named
 * prerequisites rather than producers nobody got round to writing, and neither is stubbed here.
 *
 * <p><b>This runs in the buffer, at the freeze, and it has to.</b> The holder of a carried work is a
 * draft: by the time the commit stage runs, the notability cut has dropped most of them (§S7.4) and
 * the rest carry no death place — so a move worked out at install would resolve its holder to
 * nothing and strand the book on somebody the world has no record of. Here every person the pass
 * produced is still in the book, dead ones included, and it is the only moment that is true.
 *
 * <p><b>It is a fold over years and not a list of independent rules, because the movers compose.</b>
 * A book bequeathed to an heir is then carried by the heir, and what happens when <em>they</em> die
 * is a question about the slot as it stands and not about the mint. So the pass walks the years it
 * has events for, keeps the running location of every object, and each producer reads that rather
 * than the record it was minted with. Two consequences fall out rather than being enforced: a
 * producer whose premise has stopped being true simply finds the object elsewhere and writes
 * nothing, and the rows come out in the order they happened, which is the order the ledger's
 * {@code from}-matching requires them to arrive in.
 *
 * <p><b>Nothing here rolls a number.</b> A freeze holds no {@link net.minecraft.util.RandomSource},
 * and it should not: two workers building the same region independently must produce identical
 * regions (§S4.5), so every choice below is a function of what the pass already wrote down — who
 * died in which year, who was linked to whom and since when, and when a person's people call them an
 * adult. Where a tie has to be broken it is broken by the order the pass recorded things in.
 */
final class Movers {
	private Movers() {
	}

	/**
	 * Everything that happened to {@code proxies} after they were minted, oldest first.
	 *
	 * <p>Empty for a pass whose people all outlived their books, which is most passes and most years.
	 */
	static List<Displacement> movesOf(List<Proxied> proxies, DraftBook people,
			List<Relationship> bonds, Races races) {
		if (proxies.isEmpty()) {
			return List.of();
		}

		Slots slots = new Slots(proxies);
		Map<FigureId, List<Relationship>> ties = index(bonds);
		List<Displacement> moves = new ArrayList<>();

		for (Map.Entry<Integer, Year> entry : years(people, races).entrySet()) {
			int year = entry.getKey();

			// The finding runs before the year's deaths, so a thing lost this year is not turned up
			// in the same year by somebody who was not there when it fell. There is no argument for
			// the other order and this one is what makes "lost" last at least a season.
			for (FigureDraft finder : entry.getValue().cameOfAge) {
				found(slots, moves, finder, year);
			}

			for (FigureDraft dead : entry.getValue().died) {
				buried(slots, moves, people, ties, races, dead, year);
			}
		}

		return List.copyOf(moves);
	}

	/**
	 * <b>Somebody picks up a lost object</b> (§5.4), and the flag clears — the first reader §5.2's
	 * placement flag has had, rather than the first writer.
	 *
	 * <p><b>The finder is somebody who was not there when it was lost</b>, which is what makes this a
	 * different event from an inheritance rather than a second spelling of one. A person of that place
	 * reaching the age their people call adult is the pass's own way of saying somebody new is about
	 * to start doing things there, and it is a year this buffer already holds rather than an interval
	 * invented to space two events apart. A people with no {@code adult_age} the worker can see finds
	 * nothing, which is why a region generated against no race table produces none of these.
	 *
	 * <p><b>They pick up everything lying there, not one thing.</b> The pass has no reason to say he
	 * took the psalter and stepped over the chronicle, and choosing one would be choosing by a rule
	 * that models nothing. What is on a floor is what one person can clear.
	 *
	 * <p>Only what is <em>scattered</em> is on the floor to be found. A book in the abbey's keeping is
	 * not lost, and walking off with it is theft — which is a plot, belongs to the motivation layer,
	 * and is not this.
	 */
	private static void found(Slots slots, List<Displacement> moves, FigureDraft finder, int year) {
		Optional<SiteId> home = finder.homeSite();

		if (home.isEmpty()) {
			return;
		}

		for (ArtifactId lost : slots.lyingAt(home.get())) {
			moves.add(slots.move(lost, Whereabouts.carriedBy(finder.id()), year));
		}
	}

	/**
	 * <b>What a dead holder's objects do</b>, which is one of two things and never both (§5.4).
	 *
	 * <p><b>Handed over, if there was anybody there to hand it to.</b> Somebody the dead person was
	 * linked to, living at the same place and grown, takes what they were carrying — §5.4's *given,
	 * traded, surrendered*, in the one form this build can date without inventing an occasion. The
	 * object never touches the ground, so no flag is written and none is cleared.
	 *
	 * <p><b>Scattered, otherwise</b> — and this is the only writer in the world that scatters
	 * anything. A man who died carrying a book did not put it away: it is at the place he fell and in
	 * nobody's keeping, which is what a realisation reads to strew it about rather than shelve it
	 * (§5.2). Whether the place could have shelved it is the mint's question, asked of a living author
	 * handing over a finished manuscript; a death is the other case entirely.
	 *
	 * <p><b>Where they died is where they lived</b>, because nothing in this build walks anywhere. A
	 * figure's site is their home from mint to grave, so the two are the same question until travel
	 * lands and gives a death a place of its own. When it does, this reads that and nothing else in
	 * the chain changes.
	 *
	 * <p><b>A holder who lived nowhere writes {@link Whereabouts#nowhere()}</b> — lost, an ordinary
	 * state and not a failure (§2.4) — and has no heir either, because an heir has to be somewhere in
	 * order to be in the same place. Today that is a beast, and beasts do not write; the branch exists
	 * because the alternative is inventing a site for somebody who lived at none.
	 */
	private static void buried(Slots slots, List<Displacement> moves, DraftBook people,
			Map<FigureId, List<Relationship>> ties, Races races, FigureDraft dead, int year) {
		List<ArtifactId> hands = slots.carriedBy(dead.id());

		if (hands.isEmpty()) {
			return;
		}

		Whereabouts destination = heirOf(people, ties, races, dead, year)
				.<Whereabouts>map(heir -> Whereabouts.carriedBy(heir.id()))
				.orElseGet(() -> dead.homeSite()
						.<Whereabouts>map(Whereabouts::scattered)
						.orElseGet(Whereabouts::nowhere));

		for (ArtifactId held : hands) {
			moves.add(slots.move(held, destination, year));
		}
	}

	/**
	 * Who was standing there, if anybody: someone the dead person was linked to, who lived where they
	 * lived, who was grown, and who outlived them.
	 *
	 * <p><b>Read off the link book and nothing else.</b> A family id would be the natural key and
	 * there is not one — minting one is what the races rework decides — so this asks the only record
	 * of who two people were to each other that the pass actually produces.
	 *
	 * <p><b>A rival is not an heir.</b> Every other link is, including a widowed one: a marriage that
	 * ended in a death is still the closest tie the survivor has, and the widowhood pass converts
	 * rather than deletes precisely so that it stays readable as one.
	 *
	 * <p><b>The oldest tie wins</b>, and the year a link was formed is the only ordering this world
	 * records between two people — there is no closeness, no affection and no rank to sort by, and
	 * inventing one here would be putting a number on a relationship in order to break a tie. Ties in
	 * the tie-break go to the order the pass wrote the links down in, which is stable for a given
	 * region because two workers building it write them in the same order (§S4.5).
	 *
	 * <p><b>Grown, by their own people's reckoning.</b> An infant cannot be handed anything, and
	 * {@code adult_age} is the world's existing answer to when that stops being true. A candidate
	 * whose race the worker cannot resolve is not an heir, for the reason a person of no known people
	 * finds nothing above: the worker would be guessing at a number a pack owns.
	 *
	 * <p><b>They have to outlive the year, not merely be alive in it.</b> Two people who died the same
	 * year are two graves, and passing a book from one to the other would date a bequest to a day
	 * neither of them is recorded as having had.
	 */
	private static Optional<FigureDraft> heirOf(DraftBook people,
			Map<FigureId, List<Relationship>> ties, Races races, FigureDraft dead, int year) {
		Optional<SiteId> home = dead.homeSite();

		if (home.isEmpty()) {
			return Optional.empty();
		}

		Optional<FigureDraft> heir = Optional.empty();
		int since = Integer.MAX_VALUE;

		for (Relationship tie : ties.getOrDefault(dead.id(), List.of())) {
			if (tie.kind() == LinkKind.RIVAL || tie.since() >= since) {
				continue;
			}

			Optional<FigureDraft> candidate = people.draft(tie.other(dead.id()))
					.filter(other -> home.equals(other.homeSite()))
					.filter(other -> other.deathYear().isEmpty() || other.deathYear().getAsInt() > year)
					.filter(other -> isAdult(races, other, year));

			if (candidate.isPresent()) {
				heir = candidate;
				since = tie.since();
			}
		}

		return heir;
	}

	/** Whether {@code figure}'s own people call them grown in {@code year}. */
	private static boolean isAdult(Races races, FigureDraft figure, int year) {
		return races.get(figure.race()).filter(race -> race.isAdult(figure.ageIn(year))).isPresent();
	}

	/**
	 * The years this pass has anything to say about, in order, and what happens in each.
	 *
	 * <p>Sparse and sorted rather than a walk from the region's first year to its last: a pass over
	 * three centuries has events in a handful of them, and the fold has to visit the years in order
	 * for the rows to come out in order.
	 */
	private static TreeMap<Integer, Year> years(DraftBook people, Races races) {
		TreeMap<Integer, Year> years = new TreeMap<>();

		for (FigureDraft draft : people.drafts()) {
			if (draft.deathYear().isPresent()) {
				years.computeIfAbsent(draft.deathYear().getAsInt(), year -> new Year()).died.add(draft);
			}

			Optional<Race> race = races.get(draft.race());

			if (race.isPresent()) {
				int grown = draft.birthYear() + race.get().adultAge();
				years.computeIfAbsent(grown, year -> new Year()).cameOfAge.add(draft);
			}
		}

		return years;
	}

	/** Who this pass links to whom, from either end. A link is symmetric to a reader of it. */
	private static Map<FigureId, List<Relationship>> index(List<Relationship> bonds) {
		Map<FigureId, List<Relationship>> ties = new LinkedHashMap<>();

		for (Relationship bond : bonds) {
			ties.computeIfAbsent(bond.from(), figure -> new ArrayList<>()).add(bond);
			ties.computeIfAbsent(bond.to(), figure -> new ArrayList<>()).add(bond);
		}

		return ties;
	}

	/** A year with something in it. Two lists rather than one, because the two are ordered. */
	private static final class Year {
		private final List<FigureDraft> died = new ArrayList<>();
		private final List<FigureDraft> cameOfAge = new ArrayList<>();
	}

	/**
	 * Where every object is as the fold stands, with the two questions a producer asks answered
	 * without a scan: what is this person carrying, and what is lying on this floor.
	 *
	 * <p>Indexed rather than swept because both questions are asked per event and the sweep would be
	 * over every object the pass minted — a region that composed a thousand works and buried a
	 * thousand people would walk a million slots to find out that most people were carrying nothing.
	 *
	 * <p>The indexes are derived from the slot and never written beside it: {@link #move} is the only
	 * mutator and it rewrites all three together, so an object cannot be in one person's hands
	 * according to the index and in another's according to the slot.
	 */
	private static final class Slots {
		private final Map<ArtifactId, Whereabouts> where = new LinkedHashMap<>();
		private final Map<FigureId, List<ArtifactId>> hands = new LinkedHashMap<>();
		private final Map<SiteId, List<ArtifactId>> floors = new LinkedHashMap<>();

		private Slots(List<Proxied> proxies) {
			for (Proxied proxy : proxies) {
				ArtifactRecord record = proxy.record();
				where.put(record.id(), record.where());
				attach(record.id(), record.where());
			}
		}

		/** What {@code figure} is carrying, as a copy: a producer moves what it reads. */
		private List<ArtifactId> carriedBy(FigureId figure) {
			return List.copyOf(hands.getOrDefault(figure, List.of()));
		}

		/** What is loose at {@code site}, as a copy, for the same reason. */
		private List<ArtifactId> lyingAt(SiteId site) {
			return List.copyOf(floors.getOrDefault(site, List.of()));
		}

		/**
		 * Moves {@code artifact} and answers the row that says so.
		 *
		 * <p>The origin is read from the running slot rather than from the record, which is the whole
		 * point of folding: the second thing to happen to an object has to start where the first one
		 * left it, or the ledger refuses the row as a move onto something else has since moved (§2.4).
		 */
		private Displacement move(ArtifactId artifact, Whereabouts destination, int year) {
			Whereabouts from = where.get(artifact);

			detach(artifact, from);
			where.put(artifact, destination);
			attach(artifact, destination);

			return new Displacement(artifact, from, destination, year);
		}

		private void attach(ArtifactId artifact, Whereabouts at) {
			if (at instanceof Whereabouts.Carried held) {
				hands.computeIfAbsent(held.holder(), figure -> new ArrayList<>()).add(artifact);
			} else if (at.isScattered()) {
				floors.computeIfAbsent(((Whereabouts.AtSite) at).site(), site -> new ArrayList<>())
						.add(artifact);
			}
		}

		private void detach(ArtifactId artifact, Whereabouts at) {
			if (at instanceof Whereabouts.Carried held) {
				drop(hands, held.holder(), artifact);
			} else if (at.isScattered()) {
				drop(floors, ((Whereabouts.AtSite) at).site(), artifact);
			}
		}

		/** Empty buckets are removed rather than left, so an index entry means something is there. */
		private static <K> void drop(Map<K, List<ArtifactId>> index, K key, ArtifactId artifact) {
			List<ArtifactId> bucket = index.get(key);

			if (bucket != null && bucket.remove(artifact) && bucket.isEmpty()) {
				index.remove(key);
			}
		}
	}
}
