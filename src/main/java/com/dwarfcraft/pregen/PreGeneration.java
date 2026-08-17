package com.dwarfcraft.pregen;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.history.CivFounding;
import com.dwarfcraft.sim.history.FoundingAbort;
import com.dwarfcraft.sim.history.FoundingWatchLog;
import com.dwarfcraft.sim.history.PreHistory;
import com.dwarfcraft.sim.history.PreHistoryLog;
import com.dwarfcraft.sim.history.PreHistoryProgress;
import com.dwarfcraft.sim.history.WorldFounding;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionFounding;
import com.dwarfcraft.sim.region.RegionPipeline;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.server.MinecraftServer;

import java.util.Objects;

/**
 * A founding an operator started, run a slice at a time while the server keeps ticking (§A13).
 *
 * <p><b>Why this is not just {@code WorldFounding.foundOnce} on a command.</b> The startup founding
 * runs before the tick loop is doing anything and behind a loading screen, so it can take as long as
 * it takes. A founding started from a command runs <em>inside</em> a server tick, and a dedicated
 * server's watchdog kills the process when one tick runs past {@code max-tick-time} — sixty seconds
 * by default, against a large world that is honestly estimated at tens of minutes. A command that
 * founded synchronously would therefore crash exactly the worlds it exists for. So this is shaped
 * the way every bulk pre-generator has to be: bounded work per tick, resumed on the next one, with
 * progress on the console.
 *
 * <p><b>Same machine, same years, same order.</b> Nothing here is a second founding implementation.
 * The world tier's years come from {@link PreHistory#runYear} and the regions from
 * {@link RegionFounding.Job} — the same calls the startup path makes, in the same sequence, under
 * the same random streams. A world founded from the console is the world that seed and those dials
 * would have produced on a loading screen.
 *
 * <p><b>The age is written last.</b> Every other founding captures the world's age first, because
 * nothing can interrupt it. This one can be interrupted — {@code /stop} lands between two slices —
 * and a world left carrying an age over half a founding is the "captured but never run" state that
 * must not exist: its calendar would start at five hundred over a history that stopped at two
 * hundred, and nothing afterwards could tell. Writing the age at the end inverts that into a world
 * that is simply not founded yet and founds again from the beginning, which is safe because the
 * founding is a pure function of the seed and the dials — the same regions, the same derived ids
 * (§S3.5), committed over the top of themselves.
 *
 * <p>Held as a non-persistent attachment on the overworld, like the region pipeline: it is a worker
 * pool and a cursor, and a save that carried it would restore a founding that is not running.
 */
public final class PreGeneration {
	/**
	 * How long one tick may spend on the founding.
	 *
	 * <p>Two seconds, which is a strange-looking tick and the right number anyway. Nobody can be in
	 * a world that has not been founded — {@link PreGenGate} refuses logins until it is — so there
	 * is no tick rate to protect and the only reason not to spend the whole tick is the console: an
	 * operator's {@code /stop} waits at most one slice. Two seconds leaves thirty times the margin
	 * against the sixty-second watchdog that makes this class necessary in the first place.
	 */
	public static final long SLICE_NANOS = 2_000_000_000L;

	private final WorldSizing sizing;
	private final int years;
	private final int totalScopeYears;
	private final PreHistoryProgress progress;
	private final StageMachine machine = AnnualCycle.machine();
	private final WorkListScope scope;
	private final RandomScope worldStream;
	private final long startNanos = System.nanoTime();

	/** The next world-tier year to run. Past {@link #years} once the world tier is finished. */
	private int nextYear = WorldAge.FIRST_YEAR + 1;

	private RegionFounding.Job regions;
	private boolean finished;

	private PreGeneration(MinecraftServer server, WorldSizing sizing, int civilizedRegions) {
		this.sizing = sizing;
		this.years = sizing.preHistoryYears();
		this.totalScopeYears = WorldFounding.scopeYears(years, civilizedRegions);
		this.scope = WorldFounding.worldScope(server);
		this.worldStream = RandomScope.root(server.overworld().getSeed(), scope.name());

		// The console is the only channel a founding started from a command has: there is no
		// loading screen open to report into, and the operator who asked is reading a log.
		this.progress = PreHistoryLog.toLog();
		this.progress.begin(totalScopeYears);
	}

