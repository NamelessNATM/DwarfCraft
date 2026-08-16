package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.ArtifactId;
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
import java.util.NavigableSet;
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
 * <p><b>What a library actually holds is ids.</b> Which works it has copies of, and how many of
 * each as a fold over the events (§2.4). No desired count: that is the live clock's, and a
 * generation pass consults nothing of the kind. The works themselves are the
 * region's, and after commit the world's; nothing here owns a book.
 */
public final class RegionLibrary implements Library {
	private final WorkIds ids;

	/**
	 * Where the id of the book a copy makes comes from (Artifacts §8.1).
	 *
	 * <p>Allocated here, at the act, and minted into a record at the freeze — the same split every
	 * other worldgen record uses (§S3.4), and the reason the event can name the object it produced
	 * without this class knowing what an artifact record looks like.
	 */
	private final ObjectIds objects;

	private final Titles titles;
	private final Judge judge;
	private final Forms forms;
	private final References references;
	private final Agendas agendas;

	private final Map<WorkId, WrittenContent> works = new LinkedHashMap<>();

	/** The same ids as {@link #works}, indexable, so drawing one is a draw and not a scan. */
	private final List<WorkId> known = new ArrayList<>();

	private final List<CopyEvent> copyLog = new ArrayList<>();
	private final List<CompositionEvent> compositionLog = new ArrayList<>();

	/**
	 * What each place holds: a set of work ids, deduplicated and ordered (§2.4).
	 *
	 * <p>Derived from the log rather than a second record of it — every write here happens beside the
	 * event that caused it, and a rebuild from {@link #copyEvents()} plus the compositions would
	 * produce it again. It exists so that "does this place have that work" is a probe rather than a
	 * fold over three centuries of events.
	 *
	 * <p><b>How many copies are here is not stored beside it.</b> {@link #copies(WorkId, SiteId)}
	 * folds the logs, because a tally kept here would be a second answer to a question the events
	 * already settle, and it is the one that would go wrong. The shelf answers what a place has; the
	 * log answers how much of it.
	 */
	private final Holdings holdings = new Holdings();

	/**
	 * A library whose works are about nothing: a scope with no event log and no knowledge records to
	 * choose a subject from (§2.4). What every caller that is not about aboutness wants.
	 */
	public RegionLibrary(WorkIds ids, ObjectIds objects, Titles titles, Judge judge, Forms forms) {
		this(ids, objects, titles, judge, forms, References.none(), Agendas.none());
	}

	/** A library whose works argue nothing: a scope with no value registry to draw from (§2.4). */
	public RegionLibrary(WorkIds ids, ObjectIds objects, Titles titles, Judge judge, Forms forms,
			References references) {
		this(ids, objects, titles, judge, forms, references, Agendas.none());
	}

	public RegionLibrary(WorkIds ids, ObjectIds objects, Titles titles, Judge judge, Forms forms,
			References references, Agendas agendas) {
		this.ids = Objects.requireNonNull(ids, "ids");
		this.objects = Objects.requireNonNull(objects, "objects");
		this.titles = Objects.requireNonNull(titles, "titles");
		this.judge = Objects.requireNonNull(judge, "judge");
		this.forms = Objects.requireNonNull(forms, "forms");
		this.references = Objects.requireNonNull(references, "references");
		this.agendas = Objects.requireNonNull(agendas, "agendas");
	}

	@Override
	public Collection<WorkId> held(SiteId site) {
		return holdings.at(site);
	}

	@Override
	public Optional<WorkId> wanted(SiteId site, RandomSource random) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");

		if (known.isEmpty()) {
			return Optional.empty();
		}

		// One draw over everything the region has written, not over what this place already holds:
		// drawing something it has no copy of is what makes the first copy travel (§2.4). Handed back
		// whatever the place already has of it — the generation clock has no desired count to refuse
		// against (D8b), so a place with one copy of everything spends its year making a second.
		return Optional.of(known.get(random.nextInt(known.size())));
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

		// Before an id is taken, because §2.4's refusal is a work that never existed rather than one
		// that was started: an ordinal burned on an author the composer then declined would leave a
		// gap in the region's work space that nothing wrote and nothing explains.
		Optional<Identifier> form = forms.form(author, random);

		if (form.isEmpty()) {
			return Optional.empty();
		}

		Optional<WorkId> allocated = ids.next();

