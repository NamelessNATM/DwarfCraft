package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.Judge;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.RegionLibrary;
import com.dwarfcraft.sim.work.Titles;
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
 * <li><b>No cultures, and untitled works.</b> The ethics registries and the text sets have not made
 * the trip to the worker that {@link RegionTables} now makes for the lexicon and the race table.
 * Until they do, a region's works come out untitled, which §2.2 makes a legal and designed state
 * rather than a defect.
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
	private final RegionLibrary library;
	private final ActorMint mint;

	/**
	 * Who this region's actors are (§A3), accumulated across the pass.
	 *
	 * <p>Mutable here and immutable in itself: {@link ActorRoster#with} returns a new table and this
	 * field points at the latest, so a work-list rebuild reading it mid-year gets a consistent
	 * snapshot rather than a table being written. The buffer is thread-confined, so one worker owns
	 * every write.
	 */
	private ActorRoster roster = ActorRoster.EMPTY;

	RegionScope(RegionScratch region) {
		this.region = Objects.requireNonNull(region, "region");
		this.name = "region:" + region.pos().x() + "," + region.pos().z();

		this.library = new RegionLibrary(this::nextWorkId, Titles.untitled(), Judge.rolled());

		// A region with no peoples and no concepts cannot say who a recruit is, and answering that
		// nobody was available is the same answer an exhausted region gives — so the quota stage
		// still has one case rather than two (§A6).
		this.mint = region.tables().populates() ? new ScratchActorMint(this) : ActorMint.none();
	}

	/** The buffer this scope is a view of. Package-private: the mint writes people into it. */
	RegionScratch region() {
		return region;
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
	public ActorMint actorMint() {
		return mint;
	}

	@Override
	public Relations relations() {
		return bonds;
	}

	@Override
	public Library library() {
		return library;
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

	@Override
	public String toString() {
		return "WorkListScope[" + name + "]";
	}
}
