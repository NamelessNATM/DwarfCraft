package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.actor.ActorStanding;
import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.Displacement;
import com.dwarfcraft.sim.artifact.Proxied;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.birth.BirthMint;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.QuotaMint;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.WrittenContent;

import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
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
	 * The other existing door, for the region's beasts (§A6.5). Not a third one, and not
	 * generation's own: a beast committed here is the same event the global tier mints through, seen
	 * at the distance §S3.2 describes.
	 *
	 * <p>A beast did not take a profession, and putting one through the profession door would have
	 * written a workstation claim nobody made — exactly the untruth §A6.4 opened the second door to
	 * avoid.
	 */
	private final QuotaMint beasts;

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

	/**
	 * Where the pass's relationships land (§5.2). Required for the reason the content ledger is, and
	 * with a failure that is invisible in the same way: a committer without one would install three
	 * centuries of people who had never met anybody, and nothing counts bonds or expects a number, so
	 * nobody would be short of anything they knew to look for.
	 */
	private final RelationLedger relations;

	/**
	 * Where the pass's unhonoured matches land (§3.1). Required for the reason the relation ledger
	 * is, and with a failure that is worse than invisible: a committer without one would drop every
	 * match a region scheduled in the year before it stopped, so marriages would work in the middle
	 * of a catch-up and silently stop working at its edges.
	 */
	private final MarriageQueue betrothals;

	/**
	 * Where the pass's booked conceptions land (§4.3). Required for the reason the marriage queue is,
	 * and with the same failure: a committer without one would drop every conception a region booked
	 * in the year before it stopped, so births would work in the middle of a catch-up and silently
	 * stop working at its edges.
	 */
	private final ConceptionQueue conceptions;

	/**
	 * Where the pass's pregnancies land (§4.3). Required for the reason the conception queue is, and
	 * with a worse failure: a booking dropped can be booked again next year, but a pregnancy dropped
	 * takes the father's genes with it, and there is no recovering them once he is dead.
	 */
	private final PregnancyQueue pregnancies;

	/**
	 * Where the pass's promotions land (§A3). Required for the reason the relation ledger is, and
	 * with the failure this one was actually found in: a committer without one installs a region's
	 * beasts and heroes as ordinary people, and the standing cannot be worked out again afterwards
	 * — a category is stored precisely because it is not a function of the figure's other fields.
	 */
	private final ActorRosterData actors;

	/** The third door (§7.1), for the children the pass's births produced. */
	private final BirthMint births;

	/**
	 * Where a child's membership lands (§59.7, V5.1a). Required for the reason the relation ledger
	 * is, and with a failure of the same kind: a committer without one would install three centuries
	 * of children who belong to nothing, every one of them refused by the member gate for every seat
	 * their parents held — and a heir arm that seats nobody looks exactly like a world with no heirs.
	 */
	private final Chronicle history;

	private final PopulationPoolData population;
	private final NotabilityFilter notability;

	/**
	 * Which civilization a region's residents are founded into (V5.1b). A parameter with no default
	 * for the reason the filter is one: seeding is what a founding does and not what a commit does,
	 * so the choice has to be made at the call site rather than inherited by every caller that did
	 * not think about it — and the play path's answer is {@link RegionOwners#nobody()}.
	 */
	private final RegionOwners owners;

	private final Thread owner;

	/** Lock-free handover: workers offer from their own threads, the owner drains from its own. */
	private final Queue<GeneratedRegion> pending = new ConcurrentLinkedQueue<>();

	/**
	 * Build on the thread that will commit — the server thread.
	 *
	 * <p>The filter is a parameter with no default (§S7.4). There used to be one, and it is how a
	 * filter reading four names nothing wrote stayed wired into every call site that did not think
	 * about it: who a region remembers is not the kind of choice a constructor should make quietly.
	 * {@link RegionOwners} is a parameter on the same terms and for the same reason.
	 */
	public RegionCommitter(FigureLedger figures, Chronicle history, ContentLedger content,
			CopyLedger copies, ArtifactLedger artifacts, RelationLedger relations,
			MarriageQueue betrothals, ConceptionQueue conceptions, PregnancyQueue pregnancies,
			ActorRosterData actors, PopulationPoolData population, NotabilityFilter notability,
			RegionOwners owners) {
		this.figures = Objects.requireNonNull(figures, "figures");
		this.history = Objects.requireNonNull(history, "history");
		this.mint = new ProfessionMint(this.figures);
		this.beasts = new QuotaMint(this.figures);
		this.births = new BirthMint(this.figures, this.history);
		this.pregnancies = Objects.requireNonNull(pregnancies, "pregnancies");
		this.content = Objects.requireNonNull(content, "content");
		this.copies = Objects.requireNonNull(copies, "copies");
		this.artifacts = Objects.requireNonNull(artifacts, "artifacts");
		this.relations = Objects.requireNonNull(relations, "relations");
		this.betrothals = Objects.requireNonNull(betrothals, "betrothals");
		this.conceptions = Objects.requireNonNull(conceptions, "conceptions");
		this.actors = Objects.requireNonNull(actors, "actors");
		this.population = Objects.requireNonNull(population, "population");
		this.notability = Objects.requireNonNull(notability, "notability");
		this.owners = Objects.requireNonNull(owners, "owners");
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
		List<GeneratedRegion.PendingFigure> notable =
				notability.select(region.figures(), region.bonds());
		check(region, notable);

		for (SiteDraft site : region.sites()) {
			if (population.isEstablished(site.id())) {
				// Already installed, by this region on an earlier pass or by the neighbour that
				// shares it. Its people came with it; crediting them again would invent a village.
				tally.sitesShared++;
				continue;
			}

			// One call, because a founding is one act: the race, the headcount and the base the
			// site is bounded by are written together and cannot disagree (§59.5).
			population.establish(site.id(), site.race(), site.population());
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

			// Per trigger as well as in total (Artifacts §9.1). Keyed on the occasion the mint
			// stamped rather than on anything read off the record: what a founding produced is a
			// question about which acts happened, and a count derived from what the objects turned
			// out to be is §1.1's sweep arriving as a statistic.
			tally.proxiesByOccasion.merge(proxy.occasion(), 1, Integer::sum);
		}

		// And where the pass's deaths left them (§2.4). After the proxies, because a displacement
		// names an object the ledger has to already hold — and in this order rather than folded into
		// the mint, because the slot a proxy is registered with is where its work started and this is
		// what happened to it afterwards. Both rows survive: the ledger holds the object's history,
		// and a history whose first entry was silently pre-applied would be a trail missing its head.
		//
		// A region committed twice installs its moves once: the second pass finds each object already
		// where the move puts it, which is the ledger's no-op path rather than a second lost book.
		for (Displacement move : region.displacements()) {
			if (artifacts.displace(move)) {
				tally.worksDisplaced++;
			} else {
				tally.worksAlreadyDisplaced++;
			}
		}

		// The dropped keep their place in the statistical pool, which is why nothing is credited
		// back for them — they were never debited (§S3.4), and the site's headcount still holds them.
		tally.figuresDropped += region.figures().size() - notable.size();

		// Whoever holds this region's ground, read once rather than per person: ownership is a fact
		// about the ground and a settlement cannot be in two regions (V5.1b).
		Optional<CivId> holder = owners.owner(region.pos());

		for (GeneratedRegion.PendingFigure pending : notable) {
			if (figures.isRecorded(pending.draft().id())) {
				tally.figuresAlreadyRecorded++;
				continue;
			}

			// A resident of a settlement standing on ground a civilization holds is founded into it
			// (V5.1b). Applied to the draft before any door sees it, so what the ledger mints and
			// what the roster is rebuilt from are one write and not two — the same shape §59.7 gives
			// a founder, one tier down. A beast is not a resident and is not seeded: it came out of
			// the wilds, belongs to no settlement, and an affiliation would be the first thing this
			// world ever said about who a monster's people are (§A6.5).
			FigureDraft draft = pending.origin().isPresent() && holder.isPresent()
					? pending.draft().withPrimaryEntity(holder.get())
					: pending.draft();

			if (pending.from() == GeneratedRegion.Provenance.BIRTH) {
				// A child (§7.1). It names a settlement — its mother's, where it lives — and that
				// settlement pays nothing, because a birth is a new person rather than a promotion
				// and the pool never held them. The third door is the only one that can say that.
				//
				// The seed above is its mother's answer arrived at from the ground rather than from
				// her: a child born in the pass carries whatever her draft carried, which is nothing,
				// because the worker holds no world to ask (§V5.1a). Both readings agree here — she
				// lives in this region too — and the day a mother can be seeded before her child is
				// born, the copy is what runs and this line changes nothing.
				births.born(draft);
				tally.figuresBorn++;
				tally.childrenSeeded += holder.isPresent() ? 1 : 0;
				continue;
			}

			if (pending.origin().isEmpty()) {
				// A beast (§A6.5). It came out of the wilds, so there is no pool to debit and no
				// site to name — the second door takes it without one, and the count is kept apart
				// so that a commit report says how much of a region's cast was monsters.
				beasts.rousedFromTheWilds(draft);
				tally.beastsMinted++;
				continue;
			}

			// Through the same trigger a live workstation claim goes through, because it is the same
			// event (§S3.2): this person took a profession, it merely happened before anyone was
			// watching. Mints and debits in one call (§S3.4) — the pool was credited above, so the
			// headcount this person leaves is the one their own region generated.
			mint.professionTaken(pending.origin().orElseThrow(), draft);
			tally.figuresMinted++;

			// The tie the mint could not write. The profession door is shared with live play, whose
			// tier holds no chronicle, so the membership is recorded here rather than inside it —
			// which is the one place V5.1a's "mints the person and writes the tie in one call" does
			// not hold, and it is why the two lines are adjacent and the seed is on the draft: what
			// the ledger recorded and what history records are read off one value.
			if (draft.primaryEntity().isPresent()) {
				history.record(FigureEntityLink.member(draft.id(), draft.primaryEntity().get()));
				tally.residentsSeeded++;
			}
		}

		// Last, and not filtered against what was minted above. A link is two ids and a year, and
		// the ledger it goes into resolves neither of them (§S2.3): one naming somebody the
		// notability cut dropped resolves to an absence, and one naming somebody later stripped
		// resolves to a tombstone. Both are answers. Refusing the link instead would turn "little is
		// remembered of her" into "she was never anybody's mother", and would make what a figure's
		// descent looks like depend on which region committed first.
		for (Relationship bond : region.bonds()) {
			if (relations.install(bond)) {
				tally.bondsRecorded++;
			} else {
				tally.bondsAlreadyRecorded++;
			}
		}

		// And who it promised to whom (§3.1). Installed on the same terms as the links and for the
		// same reasons: two ids and two ints, resolving nobody, not filtered against the notability
		// cut. A match naming somebody who was dropped will fail its re-validation next year, which is
		// the outcome the finalisation exists to produce and not a reason to refuse it here.
		for (PendingMarriage match : region.betrothals()) {
			if (betrothals.install(match)) {
				tally.matchesScheduled++;
			} else {
				tally.matchesAlreadyScheduled++;
			}
		}

		// And who it booked a child for (§4.3), on exactly the same terms: two ids and two ints,
		// resolving nobody, not filtered against the notability cut. A booking naming somebody the
		// cut dropped fails its re-validation next year, which is the outcome the drain exists to
		// produce and not a reason to refuse it here.
		for (Conception booking : region.conceptions()) {
			if (conceptions.install(booking)) {
				tally.conceptionsBooked++;
			} else {
				tally.conceptionsAlreadyBooked++;
			}
		}

		// And who the pass promoted, and to what (§A3). Not on the same terms as the links: a
		// standing is per-figure state and says nothing at all about somebody the ledger has no
		// record of, whereas a link naming a dropped figure still makes a lineage legible (§S2.3).
		// The roster also has no prune path — nothing ever takes a figure off it — so a standing
		// installed for somebody the notability cut dropped would sit in an always-resident store
		// forever, describing nobody. Assigning is idempotent, so a region committed twice promotes
		// once.
		for (GeneratedRegion.PendingFigure pending : notable) {
			FigureId promoted = pending.draft().id();
			Optional<ActorStanding> standing = region.promotions().standing(promoted);

			if (standing.isEmpty()) {
				continue;
			}

			boolean alreadyHeld = actors.standing(promoted).equals(standing);
			actors.assign(promoted, standing.get().category(), standing.get().sinceYear());

			if (alreadyHeld) {
				tally.standingsAlreadyHeld++;
			} else {
				tally.standingsRecorded++;
			}
		}

		// And who it conceived (§4.3), on the same terms one hop further out. This is the row that
		// carries the father's genes, so it is also the one whose loss could not be undone by
		// booking again next year — which is exactly why it is installed here rather than left in a
		// buffer that an eviction throws away.
		for (Pregnancy pregnancy : region.pregnancies()) {
			if (pregnancies.install(pregnancy)) {
				tally.conceived++;
			} else {
				tally.alreadyConceived++;
			}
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

			// A settlement holding more than it was founded to hold is no longer expressible: the
			// draft carries one number and the pool is established from it, so the two cannot
			// disagree. What can still disagree is two passes about a shared site.
			if (population.isEstablished(site.id())
					&& (population.base(site.id()) != site.population()
							|| !population.race(site.id()).equals(Optional.of(site.race())))) {
				throw new IllegalStateException("region " + region.pos() + " generated shared site "
						+ site.id().display() + " as " + site.population() + " " + site.race()
						+ ", but it is already established as " + population.base(site.id()) + " "
						+ population.race(site.id()).map(Object::toString).orElse("nobody")
						+ "; the two passes disagree about the world");
			}
		}

		for (GeneratedRegion.PendingFigure figure : region.figures()) {
			// A beast comes out of no site and there is nothing to check: the absence is the whole
			// record of where it came from (§A6.5).
			if (figure.origin().isEmpty()) {
				continue;
			}

			SiteId origin = figure.origin().get();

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

		Map<FigureId, List<FigureId>> parents = Descent.byChild(region.bonds());

		for (GeneratedRegion.PendingFigure figure : notable) {
			for (FigureId parent : parents.getOrDefault(figure.draft().id(), List.of())) {
				checkParent(region, figure.draft().id(), parent, committing);
			}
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
			int beastsMinted,
			int figuresBorn,
			int residentsSeeded,
			int childrenSeeded,
			int figuresAlreadyRecorded,
			int figuresDropped,
			int worksRecorded,
			int worksAlreadyRecorded,
			int copiesRecorded,
			int copiesAlreadyRecorded,
			int proxiesRecorded,
			Map<Identifier, Integer> proxiesByOccasion,
			int worksDisplaced,
			int worksAlreadyDisplaced,
			int bondsRecorded,
			int bondsAlreadyRecorded,
			int matchesScheduled,
			int matchesAlreadyScheduled,
			int conceptionsBooked,
			int conceptionsAlreadyBooked,
			int conceived,
			int alreadyConceived,
			int standingsRecorded,
			int standingsAlreadyHeld) {
		/**
		 * <b>The breakdown has to add up to the total, and that is checked rather than trusted.</b>
		 * The two are written by one loop, so a trigger minting objects the breakdown does not name is
		 * a founding reporting artifacts it cannot say the cause of — which is exactly the thing §9.1
		 * exists to keep legible, and it would otherwise show up as a number quietly short.
		 */
		public CommitReport {
			// Sorted rather than merely copied: this is read out of a log line, and a founding that
			// reports its triggers in a different order on every run is one nobody can diff.
			proxiesByOccasion =
					Collections.unmodifiableSortedMap(new TreeMap<>(proxiesByOccasion));

			int counted = proxiesByOccasion.values().stream().mapToInt(Integer::intValue).sum();

			if (counted != proxiesRecorded) {
				throw new IllegalArgumentException("a commit recorded " + proxiesRecorded
						+ " named objects but accounts for " + counted + " of them by trigger: "
						+ proxiesByOccasion + " (Artifacts §9.1)");
			}
		}

		public boolean isEmpty() {
			return regions == 0;
		}

		/** How many named objects {@code occasion} minted, or zero where it minted none. */
		public int proxiesRecorded(Identifier occasion) {
			return proxiesByOccasion.getOrDefault(occasion, 0);
		}
	}

	private static final class Tally {
		private int regions;
		private int sitesEstablished;
		private int sitesShared;
		private int figuresMinted;

		/** Beasts, counted apart from the people because nothing paid for them (§A6.5). */
		private int beastsMinted;

		/** Children, counted apart for the same reason and a second one: it is the number §7 wants. */
		private int figuresBorn;

		/**
		 * The two columns V5.1b is read on: people founded into the civilization holding their
		 * ground, and children born into it. Two and not one, because they are written through
		 * different doors — the profession door and the birth door — and a seed that reached only
		 * one of them would be a world whose first generation belongs to something and whose second
		 * does not, which is the shape a heir arm is least able to report.
		 */
		private int residentsSeeded;
		private int childrenSeeded;

		private int figuresAlreadyRecorded;
		private int figuresDropped;
		private int worksRecorded;
		private int worksAlreadyRecorded;
		private int copiesRecorded;
		private int copiesAlreadyRecorded;
		private int proxiesRecorded;

		/** And which of §9.1's triggers each of them came from. */
		private final Map<Identifier, Integer> proxiesByOccasion = new TreeMap<>();

		/** Books that moved because whoever was carrying them died (§2.4). */
		private int worksDisplaced;

		/** And the ones a re-committed region had already moved. */
		private int worksAlreadyDisplaced;

		private int bondsRecorded;
		private int bondsAlreadyRecorded;
		private int matchesScheduled;
		private int matchesAlreadyScheduled;
		private int conceptionsBooked;
		private int conceptionsAlreadyBooked;
		private int conceived;
		private int alreadyConceived;

		/** Promotions installed into the world's roster (§A3), and the ones it already held. */
		private int standingsRecorded;
		private int standingsAlreadyHeld;

		private CommitReport toReport() {
			return new CommitReport(regions, sitesEstablished, sitesShared, figuresMinted,
					beastsMinted, figuresBorn, residentsSeeded, childrenSeeded, figuresAlreadyRecorded,
					figuresDropped, worksRecorded,
					worksAlreadyRecorded, copiesRecorded, copiesAlreadyRecorded, proxiesRecorded,
					proxiesByOccasion, worksDisplaced, worksAlreadyDisplaced, bondsRecorded,
					bondsAlreadyRecorded, matchesScheduled, matchesAlreadyScheduled, conceptionsBooked,
					conceptionsAlreadyBooked, conceived, alreadyConceived, standingsRecorded,
					standingsAlreadyHeld);
		}
	}
}
