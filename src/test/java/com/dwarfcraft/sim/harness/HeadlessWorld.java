package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.seed.RegionSeeds;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * A world with no Minecraft in it: a seed, a clock, a square region grid, and the tiered scheduler
 * that drives systems across them.
 *
 * <p>This is where simulation tests live. Nothing here loads a level, a registry or a datafixer, so
 * a test can construct a world and advance it a century in milliseconds — which is the only way to
 * assert on systems whose behaviour is measured in years.
 *
 * <p>Three properties the harness enforces, because they are the ones that break silently in the
 * real server:
 *
 * <ul>
 * <li><b>Frozen when unloaded.</b> Firings that land on an unloaded region are dropped. Loading a
 * region does not replay them, so a system cannot pass its tests by back-simulating.
 * <li><b>Staggered ticking.</b> A system's firings are offset per region by the region id's hash,
 * so no tick does all of a system's work. Tests that assume "everything ticks together" fail here
 * rather than in profiling.
 * <li><b>Determinism.</b> Firings are ordered by (tick, system registration order, region grid
 * order) — never by hash iteration — so the same world advanced the same way produces the same
 * sequence of calls every run.
 * </ul>
 *
 * <p>Grid bounds are hard: asking for a region outside the grid throws rather than growing it, so a
 * test that walks off its world says so.
 */
public final class HeadlessWorld {
	/** Regions on each side of the origin. A radius of 2 is a 5x5 grid of 25 regions. */
	public static final int DEFAULT_RADIUS = 2;

	private final long seed;
	private final int radius;
	private final SimClock clock = new SimClock();

	/** Row-major from the grid's lower corner; index order is the scheduler's tie-breaker. */
	private final List<HeadlessRegion> regions = new ArrayList<>();

	private final List<RegionSystem> systems = new ArrayList<>();
	private final PriorityQueue<Firing> schedule = new PriorityQueue<>(
			Comparator.comparingLong(Firing::tick)
					.thenComparingInt(Firing::system)
					.thenComparingInt(Firing::region));

	private HeadlessWorld(long seed, int radius) {
		this.seed = seed;
		this.radius = radius;

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new HeadlessRegion(seed, x, z, RegionSeeds.derive(seed, x, z)));
			}
		}
	}

	public static HeadlessWorld create(long seed) {
		return create(seed, DEFAULT_RADIUS);
	}

	public static HeadlessWorld create(long seed, int radius) {
		if (radius < 0) {
			throw new IllegalArgumentException("grid radius must be non-negative, got " + radius);
		}

		return new HeadlessWorld(seed, radius);
	}

	public long seed() {
		return seed;
	}

	public SimClock clock() {
		return clock;
	}

	/** Every region in the grid, in a fixed order. */
	public List<HeadlessRegion> regions() {
		return List.copyOf(regions);
	}

	/** Regions currently loaded, in grid order. */
	public List<HeadlessRegion> loadedRegions() {
		return regions.stream().filter(HeadlessRegion::isLoaded).toList();
	}

	public HeadlessRegion region(int x, int z) {
		if (Math.abs(x) > radius || Math.abs(z) > radius) {
			throw new IllegalArgumentException("region " + x + "," + z + " is outside the "
					+ (2 * radius + 1) + "x" + (2 * radius + 1) + " grid");
		}

		return regions.get((x + radius) * (2 * radius + 1) + (z + radius));
	}

	/**
	 * Unloads a region: it stops receiving firings immediately, and accrues nothing while away.
	 * Returns whether the region had been loaded.
	 */
	public boolean unload(int x, int z) {
		HeadlessRegion region = region(x, z);
		boolean was = region.isLoaded();
		region.setLoaded(false);
		return was;
	}

	/**
	 * Loads a region. Deliberately does no catch-up — the next firing is whichever one the schedule
	 * was already going to produce.
	 */
	public boolean load(int x, int z) {
		HeadlessRegion region = region(x, z);
		boolean was = region.isLoaded();
		region.setLoaded(true);
		return !was;
	}

	/**
	 * Registers a system and schedules its first firing for every region. Systems fire in
	 * registration order when they land on the same tick.
	 */
	public HeadlessWorld addSystem(RegionSystem system) {
		if (system.tickInterval() < 1) {
			throw new IllegalArgumentException("system " + system.name() + " has tick interval "
					+ system.tickInterval() + "; a system that never ticks is a bug, not a tier");
		}

		int index = systems.size();
		systems.add(system);

		for (int region = 0; region < regions.size(); region++) {
			schedule.add(nextFiring(index, region, clock.tick()));
		}

		return this;
	}

	public void advanceTicks(long ticks) {
		run(clock.tick() + SimClock.requireNonNegative(ticks, "ticks"));
	}

	public void advanceDays(long days) {
		advanceTicks(SimClock.requireNonNegative(days, "days") * SimClock.TICKS_PER_DAY);
	}

	public void advanceYears(long years) {
		advanceTicks(SimClock.requireNonNegative(years, "years") * SimClock.TICKS_PER_YEAR);
	}

	private void run(long target) {
		while (!schedule.isEmpty() && schedule.peek().tick() <= target) {
			Firing firing = schedule.poll();
			HeadlessRegion region = regions.get(firing.region());
			RegionSystem system = systems.get(firing.system());

			clock.set(firing.tick());

			// Unloaded is frozen: the firing is dropped outright, never deferred to load time.
			if (region.isLoaded()) {
				system.tick(region, firing.tick());
			}

			schedule.add(nextFiring(firing.system(), firing.region(), firing.tick()));
		}

		clock.set(target);
	}

	/**
	 * The system's next firing for a region strictly after {@code after}. The per-region offset is
	 * the id hash, which is what spreads a system's work across its interval instead of spiking one
	 * tick with every region at once.
	 */
	private Firing nextFiring(int system, int region, long after) {
		long interval = systems.get(system).tickInterval();
		long offset = Math.floorMod(regions.get(region).id().uuid().hashCode(), interval);
		return new Firing(after + interval - Math.floorMod(after - offset, interval), system, region);
	}

	private record Firing(long tick, int system, int region) {
	}
}
