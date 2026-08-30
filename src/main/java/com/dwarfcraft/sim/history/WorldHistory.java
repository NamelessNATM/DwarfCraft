package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.WarId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * World-scale state, written as spans and read by year (§A8).
 *
 * <p><b>Every query takes a year, and there is no query that does not.</b> That is the whole design
 * and it is enforced by the absence of the alternative: there is no {@code currentRuler()}, no
 * {@code isAtWar()}, no "now" overload anywhere on this type. A caller who wants the present passes
 * the present, so the present is not a second code path that can disagree with the past — it is the
 * same lookup with a different argument (§A8.2).
 *
 * <p>The pressure this removes is real. With a current-value field, a region catching up at year 40
 * asks who rules and is told who rules <em>now</em>, in year 300; every record it writes is then
 * consistent with a world that will not exist for two and a half centuries, and nothing fails. With
 * spans, the year-40 question is answerable and the year-300 question is the same method.
 *
 * <p><b>Immutable, and small.</b> It holds civilizations, reigns, offices and wars — not people, not
 * sites, not events — so it is a structure the whole world can keep resident and a worker can be
 * handed a snapshot of without a lock (§S4.5). Every mutator returns a new history.
 *
 * <p>Overlapping reigns for one civilization are refused at construction rather than checked
 * annually: two rulers in one year is self-referential state of exactly the kind DF hard-fails on
 * (§A8.3), and catching it where the record is built names the write that did it. One office held by
 * two people at once is refused on the same terms and for the same reason.
 *
 * <h2>Dead gates the answer, and the gate is {@link #stoodIn} (§S3.6.1a)</h2>
 *
 * <p>DF tests a dead flag at 62 sites with one polarity: dead means the work is skipped, by returning
 * at the head or continuing the loop. Most of that is free here because a dissolved civilization
 * leaves the live collection and every iterating pass skips it without a gate — but <b>an id still
 * resolves</b>, so the by-id queries are exactly the sites where DF's flag test survives, and they
 * carry it. {@link #rulerOf}, {@link #holderOf}, {@link #officesOf} and {@link #atWar} return at the
 * head; {@link #officesHeldBy} continues the loop. Both arms are DF's, in DF's polarity.
 *
 * <p>The flag itself does not survive: what is tested is the span, because {@link #stoodIn} is a
 * question about a year and a flag is a question about now. That is the same substitution §A8.1 makes
 * everywhere else, applied to liveness — a region catching up at year 40 asks whether a civilization
 * stood <em>in year 40</em>, and gets a different answer than global history at 300 for exactly the
 * civilizations that fell in between.
 *
 * <p><b>Two queries take no year and are deliberately not gated.</b> {@link #civilization} resolves a
 * record whether or not it still stands — that is the tombstone posture §S3.6.3 requires, and a
 * tombstone that read as a missing entity would turn every skip site into an error path.
 * {@link #lineOf} is a line of succession rather than a point in time, so there is no year for a
 * gate to test.
 *
 * <p><b>{@code incumbencies} is sparse and reads empty on every save written before it existed.</b>
 * A vacant office stores nothing (§S3.2), so a history with none of them is a world whose offices
 * are all vacant — which is exactly what a pre-T3.2 save was. That is why the field is an absent
 * list rather than a save version: there is no old value to salvage and no sentinel to invent.
 */
public record WorldHistory(List<Civilization> civilizations, List<Reign> reigns,
		List<Incumbency> incumbencies, List<War> wars, List<FigureEntityLink> links) {
	public static final WorldHistory EMPTY =
			new WorldHistory(List.of(), List.of(), List.of(), List.of(), List.of());

	public static final Codec<WorldHistory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Civilization.CODEC.listOf().optionalFieldOf("civilizations", List.of())
					.forGetter(WorldHistory::civilizations),
			Reign.CODEC.listOf().optionalFieldOf("reigns", List.of()).forGetter(WorldHistory::reigns),
			Incumbency.CODEC.listOf().optionalFieldOf("incumbencies", List.of())
					.forGetter(WorldHistory::incumbencies),
			War.CODEC.listOf().optionalFieldOf("wars", List.of()).forGetter(WorldHistory::wars),
			FigureEntityLink.CODEC.listOf().optionalFieldOf("links", List.of())
					.forGetter(WorldHistory::links))
			.apply(instance, WorldHistory::new));

	/**
	 * Frozen (§S6.5): the layout {@link WorldHistoryData#DATA_VERSION} 2 wrote — everything the
	 * current codec holds except the figure-entity links, which F2.9 added along with the founder
	 * cohort that is the only thing minting them.
	 *
	 * <p><b>A version-2 world reads back with an empty link list, and that is the truth about it.</b>
	 * Its civilizations were founded before the cohort existed, so each of them genuinely has one
	 * named figure and no members — the roster it produces is the roster that build wrote, and
	 * nothing has to be invented to fill a list that was never short of anything.
	 */
	static final Codec<WorldHistory> V2_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Civilization.CODEC.listOf().optionalFieldOf("civilizations", List.of())
					.forGetter(WorldHistory::civilizations),
			Reign.CODEC.listOf().optionalFieldOf("reigns", List.of()).forGetter(WorldHistory::reigns),
			Incumbency.CODEC.listOf().optionalFieldOf("incumbencies", List.of())
					.forGetter(WorldHistory::incumbencies),
			War.CODEC.listOf().optionalFieldOf("wars", List.of()).forGetter(WorldHistory::wars))
			.apply(instance, (civilizations, reigns, incumbencies, wars) ->
					new WorldHistory(civilizations, reigns, incumbencies, wars, List.of())));

	/**
	 * Frozen (§S6.5): the layout {@link WorldHistoryData#DATA_VERSION} 1 wrote. It differs from
	 * {@link #CODEC} in one place — the civilizations, which carried a scalar seat — so it defers to
	 * {@link Civilization#V1_CODEC} and is otherwise this codec transcribed.
	 *
	 * <p>Transcribed rather than shared. Three of the four lists are byte-identical to the current
	 * ones today, and a reader that reached for {@link Reign#CODEC} to say so would silently follow
	 * the next change to a reign into a file written before that change existed.
	 */
	static final Codec<WorldHistory> V1_CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Civilization.V1_CODEC.listOf().optionalFieldOf("civilizations", List.of())
					.forGetter(WorldHistory::civilizations),
			Reign.CODEC.listOf().optionalFieldOf("reigns", List.of()).forGetter(WorldHistory::reigns),
			Incumbency.CODEC.listOf().optionalFieldOf("incumbencies", List.of())
					.forGetter(WorldHistory::incumbencies),
			War.CODEC.listOf().optionalFieldOf("wars", List.of()).forGetter(WorldHistory::wars))
			.apply(instance, (civilizations, reigns, incumbencies, wars) ->
					new WorldHistory(civilizations, reigns, incumbencies, wars, List.of())));

	public WorldHistory {
		civilizations = List.copyOf(civilizations);
		reigns = List.copyOf(reigns);
		incumbencies = List.copyOf(incumbencies);
		wars = List.copyOf(wars);
		links = List.copyOf(links);
		rejectOverlappingReigns(reigns);
		rejectContestedOffices(incumbencies);
	}

	// ---- Queries. Every one of them takes the year it is asking about. ----

	/** Which civilizations stood in {@code year}. Ask with this year for now, with 40 for year 40. */
	public List<Civilization> civilizationsIn(int year) {
		List<Civilization> standing = new ArrayList<>();

		for (Civilization civilization : civilizations) {
			if (civilization.stoodIn(year)) {
				standing.add(civilization);
			}
		}

		return List.copyOf(standing);
	}

	/** Whether {@code civ} stood in {@code year}. */
	public boolean stoodIn(CivId civ, int year) {
		Objects.requireNonNull(civ, "civ");

		for (Civilization civilization : civilizations) {
			if (civilization.id().equals(civ)) {
				return civilization.stoodIn(year);
			}
		}

		return false;
	}

	/**
	 * Who ruled {@code civ} in {@code year}, or an absence — an interregnum is an ordinary answer, and
	 * so is a civilization that had not been founded yet or had already fallen (§S3.6.1a).
	 */
	public Optional<Reign> rulerOf(CivId civ, int year) {
		Objects.requireNonNull(civ, "civ");

		if (!stoodIn(civ, year)) {
			return Optional.empty();
		}

		for (Reign reign : reigns) {
			if (reign.civ().equals(civ) && reign.ruledIn(year)) {
				return Optional.of(reign);
			}
		}

		return Optional.empty();
	}

	/**
	 * Who held {@code position} in {@code civ} in {@code year}, or an absence — and an absence is the
	 * ordinary answer, because every office but the ruler's starts vacant (§S3.2).
	 */
	public Optional<Incumbency> holderOf(CivId civ, Identifier position, int year) {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(position, "position");

		if (!stoodIn(civ, year)) {
			return Optional.empty();
		}

		for (Incumbency incumbency : incumbencies) {
			if (incumbency.isSeat(civ, position) && incumbency.heldIn(year)) {
				return Optional.of(incumbency);
			}
		}

		return Optional.empty();
	}

	/** Every office of {@code civ} that was filled in {@code year}. The vacant ones are not here. */
	public List<Incumbency> officesOf(CivId civ, int year) {
		Objects.requireNonNull(civ, "civ");

		if (!stoodIn(civ, year)) {
			return List.of();
		}

		List<Incumbency> filled = new ArrayList<>();

		for (Incumbency incumbency : incumbencies) {
			if (incumbency.civ().equals(civ) && incumbency.heldIn(year)) {
				filled.add(incumbency);
			}
		}

		return List.copyOf(filled);
	}

	/**
	 * Every office {@code holder} held in {@code year}, across every civilization. Empty for almost
	 * everybody: an office-holder is a rounding error against the people a world has.
	 */
	public List<Incumbency> officesHeldBy(FigureId holder, int year) {
		Objects.requireNonNull(holder, "holder");
		List<Incumbency> held = new ArrayList<>();

		for (Incumbency incumbency : incumbencies) {
			// The loop-body arm of the same gate (§S3.6.1a): an office of a civilization that did not
			// stand in this year is skipped rather than reported, so a holder is never shown sitting in
			// the seat of a world that had ended. Linear inside linear, which costs nothing — offices
			// are a handful per civilization and civilizations are a handful per world.
			if (!stoodIn(incumbency.civ(), year)) {
				continue;
			}

			if (incumbency.holder().equals(holder) && incumbency.heldIn(year)) {
				held.add(incumbency);
			}
		}

		return List.copyOf(held);
	}

	/** Which wars were running in {@code year}. */
	public List<War> warsIn(int year) {
		List<War> running = new ArrayList<>();

		for (War war : wars) {
			if (war.ranIn(year)) {
				running.add(war);
			}
		}

		return List.copyOf(running);
	}

	/** Whether these two civilizations were at war in {@code year}, in either direction. */
	public boolean atWar(CivId one, CivId other, int year) {
		Objects.requireNonNull(one, "one");
		Objects.requireNonNull(other, "other");

		if (!stoodIn(one, year) || !stoodIn(other, year)) {
			return false;
		}

		for (War war : wars) {
			if (war.ranIn(year) && war.involves(one) && war.involves(other)) {
				return true;
			}
		}

		return false;
	}

	/** Every reign of {@code civ}, oldest first. The line of succession, not a point in time. */
	public List<Reign> lineOf(CivId civ) {
		Objects.requireNonNull(civ, "civ");
		List<Reign> line = new ArrayList<>();

		for (Reign reign : reigns) {
			if (reign.civ().equals(civ)) {
				line.add(reign);
			}
		}

		line.sort(Comparator.comparingInt(reign -> reign.span().from()));
		return List.copyOf(line);
	}

	/**
	 * Every figure this civilization's record names, in the order they took what they held: its
	 * rulers, then its office-holders. The roster §S3.6.1's predicate is asked about.
	 *
	 * <p><b>It takes no year, for {@link #lineOf}'s reason.</b> "Is anybody on this roster still
	 * alive" is not a question about a year — a king who acceded in year 25 and is alive in year 300
	 * keeps his civilization standing in year 300, and a roster filtered to the year being asked
	 * about would drop exactly the people whose survival the predicate turns on. Membership here is
	 * cumulative and nothing removes from it, which is DF's posture: an entity's figure list keeps
	 * its dead.
	 *
	 * <p><b>It is derived from this record and not from the figure ledger, and that is the property
	 * §S3.6.1 asks for.</b> A civilization is re-evaluated from its own stored aggregates, with
	 * nothing having notified it — so the roster has to be something the always-resident history can
	 * answer, not a sweep of everybody in the world asking whose primary entity this is. That sweep is
	 * the shape §A7 rules out, and a worker holding one region could not run it anyway.
	 *
	 * <p><b>Membership is the third source, and adding it is what F2.9 predicted would happen.</b>
	 * This used to be rulers and office-holders alone, which was the whole roster only for as long as
	 * the one named figure of a civilization <em>was</em> its ruler. The founder cohort mints nine
	 * more people who hold no office and lead nothing (§59.7); a roster that could not see them would
	 * have dissolved a civilization with nine living citizens in it the year its king died, and the
	 * universal ageing pass that walks {@link #everyRosterFigure} would never have aged one of them.
	 * They are on it through their {@link EntityLinkKind#MEMBER} link, which is the record DF puts
	 * them on an entity's figure list with.
	 *
	 * <p><b>Only {@link EntityLinkKind#MEMBER} rosters</b>, and the kind is read rather than assumed.
	 * A worship link is on the same list at its own strength and names a god rather than a polity, so
	 * it can never match a {@link CivId} — but a reader that ignored the kind would be one bug away
	 * from keeping a civilization alive on the strength of who worships its gods.
	 */
	public List<FigureId> rosterOf(CivId civ) {
		Objects.requireNonNull(civ, "civ");
		Set<FigureId> roster = new LinkedHashSet<>();

		for (Reign reign : lineOf(civ)) {
			roster.add(reign.ruler());
		}

		List<Incumbency> tenures = new ArrayList<>();

		for (Incumbency incumbency : incumbencies) {
			if (incumbency.civ().equals(civ)) {
				tenures.add(incumbency);
			}
		}

		// Sorted rather than left in write order: two histories holding the same tenures must produce
		// the same roster, and the list is merged into by key rather than appended to (§A8.3).
		tenures.sort(Comparator.comparingInt((Incumbency tenure) -> tenure.span().from())
				.thenComparing(tenure -> tenure.position().toString())
				.thenComparing(tenure -> tenure.holder().uuid()));

		for (Incumbency tenure : tenures) {
			roster.add(tenure.holder());
		}

		// Members last and in write order: the founding seats its officeholder before it mints the
		// cohort (§59.6 before §59.7), so the two loops above have already added him under his office
		// and the set drops the duplicate. That is what makes the officeholder charged against the
		// ten rather than an eleventh.
		for (FigureEntityLink link : links) {
			if (link.kind().rosters() && link.entity().equals(civ)) {
				roster.add(link.figure());
			}
		}

		return List.copyOf(roster);
	}

	/**
	 * Every figure any civilization in this history names, in civilization order (T4.1b).
	 *
	 * <p>The membership the world tier's {@link com.dwarfcraft.sim.figure.LedgerBook} steps, and it
	 * is {@link #rosterOf} unioned rather than a second definition of who belongs to a world: the set
	 * the universal pass ages and the set §S3.6.1's predicate asks about are the same set, derived
	 * once, so no world can age somebody its dissolution cannot see or vice versa.
	 *
	 * <p>Takes no year, for the reason {@link #rosterOf} takes none: membership is cumulative and
	 * keeps its dead. The dead are filtered by the book, which reads the ledger — not here, which
	 * holds no record of anybody.
	 *
	 * <p>Fallen civilizations are included, and that costs nothing: every figure on a fallen
	 * civilization's roster is dead, which is what dissolved it, so they never reach the living set.
	 * Excluding them by year would make this the one query in this record that disagreed with the
	 * roster it is built from.
	 */
	public List<FigureId> everyRosterFigure() {
		Set<FigureId> named = new LinkedHashSet<>();

		for (Civilization civilization : civilizations) {
			named.addAll(rosterOf(civilization.id()));
		}

		return List.copyOf(named);
	}

	// ---- Writes. Each returns a new history; nothing is edited in place. ----

	/**
	 * This history with {@code civilization} in it, replacing any record under the same id.
	 *
	 * <p><b>A span may only gain its end (§S3.6.2).</b> Dead is a one-way latch — six set sites and
	 * zero clear ones in DF — and this is the writer, so this is where the latch lives. A record
	 * whose span reopens, whose fall moves, or whose founding year moves is refused: the first is a
	 * civilization resurrected, and the other two are two accounts of when the same thing happened,
	 * with nothing later able to say which was right.
	 *
	 * <p><b>It is a refusal rather than an argument about callers.</b> No shipped path can reach it:
	 * the one writer of an open span is {@link CivFounder}, and {@link CivFounding#found} takes its
	 * first ordinal from the count of records the history already holds, so a re-run mints fresh ids
	 * instead of writing over old ones. That is a property of today's call graph and not of this
	 * record — the same shape as the half-written founding §S3.6.1 names — and it is one comparison
	 * to make it a property of the record. Nothing downstream would have caught it: {@code
	 * ValidateStage} tests that a civ on the year's list stood in that year, and a reign or tenure
	 * inside a <em>widened</em> span is still contained by it.
	 *
	 * <p>An identical record over the top of itself is allowed, and has to be: {@link
	 * CivFounding#commit} is idempotent by design, so an interrupted founding restarts by committing
	 * the same civilizations again.
	 *
	 * @throws IllegalStateException if it would reopen or re-date a span this history already holds
	 */
	public WorldHistory with(Civilization civilization) {
		Objects.requireNonNull(civilization, "civilization");
		List<Civilization> merged = new ArrayList<>(civilizations.size() + 1);

		for (Civilization existing : civilizations) {
			if (existing.id().equals(civilization.id())) {
				rejectReopening(existing, civilization);
			} else {
				merged.add(existing);
			}
		}

		merged.add(civilization);
		return new WorldHistory(merged, reigns, incumbencies, wars, links);
	}

	/**
	 * The latch, tested where the record is written (§S3.6.2).
	 *
	 * <p>Two spans of one civilization agree or one of them is wrong. The legal revision is exactly
	 * DF's set site — an open span gaining the year it ended — and everything else is a clear site,
	 * of which DF has none.
	 */
	private static void rejectReopening(Civilization existing, Civilization written) {
		Span held = existing.span();
		Span incoming = written.span();

		if (held.equals(incoming)) {
			return;
		}

		if (held.isOpen() && incoming.from() == held.from()) {
			// The fall: the record gains its second date, which is the whole of what may change.
			return;
		}

		throw new IllegalStateException("civilization " + existing.id().display() + " stood "
				+ held + " and cannot be rewritten as " + incoming + "; dead is a one-way latch and "
				+ "a span may only gain its end (§S3.6.2)");
	}

	/**
	 * This history with {@code reign} in it, replacing the same ruler's reign over the same civ.
	 *
	 * <p>Replacing by (civ, ruler, accession) rather than appending is what makes ending a reign an
	 * update to the record that already exists instead of a second, contradictory one.
	 */
	public WorldHistory with(Reign reign) {
		Objects.requireNonNull(reign, "reign");
		List<Reign> merged = new ArrayList<>(reigns.size() + 1);

		for (Reign existing : reigns) {
			boolean same = existing.civ().equals(reign.civ())
					&& existing.ruler().equals(reign.ruler())
					&& existing.span().from() == reign.span().from();

			if (!same) {
				merged.add(existing);
			}
		}

		merged.add(reign);
		return new WorldHistory(civilizations, merged, incumbencies, wars, links);
	}

	/**
	 * This history with {@code incumbency} in it, replacing the same holder's tenure of the same
	 * office of the same civilization.
	 *
	 * <p>Keyed by (civ, position, holder, accession) for the reason {@link #with(Reign)} is: ending a
	 * tenure is an update to the record that exists, and a holder who takes an office, leaves it and
	 * takes it again is two tenures rather than one that lost its middle.
	 */
	public WorldHistory with(Incumbency incumbency) {
		Objects.requireNonNull(incumbency, "incumbency");
		List<Incumbency> merged = new ArrayList<>(incumbencies.size() + 1);

		for (Incumbency existing : incumbencies) {
			boolean same = existing.isSeat(incumbency.civ(), incumbency.position())
					&& existing.holder().equals(incumbency.holder())
					&& existing.span().from() == incumbency.span().from();

			if (!same) {
				merged.add(existing);
			}
		}

		merged.add(incumbency);
		return new WorldHistory(civilizations, reigns, merged, wars, links);
	}

	/** This history with {@code war} in it, replacing any record under the same id. */
	public WorldHistory with(War war) {
		Objects.requireNonNull(war, "war");
		List<War> merged = new ArrayList<>(wars.size() + 1);

		for (War existing : wars) {
			if (!existing.id().equals(war.id())) {
				merged.add(existing);
			}
		}

		merged.add(war);
		return new WorldHistory(civilizations, reigns, incumbencies, merged, links);
	}

	/**
	 * This history with {@code link} in it, replacing the same figure's link of the same kind to the
	 * same entity.
	 *
	 * <p>Keyed by the tie rather than by the tie plus its strength, which is what makes re-recording
	 * a link an <em>update</em> to what the figure is to that entity instead of a second, disagreeing
	 * answer. A figure worships one god at one strength; two worship links to one god at two
	 * strengths is not a devouter worshipper, it is a lost write.
	 *
	 * <p><b>A figure may hold several links to several entities, and that is not the same thing.</b>
	 * The founder cohort mints three per person — the civilization, the site's government and a god
	 * — and all three coexist because they differ in the key. What cannot coexist is two of one.
	 */
	public WorldHistory with(FigureEntityLink link) {
		Objects.requireNonNull(link, "link");
		List<FigureEntityLink> merged = new ArrayList<>(links.size() + 1);

		for (FigureEntityLink existing : links) {
			if (!existing.isTie(link.figure(), link.entity(), link.kind())) {
				merged.add(existing);
			}
		}

		merged.add(link);
		return new WorldHistory(civilizations, reigns, incumbencies, wars, merged);
	}

	/**
	 * Every entity {@code figure} is tied to, in write order: its civilization, the government of the
	 * site it was founded at, and the god it worships (§59.7).
	 *
	 * <p>The read side of {@link #rosterOf} turned around. It exists because "who does this person
	 * worship" has no other answer — a {@code DEITY} link is the only record of it anywhere, and
	 * the pantheon it points into is derived rather than stored.
	 */
	public List<FigureEntityLink> linksOf(FigureId figure) {
		Objects.requireNonNull(figure, "figure");
		List<FigureEntityLink> held = new ArrayList<>();

		for (FigureEntityLink link : links) {
			if (link.figure().equals(figure)) {
				held.add(link);
			}
		}

		return List.copyOf(held);
	}

	/** The war under {@code id}, whenever it ran. For closing one; queries go by year. */
	public Optional<War> war(WarId id) {
		Objects.requireNonNull(id, "id");

		for (War war : wars) {
			if (war.id().equals(id)) {
				return Optional.of(war);
			}
		}

		return Optional.empty();
	}

	/** The civilization under {@code id}, whether or not it still stands. */
	public Optional<Civilization> civilization(CivId id) {
		Objects.requireNonNull(id, "id");

		for (Civilization civilization : civilizations) {
			if (civilization.id().equals(id)) {
				return Optional.of(civilization);
			}
		}

		return Optional.empty();
	}

	public boolean isEmpty() {
		return civilizations.isEmpty() && reigns.isEmpty() && incumbencies.isEmpty()
				&& wars.isEmpty();
	}

	private static void rejectOverlappingReigns(List<Reign> reigns) {
		Map<CivId, List<Reign>> byCiv = new HashMap<>();

		for (Reign reign : reigns) {
			byCiv.computeIfAbsent(reign.civ(), civ -> new ArrayList<>()).add(reign);
		}

		byCiv.forEach((civ, line) -> {
			for (int i = 0; i < line.size(); i++) {
				for (int j = i + 1; j < line.size(); j++) {
					if (line.get(i).span().overlaps(line.get(j).span())) {
						throw new IllegalArgumentException("civilization " + civ.display()
								+ " has two rulers at once: " + line.get(i).ruler().display() + " "
								+ line.get(i).span() + " and " + line.get(j).ruler().display() + " "
								+ line.get(j).span() + " (§A8.3)");
					}
				}
			}
		});
	}

	/**
	 * One office of one civilization, held by two people in the same year, refused where the record
	 * is built (§A8.3).
	 *
	 * <p>Keyed on the seat and not on the civilization: two people holding two <em>different</em>
	 * offices of one civilization is the ordinary case and the whole point of a roster. The
	 * self-referential state is a seat with two incumbents, which is what a succession that seated a
	 * new holder without ending the old one's tenure would leave behind.
	 */
	private static void rejectContestedOffices(List<Incumbency> incumbencies) {
		Map<TenureKey, List<Incumbency>> bySeat = new HashMap<>();

		for (Incumbency incumbency : incumbencies) {
			bySeat.computeIfAbsent(new TenureKey(incumbency.civ(), incumbency.position()),
					seat -> new ArrayList<>()).add(incumbency);
		}

		bySeat.forEach((seat, held) -> {
			for (int i = 0; i < held.size(); i++) {
				for (int j = i + 1; j < held.size(); j++) {
					if (held.get(i).span().overlaps(held.get(j).span())) {
						throw new IllegalArgumentException("civilization " + seat.civ().display()
								+ " has two holders of " + seat.position() + " at once: "
								+ held.get(i).holder().display() + " " + held.get(i).span() + " and "
								+ held.get(j).holder().display() + " " + held.get(j).span()
								+ " (§A8.3)");
					}
				}
			}
		});
	}

	/**
	 * One office of one civilization: what an {@link Incumbency} is a tenure of. Grouping key only.
	 *
	 * <p>Not {@link com.dwarfcraft.sim.office.Seat}, and it carries no seat index because an
	 * incumbency carries none either — the tenure ledger records who held an office over which years,
	 * and which of that office's seats they sat in is the seat record's question (§60.1).
	 */
	private record TenureKey(CivId civ, Identifier position) {
	}
}
