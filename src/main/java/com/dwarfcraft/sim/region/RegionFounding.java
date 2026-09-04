package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterStorage;
import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.RelationLedgerStorage;
import com.dwarfcraft.sim.birth.ConceptionQueueStorage;
import com.dwarfcraft.sim.birth.PregnancyQueueStorage;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.marriage.MarriageQueueStorage;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.population.PopulationRegionStorage;
import com.dwarfcraft.sim.seed.RegionSeedStorage;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.territory.TerritoryStorage;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.CopyLedgerStorage;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/**
 * Runs every civilized region's pre-history, once, at world creation (§S7.1).
 *
 * <p><b>Every civilized region, at full resolution.</b> Not the ones near spawn, not the ones a
 * player is about to walk into — the whole extent, the same span, through the same
 * {@link RegionGenerator} and the same {@link AnnualPass} that will run its next year during play.
 * A village found in year three of play has records as deep as the one visible from world spawn,
 * because both were founded here (§S7.2). The earlier rule that presence generates historical
 * density is withdrawn; what replaces it is that the civilized area is bounded, so founding all of
 * it is a cost the player chose at world creation rather than one that grows with where they walk.
 *
 * <p><b>Blocking is correct here, and only here.</b> {@link RegionDriver} exists so that no tick
 * ever waits on a generation pass; this runs before any player is in the world, on the loading
 * screen, so it waits on purpose. What it does not do is hold the whole world in memory at once: at
 * most {@link #WINDOW} regions are in flight, and each is committed and dropped before another is
 * submitted. A founded region is not resident afterwards — its people are in the ledgers and its
 * baseline is in the write-back store, which is the whole of what survives a drop (§S6.2, §S6.3).
 *
 * <p><b>Commit keeps everyone.</b> The notability filter is retained and not applied at founding
 * (§S7.4), so what the pass simulated is what the world has.
 *
 * <p><b>And it is where a region's people are founded into a polity (V5.1b).</b> A region founds
 * settlements and nobody into anything ({@link RegionSites}), so until the commit reads the
 * territory record every person three centuries produced belonged to nothing and was refused by the
 * member gate for every seat of every entity. The read happens here, once, because this is the only
 * path that founds: the play path commits against {@link RegionOwners#nobody()}, and there is
 * therefore exactly one writer of a resident's affiliation in the tree.
 *
 * <p>What is left lazy afterwards is exactly one thing: the years a region owes when it is
 * re-entered after eviction (§S7.3). Those are years of play, not centuries of pre-history, and
 * they run through this same machine with a different span.
 */
public final class RegionFounding {
	/**
	 * Regions in flight at once. Twice the worker count, matching {@link RegionDriver#MAX_IN_FLIGHT}
	 * — enough that no worker idles between submissions, small enough that peak memory is a handful
	 * of finished regions rather than a whole world of them.
	 */
	public static final int WINDOW = RegionGenerationPool.MAX_WORKERS * 2;

