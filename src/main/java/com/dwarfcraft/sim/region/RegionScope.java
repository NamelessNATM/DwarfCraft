package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.ConceptionBook;
import com.dwarfcraft.sim.birth.Conceptions;
import com.dwarfcraft.sim.birth.Midwife;
import com.dwarfcraft.sim.birth.Pregnancies;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.birth.PregnancyBook;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.marriage.MarriageBook;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.population.Settlements;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.Forms;
import com.dwarfcraft.sim.work.Judge;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.References;
import com.dwarfcraft.sim.artifact.ArtifactNames;
import com.dwarfcraft.sim.artifact.CopyMint;
import com.dwarfcraft.sim.work.RegionLibrary;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.worklist.WorkListScope;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One region's scratch buffer seen as something the annual machine can step (§A1, region scope).
 *
 * <p><b>This is the second half of "one machine, two scopes".</b> The machine, the stages, the
 * work-lists and the shuffle were always the same code at both tiers; what was missing was anything
 * in production that presented a region as a scope, so the region tier ran an empty pass while the
 * only thing that ever exercised it was a test harness. A stage still cannot tell which tier it is
 * on — everything below is the ordinary {@link WorkListScope} surface — which is the property §A1
 * exists to protect.
 *
 * <p><b>Thread-confined, like the buffer it wraps.</b> One worker builds one region and owns both.
 * Nothing here touches a ledger, a level, a registry or another region, so the parallel half of
 * §S4.5 survives unchanged: what the pass writes goes into drafts and into a scratch library, and
 * becomes records only if the commit stage installs them (§S7.4).
 *
 * <p><b>What a region's scope does not have yet, and why each is an absence rather than a stub.</b>
 * {@link WorkListScope}'s accessors default to empty precisely so that a tier can declare what it
 * actually holds, and these are declared by omission:
 *
 * <ul>
 * <li><b>No cultures.</b> The ethics registries have not made the trip to the worker that
 * {@link RegionTables} makes for the lexicon, the race table and — since §2.2's pipeline was
 * wired — the content forms and text sets. A region's works are titled; what its people believe is
 * still the world's business and not a worker's.
 * <li><b>No history.</b> {@link com.dwarfcraft.sim.history.Chronicle} is world-scale state written
 * with spans (§A8), and a worker holds no world. A region catching up therefore resolves no rulers
 * and no wars, and the stages that would read them find nothing rather than something stale.
 * </ul>
 *
 * <p>Everything else it does have. The places come from {@link RegionSites} at founding, the people
 * from the quota stage through {@link ScratchActorMint} (§A6.3), and both write into the buffer this
 * wraps.
 */
public final class RegionScope implements WorkListScope {
	private final RegionScratch region;
	private final String name;

	private final RelationBook bonds = new RelationBook();

	/**
	 * The matches this pass made and has not honoured (§3.1). In the buffer for the same reason the
	 * bonds are: a worker holds no world, and a match is world state that this pass merely produces.
	 */
	private final MarriageBook matches = new MarriageBook();

	/**
	 * The conceptions this pass booked and has not honoured (§4.3). In the buffer for the reason the
	 * matches are: a worker holds no world, and a booking is world state this pass merely produces.
	 */
	private final ConceptionBook bookings = new ConceptionBook();

	/**
	 * The conceptions this pass made and has not delivered (§4.3). One hop further out than the
	 * bookings and in the buffer for the same reason: a worker holds no world, and a pregnancy is
	 * world state this pass merely produces.
	 */
	private final PregnancyBook expecting = new PregnancyBook();

	private final RegionLibrary library;
	private final ActorMint mint;
	private final Midwife midwife;

	/**
	 * Who this region's actors are (§A3), accumulated across the pass.
	 *
	 * <p>Mutable here and immutable in itself: {@link ActorRoster#with} returns a new table and this
	 * field points at the latest, so a work-list rebuild reading it mid-year gets a consistent
	 * snapshot rather than a table being written. The buffer is thread-confined, so one worker owns
	 * every write.
	 *
	 * <p><b>Drained at freeze, like the nine accumulators around it</b> (T0.3). It used to be the
	 * one that was not, and the loss was total rather than partial: a category is not recomputable
	 * from the figure's other fields (§A3), so a promotion left here was not a fact the world could
	 * work out again from what it committed — it was a fact the world no longer had.
	 */
	private ActorRoster roster = ActorRoster.EMPTY;