		if (allocated.isEmpty()) {
			return Optional.empty();
		}

		WorkId id = allocated.get();

		// Before the title, because the title is generated from the chosen reference (§2.2) — and
		// stated here as an order of statements only because the signature already refuses the other
		// order. The form goes in because §2.4 ties the subject to the discipline it was derived from,
		// and drawing the form first is what turns that into an argument rather than an ordering.
		List<ContentReference> about = references.about(author, form.get(), random);

		// After the title and not before it: what a work argues is not what it is about, and a title
		// drawn from an agenda would give a real title to a work with no subject (§2.4, Agendas).
		WrittenContent content = new WrittenContent(id, titles.title(form.get(), about, year, random),
				Optional.of(author), form.get(), agendas.arguing(about, author, form.get(), random),
				site, year, judge.judge(practice, year, random));

		works.put(id, content);
		known.add(id);
		compositionLog.add(new CompositionEvent(id, author, site, year));

		// Writing it is what puts the first copy on the shelf, and it is the copy §2.1 says every
		// count starts from. No event: composing is not copying, and logging one here would make
		// every work born already wanted.
		holdings.add(site, id);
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
		//
		// And the book it made, which is an object of its own (Artifacts §8.1) rather than another
		// printing of the one that was copied. The id is taken here because this is where the act
		// is; what it names does not exist until the freeze mints a record under it, which is the
		// same order composition takes for a work.
		// Empty when this scope was shipped no object register: the act happened and is logged, and
		// what it made is a book nothing can name, which §1.0.1 says is no object rather than a
		// nameless one. Same degradation as an untitled work in a scope with no title sets.
		copyLog.add(objects.next()
				.map(object -> CopyEvent.atSite(work, site, year, object))
				.orElseGet(() -> CopyEvent.atSite(work, site, year)));

		// The copy stays where it was made, and a place copying something it had never held is how a
		// work spreads between the sites of a region without anything modelling a courier. A second
		// copy of something already here adds no entry: the shelf says what is here, not how much.
		holdings.add(site, work);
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

		if (!works.containsKey(work)) {
			return 0;
		}

		// The same fold as the flat count, over a narrower slice: composing put the first copy here
		// (§2.1), and every copy event here adds one. Over the logs rather than off the shelf,
		// because the shelf is a set — it says this place has the book, and how many is what the
		// events say. Two structures answering it is what §2.4 refuses.
		int copies = 0;

		for (CompositionEvent event : compositionLog) {
			if (event.work().equals(work) && event.site().equals(site)) {
				copies++;
			}
		}

		for (CopyEvent event : copyLog) {
			if (event.work().equals(work) && event.site().equals(site)) {
				copies++;
			}
		}

		return copies;
	}

	@Override
	public List<CopyEvent> copyEvents() {
		return List.copyOf(copyLog);
	}

	/**
	 * Which works each place holds. For the commit stage and for the placement pass.
	 *
	 * <p>Ordered throughout rather than {@code Map.copyOf} or {@code Set.copyOf}, whose iteration
	 * order is salted per JVM run: a caller installing these would otherwise write one region's
	 * shelves in a different order in every process that founded it (§S7.7).
	 */
	public Map<SiteId, NavigableSet<WorkId>> holdings() {
		return holdings.bySite();
	}

	/** Allocates ids for works this region writes. A region's scratch buffer is one of these. */
	@FunctionalInterface
	public interface WorkIds {
		/** The next id, or empty if this scope cannot name any more works. */
		Optional<WorkId> next();
	}

	/**
	 * Allocates ids for the objects this region's copying makes (Artifacts §8.1). A region's scratch
	 * buffer is one of these too.
	 *
	 * <p>Empty means something different here than it does on {@link WorkIds}. A work comes back empty
	 * when a scope has run out of room to name one, and the composition does not happen; a copy has
	 * already happened by the time this is asked, so empty means the act made a book this world has
	 * no register to name — and the copy still counts.
	 */
	@FunctionalInterface
	public interface ObjectIds {
		/**
		 * The next id in this region's own ordinal space, or empty for a scope that cannot name an
		 * object at all. Allocating is not minting.
		 */
		Optional<ArtifactId> next();

		/** A scope with nothing to name objects out of. Its copying makes books nobody can refer to. */
		static ObjectIds none() {
			return Optional::empty;
		}
	}
}