	private static final RegionCommitter.CommitReport NOTHING_COMMITTED =
			new RegionCommitter.CommitReport(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(),
					0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

	private RegionFounding() {
	}

	/**
	 * How far a founding has got. Reported per region rather than per year: region passes run on
	 * workers in parallel, so a per-year callback would be several threads writing to one counter,
	 * and a founding has enough regions for the region to be a fine enough grain to watch.
	 */
	public interface Progress {
		void founded(int regionsDone, int regionsTotal);

		static Progress none() {
			return (done, total) -> {
			};
		}
	}

	/** What a founding ran and what it installed. */
	public record Report(int regions, int throughYear, RegionCommitter.CommitReport commits,
			long elapsedNanos) {
		public Report {
			Objects.requireNonNull(commits, "commits");
		}

		/** Whether this founding ran anything. False for a world with no pre-history (§A9). */
		public boolean isEmpty() {
			return regions == 0;
		}

		/**
		 * <p>The named objects are reported by trigger rather than as a total (Artifacts §9.1). This
		 * is the one line an operator sees of a founding's whole artifact layer, and a world holding
		 * three hundred named things says nothing about why any of them is one.
		 */
		@Override
		public String toString() {
			return "RegionFounding[" + regions + " regions through year " + throughYear + ", "
					+ commits.figuresMinted() + " figures, " + commits.sitesEstablished() + " sites, "
					+ commits.proxiesRecorded() + " named objects " + commits.proxiesByOccasion()
					+ ", founded into a civilization: " + commits.residentsSeeded() + " residents and "
					+ commits.childrenSeeded() + " children]";
		}
	}

	/**
	 * Founds every civilized region of {@code server}'s world through {@code throughYear}, waiting
	 * for all of it. Server thread only, once, at world creation.
	 *
	 * <p>A world with no pre-history founds nothing and says so: every region's baseline is already
	 * {@link RegionState#FIRST_YEAR}, so there is no span to run and no record to write.
	 *
	 * <p>This is the loading-screen path, where waiting is what the screen is for. The path that
	 * cannot wait — a founding driven from a command, inside a tick the watchdog is timing — drives
	 * the same {@link Job} a slice at a time instead.
	 */
	public static Report foundAll(MinecraftServer server, int throughYear, Progress progress) {
		try (Job job = begin(server, throughYear, progress)) {
			while (!job.isDone()) {
				job.awaitNext();
			}

			return job.report();
		}
	}

	/**
	 * A founding of {@code server}'s whole extent, not started and not waited on.
	 *
	 * <p>The job owns the worker pool it was opened with, so closing it stops the founding wherever
	 * it had got to. Server thread only, like every method on the job it returns.
	 */
	public static Job begin(MinecraftServer server, int throughYear, Progress progress) {
		Objects.requireNonNull(server, "server");
		Objects.requireNonNull(progress, "progress");

		ServerLevel overworld = server.overworld();
		Skeleton skeleton = SkeletonStorage.get(server);

		FigureLedger ledger = FigureLedgerStorage.ledger(server,
				PopulationRegionStorage.forServer(server));

		// The founding committer, not the pipeline's: §S7.4 keeps everyone here and filters during
		// play, and the two must not share one, or the setting would depend on which ran first.
		RegionCommitter committer = new RegionCommitter(ledger,
				WorldHistoryStorage.chronicle(server), ContentLedgerStorage.ledger(server),
				CopyLedgerStorage.ledger(server), ArtifactLedgerStorage.ledger(server),
				RelationLedgerStorage.ledger(server), MarriageQueueStorage.queue(server),
				ConceptionQueueStorage.queue(server), PregnancyQueueStorage.queue(server),
				ActorRosterStorage.actors(server), PopulationPoolStorage.get(server),
				NotabilityFilter.everyone(),
				// The one call, and the whole of V5.1b's writer. The territory is read here rather
				// than in a worker for the reason the seed and the owed years are: it is level state,
				// and this is the thread allowed to touch it. Read once for the founding because the
				// stamp is written at world creation and never rewritten — the day it can grow, this
				// becomes a read per region and the committer does not change.
				RegionOwners.holding(TerritoryStorage.state(server).territory()));

		RegionGenerationPool pool = new RegionGenerationPool(skeleton, RegionTables::current);

		return new Job(skeleton.extent().ordered(),
			pos -> RegionSeedStorage.seedFor(overworld, pos.x(), pos.z()),
			throughYear, pool, pool, committer, RegionStateStorage.get(overworld), progress);
	}

	/**
	 * Package-private seam: the same founding over supplied parts, so a test can drive it without a
	 * server. The public entry point above is only the resolution of these six things from one.
	 */
	static Report foundAll(List<RegionPos> regions, RegionDriver.SeedSource seeds, int throughYear,
			RegionGenerationPool pool, RegionCommitter committer, RegionStateData states,
			Progress progress) {
		Job job = begin(regions, seeds, throughYear, pool, committer, states, progress);

		while (!job.isDone()) {
			job.awaitNext();
		}

		return job.report();
	}

	/**
	 * The same seam, left unstarted, so a test can drive a founding the way a tick does — a slice at
	 * a time — and check it lands on the same world as the blocking path.
	 */
	static Job begin(List<RegionPos> regions, RegionDriver.SeedSource seeds, int throughYear,
			RegionGenerationPool pool, RegionCommitter committer, RegionStateData states,
			Progress progress) {
		// Null owned pool: the caller opened this one and closes it, which is what keeps the seam
		// a seam rather than a second lifecycle.
		return new Job(regions, seeds, throughYear, pool, null, committer, states, progress);
	}

	/**
	 * A founding in progress: what is left to submit, what is in flight, and what has been committed
	 * so far.
	 *
	 * <p><b>Resumable because the founding of a large world does not fit in a tick.</b> The startup
	 * path can block — nothing is ticking yet and the loading screen is the wait. A founding started
	 * from a command cannot: it runs inside a server tick, and a dedicated server's watchdog kills
	 * the process when one tick takes longer than {@code max-tick-time}. So the work is exposed as
	 * something a caller can advance by as much as it can afford and come back to, which is how
	 * every bulk pre-generator has to be shaped.
	 *
	 * <p><b>Regions are founded in the extent's own order and committed in that order too.</b> Order
	 * decides nothing — every id is derived rather than allocated (§S3.5) — but a founding whose
	 * commit order depended on which worker finished first would write two byte-different saves for
	 * one world, and that difference is the kind nobody can explain later. That is why
	 * {@link #advance} commits the oldest region or nothing: a younger region that finished early
	 * waits its turn rather than jumping it.
	 *
	 * <p>Not thread-safe, and not meant to be: every method is the server thread's, because commits
	 * write to the ledgers and the write-back store.
	 */
	public static final class Job implements AutoCloseable {
		private final RegionDriver.SeedSource seeds;
		private final int throughYear;
		private final int total;
		private final RegionGenerationPool pool;
		private final RegionGenerationPool ownedPool;
		private final RegionCommitter committer;
		private final RegionStateData states;
		private final Progress progress;
		private final CatchUpSpan span;
		private final Deque<RegionPos> queued;
		private final Map<RegionPos, CompletableFuture<GeneratedRegion>> inFlight =
				new LinkedHashMap<>();
		private final long start = System.nanoTime();

		private RegionCommitter.CommitReport commits = NOTHING_COMMITTED;
		private int founded;
		private long elapsedNanos = -1L;

		private Job(List<RegionPos> regions, RegionDriver.SeedSource seeds, int throughYear,
				RegionGenerationPool pool, RegionGenerationPool ownedPool,
				RegionCommitter committer, RegionStateData states, Progress progress) {
			Objects.requireNonNull(regions, "regions");
			this.seeds = Objects.requireNonNull(seeds, "seeds");
			this.throughYear = throughYear;
			this.total = regions.size();
			this.pool = Objects.requireNonNull(pool, "pool");
			this.ownedPool = ownedPool;
			this.committer = Objects.requireNonNull(committer, "committer");
			this.states = Objects.requireNonNull(states, "states");
			this.progress = Objects.requireNonNull(progress, "progress");
			this.span = throughYear > RegionState.FIRST_YEAR
					? new CatchUpSpan(RegionState.FIRST_YEAR, throughYear)
					: null;

			// §A9: a year-zero world's regions owe nothing, and their baselines already say so, so
			// there is nothing to queue and the job is born finished.
			this.queued = new ArrayDeque<>(span == null ? List.of() : regions);
		}

		/** How many regions this founding has to get through. Zero for a year-zero world. */
		public int total() {
			return span == null ? 0 : total;
		}

		/** How many it has committed so far. */
		public int founded() {
			return founded;
		}

		public boolean isDone() {
			return queued.isEmpty() && inFlight.isEmpty();
		}

		/**
		 * Submits what the window has room for and commits every region that is ready in order,
		 * without ever waiting. Returns having done as much as could be done without blocking, which
		 * on a busy pool is frequently nothing at all.
		 *
		 * <p>Called once a tick, that is exactly right: the workers keep running between calls, and
		 * a poll that finds the oldest region unfinished has cost one {@code isDone} rather than a
		 * tick spent parked on it.
		 */
		public void advance() {
			topUp();

			while (!inFlight.isEmpty()) {
				Map.Entry<RegionPos, CompletableFuture<GeneratedRegion>> oldest = oldest();

				if (!oldest.getValue().isDone()) {
					return;
				}

				commit(oldest);
				topUp();
			}
		}

		/**
		 * Waits for the oldest region in flight and commits it. The blocking step, for the founding
		 * that happens on a loading screen with nothing else to do.
		 */
		public void awaitNext() {
			topUp();

			if (inFlight.isEmpty()) {
				return;
			}

			// join, not isDone: this is the one path allowed to wait, and a pass that threw must
			// stop the founding rather than leave one quarter of the world without history.
			commit(oldest());
		}

		/** What this founding has done. Only final once {@link #isDone} is true. */
		public Report report() {
			return new Report(founded, throughYear, commits,
					elapsedNanos < 0 ? System.nanoTime() - start : elapsedNanos);
		}

		/** Stops the founding and releases its workers. Safe to call on a finished job. */
		@Override
		public void close() {
			if (elapsedNanos < 0) {
				elapsedNanos = System.nanoTime() - start;
			}

			if (ownedPool != null) {
				ownedPool.close();
			}
		}

		private void topUp() {
			while (inFlight.size() < WINDOW && !queued.isEmpty()) {
				RegionPos pos = queued.removeFirst();
				inFlight.put(pos, pool.submit(pos, seeds.seedFor(pos), span));
			}
		}

		private Map.Entry<RegionPos, CompletableFuture<GeneratedRegion>> oldest() {
			return inFlight.entrySet().iterator().next();
		}

		private void commit(Map.Entry<RegionPos, CompletableFuture<GeneratedRegion>> oldest) {
			inFlight.remove(oldest.getKey());

			GeneratedRegion region = oldest.getValue().join();

			commits = add(commits, committer.commit(region));
			record(states, region);
			progress.founded(++founded, total);

			if (isDone()) {
				elapsedNanos = System.nanoTime() - start;
			}
		}
	}

	/**
	 * Writes the founded region's baseline straight to the write-back store, without residency.
	 *
	 * <p>Founding is not entry. A region installed in the cache here would occupy one of the few
	 * resident slots for a world nobody is standing in yet, and the last {@code capacity} regions of
	 * the extent would evict the rest anyway. The baseline is the only thing a dropped region needs
	 * to have kept (§S6.4): without it, the first player to walk in would owe the whole pre-history
	 * again and run it twice.
	 */
	private static void record(RegionStateData states, GeneratedRegion region) {
		RegionState state = new RegionState();
		region.simulatedTo().ifPresent(state::markSimulated);
		states.flush(region.pos(), state);
	}

	private static RegionCommitter.CommitReport add(RegionCommitter.CommitReport running,
			RegionCommitter.CommitReport one) {
		return new RegionCommitter.CommitReport(
				running.regions() + one.regions(),
				running.sitesEstablished() + one.sitesEstablished(),
				running.sitesShared() + one.sitesShared(),
				running.figuresMinted() + one.figuresMinted(),
				running.beastsMinted() + one.beastsMinted(),
				running.figuresBorn() + one.figuresBorn(),
				running.residentsSeeded() + one.residentsSeeded(),
				running.childrenSeeded() + one.childrenSeeded(),
				running.figuresAlreadyRecorded() + one.figuresAlreadyRecorded(),
				running.figuresDropped() + one.figuresDropped(),
				running.worksRecorded() + one.worksRecorded(),
				running.worksAlreadyRecorded() + one.worksAlreadyRecorded(),
				running.copiesRecorded() + one.copiesRecorded(),
				running.copiesAlreadyRecorded() + one.copiesAlreadyRecorded(),
				running.proxiesRecorded() + one.proxiesRecorded(),
				mergeCounts(running.proxiesByOccasion(), one.proxiesByOccasion()),
				running.worksDisplaced() + one.worksDisplaced(),
				running.worksAlreadyDisplaced() + one.worksAlreadyDisplaced(),
				running.bondsRecorded() + one.bondsRecorded(),
				running.bondsAlreadyRecorded() + one.bondsAlreadyRecorded(),
				running.matchesScheduled() + one.matchesScheduled(),
				running.matchesAlreadyScheduled() + one.matchesAlreadyScheduled(),
				running.conceptionsBooked() + one.conceptionsBooked(),
				running.conceptionsAlreadyBooked() + one.conceptionsAlreadyBooked(),
				running.conceived() + one.conceived(),
				running.alreadyConceived() + one.alreadyConceived(),
				running.standingsRecorded() + one.standingsRecorded(),
				running.standingsAlreadyHeld() + one.standingsAlreadyHeld());
	}

	/**
	 * Two regions' per-trigger counts, added key by key.
	 *
	 * <p>A union rather than a fixed set of columns: a region that composed nothing names no
	 * composition trigger, and a founding is the sum of what its regions actually did. That is also
	 * what lets Artifacts §9.1 gain a trigger without this method learning about it.
	 */
	private static Map<Identifier, Integer> mergeCounts(Map<Identifier, Integer> running,
			Map<Identifier, Integer> one) {
		Map<Identifier, Integer> merged = new TreeMap<>(running);
		one.forEach((occasion, count) -> merged.merge(occasion, count, Integer::sum));
		return merged;
	}
}