	RegionScope(RegionScratch region) {
		this.region = Objects.requireNonNull(region, "region");
		this.name = "region:" + region.pos().x() + "," + region.pos().z();

		// Unlearned rather than refusing: pools are world-resident and a worker holds no world, but
		// a region's people are people this region minted, so they have records and their records
		// are empty (§2.4). Facets still choose in full, since personality is derived from the id.
		//
		// Narrative rather than none, over a log that is empty: §2.4's engine is wired and selects
		// nothing, because no ledger produces events yet (EventLog). A scope that answered
		// References.none() would look the same from outside and would have to be found and changed
		// by whoever lands the ledger; this one starts working the year events exist.
		//
		// Narrative alone, and not composed with References.scholarly: the scholarly engine reads a
		// knowledge pool and the loaded flag tree, and a worker has neither — pools are world-resident
		// for the same reason Forms.unlearned() is what this scope answers, and the tree is datapack
		// content that has not made the trip (RegionTables). Wiring it here would be an engine that
		// cannot select rather than one that selects nothing, which is a different and worse claim.
		//
		// No agendas, by the same rule and for the same reason as the scholarly engine: §2.4's row
		// lives on the loaded ContentForm and the value it draws comes out of the loaded value
		// registry, and neither is on a worker (RegionTables). Wiring Agendas.of over registries
		// this scope does not have would be a mechanism that cannot argue rather than one that
		// argues nothing. Two things make it moot today: no shipped form declares the row (C4), and
		// this scope's authors are unlearned — the one state the scholar gate refuses outright (C4c).
		//
		// Titled out of the tables the worker was handed (§2.2), which is the trip this scope's
		// javadoc used to record as missing. What it still has nothing to resolve is the subject: the
		// narrative engine below reads an empty log, so every work here takes §2.2's [NOUN] fallback
		// and is titled by register rather than about anything (RegionTables#titles).
		//
		// Unsaved subject pools, for the reason the records are unlearned: pools are world-resident and
		// a worker holds no world (§2.4). Free today and not always — the pools a founding pass fills
		// are thrown away with the worker, so the world's authors read history from the top the first
		// time they compose after the pass. That is one scan per author, not one per work, and it is
		// what changes when the ledger lands with a store behind it.
		this.library = new RegionLibrary(this::nextWorkId, objectIds(region), region.tables().titles(), Judge.rolled(),
				Forms.unlearned(), References.narrative(EventLog.none(), homeSites(),
						References.Subjects.unsaved()));

		// A region with no peoples and no concepts cannot say who a recruit is, and answering that
		// nobody was available is the same answer an exhausted region gives — so the quota stage
		// still has one case rather than two (§A6).
		this.mint = region.tables().populates() ? new ScratchActorMint(this) : ActorMint.none();

		// The same condition and the same answer: a region with no peoples and no lexicon cannot say
		// who a child would be, and answering that nobody was born is what the drain reads as an
		// ordinary year (§4.3).
		this.midwife = region.tables().populates() ? new ScratchMidwife(this) : Midwife.none();
	}

	/** The buffer this scope is a view of. Package-private: the mint writes people into it. */
	RegionScratch region() {
		return region;
	}

	/**
	 * Who this region's authors count as, for what they may write about (§2.4).
	 *
	 * <p>Their own home site, off the draft that named it — a map lookup, because subject choice asks
	 * this once per composition and a walk over the region's people to find one person's home would
	 * put a scan into a per-author path.
	 *
	 * <p><b>No civilization half.</b> Nothing a worker can see links a figure to a {@code CivId} —
	 * V5.1b's seed is the commit stage's write and this scope is upstream of it — so the
	 * civilization test in the gate is asked and always answers no. Answering the site half is not a
	 * partial implementation of the gate — it is the whole of it, over the only membership the world
	 * currently records.
	 */
	private References.Affiliation homeSites() {
		return new References.Affiliation() {
			@Override
			public Optional<SiteId> site(FigureId author) {
				return region.people().draft(author).flatMap(FigureDraft::homeSite);
			}

			@Override
			public Optional<CivId> civ(FigureId author) {
				Objects.requireNonNull(author, "author");
				return Optional.empty();
			}
		};
	}

