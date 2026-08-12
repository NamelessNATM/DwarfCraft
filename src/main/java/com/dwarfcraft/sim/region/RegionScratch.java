package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.artifact.WorldgenProxyMint;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One worker's scratch buffer for one region (§S4.5).
 *
 * <p>A worker builds its region in here and hands the result to the commit stage. Nothing in this
 * class touches a registry, a ledger, a level or another region's buffer, so any number of workers
 * can run at once without a lock — the parallel half of §S4.5 is structural, not scheduled.
 *
 * <p><b>Thread-confined.</b> A scratch buffer belongs to the thread that created it and throws if
 * another thread touches it. Two workers sharing one buffer would produce a region whose contents
 * depend on thread interleaving, which is the one bug class that survives every replay and cannot
 * be reproduced from a seed.
 *
 * <p>Ids are allocated from local ordinals and derived from {@code (regionId, ordinal)}, so workers
 * need no shared counter and no coordination: two workers building the same region independently
 * allocate identical ids in identical order. Allocating an id is <em>not</em> minting — nothing is
 * recorded and no population is debited (§S3.4) until the commit stage runs.
 */
public final class RegionScratch {
	private final RegionPos pos;
	private final RegionId id;
	private final boolean civilized;
	private final RegionTables tables;
	private final Thread owner;

	private final List<SiteDraft> sites = new ArrayList<>();

	/**
	 * Who is left in each site's generated headcount, by race, after the people this pass has
	 * already written down (§S3.4).
	 *
	 * <p>The scratch half of the population debit. The real one happens at commit, against the pool
	 * this region is about to establish — but the pass has to know when a site is exhausted while it
	 * is still running, or a region would generate three centuries of people out of a village of
	 * twenty and the commit stage would throw on the twenty-first. Counting here is what makes an
	 * exhausted site an ordinary outcome (§A6) instead of a failed install.
	 */
	private final Map<SiteId, Map<Identifier, Integer>> unclaimed = new LinkedHashMap<>();

	/**
	 * The people this region's years produced.
	 *
	 * <p>A {@link DraftBook} rather than a bare map because it is also what the annual machine steps
	 * through {@link RegionScope} (§A1) — aging, death and deeds all write here. Two stores, one for
	 * the buffer and one for the pass, would mean a person who died in the pass was still alive in
	 * what the commit stage installed.
	 *
	 * <p>Keyed by figure, so a life revised later in the pass replaces itself rather than doubling.
	 */
	private final DraftBook people = new DraftBook();

	/**
	 * Which site's headcount pays for each person (§S3.4). Separate from the draft because it is the
	 * buffer's bookkeeping and not part of who they are — a draft revised by the pass must not be
	 * able to lose it.
	 */
	private final Map<FigureId, SiteId> origins = new LinkedHashMap<>();

	private long nextFigureOrdinal;
	private long nextSiteOrdinal;
	private long nextWorkOrdinal;
	private long nextEventOrdinal;
	private long nextArtifactOrdinal;

	private OptionalInt simulatedTo = OptionalInt.empty();

	/**
	 * This region as the annual machine sees it (§A1), built on first use.
	 *
	 * <p>Lazy because a region outside the civilized extent never runs a year and has nothing to
	 * present, and because the scope accumulates the pass's state — the drafts, the bonds, the
	 * scratch library — so there must be exactly one of them per buffer. A scope built per year
	 * would start every year with an empty library and a region would end three centuries with at
	 * most one year of anything.
	 */
	private RegionScope scope;

	private boolean frozen;

	/** A buffer with no datapack tables behind it: nowhere to found sites from, nobody to name. */
	public RegionScratch(RegionPos pos, RegionId id, boolean civilized) {
		this(pos, id, civilized, RegionTables.NONE);
	}

	public RegionScratch(RegionPos pos, RegionId id, boolean civilized, RegionTables tables) {
		this.pos = Objects.requireNonNull(pos, "pos");
		this.id = Objects.requireNonNull(id, "id");
		this.civilized = civilized;
		this.tables = Objects.requireNonNull(tables, "tables");
		this.owner = Thread.currentThread();
	}

	public RegionPos pos() {
		requireOwner();
		return pos;
	}

	public RegionId id() {
		requireOwner();
		return id;
	}

	/** Whether the Skeleton says this region is inside the civilized world (§S4.1). */
	public boolean isCivilized() {
		requireOwner();
		return civilized;
	}

	/** The next figure id in this region's own ordinal space. Allocating is not minting. */
	public FigureId nextFigureId() {
		requireWritable();
		return FigureId.of(id, nextFigureOrdinal++);
	}

	public SiteId nextSiteId() {
		requireWritable();
		return SiteId.of(id, nextSiteOrdinal++);
	}

	public WorkId nextWorkId() {
		requireWritable();
		return WorkId.of(id, nextWorkOrdinal++);
	}

	public EventId nextEventId() {
		requireWritable();
		return EventId.of(id, nextEventOrdinal++);
	}