	/**
	 * Generates the world's Skeleton from {@code sizing} and opens a founding over it. Server thread
	 * only, and only for a world that has none of either yet.
	 *
	 * <p>The Skeleton is written here rather than at the end with the age, because the founding is
	 * run <em>against</em> it: which regions exist to be founded is the first thing it needs, and it
	 * is a pure function of the seed and the dials, so a restarted pre-generation regenerates the
	 * same one and finds it already there.
	 */
	public static PreGeneration start(MinecraftServer server, WorldSizing sizing) {
		Objects.requireNonNull(server, "server");
		Objects.requireNonNull(sizing, "sizing");

		if (WorldFounding.isFounded(server)) {
			throw new IllegalStateException("this world has already been founded; a founding runs "
					+ "once and its records are dated against it");
		}

		SkeletonStorage.generateOnce(server, sizing);

		// The founding's first stage, before its first year and on the same terms as the startup
		// path (§S3.2.4): place the civilizations, decide whether this world is worth keeping, and
		// commit the accepted placement. An operator has no loading screen to watch and no key to
		// stop it with, so the watch is the console and nothing aborts.
		//
		// The years are the one thing that cannot run inside that call here — a dedicated server's
		// watchdog is why this class exists — so the accepted attempt returns immediately and the
		// slices below are its years. Which is safe for the reason the whole class is safe: a
		// founding this one did not finish is a world that is not founded, and the next start places
		// the same civilizations from the same seed over the top of themselves.
		CivFounding.found(server, sizing.civilizationCount(), FoundingAbort.never(),
				FoundingWatchLog.toLog(), (roster, attemptIndex) -> roster);

		return new PreGeneration(server, sizing,
				SkeletonStorage.get(server).extent().size());
	}

	/** The sizing this founding is running, for anyone reporting on it. */
	public WorldSizing sizing() {
		return sizing;
	}

	public boolean isFinished() {
		return finished;
	}

	/** How far along, in the unit the founding counts: one year run over one scope. */
	public int scopeYearsDone() {
		return Math.min(nextYear - 1, years)
				+ (regions == null ? 0 : years * regions.founded());
	}

	public int totalScopeYears() {
		return totalScopeYears;
	}

	/**
	 * Runs the founding for up to {@link #SLICE_NANOS}, and finishes it if that was the last of it.
	 * Server thread only, once a tick.
	 *
	 * <p>The two tiers are consecutive rather than interleaved, exactly as they are at startup: the
	 * world's own years write world-scale state that every region's pass then runs against.
	 */
	public void advance(MinecraftServer server) {
		if (finished) {
			return;
		}

		long deadline = System.nanoTime() + SLICE_NANOS;

		while (nextYear <= years && System.nanoTime() < deadline) {
			PreHistory.runYear(machine, scope, nextYear, worldStream);
			progress.year(nextYear - WorldAge.FIRST_YEAR, totalScopeYears);
			nextYear++;
		}

		if (nextYear <= years) {
			return;
		}

		if (regions == null) {
			DwarfCraft.LOGGER.info("Play begins in year {}", years);
			regions = RegionFounding.begin(server, years,
					(done, all) -> progress.year(WorldFounding.scopeYears(years, done),
							totalScopeYears));
		}

		// Never blocks: it commits whatever the workers have finished, in extent order, and leaves
		// the rest for the next tick. The pool keeps generating in between.
		regions.advance();

		if (regions.isDone()) {
			finish(server);
		}
	}

	/**
	 * Writes the world's age, closes the founding down and opens the world for play.
	 *
	 * <p>The age last, and the pipeline after it: until this method runs the world is unfounded and
	 * refuses logins, and once it has run every part of a founded world is in place.
	 */
	private void finish(MinecraftServer server) {
		RegionFounding.Report report = regions.report();

		progress.end(totalScopeYears, System.nanoTime() - startNanos);
		close();
		finished = true;

		// Before the age, because the age is what opens the world: a census taken after it would be
		// a snapshot of a world play had already started moving things around in (Artifacts §6.1).
		WorldFounding.censusOnce(server);

		WorldAgeStorage.captureOnce(server, years);
		RegionPipeline.startOnce(server);

		DwarfCraft.LOGGER.info("Founded {} civilized regions: {}", report.regions(), report);
		DwarfCraft.LOGGER.info("This world is founded and open: {}", sizing);
	}

	/**
	 * Stops the founding where it is and releases its workers. The world is left unfounded, which is
	 * the honest state for a founding that did not finish and the one the next start founds from.
	 */
	public void close() {
		if (regions != null) {
			regions.close();
		}

		if (!worldStream.isClosed()) {
			worldStream.close();
		}
	}
}
