package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.WrittenContent;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The serial half of §S4.5: workers hand finished regions here, and they are installed one at a
 * time, on one thread.
 *
 * <p><b>Single-threaded by construction.</b> The committer remembers the thread it was built on —
 * the server thread — and refuses to install from any other. On a server whose registries are not
 * thread-safe, that thread <em>is</em> the lock: the install holds it for the length of one region
 * and nothing else can be running against the ledgers while it does. A mutex here would be
 * ceremony, because there is no second party to exclude; the ownership check is what keeps that
 * true as the code grows, and it fails loudly the first time someone installs from a worker.
 *
 * <p><b>Bounded per call.</b> {@link #drain} installs at most a budget of regions and returns, so
 * however many finish at once, commit takes a bounded slice of the tick and the rest waits a beat
 * (§S4.2). Handing work in is lock-free and safe from any worker thread.
 *
 * <p><b>Installing twice is harmless, which is the point.</b> Ids are derived from
 * {@code (regionId, ordinal)} rather than allocated, so a region generated twice produces the same
 * ids both times: minting is idempotent per person (§S3.5), and a site that is already established
 * is recognised rather than duplicated. The committer therefore keeps no "already committed" set
 * and needs none across a restart — the determinism does the work a bookkeeping table would
 * otherwise have to.
 *
 * <p><b>Not everyone generated is recorded.</b> {@link NotabilityFilter} runs here, on the finished
 * region, and drops the people the pass simulated who left no trace (§S7.4). Dropping costs nothing
 * and loses nothing countable: an uncommitted person was never debited from their site's pool, so
 * the statistical layer still holds them and every aggregate stays correct (§S7.6).
 *
 * <p><b>Shared entities resolve rather than duplicate.</b> Two neighbouring regions that both know
 * about a settlement on their border commit it once: the first install establishes it, the second
 * recognises it and adds nothing. The capacities must agree — a disagreement means the two passes
 * generated different worlds and is thrown rather than resolved by whichever committed first, which
 * would make the result depend on completion order.
 */
public final class RegionCommitter {
	/** Regions installed per {@link #drain}. History populates a beat behind terrain, not ahead. */
	public static final int DEFAULT_BUDGET = 4;

	private final FigureLedger figures;

	/** Generation does not get its own door into the ledger; it takes the one door (§S3.2). */
	private final ProfessionMint mint;

	/**
	 * Where composed works land (§2.4). Required rather than defaulted, because a committer without
	 * one would install a region's people and silently drop its literature — and the drop would be
	 * invisible: works have no prune path and nothing counts them, so nobody would be short of
	 * anything they knew to expect.
	 */
	private final ContentLedger content;

	/**
	 * Where the pass's copying lands (§2.4). Required for the same reason the content ledger is, and
	 * with the same invisible failure: a committer without one would install every work at one copy,
	 * which is a world where nothing was ever famous and nothing says so.
	 */
	private final CopyLedger copies;

	/**
	 * Where locatable proxies land (§2.4). Required for the same reason the content ledger is, and
	 * with a sharper failure: a committer without one would install a region's literature as
	 * findable-by-nobody, which is indistinguishable at every later ask from the design working.
	 */
	private final ArtifactLedger artifacts;

	private final PopulationPoolData population;
	private final NotabilityFilter notability;
	private final Thread owner;

	/** Lock-free handover: workers offer from their own threads, the owner drains from its own. */
	private final Queue<GeneratedRegion> pending = new ConcurrentLinkedQueue<>();

	/** Build on the thread that will commit — the server thread. */
	public RegionCommitter(FigureLedger figures, ContentLedger content, CopyLedger copies,
			ArtifactLedger artifacts, PopulationPoolData population) {
		this(figures, content, copies, artifacts, population, NotabilityFilter.placeholder());
	}

	/** As above, with the notability filter supplied rather than defaulted (§S7.4). */
	public RegionCommitter(FigureLedger figures, ContentLedger content, CopyLedger copies,
			ArtifactLedger artifacts, PopulationPoolData population, NotabilityFilter notability) {
		this.figures = Objects.requireNonNull(figures, "figures");
		this.mint = new ProfessionMint(this.figures);
		this.content = Objects.requireNonNull(content, "content");
		this.copies = Objects.requireNonNull(copies, "copies");
		this.artifacts = Objects.requireNonNull(artifacts, "artifacts");
		this.population = Objects.requireNonNull(population, "population");
		this.notability = Objects.requireNonNull(notability, "notability");
		this.owner = Thread.currentThread();
	}

	/** Hands a finished region to the commit stage. Safe from any thread; installs nothing. */
	public void offer(GeneratedRegion region) {
		pending.add(Objects.requireNonNull(region, "region"));
	}

	public int pendingCount() {
		return pending.size();
	}

	/** Installs up to {@link #DEFAULT_BUDGET} waiting regions. Owner thread only. */
	public CommitReport drain() {
		return drain(DEFAULT_BUDGET);
	}

	/**
	 * Installs up to {@code budget} waiting regions and reports what happened. Owner thread only.
	 *
	 * <p>Regions are installed in the order they were handed over, but the order does not change
	 * the outcome: every id is derived, so no region's contents depend on which committed first.
	 */
	public CommitReport drain(int budget) {
		requireOwner();

		if (budget < 1) {
			throw new IllegalArgumentException("commit budget must be at least 1, got " + budget);
		}

		Tally tally = new Tally();

		for (int installed = 0; installed < budget; installed++) {
			GeneratedRegion region = pending.poll();

			if (region == null) {
				break;
			}

			install(region, tally);
			tally.regions++;
		}

		return tally.toReport();
	}

	/** Installs one region immediately, bypassing the queue. Owner thread only. */
	public CommitReport commit(GeneratedRegion region) {
		requireOwner();
		Objects.requireNonNull(region, "region");

		Tally tally = new Tally();
		install(region, tally);
		tally.regions++;
		return tally.toReport();
	}

	/**
	 * Checks the whole region before changing anything, then applies it. A region that is going to
	 * be refused is refused before it has established half its sites — a partial install would
	 * leave the world holding places nobody generated.
	 */
	private void install(GeneratedRegion region, Tally tally) {
		// §S7.4: the pass simulated everyone; only those who left a trace are recorded, plus whoever
		// they descend from (§S7.5). Selected before the check so that the ancestry the check
		// validates is the ancestry that is about to be minted.
		List<GeneratedRegion.PendingFigure> notable = notability.select(region.figures());
		check(region, notable);

		for (SiteDraft site : region.sites()) {
			if (population.isEstablished(site.id())) {
				// Already installed, by this region on an earlier pass or by the neighbour that
				// shares it. Its people came with it; crediting them again would invent a village.
				tally.sitesShared++;
				continue;
			}

			population.establish(site.id(), site.capacity());

			for (Headcount headcount : site.population()) {
				int admitted = population.credit(site.id(), headcount.race(), headcount.count());

				if (admitted != headcount.count()) {
					throw new IllegalStateException("site " + site.id().display() + " in region "
							+ region.pos() + " was generated holding " + headcount.count() + " "
							+ headcount.race() + " but only had room for " + admitted);
				}
			}

			tally.sitesEstablished++;
		}

		// Works are installed before the people, and are not subject to the notability cut. A work
		// is global and permanent (§2.1) and outlives everyone who touched it, so a book whose author
		// was dropped is the ordinary case rather than an orphan — it resolves to a byline saying
		// nobody is remembered, which is the whole return on tombstones (§S8).
		for (WrittenContent work : region.works()) {
			if (content.isRecorded(work.id())) {
				// A retried pass installing what it installed before. register() would accept an
				// identical record silently; counting it separately is what keeps a re-commit
				// distinguishable from a world that wrote twice as much.
				tally.worksAlreadyRecorded++;
				continue;
			}

			content.register(work);
			tally.worksRecorded++;
		}

		// After the works, because a copy event names a work the ledger has to already hold — a copy
		// of nothing is the one thing the log refuses. Installing rather than appending: a region
		// generated twice produces the same century of copying twice, and the second one is a
		// re-commit rather than a world that read everything again (§S4.5).
		for (CopyEvent copy : region.copies()) {
			if (copies.install(copy)) {
				tally.copiesRecorded++;
			} else {
				tally.copiesAlreadyRecorded++;
			}
		}

		// And the small set of them the world can be asked to find (§2.4). Installed beside the
		// works rather than derived from them, because which works are proxied is a fact about the
		// clock that composed them and not about the works: a live-composed record installed through
		// the same content ledger arrives here with nothing beside it, and stays unfindable.
		for (Proxied proxy : region.proxies()) {
			if (artifacts.isRecorded(proxy.record().id())) {
				continue;
			}

			artifacts.register(proxy);
			tally.proxiesRecorded++;
		}

		// The dropped keep their place in the statistical pool, which is why nothing is credited
		// back for them — they were never debited (§S3.4), and the site's headcount still holds them.
		tally.figuresDropped += region.figures().size() - notable.size();

		for (GeneratedRegion.PendingFigure pending : notable) {
			if (figures.isRecorded(pending.draft().id())) {
				tally.figuresAlreadyRecorded++;
				continue;
			}

			// Through the same trigger a live workstation claim goes through, because it is the same
			// event (§S3.2): this person took a profession, it merely happened before anyone was
			// watching. Mints and debits in one call (§S3.4) — the pool was credited above, so the
			// headcount this person leaves is the one their own region generated.
			mint.professionTaken(pending.origin(), pending.draft());
			tally.figuresMinted++;
		}
	}

	/**
	 * Everything that would make an install ambiguous, refused up front: a region that names the
	 * same site twice, a shared site the two regions disagree about, a person coming out of a
	 * headcount that no region has established, or a lineage that would land in the ledger with a
	 * parent nobody recorded.
	 */
	private void check(GeneratedRegion region, List<GeneratedRegion.PendingFigure> notable) {
		Set<SiteId> declared = new HashSet<>(region.sites().size());

		for (SiteDraft site : region.sites()) {
			if (!declared.add(site.id())) {
				throw new IllegalStateException("region " + region.pos() + " declares site "
						+ site.id().display() + " twice");
			}

			if (site.occupancy() > site.capacity()) {
				throw new IllegalStateException("site " + site.id().display() + " in region "
						+ region.pos() + " was generated holding " + site.occupancy()
						+ " people in a settlement bounded at " + site.capacity());
			}

			if (population.isEstablished(site.id())
					&& population.capacity(site.id()) != site.capacity()) {
				throw new IllegalStateException("region " + region.pos() + " generated shared site "
						+ site.id().display() + " with capacity " + site.capacity()
						+ ", but it is already established with capacity "
						+ population.capacity(site.id()) + "; the two passes disagree about the world");
			}
		}

		for (GeneratedRegion.PendingFigure figure : region.figures()) {
			SiteId origin = figure.origin();

			if (!declared.contains(origin) && !population.isEstablished(origin)) {
				throw new IllegalStateException("region " + region.pos() + " commits figure "
						+ figure.draft().id().display() + " out of site " + origin.display()
						+ ", which no region has established; the headcount they leave does not exist");
			}
		}

		checkAncestry(region, notable);
	}

	/**
	 * §S7.5's guarantee, enforced rather than assumed: nobody about to be minted has a parent that
	 * would resolve to nothing.
	 *
	 * <p>A parent is either being committed alongside them — which is what the upward closure in
	 * {@link NotabilityFilter#select} is for — or was recorded by an earlier commit, in which case
	 * it resolves to a figure or to a tombstone and both are fine (§S2.3). Neither being true means
	 * the pass produced a lineage it did not produce the ancestors for, and since parentage is only
	 * set when both parents were themselves figures (§S3.2), that is a defect in the pass rather
	 * than a legitimate absence. It is thrown here, before any of the region is installed, because
	 * a half-installed region would leave the ledger holding exactly the broken link this checks
	 * for.
	 */
	private void checkAncestry(GeneratedRegion region, List<GeneratedRegion.PendingFigure> notable) {
		Set<FigureId> committing = new HashSet<>(notable.size());

		for (GeneratedRegion.PendingFigure figure : notable) {
			committing.add(figure.draft().id());
		}

		for (GeneratedRegion.PendingFigure figure : notable) {
			Optional<Figure.Parentage> parentage = figure.draft().parentage();

			if (parentage.isEmpty()) {
				continue;
			}

			checkParent(region, figure.draft().id(), parentage.get().mother(), committing);
			checkParent(region, figure.draft().id(), parentage.get().father(), committing);
		}
	}

	private void checkParent(GeneratedRegion region, FigureId child, FigureId parent,
			Set<FigureId> committing) {
		if (committing.contains(parent) || figures.isRecorded(parent)) {
			return;
		}

		throw new IllegalStateException("region " + region.pos() + " commits figure "
				+ child.display() + " descended from " + parent.display()
				+ ", who is neither committed with them nor already recorded; the lineage would "
				+ "resolve to nothing (§S7.5)");
	}

	private void requireOwner() {
		Thread current = Thread.currentThread();

		if (current != owner) {
			throw new IllegalStateException("the commit stage belongs to " + owner.getName()
					+ " but was run on " + current.getName() + "; installs are serial (§S4.5) and "
					+ "the ledgers are not thread-safe");
		}
	}

	/** What one drain did. Counts, not records: the records are in the ledgers. */
	public record CommitReport(
			int regions,
			int sitesEstablished,
			int sitesShared,
			int figuresMinted,
			int figuresAlreadyRecorded,
			int figuresDropped,
			int worksRecorded,
			int worksAlreadyRecorded,
			int copiesRecorded,
			int copiesAlreadyRecorded,
			int proxiesRecorded) {
		public boolean isEmpty() {
			return regions == 0;
		}
	}

	private static final class Tally {
		private int regions;
		private int sitesEstablished;
		private int sitesShared;
		private int figuresMinted;
		private int figuresAlreadyRecorded;
		private int figuresDropped;
		private int worksRecorded;
		private int worksAlreadyRecorded;
		private int copiesRecorded;
		private int copiesAlreadyRecorded;
		private int proxiesRecorded;

		private CommitReport toReport() {
			return new CommitReport(regions, sitesEstablished, sitesShared, figuresMinted,
					figuresAlreadyRecorded, figuresDropped, worksRecorded, worksAlreadyRecorded,
					copiesRecorded, copiesAlreadyRecorded, proxiesRecorded);
		}
	}
}