	/** Records that {@code figure} became an actor of {@code category} in {@code year} (§A3). */
	void recruited(FigureId figure, ActorCategory category, int year) {
		roster = roster.with(figure, category, year);
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public Collection<FigureId> figures() {
		return region.people().figures();
	}

	@Override
	public Collection<SiteId> sites() {
		return region.siteIds();
	}

	@Override
	public FigureBook book() {
		// The buffer's own store, not a copy: aging, death and the composition deed all write
		// through here into what the commit stage will install.
		return region.people();
	}

	@Override
	public ActorRoster actors() {
		return roster;
	}

	@Override
	public Races races() {
		// The snapshot the worker was handed at submit, which is also what its people were minted
		// from — so every figure in this buffer is of a people this table can still describe.
		return region.tables().races();
	}

	@Override
	public ActorMint actorMint() {
		return mint;
	}

	@Override
	public Relations relations() {
		return bonds;
	}

	@Override
	public Betrothals betrothals() {
		return matches;
	}

	@Override
	public Conceptions conceptions() {
		return bookings;
	}

	@Override
	public Pregnancies pregnancies() {
		return expecting;
	}

	@Override
	public Midwife midwife() {
		return midwife;
	}

	@Override
	public Settlements settlements() {
		// The buffer's own drafts: this region founded its places (§S3.1) and holds what each was
		// founded to hold. It does not reach for the world's population pool, which a worker has no
		// business touching — and which would answer the same number for these sites anyway, since
		// the pool is established from these drafts at commit.
		return region::base;
	}

	@Override
	public Library library() {
		return library;
	}

	/**
	 * Who this pass made into something to each other. Installed into the world's link store at
	 * commit (§5.2), which is what makes a bond outlive the region that formed it — the buffer is
	 * gone the moment the region is evicted, and a relationship is not a regional fact.
	 */
	public List<Relationship> bonds() {
		return bonds.all();
	}

	/**
	 * The matches this pass scheduled and nothing has honoured. Installed into the world's marriage
	 * queue at commit (§3.1), for the reason the bonds are installed into the link store: the
	 * finalisation is a later pass, the region may be evicted before it runs, and a match left in the
	 * buffer would be a marriage that never happened with nothing anywhere saying so.
	 */
	public List<PendingMarriage> betrothed() {
		return matches.all();
	}

	/**
	 * The conceptions this pass booked and nothing has honoured. Installed into the world's
	 * conception queue at commit (§4.3), for the reason the matches are: the drain is a later pass,
	 * the region may be evicted before it runs, and a booking left in the buffer would be a birth
	 * that never happened with nothing anywhere saying so.
	 */
	public List<Conception> booked() {
		return bookings.all();
	}

	/**
	 * The conceptions this pass made and nothing has delivered. Installed into the world's pregnancy
	 * queue at commit (§4.3), for the reason the bookings are: the birth is a later pass, the region
	 * may be evicted before it runs, and a pregnancy left in the buffer would be a child who is never
	 * born with nothing anywhere saying so.
	 */
	public List<Pregnancy> expecting() {
		return expecting.all();
	}

	/** What this region wrote, as composed. Installed into the content ledger at commit (§2.4). */
	public List<WrittenContent> works() {
		return library.works();
	}

	/**
	 * What this region's copying amounted to. Installed into the world's copy log at commit (§2.4),
	 * where it becomes the count that says which of these books anybody wanted twice.
	 */
	public List<CopyEvent> copyEvents() {
		return library.copyEvents();
	}

	/**
	 * Ids for works, from the buffer's own ordinal space.
	 *
	 * <p>Never exhausts in practice and is written as though it could, because the alternative is a
	 * composition step that throws in the one world large enough to reach the end of a region's
	 * ordinals. Allocating is not minting (§S3.4): an id here costs nothing and promises nothing
	 * until the commit stage installs the record that carries it.
	 */
	private Optional<WorkId> nextWorkId() {
		return Optional.of(region.nextWorkId());
	}

	/**
	 * Ids for the objects this region's copying makes (Artifacts §8.1), or nothing at all for a scope
	 * that has no register to name one out of.
	 *
	 * <p><b>The gate is the same one titling has</b> (§2.2): a pass shipped no text sets writes
	 * untitled works, and it copies them into books nobody can refer to. Asked once, here, rather
	 * than at each act — the tables a worker holds are a snapshot resolved before it started, so this
	 * cannot change part-way through a pass and leave half a region's copies named.
	 *
	 * <p>Ordinals are burned only when an id is actually handed out, which is what keeps a re-run
	 * deriving the same ids: a scope that names nothing allocates nothing, and one that names
	 * everything allocates in the order its copying happened.
	 */
	private static RegionLibrary.ObjectIds objectIds(RegionScratch region) {
		ArtifactNames names = new ArtifactNames(region.tables().sets());

		if (region.tables().sets().get(names.setFor(CopyMint.OCCASION)).isEmpty()
				&& region.tables().sets().get(ArtifactNames.GENERAL).isEmpty()) {
			return RegionLibrary.ObjectIds.none();
		}

		return () -> Optional.of(region.nextArtifactId());
	}

	@Override
	public String toString() {
		return "WorkListScope[" + name + "]";
	}
}
