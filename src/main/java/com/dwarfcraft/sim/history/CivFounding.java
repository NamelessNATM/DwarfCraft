package com.dwarfcraft.sim.history;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.actor.ActorRosterStorage;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.population.PopulationRegionStorage;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteData;
import com.dwarfcraft.sim.site.SiteGovernment;
import com.dwarfcraft.sim.site.SiteLinks;
import com.dwarfcraft.sim.site.SiteStorage;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.territory.TerritoryData;
import com.dwarfcraft.sim.territory.TerritoryStorage;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The founding's first stage, wired: civilizations placed at year 1, judged, and — on the one attempt
 * that is kept — written down, before a single history stage runs (§S3.2.4, §S3.3).
 *
 * <p><b>This is where three built things stop being unreachable.</b> {@link CivPlacement}'s loop had
 * no {@link CivPlacement.Founder} to call and {@link CivFounder} is now it; {@link FoundingAttempts}'
 * re-roll had never run against anything but a test founder and now runs against the real one; and
 * {@code Figure.primaryEntity} had no writer, which the ruler mint below is.
 *
 * <h2>Both founding paths come through here, and that is the point of the class</h2>
 *
 * <p>A world is founded from a loading screen ({@code WorldFounding}) or from an operator's command
 * ({@code PreGeneration}), and the two differ in how they spend the <em>years</em> — one blocks, one
 * slices across ticks. They must not differ in what they found. So the placement, the verdict, the
 * re-roll and the commit are one call taking the caller's years as a parameter, the way the census is
 * one call taking neither.
 *
 * <p><b>The commit is inside the accepted attempt and cannot be skipped.</b> {@code years} is invoked
 * by this class, after {@link #commit}, so a caller cannot reach its own years without the
 * civilizations having been written — and a rejected attempt never reaches either. That is the whole
 * of what makes a discard free: {@link FoundingAttempts.Placing} writes nothing, and the only thing
 * that does is on the far side of the verdict.
 *
 * <h2>A world can no longer ask for more civilizations than it can seat</h2>
 *
 * <p><b>Struck, with the exclusive seat pool it belonged to.</b> This class used to refuse a dial
 * larger than the civilized extent, once, before the first attempt — because seats were dealt one to
 * a region, a world short of them raised {@link RejectReason}'s re-rollable reason on every derived
 * attempt identically, and the default policy would have rejected such a world forever behind a
 * loading screen with no end.
 *
 * <p>{@link CivSeats} now scores regions and quarters a score per resident instead of excluding
 * anybody, which is DF's actual mechanism. A world of one civilized region seats the whole dial in
 * that region: crowded, and founded. There is no shortfall for the extent to cause, so there is
 * nothing here to refuse and no re-rollable reason left in the enum.
 */
public final class CivFounding {
	/**
	 * The year civilizations are founded in. §S3.3's "all at year 1, before any history stage runs" —
	 * {@link WorldAge#FIRST_YEAR} is year zero, the instant before the world has a history, and the
	 * pre-history loop runs from the year after it.
	 */
	public static final int FOUNDING_YEAR = WorldAge.FIRST_YEAR + 1;

	private CivFounding() {
	}

	/**
	 * One attempt's placement: every civilization it seated, what the loop reported, and how many
	 * seats the world had.
	 *
	 * <p>Nothing in here is written anywhere. A rejected attempt drops the whole record, which is why
	 * the rulers are still {@link com.dwarfcraft.sim.figure.FigureDraft}s and not figures.
	 *
	 * @param links every entity-site tie the attempt stamped, on both sides. Carried beside the
	 *        foundings rather than inside them because a link belongs to a pair — see
	 *        {@link CivFounder#links()}
	 * @param seats how many regions the world had to spread over. No longer a limit: a crowded region
	 *        is seated again rather than skipped, so this is reported and not compared
	 */
	public record Roster(List<CivFounder.Founding> founded, SiteLinks links,
			CivPlacement.Report report, int seats) {
		public Roster {
			founded = List.copyOf(founded);
			Objects.requireNonNull(links, "links");
			Objects.requireNonNull(report, "report");
		}

		/** How many civilizations this attempt seated. */
		public int size() {
			return founded.size();
		}

		/** The settlements it secured — one per civilization, each above the record that founded it. */
		public List<Site> sites() {
			List<Site> sites = new ArrayList<>(founded.size());

			for (CivFounder.Founding founding : founded) {
				sites.add(founding.site());
			}

			return List.copyOf(sites);
		}

		/**
		 * The bodies that govern them, and therefore the entities that hold them (§59.10).
		 *
		 * <p><b>Not committed anywhere, and that is deliberate.</b> A year-1 government is recomputable
		 * from the site and its maker, so the store holds none — see {@link SiteData}. What is written
		 * down is its id, on the residence link that makes it the site's owner, which is the half that
		 * cannot be recovered. This is the mint's own output, read by the founding's guards.
		 */
		public List<SiteGovernment> governments() {
			List<SiteGovernment> governments = new ArrayList<>(founded.size());

			for (CivFounder.Founding founding : founded) {
				governments.add(founding.government());
			}

			return List.copyOf(governments);
		}

		@Override
		public String toString() {
			return "Roster[" + report + ", " + founded.size() + " sites over " + seats
					+ " regions]";
		}
	}

	/**
	 * Founds {@code server}'s civilizations and then its years.
	 *
	 * <p>Server thread only, once per world, before anything reads world history.
	 *
	 * @param asked the dial (§S3.2.1). <b>A parameter rather than a read of the game rules</b>,
	 *        because the two callers hold it in two places — the startup path reads the rules the
	 *        years come from, and the command path holds the {@code WorldSizing} the operator
	 *        confirmed. Reading the rules here would have worked only because the command happens to
	 *        write them first, which is agreement under the current call order and not a reference.
	 * @param years what the accepted attempt does next — the expensive half, run once and never on a
	 *        rejected attempt. It is handed a roster that has already been committed.
	 * @throws FoundingAborted if {@code abort} answers yes between attempts
	 */
	public static <T> FoundingAttempts.Founded<T> found(MinecraftServer server, int asked,
			FoundingAbort abort, FoundingWatch watch, FoundingAttempts.Years<Roster, T> years) {
		Objects.requireNonNull(server, "server");
		Objects.requireNonNull(years, "years");

		RegionTables tables = RegionTables.current();
		CivTemplates templates = DwarfCraft.civTemplateLoader().templates();
		CivilizedExtent extent = SkeletonStorage.get(server).extent();
		long worldSeed = server.overworld().getSeed();

		// Continued from whatever the world already has, never assumed to be zero: the roster is fixed
		// at founding, but it is not closed, and the held underworld-breach path adds to it (§S3.7).
		int already = WorldHistoryStorage.history(server).civilizations().size();
		Values values = DwarfCraft.ethicsLoader().values();

		return FoundingAttempts.found(worldSeed, RejectPolicy.DEFAULT, abort, watch,
			(stream, attemptIndex) -> place(worldSeed, already, asked, tables, templates, values,
					extent, stream),
			(roster, attemptIndex) -> {
				commit(server, roster);
				return years.run(roster, attemptIndex);
			});
	}

	/**
	 * One attempt, over supplied parts and with nothing resolved from a server — the seam a test drives
	 * and the body {@link #found} calls.
	 *
	 * <p>Writes nothing, by having nothing to write to. That is not a property of this method's
	 * discipline but of its parameters: it is handed tables, an extent and a stream, and there is no
	 * ledger, chronicle or roster in reach.
	 */
	public static FoundingAttempts.Placed<Roster> place(long worldSeed, int firstOrdinal, int asked,
			RegionTables tables, CivTemplates templates, Values values, CivilizedExtent extent,
			RandomScope stream) {
		Objects.requireNonNull(tables, "tables");
		Objects.requireNonNull(templates, "templates");
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(stream, "stream");

		Races races = tables.races();
		PlacementPool pool = PlacementPool.of(races, templates);

		if (asked == 0) {
			// A world the player asked to have no civilizations succeeded at having none (§S3.2.4),
			// and it must not touch the stream: an empty founding that drew anything would give a
			// zero-civilization world different region seeds from the same seed and dials.
			return FoundingAttempts.Placed.clean(new Roster(List.of(), new SiteLinks(),
					new CivPlacement.Report(List.of(), 0, 0), extent.size()));
		}

		CivSeats seats = CivSeats.over(extent);

		CivFounder founder = CivFounder.over(worldSeed, firstOrdinal, FOUNDING_YEAR, seats, extent,
				templates, values, tables.requireLexicon(), tables.requireGrammar(), stream);

		CivPlacement.Report report = CivPlacement.place(asked, pool, stream.random(), founder);

		return new FoundingAttempts.Placed<>(
				new Roster(founder.founded(), founder.links(), report, seats.capacity()),
				RejectReason.raisedBy(pool, report));
	}

	/**
	 * Writes an accepted attempt down: the civilizations, their reigns and the one office each of them
	 * has filled into world history, their rulers into the figure ledger, those rulers onto the actor
	 * roster, and what each of them holds and reaches into the territory record.
	 *
	 * <p>Server thread only, and idempotent: every id is derived from the world seed and a civilization
	 * ordinal, and every store replaces by id — the territory record by union, which comes to the same
	 * thing for a claim that is a function of the seat — so a founding that was interrupted and
	 * restarted commits the same records over the top of themselves (which is what
	 * {@code PreGeneration} relies on).
	 *
	 * <p><b>The ruler is minted before the reign is recorded.</b> A reign naming a figure the ledger
	 * has never heard of is a succession that resolves to nobody, and the order is the cheapest way to
	 * make that unreachable rather than merely unlikely.
	 *
	 * <p><b>The settlements go down in one write, links included.</b> A site and the two ties over it
	 * are one transaction with no legal intermediate state (§59.11), so there is no ordering here to
	 * get wrong — {@link SiteData#record} takes both or neither, and the founding's whole link book
	 * goes with them because a link belongs to a pair rather than to a civilization.
	 *
	 * <p><b>The site governments are not written and must not be.</b> A year-1 government is a pure
	 * function of the site and the civilization the site names as its maker, so it is recomputed
	 * rather than stored — see {@link SiteData}, which carries the argument and the one case that will
	 * break it.
	 */
	public static void commit(MinecraftServer server, Roster roster) {
		Objects.requireNonNull(server, "server");
		Objects.requireNonNull(roster, "roster");

		if (roster.founded().isEmpty()) {
			return;
		}

		Chronicle chronicle = WorldHistoryStorage.chronicle(server);
		ActorRosterData actors = ActorRosterStorage.actors(server);
		TerritoryData territory = TerritoryStorage.state(server);
		SiteData sites = SiteStorage.sites(server);

		FigureLedger ledger = FigureLedgerStorage.ledger(server,
				PopulationRegionStorage.forServer(server));

		for (CivFounder.Founding founding : roster.founded()) {
			ledger.mint(founding.minting());
			chronicle.record(founding.civilization());
			chronicle.record(founding.reign());
			chronicle.record(founding.office());
			actors.assign(founding.ruler().id(), ActorCategories.CIV_ACTOR, FOUNDING_YEAR);
			territory.claim(founding.civilization().id(), founding.claim());
		}

		sites.record(roster.sites(), roster.links().all());

		DwarfCraft.LOGGER.info("The world is founded on {} civilizations: {}, standing on {} "
				+ "settlements, holding {} and reaching {} of its {} civilized regions",
				roster.size(), roster.report(), sites.size(),
				territory.territory().claimedRegions(), territory.territory().influencedRegions(),
				roster.seats());
	}
}
