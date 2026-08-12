package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.skeleton.Skeleton;

import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * The bounded worker pool region generation runs on (§S4.2, §S4.5).
 *
 * <p>Bounded is the point. Terrain streams on vanilla's own schedule and the player never waits for
 * history, so the heavy layer runs behind it on a small fixed set of threads that cannot grow into
 * the tick budget however fast someone walks. Submitting is non-blocking: the server thread hands
 * over a position and a seed and gets a future.
 *
 * <p>One region is generated once at a time. Submitting a region that is already in flight returns
 * the future already running rather than starting a second pass, so two chunks loading either side
 * of a region border cost one generation, not two.
 *
 * <p>Not a singleton and not static state: a pool belongs to whatever drives generation and dies
 * with it. {@link #close} abandons whatever had not finished — an unloaded region does not
 * accumulate work to catch up on.
 */
public final class RegionGenerationPool implements AutoCloseable {
	/** Hard cap on workers. The tick budget is 50ms for the whole game; history gets a corner. */
	public static final int MAX_WORKERS = 4;

	/**
	 * Runaway backstop, not a capacity plan. At most one entry exists per region and the civilized
	 * world is bounded, so reaching this means a caller is resubmitting in a loop.
	 */
	public static final int MAX_PENDING = 1024;

	private final ThreadPoolExecutor workers;
	private final Supplier<RegionTables> tables;
	private final GenerationTask task;

	/** One future per region in flight. Removed on completion, so a re-entered region regenerates. */
	private final Map<RegionPos, CompletableFuture<GeneratedRegion>> inFlight = new ConcurrentHashMap<>();

	/**
	 * Generates regions of {@code skeleton}'s world, against the datapack tables {@code tables}
	 * resolves. The Skeleton is immutable, so workers share it.
	 *
	 * <p><b>The tables are resolved per submit, on the calling thread.</b> They come off reload
	 * listeners, which a worker may not touch, and a pack reloaded mid-session swaps what they hold
	 * — so a snapshot taken once when the pool was built would hand every later region a table the
	 * world no longer has. Reading them at submit puts the read on the server thread, beside the
	 * seed and the catch-up span, which is where every other level-side value for a pass is read
	 * (§S5.2).
	 */
	public RegionGenerationPool(Skeleton skeleton, Supplier<RegionTables> tables) {
		this(defaultWorkerCount(), tables, (pos, seed, owed, snapshot) ->
				RegionGenerator.generate(pos, seed, skeleton, owed, snapshot));
	}

	/** The same seam over a pass that supplies its own tables, or wants none. */
	RegionGenerationPool(int workerCount, GenerationTask task) {
		this(workerCount, () -> RegionTables.NONE, task);
	}

	/**
	 * Package-private seam: a test needs to control what a worker does to observe how many run at
	 * once. Nothing outside this package can substitute the generation step.
	 */
	RegionGenerationPool(int workerCount, Supplier<RegionTables> tables, GenerationTask task) {
		if (workerCount < 1 || workerCount > MAX_WORKERS) {
			throw new IllegalArgumentException("worker count " + workerCount + " is outside 1.."
					+ MAX_WORKERS);
		}

		this.tables = Objects.requireNonNull(tables, "tables");
		this.task = Objects.requireNonNull(task, "task");
		this.workers = new ThreadPoolExecutor(workerCount, workerCount, 0L, TimeUnit.MILLISECONDS,
				new LinkedBlockingQueue<>(MAX_PENDING), new WorkerFactory());
	}

	/**
	 * Queues {@code pos} for generation and returns the future its result will arrive on, or the
	 * one already running for it.
	 *
	 * <p>The seed and the owed years are both resolved by the caller, on the server thread, because
	 * both read level state: a pin lives in the save (§S5.2) and the baseline lives in the
	 * write-back store (§S6.4). A submit for a region already in flight keeps the seed and span the
	 * first submit came with — a region is generated once, and neither a pin nor a year changing
	 * mid-flight is a case the design has.
	 */
	public CompletableFuture<GeneratedRegion> submit(RegionPos pos, long regionSeed, CatchUpSpan owed) {
		Objects.requireNonNull(pos, "pos");
		Objects.requireNonNull(owed, "owed");

		CompletableFuture<GeneratedRegion> future;

		// Read here rather than inside the worker: this is the thread allowed to touch a loader.
		RegionTables snapshot = tables.get();

		try {
			future = inFlight.computeIfAbsent(pos, queued -> CompletableFuture.supplyAsync(
					() -> task.generate(queued, regionSeed, owed, snapshot), workers));
		} catch (RejectedExecutionException e) {
			throw new IllegalStateException("region generation queue is full at " + MAX_PENDING
					+ " entries; something is submitting regions in a loop", e);
		}

		// A failed pass is delivered on the future and reported by whoever consumes it, on the
		// server thread, where the region's context is. Logging it here would report the same
		// failure from a worker thread with nothing around it, and would be the pool's only reason
		// to know about the rest of the mod.
		future.whenComplete((region, failure) -> inFlight.remove(pos, future));

		return future;
	}

	/** Whether {@code pos} is queued or being generated right now. */
	public boolean isGenerating(RegionPos pos) {
		return inFlight.containsKey(Objects.requireNonNull(pos, "pos"));
	}

	/**
	 * How many regions are queued or in progress. Approximate while passes are finishing — a region
	 * leaves the map on the worker's thread, a moment after its future completes.
	 */
	public int inFlightCount() {
		return inFlight.size();
	}

	public int workerCount() {
		return workers.getCorePoolSize();
	}

	/**
	 * Stops the pool and abandons unfinished work. Regions in flight are cancelled rather than
	 * awaited: nothing may be waiting on history to finish, and an abandoned region is simply
	 * generated again next time it is approached (§S6.3).
	 */
	@Override
	public void close() {
		workers.shutdownNow();

		for (CompletableFuture<GeneratedRegion> future : new ArrayList<>(inFlight.values())) {
			future.cancel(true);
		}

		inFlight.clear();
	}

	/** Leaves at least two cores for the server thread and vanilla's own workers. */
	private static int defaultWorkerCount() {
		return Math.clamp(Runtime.getRuntime().availableProcessors() - 2L, 1, MAX_WORKERS);
	}

	/** What a worker does with one region. Exists so a test can watch the pool rather than a region. */
	@FunctionalInterface
	interface GenerationTask {
		GeneratedRegion generate(RegionPos pos, long regionSeed, CatchUpSpan owed,
				RegionTables tables);
	}

	/** Daemon threads: an abandoned generation pass must never keep the JVM alive at shutdown. */
	private static final class WorkerFactory implements ThreadFactory {
		private final AtomicInteger next = new AtomicInteger(1);

		@Override
		public Thread newThread(Runnable work) {
			Thread thread = new Thread(work, "dwarfcraft-region-gen-" + next.getAndIncrement());
			thread.setDaemon(true);
			return thread;
		}
	}
}