	/** The next artifact id in this region's own ordinal space. Allocating is not minting. */
	public ArtifactId nextArtifactId() {
		requireWritable();
		return ArtifactId.of(id, nextArtifactOrdinal++);
	}

	/** The datapack tables this pass may read (§S10.3). Immutable, and resolved before it started. */
	public RegionTables tables() {
		requireOwner();
		return tables;
	}

	/** Records a place this region's history produced. Nothing is established until commit. */
	public void addSite(SiteDraft site) {
		requireWritable();
		Objects.requireNonNull(site, "site");
		sites.add(site);

		Map<Identifier, Integer> pool = unclaimed.computeIfAbsent(site.id(),
				id -> new LinkedHashMap<>());

		for (Headcount headcount : site.population()) {
			pool.merge(headcount.race(), headcount.count(), Integer::sum);
		}
	}

	/** The places this region has so far, for the work-list producers to build the site list from. */
	public List<SiteId> siteIds() {
		requireOwner();
		List<SiteId> ids = new ArrayList<>(sites.size());

		for (SiteDraft site : sites) {
			ids.add(site.id());
		}

		return List.copyOf(ids);
	}

	/**
	 * This region as a scope the annual machine can step (§A1). One per buffer, built on first use.
	 *
	 * <p>Writable state, so it is refused after the buffer is frozen for the same reason every other
	 * write is: a pass that could still run against a region already handed to the commit stage
	 * would be simulating a region that is being installed.
	 */
	public RegionScope scope() {
		requireWritable();

		if (scope == null) {
			scope = new RegionScope(this);
		}

		return scope;
	}

	/**
	 * Records a person this region's history produced, and the site whose headcount will pay for
	 * them. They become a figure only if the commit stage keeps them (§S7.4) — a draft in a scratch
	 * buffer costs nothing and promises nothing.
	 *
	 * <p><b>A person appears once, in their latest state.</b> Adding an id the buffer already holds
	 * revises that record in place: a villager written down in the year they took a profession and
	 * again in the year they died is one person whose entry now says they are dead, not two
	 * contradictory drafts. Without this the commit stage would install whichever copy it reached
	 * first — which, since it mints and then skips ids it has already recorded, is the oldest and
	 * most wrong one.
	 *
	 * <p>Revising keeps the person's original position in the buffer, so the order the region hands
	 * over depends on when each life started and not on when each was last touched.
	 */
	public void addFigure(SiteId origin, FigureDraft draft) {
		requireWritable();
		Objects.requireNonNull(origin, "origin");
		Objects.requireNonNull(draft, "draft");
		people.add(draft);
		origins.putIfAbsent(draft.id(), origin);
	}

	/**
	 * Takes one person out of {@code site}'s generated headcount, lets {@code person} say who they
	 * turn out to be, and writes them down — or answers that this site has nobody left.
	 *
	 * <p><b>One call, because the draw and the record are one operation (§S3.4).</b> The id and the
	 * race are handed to the caller rather than taken from it: allocating an id from this buffer's
	 * ordinals and picking a race the site actually holds are the buffer's business, and a caller
	 * that could choose either could produce somebody the commit stage cannot pay for. What the
	 * caller owns is the person — their name, their birth year, what they do — which is the tier's
	 * business and not this one's.
	 *
	 * <p>The race is drawn in proportion to how many of each are left, so a site's people come out
	 * of it in the mix it was founded with rather than uniformly across whoever is present.
	 *
	 * <p>An absence is an ordinary outcome and not a failure: a site is bounded (§S3.6), a long
	 * history exhausts it, and a region whose sites are all spent recruits nobody. Nothing here
	 * refills a pool — statistical births are a system that does not exist yet, and a pass inventing
	 * people to keep a site alive would be that system, badly.
	 */
	public Optional<FigureDraft> mintFrom(SiteId site, RandomSource random, Person person) {
		requireWritable();
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");
		Objects.requireNonNull(person, "person");

		Map<Identifier, Integer> pool = unclaimed.get(site);

		if (pool == null) {
			throw new IllegalArgumentException("region " + pos + " tried to draw somebody out of "
					+ site.display() + ", which this pass never founded; the headcount they would "
					+ "leave does not exist");
		}

		Optional<Identifier> race = draw(pool, random);

		if (race.isEmpty()) {
			return Optional.empty();
		}

		FigureDraft draft = person.describe(nextFigureId(), race.get());

		if (!draft.race().equals(race.get())) {
			// The race decides which headcount is debited at commit. A draft that came back with a
			// different one would be paid for by people the site does not have.
			throw new IllegalStateException("figure " + draft.id().display() + " was drawn out of "
					+ site.display() + " as " + race.get() + " but describes itself as "
					+ draft.race() + "; the debit and the record would disagree");
		}

		addFigure(site, draft);
		return Optional.of(draft);
	}

