package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A {@link Library} over one region's own works, held in a scratch buffer during a catch-up
 * (§S7.4).
 *
 * <p>Nothing here registers into the global ledger. These are records and copy events until the
 * commit stage installs them, and §S7's filter drops most of what a three-century pass produces — a
 * work nobody ever copied, written by somebody nobody remembers, is exactly the kind of detail that
 * should not survive being unwitnessed.
 *
 * <p><b>Copies are events, and the count is a query over them (§2.1).</b> There is no copy counter
 * to set and none to get wrong: a work exists in the one copy writing it implies plus one per year
 * a site chose to copy it, which is what makes fame mean "scribes kept wanting this" rather than "a
 * generator decided this was famous". The log here is the region-scoped stand-in for the world's
 * own {@link CopyLedger}, and the commit stage installs it into that log event for event — the same
 * query, asked of the same records, before and after a pass is committed.
 *
 * <p><b>What a library actually holds is ids and a number.</b> Which works it has copies of, how
 * many of each, and the count it wants of everything it knows (§2.4). The works themselves are the
 * region's, and after commit the world's; nothing here owns a book.
 */
public final class RegionLibrary implements Library {
	/**
	 * What a work written by a region's scribes is, until composition classifies it (§2.1).
	 *
	 * <p><b>Still a placeholder, and tracked as one.</b> Picking a real {@link ContentForm} means
	 * getting the loaded {@link ContentForms} table onto a region worker, the way the Skeleton
	 * already is — and the same trip carries the {@link com.dwarfcraft.sim.text.TextSets} the title
	 * pipeline needs, since a form is what selects a title set (§2.2). Until then no shipped set
	 * matches this id and every generated work comes out untitled, which is a legal and designed
	 * state (§2.2) rather than a broken one: an untitled work degrades to no title, never to a wrong
	 * one.
	 */
	public static final Identifier MANUSCRIPT =
			Identifier.fromNamespaceAndPath("dwarfcraft", "manuscript");

	private final WorkIds ids;
	private final Titles titles;
	private final Judge judge;
	private final int desiredCopies;

	private final Map<WorkId, WrittenContent> works = new LinkedHashMap<>();

	/** The same ids as {@link #works}, indexable, so drawing one is a draw and not a scan. */
	private final List<WorkId> known = new ArrayList<>();

	private final List<CopyEvent> copyLog = new ArrayList<>();
	private final List<CompositionEvent> compositionLog = new ArrayList<>();

	/**
	 * What each place holds and how many of each. The whole of a library: ids and counts (§2.4).
	 *
	 * <p>Derived from the log rather than a second record of it — every write here happens beside the
	 * event that caused it, and a rebuild from {@link #copyEvents()} plus the compositions would
	 * produce it again. It exists so that "is this place short of that work" is a probe rather than a
	 * fold over three centuries of events, which is what keeps a site's year O(1).
	 */
	private final Map<SiteId, Map<WorkId, Integer>> holdings = new LinkedHashMap<>();

	public RegionLibrary(WorkIds ids, Titles titles, Judge judge) {
		this(ids, titles, judge, Library.DESIRED_COPIES);
	}

	/** The same library wanting a different number of each work. Tuning, and what tests vary. */
	public RegionLibrary(WorkIds ids, Titles titles, Judge judge, int desiredCopies) {
		this.ids = Objects.requireNonNull(ids, "ids");
		this.titles = Objects.requireNonNull(titles, "titles");
		this.judge = Objects.requireNonNull(judge, "judge");

		if (desiredCopies < 1) {
			throw new IllegalArgumentException("a library wanting " + desiredCopies + " copies of "
					+ "what it knows wants the works it holds not to exist");
		}

		this.desiredCopies = desiredCopies;
	}

	@Override
	public Collection<WorkId> held(SiteId site) {
		return List.copyOf(holdings.getOrDefault(Objects.requireNonNull(site, "site"), Map.of())
				.keySet());
	}

