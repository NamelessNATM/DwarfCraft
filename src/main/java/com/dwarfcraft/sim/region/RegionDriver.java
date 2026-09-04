package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterStorage;
import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.RelationLedgerStorage;
import com.dwarfcraft.sim.birth.ConceptionQueueStorage;
import com.dwarfcraft.sim.birth.PregnancyQueueStorage;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.marriage.MarriageQueueStorage;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.CopyLedgerStorage;
import com.dwarfcraft.sim.population.PopulationRegionStorage;
import com.dwarfcraft.sim.seed.RegionSeedStorage;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.time.WorldAgeStorage;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * §S4.5 as a loop: approached regions go out to the worker pool, finished ones come back and are
 * installed on the server thread, and neither half ever waits for the other.
 *
 * <p><b>Nothing here blocks.</b> The only thing this class does with a future is ask whether it is
 * done. There is no {@code join}, no {@code get}, no timeout and no latch, so however long a
 * generation pass takes, the tick it was submitted on and every tick after it cost the same: a walk
 * over a handful of futures. That is what "the player never blocks on the heavy layer" has to mean
 * mechanically — not that it is usually fast, but that there is no code path on which the server
 * thread waits for it.
 *
 * <p><b>Both directions are bounded.</b> At most {@link #SUBMIT_BUDGET} regions are handed out per
 * tick and at most {@link #COMMIT_BUDGET} installed, with at most {@link #MAX_IN_FLIGHT} passes
 * outstanding at once. A player flying across a world therefore cannot make either half of this
 * grow: requests they outrun are dropped by the tracker rather than queued forever
 * ({@link RegionApproachTracker#MAX_PENDING}), and history simply populates behind them.
 *
 * <p><b>Collect and commit come before submit</b>, so a tick spends its commit budget on the oldest
 * finished work rather than on whatever a player just walked toward, and so a region requested this
 * tick is never expected back on it.
 *
 * <p>Server thread only, and it says so: the committer already refuses to install from anywhere
 * else (§S4.5), and this checks its own thread for the same reason — the ledgers and the region
 * cache are not thread-safe, and the whole design is that they never need to be.
 */
public final class RegionDriver implements AutoCloseable {
	/** Regions handed to workers per tick. Terrain leads; history follows a beat behind (§S4.2). */
	public static final int SUBMIT_BUDGET = 2;

	/** Regions installed per tick. The serial half of §S4.5, kept to a slice of the 50ms budget. */
	public static final int COMMIT_BUDGET = RegionCommitter.DEFAULT_BUDGET;

	/**
	 * Passes outstanding at once. Twice the worker count, so every worker has something queued
	 * behind it without the queue becoming a place work goes to be forgotten.
	 */
	public static final int MAX_IN_FLIGHT = RegionGenerationPool.MAX_WORKERS * 2;

	private final RegionGenerationPool pool;
	private final RegionCache cache;
	private final RegionCommitter committer;
	private final Thread owner;

	/** Submitted and not yet collected. Insertion-ordered so collection is deterministic. */
	private final Map<RegionPos, CompletableFuture<GeneratedRegion>> inFlight = new LinkedHashMap<>();

	/** Finished and waiting for a commit slot. Oldest first. */
	private final ArrayDeque<GeneratedRegion> ready = new ArrayDeque<>();

	/** The same regions by position, so a re-approach in the gap before commit is not regenerated. */
	private final Set<RegionPos> readyPositions = new HashSet<>();

	private long submitted;
	private long installed;
	private long failed;

	/**
	 * The driver for {@code server}: a pool sized to the machine, the resident set, and a commit
	 * stage bound to this thread. Built on the server thread, at server start.
	 */
	public static RegionDriver forServer(MinecraftServer server) {
		Objects.requireNonNull(server, "server");
		ServerLevel overworld = server.overworld();

		FigureLedger ledger = FigureLedgerStorage.ledger(server,
				PopulationRegionStorage.forServer(server));

		return new RegionDriver(
				new RegionGenerationPool(SkeletonStorage.get(server), RegionTables::current),
				new RegionCache(RegionStateStorage.get(overworld)),
				new RegionCommitter(ledger, WorldHistoryStorage.chronicle(server),
						ContentLedgerStorage.ledger(server),
						CopyLedgerStorage.ledger(server), ArtifactLedgerStorage.ledger(server),
						RelationLedgerStorage.ledger(server), MarriageQueueStorage.queue(server),
						ConceptionQueueStorage.queue(server), PregnancyQueueStorage.queue(server),
						ActorRosterStorage.actors(server), PopulationPoolStorage.get(server),
						// Read per commit, not captured: the driver is built at server start and the
						// registry loads with the packs, so a snapshot could be taken before there is
						// one, and would be stale after every /reload.
						NotabilityFilter.declaredBy(DwarfCraft.counterLoader()::counters),
						// Nobody, on purpose (V5.1b). A region re-entered after eviction owes years
						// and not a founding, so the ground is not re-read and nobody recruited in
						// year 305 is founded into anything — the seed is the founding's write and
						// this path is where a second writer would otherwise appear.
						RegionOwners.nobody()));
	}

	/**
	 * Package-private seam: a test substitutes a pool whose workers it controls, which is the only
	 * way to observe that a tick returns while a pass is still running.
	 */
	RegionDriver(RegionGenerationPool pool, RegionCache cache, RegionCommitter committer) {
		this.pool = Objects.requireNonNull(pool, "pool");
		this.cache = Objects.requireNonNull(cache, "cache");
		this.committer = Objects.requireNonNull(committer, "committer");
		this.owner = Thread.currentThread();
	}

	/** One tick of the pipeline for {@code level}. Never blocks; returns what it did. */
	public Report tick(ServerLevel level, RegionApproachTracker tracker) {
		Objects.requireNonNull(level, "level");

		// Both level reads happen here, on the server thread, and are handed onward as plain values
		// — a worker must never reach a level, and neither must the part of this that a test drives.
		// The year is the world's, pre-history included (§A9): a region that has never been
		// simulated owes five hundred years in a five-hundred-year world, not none, and one that
		// has owes only the years since its own baseline.
		return tick(WorldAgeStorage.currentYear(level),
				pos -> RegionSeedStorage.seedFor(level, pos.x(), pos.z()),
				tracker);
	}

	Report tick(int presentYear, SeedSource seeds, RegionApproachTracker tracker) {
		requireOwner();
		Objects.requireNonNull(seeds, "seeds");
		Objects.requireNonNull(tracker, "tracker");

		int collected = collect();
		int committed = commit();
		int handedOut = submit(presentYear, seeds, tracker);

		return new Report(handedOut, collected, committed, inFlight.size(), ready.size());
	}

	/**
	 * Moves finished passes off the futures and into the ready queue. Asks {@code isDone} and never
	 * waits: a pass that is still running is simply not collected this tick.
	 */
	private int collect() {
		int collected = 0;

		for (Iterator<Map.Entry<RegionPos, CompletableFuture<GeneratedRegion>>> entries =
				inFlight.entrySet().iterator(); entries.hasNext(); ) {
			Map.Entry<RegionPos, CompletableFuture<GeneratedRegion>> entry = entries.next();
			CompletableFuture<GeneratedRegion> future = entry.getValue();

			if (!future.isDone()) {
				continue;
			}

			entries.remove();

			if (future.isCancelled()) {
				// Shutdown, or a pool that was closed under us. An abandoned region is generated
				// again the next time somebody approaches it (§S6.3); nothing is owed here.
				continue;
			}

			if (future.isCompletedExceptionally()) {
				// Reported here rather than in the pool: this is the thread with the region's
				// context on it, and a worker logging into the void is how a broken pass becomes a
				// world that quietly has no history in one corner.
				failed++;
				DwarfCraft.LOGGER.error("Region generation failed for {}", entry.getKey(),
						future.exceptionNow());
				continue;
			}

			GeneratedRegion region = future.resultNow();
			ready.add(region);
			readyPositions.add(region.pos());
			collected++;
		}

		return collected;
	}

	/**
	 * Installs up to {@link #COMMIT_BUDGET} finished regions: ledgers first, then residency.
	 *
	 * <p>In that order because the commit stage is what can refuse a region (§S4.5) — a region that
	 * throws must not already be sitting in the resident set, where a later read would find content
	 * whose figures were never minted.
	 */
	private int commit() {
		int committed = 0;

		while (committed < COMMIT_BUDGET && !ready.isEmpty()) {
			GeneratedRegion region = ready.poll();
			readyPositions.remove(region.pos());
			committer.commit(region);
			cache.install(region);
			installed++;
			committed++;
		}

		return committed;
	}

	/** Hands out up to {@link #SUBMIT_BUDGET} approached regions, respecting the in-flight bound. */
	private int submit(int presentYear, SeedSource seeds, RegionApproachTracker tracker) {
		int room = Math.min(SUBMIT_BUDGET, MAX_IN_FLIGHT - inFlight.size());

		if (room < 1) {
			// The pool is as far ahead as it is allowed to be. Requests stay queued on the tracker
			// and are taken on a later tick; nothing is lost and nothing waits.
			return 0;
		}

		int handedOut = 0;

		for (RegionPos pos : tracker.take(room)) {
			// Already here, already being built, or built and waiting for a commit slot. A resident
			// region that owes years is not
			// re-simulated from here: catching a loaded region up as the world ages is the annual
			// pass's job, not the entry path's.
			if (cache.isResident(pos) || inFlight.containsKey(pos) || readyPositions.contains(pos)) {
				continue;
			}

			CatchUpSpan owed = cache.catchUpSpan(pos, presentYear);
			inFlight.put(pos, pool.submit(pos, seeds.seedFor(pos), owed));
			submitted++;
			handedOut++;
		}

		return handedOut;
	}

	/** Writes back every dirty resident region without dropping any: the world save path (§S6.4). */
	public int flush() {
		requireOwner();
		return cache.flush();
	}

	/** Regions resident right now. */
	public int residentCount() {
		requireOwner();
		return cache.residentCount();
	}

	public int inFlightCount() {
		requireOwner();
		return inFlight.size();
	}

	public int readyCount() {
		requireOwner();
		return ready.size();
	}

	/** Lifetime totals. Debug and tests; never a control path. */
	public Counts counts() {
		return new Counts(submitted, installed, failed);
	}

	/**
	 * Stops the pool and writes back the resident set. Unfinished passes are abandoned rather than
	 * awaited — shutdown must not wait on the heavy layer either, and an abandoned region is
	 * regenerated on the next approach.
	 */
	@Override
	public void close() {
		requireOwner();
		pool.close();
		inFlight.clear();
		ready.clear();
		readyPositions.clear();
		cache.close();
	}

	private void requireOwner() {
		Thread current = Thread.currentThread();

		if (current != owner) {
			throw new IllegalStateException("the region driver belongs to " + owner.getName()
					+ " but was run on " + current.getName() + "; generation is parallel, "
					+ "installation is not (§S4.5)");
		}
	}

	/** Where a region's seed comes from. A level read, resolved on the server thread (§S5.2). */
	@FunctionalInterface
	interface SeedSource {
		long seedFor(RegionPos pos);
	}

	/** What one tick did. */
	public record Report(int submitted, int collected, int committed, int inFlight, int ready) {
		public boolean isIdle() {
			return submitted == 0 && collected == 0 && committed == 0;
		}
	}

	/** Lifetime totals: passes handed out, regions installed, passes that threw. */
	public record Counts(long submitted, long installed, long failed) {
	}

	/**
	 * The region at {@code pos} if it happens to be resident, and an absence if it is not — never a
	 * load and never a request (§S4.2). Debug and tests; a control path that wanted this region
	 * would have to ask for it through the tracker like everything else does.
	 */
	public Optional<LoadedRegion> resident(RegionPos pos) {
		requireOwner();
		return cache.resident(pos);
	}

	/** Every resident region, least recently used first. Debug and tests. */
	public List<RegionPos> residentOrder() {
		requireOwner();
		return new ArrayList<>(cache.residentOrder());
	}
}