	/** Removes one person from {@code pool}, weighted by how many of each race are left. */
	private static Optional<Identifier> draw(Map<Identifier, Integer> pool, RandomSource random) {
		int remaining = 0;

		for (int count : pool.values()) {
			remaining += count;
		}

		if (remaining == 0) {
			return Optional.empty();
		}

		int roll = random.nextInt(remaining);
		Identifier drawn = null;
		int held = 0;

		for (Map.Entry<Identifier, Integer> entry : pool.entrySet()) {
			roll -= entry.getValue();

			if (roll < 0) {
				drawn = entry.getKey();
				held = entry.getValue();
				break;
			}
		}

		if (drawn == null) {
			throw new IllegalStateException("a weighted draw over " + remaining + " people fell off "
					+ "the end of the pool; the counts and the total disagree");
		}

		// Zeroed entries are dropped rather than kept, for the reason the real pool drops them: an
		// absent race and a race with nobody left are the same fact.
		if (held == 1) {
			pool.remove(drawn);
		} else {
			pool.put(drawn, held - 1);
		}

		return Optional.of(drawn);
	}

	/** Who a person drawn out of a site turns out to be. The tier's answer, not the buffer's. */
	@FunctionalInterface
	public interface Person {
		/**
		 * Describes the person allocated {@code id} and drawn as {@code race}. The draft must carry
		 * that race — it is the headcount that pays for them (§S3.4).
		 */
		FigureDraft describe(FigureId id, Identifier race);
	}

	/** The people, as the annual machine steps them. The buffer's own store, not a copy of it. */
	DraftBook people() {
		requireOwner();
		return people;
	}

	/**
	 * Records that this pass carried the region's history up to {@code year}. What advances the
	 * persisted baseline; a pass that runs no years leaves it alone and the region stays clean.
	 */
	public void recordSimulatedTo(int year) {
		requireWritable();
		simulatedTo = OptionalInt.of(year);
	}

	public int siteCount() {
		requireOwner();
		return sites.size();
	}

	public int figureCount() {
		requireOwner();
		return people.size();
	}

	/**
	 * Ends the parallel half: copies everything out into an immutable result and closes this buffer
	 * for writing. The commit stage reads the result, never this — a buffer that could still be
	 * written after being handed over would let a worker edit a region that is already being
	 * installed.
	 */
	public GeneratedRegion freeze() {
		requireWritable();

		// The works go over with everything else. They are the one thing this buffer produces that
		// is global rather than regional (§2.1) — a book outlives the region that wrote it and the
		// people in it — so leaving them here would make composition a stage that runs and produces
		// nothing that survives the pass.
		List<WrittenContent> works = scope == null ? List.of() : scope.works();

		// And what the pass made of them. The count of copies is a fold over these and over nothing
		// else (§2.1), so they travel with the works rather than dying with the buffer that logged
		// them — a region whose copying was dropped at commit would install a century of literature
		// nobody had ever wanted a second copy of.
		List<CopyEvent> copies = scope == null ? List.of() : scope.copyEvents();

		// §2.4's asymmetry, and the reason it lives here rather than in the composition stage or in
		// the library: a scratch buffer exists only while a region is being generated, so a proxy
		// minted from one is a proxy minted by worldgen by construction. The composition stage and
		// the Library seam are the halves both clocks share — putting the mint in either of them
		// would proxy every book a player ever wrote, which is the design failing rather than a
		// tuning question.
		List<Proxied> proxies = new ArrayList<>(works.size());

		for (WrittenContent work : works) {
			proxies.add(WorldgenProxyMint.forWorldgen(work, nextArtifactId()));
		}

		frozen = true;

		List<GeneratedRegion.PendingFigure> pending = new ArrayList<>(people.size());

		for (FigureDraft draft : people.drafts()) {
			SiteId origin = origins.get(draft.id());

			if (origin == null) {
				// Every draft arrives through addFigure, which records one. A draft without one is a
				// person the commit stage could install for free (§S3.4), so it is refused here
				// rather than debited to nobody.
				throw new IllegalStateException("figure " + draft.id().display() + " is in region "
						+ pos + " with no site to come out of; minting and debiting are one operation");
			}

			pending.add(new GeneratedRegion.PendingFigure(origin, draft));
		}

		return new GeneratedRegion(pos, id, civilized, simulatedTo, List.copyOf(sites),
				List.copyOf(pending), works, copies, proxies);
	}

	public boolean isFrozen() {
		requireOwner();
		return frozen;
	}

	private void requireWritable() {
		requireOwner();

		if (frozen) {
			throw new IllegalStateException("region " + pos + " was already frozen and handed to the "
					+ "commit stage; a worker writing to it now would edit a committed region");
		}
	}

	private void requireOwner() {
		Thread current = Thread.currentThread();

		if (current != owner) {
			throw new IllegalStateException("scratch buffer for " + pos + " belongs to worker "
					+ owner.getName() + " but was touched by " + current.getName()
					+ "; a shared buffer makes a region depend on thread interleaving");
		}
	}
}