	@Override
	public int desiredCopies() {
		return desiredCopies;
	}

	@Override
	public Optional<WorkId> wanted(SiteId site, RandomSource random) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");

		if (known.isEmpty()) {
			return Optional.empty();
		}

		// One draw over everything the region has written, not over what this place already holds:
		// a library wants two of what it knows of, and knowing of something it has no copy of is
		// what makes the first copy travel (§2.4).
		WorkId work = known.get(random.nextInt(known.size()));
		return copies(work, site) < desiredCopies ? Optional.of(work) : Optional.empty();
	}

	@Override
	public Optional<WrittenContent> compose(FigureId author, int practice, SiteId site, int year,
			RandomSource random) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(site, "site");

		if (practice < 0) {
			throw new IllegalArgumentException(author.display() + " composed a work having written "
					+ practice + " before; a tally of works is not a signed quantity");
		}

		Optional<WorkId> allocated = ids.next();

		if (allocated.isEmpty()) {
			return Optional.empty();
		}

		WorkId id = allocated.get();
		WrittenContent content = new WrittenContent(id, titles.title(year, random),
				Optional.of(author), MANUSCRIPT, List.of(), site, year,
				judge.judge(practice, year, random));

		works.put(id, content);
		known.add(id);
		compositionLog.add(new CompositionEvent(id, author, site, year));

		// Writing it is what puts the first copy on the shelf, and it is the copy §2.1 says every
		// count starts from. No event: composing is not copying, and logging one here would make
		// every work born already wanted.
		holdings.computeIfAbsent(site, at -> new LinkedHashMap<>()).merge(id, 1, Integer::sum);
		return Optional.of(content);
	}

	@Override
	public List<CompositionEvent> compositions() {
		return List.copyOf(compositionLog);
	}

	@Override
	public void copy(WorkId work, SiteId site, int year) {
		Objects.requireNonNull(site, "site");

		if (!works.containsKey(Objects.requireNonNull(work, "work"))) {
			// A carrier pointing at nothing. Inventing a record here would hide the bug behind a
			// work with no title, which is what the content ledger refuses for the same reason.
			throw new IllegalArgumentException("work " + work.display() + " was copied at "
					+ site.display() + " in year " + year + " but nothing here ever wrote it");
		}

		// Anonymous, because a generation copy is a year of a place's scribes and the pass has no
		// person to name (§2.4). The live clock's copy carries a hand; this one carries a town.
		copyLog.add(CopyEvent.atSite(work, site, year));

		// The copy stays where it was made, and a place copying something it had never held is how a
		// work spreads between the sites of a region without anything modelling a courier.
		holdings.computeIfAbsent(site, at -> new LinkedHashMap<>()).merge(work, 1, Integer::sum);
	}

	@Override
	public List<WrittenContent> works() {
		return List.copyOf(works.values());
	}

	@Override
	public int copies(WorkId work) {
		Objects.requireNonNull(work, "work");

		if (!works.containsKey(work)) {
			return 0;
		}

		int copies = 1;

		for (CopyEvent event : copyLog) {
			if (event.work().equals(work)) {
				copies++;
			}
		}

		return copies;
	}

	@Override
	public int copies(WorkId work, SiteId site) {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(site, "site");
		return holdings.getOrDefault(site, Map.of()).getOrDefault(work, 0);
	}

	@Override
	public List<CopyEvent> copyEvents() {
		return List.copyOf(copyLog);
	}

	/** Where a work is held, and how many of it. For the commit stage and for the placement pass. */
	public Map<SiteId, Map<WorkId, Integer>> holdings() {
		return Map.copyOf(holdings);
	}

	/** Allocates ids for works this region writes. A region's scratch buffer is one of these. */
	@FunctionalInterface
	public interface WorkIds {
		/** The next id, or empty if this scope cannot name any more works. */
		Optional<WorkId> next();
	}
}
