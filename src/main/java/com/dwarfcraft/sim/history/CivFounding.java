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
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.territory.TerritoryData;
import com.dwarfcraft.sim.territory.TerritoryStorage;
import com.dwarfcraft.sim.time.WorldAge;

import net.minecraft.server.MinecraftServer;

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
 * <h2>A world cannot ask for more civilizations than it has seats, and no attempt can fix that</h2>
 *
 * <p><b>Found by wiring the loop, which is what the loop was owed.</b> {@link CivSeats} makes
 * {@link RejectReason#NO_PLACEMENT_LOCATIONS} raisable, which is what the re-roll needed — but that
 * reason is marked re-rollable because <em>terrain is the seed's</em>, and a world whose civilized
 * extent is simply smaller than the dial raises it identically on every derived attempt. The seats are
 * re-shuffled per attempt; there are never more of them. Left alone, the default policy would reject
 * such a world forever, behind a loading screen with no end, which is exactly the loop
 * {@link FoundingAttempts#found} refuses for the other two reasons.
 *
 * <p>So it is refused here instead, once, before the first attempt — because unlike the two
 * pack-decided reasons this one is not a property of the <em>reason</em> but of this world's dials, and
 * {@link RejectReason#rerollable} has nowhere to say that. The message names the two things that can
 * change, and neither of them is the seed. <b>It cannot be moved to the sizing menu</b>: the extent
 * needs a seed, and the seed box is allowed to be empty until the world is created (§S3.2.1).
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
	 */
	public record Roster(List<CivFounder.Founding> founded, CivPlacement.Report report, int seats) {
		public Roster {
			founded = List.copyOf(founded);
			Objects.requireNonNull(report, "report");
		}

		/** How many civilizations this attempt seated. */
		public int size() {
			return founded.size();
		}

		@Override
		public String toString() {
			return "Roster[" + report + ", " + seats + " seats]";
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

		refuseWorldTooSmall(asked, extent);

		return FoundingAttempts.found(worldSeed, RejectPolicy.DEFAULT, abort, watch,
			(stream, attemptIndex) -> place(worldSeed, already, asked, tables, templates, extent,
					stream),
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
			RegionTables tables, CivTemplates templates, CivilizedExtent extent, RandomScope stream) {
		Objects.requireNonNull(tables, "tables");
		Objects.requireNonNull(templates, "templates");
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(stream, "stream");

		Races races = tables.races();
		PlacementPool pool = PlacementPool.of(races, templates);

		if (asked == 0) {
			// A world the player asked to have no civilizations succeeded at having none (§S3.2.4),
			// and it must not touch the stream: an empty founding that shuffled a seat pool would give
			// a zero-civilization world different region seeds from the same seed and dials.
			return FoundingAttempts.Placed.clean(
					new Roster(List.of(), new CivPlacement.Report(List.of(), 0, 0), extent.size()));
		}

		CivSeats seats = CivSeats.over(extent, stream.random());

		CivFounder founder = CivFounder.over(worldSeed, firstOrdinal, FOUNDING_YEAR, seats, extent,
				tables.requireLexicon(), tables.requireGrammar(), stream);

		CivPlacement.Report report = CivPlacement.place(asked, pool, stream.random(), founder);

		return new FoundingAttempts.Placed<>(
				new Roster(founder.founded(), report, seats.capacity()),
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

		DwarfCraft.LOGGER.info("The world is founded on {} civilizations: {}, holding {} and reaching "
				+ "{} of its {} civilized regions", roster.size(), roster.report(),
				territory.territory().claimedRegions(), territory.territory().influencedRegions(),
				roster.seats());
	}

	/**
	 * Refuses a dial no attempt of this world could satisfy, rather than re-rolling against it until
	 * the player kills the game.
	 *
	 * <p>See the class note for why this is not a menu-level cap and why it is not expressible as
	 * {@link RejectReason#rerollable}.
	 */
	static void refuseWorldTooSmall(int asked, CivilizedExtent extent) {
		if (asked <= extent.size()) {
			return;
		}

		throw new IllegalStateException("this world is asked for " + asked + " civilizations and has "
				+ extent.size() + " civilized regions to seat them in; one civilization is founded per "
				+ "region (§S3.3), so every derived attempt falls short by the same " + (asked
				- extent.size()) + " and re-rolling would place worlds to discard until the session "
				+ "ended. Lower the civilization dial, or raise the world size or density that decides "
				+ "how far civilization reaches (§S3.2.1)");
	}
}
