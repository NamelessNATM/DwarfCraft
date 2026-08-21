package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.site.FoundingTile;
import com.dwarfcraft.sim.site.GovernmentMint;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteAllocator;
import com.dwarfcraft.sim.site.SiteGovernment;
import com.dwarfcraft.sim.site.SiteLinkFlag;
import com.dwarfcraft.sim.site.SiteLinkType;
import com.dwarfcraft.sim.site.SiteLinks;
import com.dwarfcraft.sim.site.SiteTypes;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.territory.TerritoryStamp;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * §S3.3's mint: what a founding civilization gets, in the order it gets it, all in year 1 and all
 * before the first history stage runs.
 *
 * <p>This is the {@link CivPlacement.Founder} that class was built and tested without. The loop owns
 * the countdown, the quota and the stall; this owns what a civilization <em>is</em>, and the two meet
 * at one signature — a finished {@link Civilization} or nothing at all, so no partial or aborted
 * civilization is representable anywhere (§S3.2.3).
 *
 * <h2>The six steps, and which two are not here</h2>
 *
 * <ol>
 * <li><b>A template</b>, drawn from the pool and stored by reference. The loop hands it over as half
 *     of a {@link Placement}; nothing here chooses it and nothing here copies it.
 * <li><b>Values</b>, rolled. <b>There is no code for this step and that is the step being done
 *     right</b> (§S3.1.2): a civilization's value block is a pure function of its id and its
 *     template's declarations, so it is derived at every read by {@link Civilization#values} and
 *     stored nowhere. Minting a block here would be minting the one thing O2 established nothing
 *     writes.
 * <li><b>A name</b>, composed in its people's tongue at {@link NameTypes#CIVILIZATION} — the class C
 *     row that has had no live consumer until now (§S10.17), because until now no civilization was
 *     created outside a test.
 * <li><b>A founding site</b>: a region chosen by {@link CivSeats}, and then a {@link Site} allocated
 *     on it — <b>secured before the civilization record exists</b>, which is what D1 is (§59.4).
 * <li><b>Territory</b>: the influence disc at {@link TerritoryStamp#RADIUS_REGIONS} and the
 *     ownership tile, both stamped at the site's position and clipped to the civilized extent
 *     (§S3.4).
 * <li><b>A ruler</b>, seated in the office the backwards scan chose (§S3.1) — see below.
 * </ol>
 *
 * <h2>The site is a precondition, not something the civilization does (D1)</h2>
 *
 * <p><b>This is the reordering.</b> DF's year-1 loop gates on a per-civ "site secured" flag whose
 * false branch is the function epilogue: the countdown decrement and the entity mint both sit
 * <em>below</em> it, so the dial counts civilizations minted after a site was secured rather than
 * sites founded. Sites used to be minted by region generation, which runs after the world tier's
 * years — so no site existed during history at all, and the civilization was the thing that came
 * first. Now the allocator runs above {@link Civilization#founded}, and there is no line here on
 * which a civilization exists without one.
 *
 * <p><b>Scoped to this pass and not to the type.</b> {@link Civilization} has no site field, and it
 * must not gain one: nomadic groups and outcast bands are born siteless by design, and a
 * civilization that loses every site persists. What is unbuildable is a civilization minted <em>by
 * this transaction</em> without one, which is a property of the code below rather than of the record.
 *
 * <h2>The block, in DF's order, and the order is the mechanism</h2>
 *
 * <p>Site, civilization, government, two links, territory — one straight-line block with no legal
 * intermediate state (§59.11). Two orderings in it are load-bearing rather than stylistic:
 *
 * <ul>
 * <li><b>The government's link is written before the civilization's</b>, and the capital stamp is a
 *     <em>get</em> that ORs into the link the land-holder arm made. Exactly two link objects come out
 *     of a founding whichever arm ran; three means the seat appended instead of looking up (§59.9).
 * <li><b>The links are written before anything asks who holds the site.</b> Ownership is a predicate
 *     over the link list (D12), so a reader that runs above them sees a settlement nobody holds —
 *     which is what {@code CreatedSite} refuses at its own mint.
 * </ul>
 *
 * <p><b>The site's own owner is its government and not the civilization that built it.</b> The civ's
 * link carries the seat and the land-holding; the residence tie that makes an entity a site's holder
 * belongs to the body that lives there, and {@link Site#maker()} is the only entity-facing scalar the
 * settlement itself carries — provenance, permanently true, never rewritten on conquest (§59.10).
 *
 * <h2>The depth pair is stamped here, and it is the one fact that cannot be derived</h2>
 *
 * <p>The allocator writes what the ground says; every founding door overwrites it with what that door
 * means, and the doors differ. Year-1 placement stamps {@code (0,1)} on a mountain hall and
 * {@code (0,4)} on a dark fortress, so both hold land for their civilization, and leaves everything
 * else at {@link Site.Depth#SURFACE}, which does not (§59.9). Since the pair is the door's rather
 * than the terrain's, <em>is this a land-holding site</em> is not recomputable from the site's own
 * ground — see {@link Site#stamped}.
 *
 * <h2>What the tile does not say yet</h2>
 *
 * <p><b>Every founding tile is handed in as non-mountainous, and that is an absence rather than a
 * decision.</b> {@link FoundingTile} asks two questions and the second is terrain; there is no
 * terrain query anywhere in this tree, and the tile selector that would answer it (§59.2, §59.3) has
 * its per-template biome arrays now (F1.4) and still nothing to ask. So a dwarven hall founded in
 * year 1 is
 * a hall standing beside a mountain rather than one dug into it: it farms the surface and reaches
 * nothing below. The moment the selector lands it is the one argument on this line that changes.
 *
 * <p><b>Site realisation is not here either.</b> Nothing places a block, and the site's population is
 * region-tier and arrives with the region that holds it — the allocator is reason-agnostic and every
 * caller-specific meaning is stamped after it returns (§59.4).
 *
 * <h2>The ruler</h2>
 *
 * <p>A real named figure, minted through {@link CivFounded} — a fourth door into the ledger — with
 * the civilization in their primary-entity slot, which is the first writer that slot has had (§E4,
 * T1.5). Unconditional, and the placement contains no read of any population requirement: a
 * civilization is never headless, so the bootstrapping problem that latch would otherwise create does
 * not exist (§S3.1).
 *
 * <p><b>Which office they hold, which T3.1 left deferred (T3.2).</b> The roster is scanned backwards
 * by {@link com.dwarfcraft.sim.race.CivTemplate#lawMakingOffice()}, so declaration order rather than
 * precedence decides which office fills — and the answer now has somewhere to go, which is what the
 * deferral was waiting for. {@link Incumbency} is §S3.2's position assignment: this writes the one
 * that is filled at founding, at {@link Incumbency#MAXIMUM} link strength, and every other seat on
 * the roster stays vacant by having no record at all.
 *
 * <p><b>Nothing here consults the position population requirement.</b> The latch Entries 9b and 9c
 * resolved governs offices claimed later; there is no read of it on this path and there must not be
 * one, because at year 1 a civilization has no population to satisfy it with. The seating is not
 * routed through the claim work-list for the same reason: a claim is how a <em>living world</em>
 * fills a vacancy, and there is no living world yet.
 *
 * <p><b>Cull-immunity is structural here rather than a flag.</b> §S3.3.1 asks for it because DF's
 * founding ruler would otherwise be eligible for its historical-figure cull; ours is minted at world
 * scale and never enters a region's scratch buffer, so the notability cut (§S7.4) has no path to
 * them at all. The one thing that could reach them is the ledger strip, which nothing calls.
 *
 * <p><b>They were born before the world's history starts</b>, which is why their birth year is
 * negative. A ruler seated in year 1 is an adult, and an adult in year 1 was born before it — DF's
 * founding figures have the same property. Nothing dates a record against them; {@link
 * FigureDraft#ageIn} is a subtraction and works across zero.
 *
 * <h2>Randomness</h2>
 *
 * <p>Handed a {@link RandomScope} rather than a {@link RandomSource}, and every civilization draws
 * under its own child of it (§A1). So the second civilization's name does not move when the first
 * one's does, a mint that fails costs the draws it took and nothing after it, and the attempt index
 * reaches all of this by being the name of the scope this was opened under — which is the one stream
 * a re-roll has to move (§S3.2.4).
 */
public final class CivFounder implements CivPlacement.Founder {
	/**
	 * What one completed civilization amounts to: the record, its first ruler, the reign that says so,
	 * and the office they hold it from.
	 *
	 * <p>Seven values rather than one because they land in seven stores, and none of them lands
	 * anywhere until the attempt is accepted. {@link CivPlacement.Founder} can only hand back the
	 * civilization, so the rest are collected here and read off {@link #founded()} afterwards.
	 *
	 * <p><b>The links are not among them.</b> A link object is filed in two indexes by one writer, so
	 * there is no per-civilization slice of the book to carry: the attempt's whole {@link SiteLinks}
	 * is read off {@link CivFounder#links()} and committed once.
	 *
	 * @param site what this civilization secured before it existed (D1) — depth already stamped by
	 *        this door
	 * @param government the body that lives at that site and therefore holds it (§S3.5, §59.10).
	 *        Derived from the civilization and keeping no reference back to it
	 * @param ruler still a draft: minting is a write, and nothing an attempt does may outlive a
	 *        rejected attempt (§S3.2.4)
	 * @param office the one seat of this civilization that is not vacant (§S3.2), and the reign's
	 *        other half — the reign says they led it, this says which office they led it from
	 * @param claim what this civilization holds and reaches (§S3.4). A pure function of the site's
	 *        position, the radius and the extent, so it is carried rather than recomputed at commit
	 *        only to keep the mint the one place that says what a founding civilization gets
	 */
	public record Founding(Civilization civilization, Site site, SiteGovernment government,
			FigureDraft ruler, Reign reign, Incumbency office, TerritoryStamp.Stamp claim) {
		public Founding {
			Objects.requireNonNull(civilization, "civilization");
			Objects.requireNonNull(site, "site");
			Objects.requireNonNull(government, "government");
			Objects.requireNonNull(ruler, "ruler");
			Objects.requireNonNull(reign, "reign");
			Objects.requireNonNull(office, "office");
			Objects.requireNonNull(claim, "claim");
		}

		/** The mint door for this ruler. Package-private capability, handed to the ledger at commit. */
		CivFounded minting() {
			return CivFounded.of(ruler);
		}
	}

	private final long worldSeed;
	private final int firstOrdinal;
	private final int year;
	private final CivSeats seats;
	private final CivilizedExtent extent;
	private final CivTemplates templates;
	private final Values values;
	private final Lexicon lexicon;
	private final NameGrammar grammar;
	private final RandomScope stream;

	private final List<Founding> founded = new ArrayList<>();

	/**
	 * The attempt's link book. One writer for the whole founding rather than one per civilization,
	 * because a link is filed in a per-entity and a per-site index and a book per civ could not hold
	 * the site side of a settlement two civilizations came to be tied to.
	 *
	 * <p>Written nowhere until the attempt is accepted: this is the founder's own object and a
	 * rejected attempt drops it whole, which is the same thing that makes the drafts above free.
	 */
	private final SiteLinks links = new SiteLinks();

	private CivFounder(long worldSeed, int firstOrdinal, int year, CivSeats seats,
			CivilizedExtent extent, CivTemplates templates, Values values, Lexicon lexicon,
			NameGrammar grammar, RandomScope stream) {
		this.worldSeed = worldSeed;
		this.firstOrdinal = firstOrdinal;
		this.year = year;
		this.seats = seats;
		this.extent = extent;
		this.templates = templates;
		this.values = values;
		this.lexicon = lexicon;
		this.grammar = grammar;
		this.stream = stream;
	}

	/**
	 * A founder that seats civilizations out of {@code seats}, numbering them from
	 * {@code firstOrdinal}.
	 *
	 * <p>{@code extent} is what the territory stamp is clipped against, and it is the same one
	 * {@code seats} was dealt from — passed rather than recovered, because {@link CivSeats} deals its
	 * pool down and a claim has to be clipped against the whole civilized world rather than against
	 * whatever is left unseated.
	 *
	 * <p><b>{@code firstOrdinal} is not always zero, and assuming it is would close the roster.</b>
	 * The founding roster is fixed at founding and nothing in §S3.3 may add to it later — but the
	 * held underworld-breach path does add a civilization to a world that already has some, and code
	 * that assumed a world's civilizations were numbered {@code 0..n} from an empty history would have
	 * to be unpicked to allow it. So the base is a parameter, and the caller supplies how many
	 * civilizations the world already has.
	 */
	public static CivFounder over(long worldSeed, int firstOrdinal, int year, CivSeats seats,
			CivilizedExtent extent, CivTemplates templates, Values values, Lexicon lexicon,
			NameGrammar grammar, RandomScope stream) {
		Objects.requireNonNull(seats, "seats");
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(templates, "templates");
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(grammar, "grammar");
		Objects.requireNonNull(stream, "stream");

		if (firstOrdinal < 0) {
			throw new IllegalArgumentException("a founding numbered from " + firstOrdinal
					+ "; the ordinal is a position in a derivation and counts from zero");
		}

		return new CivFounder(worldSeed, firstOrdinal, year, seats, extent, templates, values,
				lexicon, grammar, stream);
	}

	@Override
	public Optional<Civilization> found(Placement placement, int ordinal) {
		Objects.requireNonNull(placement, "placement");

		CivId id = CivId.of(worldSeed, (long) firstOrdinal + ordinal);
		Race people = placement.people();

		// One child scope per civilization, closed before the next opens (§A1). Nothing outside it
		// draws, so a mint that fails below costs this civilization's numbers and moves nothing else.
		try (RandomScope civStream = stream.push("civ:" + (firstOrdinal + ordinal))) {
			RandomSource random = civStream.random();

			// §S3.3 step 3. Step 2 — the values — is above this line in the sense that it is nowhere:
			// the block is derived from the id and the template and is never written down (§S3.1.2).
			Name name = NameComposer.compose(lexicon, PaletteSet.UNRESTRICTED, people.language(),
					NameTypes.CIVILIZATION, grammar, random);

			// Step 4, and everything below the seat is D1's reordering: the site is secured first and
			// the civilization is minted underneath it. The seat can no longer fail — crowding is a
			// penalty rather than an exclusion — so a world always has somewhere to put this one.
			RegionPos seat = seats.take(random);

			// A world-scale ordinal, for the reason the ruler's id is world-scale: the site exists
			// before any region has been generated, and an id out of that region's own space would be
			// handed out a second time by its generation pass.
			SiteId siteId = SiteId.ofWorld(worldSeed, (long) firstOrdinal + ordinal);

			// The tile, stated rather than selected. Non-mountainous on every founding until the tile
			// selector lands — see the class note, which is where that costs something.
			FoundingTile tile = new FoundingTile(seat, false);

			// The maker is this civilization, and it is provenance: stamped once, never rewritten on
			// conquest, and true of a site its builders lost centuries ago (§59.10).
			Site allocated = SiteAllocator.allocate(siteId, placement.template(), people,
					Optional.of(id), tile, year, lexicon, grammar, random);

			// The caller's stamp, over the ground's answer, and this door's rather than any door's.
			Site site = allocated.stampedDepth(yearOneDepth(allocated.type()));

			// Seatless at the mint, and seated three lines down by the capital stamp. The region the
			// seat pool dealt is above — it is where the site went, and the site is what the seat now
			// points at (F1.1, D14).
			Civilization civilization = Civilization.founded(id, placement.template().id(),
					people.id(), name, year);

			// The government of the site, derived from the civilization that founded it and keeping
			// no reference back to it (§S3.5.1). Its id is the site's, so a conquest that mints a
			// second government of one site does not collide with this one.
			SiteGovernment government = GovernmentMint.derive(GovernmentId.of(siteId, 0),
					civilization, templates, values, site.type());

			link(government.id(), civilization.id(), site);

			// Step 5, and it is two stamps rather than one: the disc it influences and the region it
			// holds (§59.11). Drawless and deterministic on purpose — both are a function of the
			// position, the radius and the extent, so stamping here costs the founding no random
			// numbers and cannot move what any civilization founded after this one gets (§S3.4).
			TerritoryStamp.Stamp claim = TerritoryStamp.of(site.position(), extent);

			// Step 6, and it is unconditional: a civilization is never headless (§S3.1). Nothing on
			// this line reads a population, a requirement or a claim — see the class note.
			FigureDraft ruler = ruler(id, people, ordinal, random);
			Identifier office = placement.template().lawMakingOffice();

			founded.add(new Founding(civilization, site, government, ruler,
					Reign.acceded(id, ruler.id(), year),
					Incumbency.seated(id, office, ruler.id(), year), claim));

			return Optional.of(civilization);
		}
	}

	/**
	 * §59.9's three calls into one writer, in DF's order, leaving exactly two link objects.
	 *
	 * <ol>
	 * <li>the government's, unconditional, {@code residence} on an {@code all} tie — the pair that
	 *     <em>is</em> the ownership predicate, so this call is what makes anything hold the site;
	 * <li>the civilization's land-holding, gated on the depth pair this door stamped;
	 * <li>the seat, which is a <b>get</b> where call 2 ran and the create where it did not.
	 * </ol>
	 *
	 * <p><b>The seat goes through {@link SiteLinks#seat} rather than through a third {@code tie}</b>
	 * (F1.1). It is the one door that sets the capital bit, so the clear-across-all it does first is
	 * on the founding path too — here it clears nothing, because a civilization three lines old holds
	 * no other link, and that is the point: there is no second way to become seated for a later
	 * capital move to have to agree with.
	 *
	 * <p><b>Neither the capital nor the land-holding is a residence</b>, so the civilization does not
	 * own the settlement it built: it holds it through the body that lives there (§59.10). And no
	 * civ-to-government link is written at all — the mint's parent is the civilization, and DF writes
	 * none.
	 */
	private void link(GovernmentId government, CivId civ, Site site) {
		links.tie(government, site.id(), SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		if (site.depth().holdsLand()) {
			links.tie(civ, site.id(), SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING,
					SiteLinkFlag.CENTRAL_HOLDING_LAND);
		}

		links.seat(civ, site.id());
	}

	/**
	 * The depth pair the year-1 door stamps over the allocator's, by site type (§59.9).
	 *
	 * <p>A mountain hall reaches one level down and a dark fortress four, and both therefore hold land
	 * for the civilization that founded them; everything else stays on the surface and does not. The
	 * table is this door's — expansion's door B stamps {@code (0,1)} on everything and its door A
	 * stamps nothing — which is why it is written out here rather than shared with the allocator.
	 *
	 * <p><b>{@link SiteTypes#DARK_FORTRESS} is type 1 and not the type-8 fortress</b>, so it takes an
	 * ordinary founding's depth and an ordinary government's full roster. The two names are the trap
	 * that predicate exists for.
	 */
	private static Site.Depth yearOneDepth(Identifier type) {
		if (SiteTypes.MOUNTAIN_HALL.equals(type)) {
			return new Site.Depth(0, 1);
		}

		if (SiteTypes.DARK_FORTRESS.equals(type)) {
			return new Site.Depth(0, 4);
		}

		return Site.Depth.SURFACE;
	}

	/**
	 * The first ruler of {@code civ}: a real named person of its people, bound to it.
	 *
	 * <p>Their id is world-scale ({@link FigureId#ofWorld}) rather than a region's, because they exist
	 * before any region has been generated and a region-derived id would collide with one that
	 * region's own pass will hand out.
	 *
	 * <p><b>Their profession is {@link ActorDrafts#UNEXPLAINED}</b>, which is §S3.3.1's "profession
	 * reset" said in the vocabulary this project already has: nobody claimed a role, and one marker
	 * for that is what the quota actor and the newborn already carry.
	 */
	private FigureDraft ruler(CivId civ, Race people, int ordinal, RandomSource random) {
		// The same ordinal the civilization was named by, so a world's n-th ruler and its n-th
		// civilization are derived from one number rather than from two counters that could drift.
		FigureId id = FigureId.ofWorld(worldSeed, (long) firstOrdinal + ordinal);

		return FigureDraft.living(id,
				NameComposer.person(lexicon, people.language(), grammar, random),
				people.id(), birthYear(people, random), ActorDrafts.UNEXPLAINED,
				Optional.empty(), Genome.EMPTY)
				.withPrimaryEntity(civ);
	}

	/**
	 * The year the first ruler was born, which is year 1 minus how old he is when he is seated.
	 *
	 * <p><b>DF's rule, and the band is a third of the shortest possible life (T4.1b).</b> The age is
	 * {@code social adulthood + uniform(0, (shortest lifespan - social adulthood) / 3)}: a floor at
	 * the age the office opens at, and a span reaching only a third of the way from there to the
	 * bottom of the people's death band. A dwarf founding ruler is therefore 36 to 74 and rules for
	 * about a century, an elf 68 to 145, a goblin 4 to 9.
	 *
	 * <p><b>What that shape buys is that an over-age founding ruler is unrepresentable.</b> The draw
	 * we had before ran the whole way to the top of the band, so a dwarf could be seated at 168
	 * against a deadline of 150 — minted already past the year age would have killed him, and
	 * therefore dead in the first year anything asked. The ceiling here is strictly below the bottom
	 * of the band, so there is no draw that outlives its own deadline, and no guard is needed to say
	 * so. (A pack declaring adulthood at or past the bottom of its own band has said its people can
	 * die before growing up; the draw degenerates to the floor and the pack keeps what it asked for.)
	 *
	 * <p><b>The birth year and the death deadline come out of one read of one band</b>, which is
	 * DF's coupling and the reason this method reads {@link Race.Lifespan#min} rather than taking an
	 * age from elsewhere. It stays a coupling and not a stored pair: the deadline is still derived
	 * from the figure's identity at every read and written down nowhere (§A7.2), so what is shared
	 * here is the band, not a rolled number.
	 *
	 * <p><b>A draw and not a constant</b>, because a constant would make every founding ruler in the
	 * world exactly the same age, and their ages are the first thing the succession stages will run
	 * against. A people that declares no lifespan (§A7.3) has no band to take a third of, so its
	 * ruler is seated at adulthood exactly — an invented span would be an invented lifespan for a
	 * people that has none, and the constant costs nothing there because age never kills them and
	 * their relative ages therefore decide nothing.
	 */
	private int birthYear(Race people, RandomSource random) {
		return year - ageAtSeating(people, random);
	}

	private static int ageAtSeating(Race people, RandomSource random) {
		int adult = people.adultAge();
		Optional<Race.Lifespan> band = people.lifespan();

		if (band.isEmpty()) {
			return adult;
		}

		int span = Math.max(0, (band.get().min() - adult) / 3);

		return adult + random.nextInt(span + 1);
	}

	/**
	 * Every civilization this founder has completed, in the order it completed them.
	 *
	 * <p>Read after {@link CivPlacement#place} returns, and only by the caller that owns the attempt.
	 * A rejected attempt drops this founder with everything in it, which is what makes a discard free.
	 */
	public List<Founding> founded() {
		return List.copyOf(founded);
	}

	/**
	 * The attempt's link book: every tie this founding wrote, on both sides.
	 *
	 * <p>Read after {@link CivPlacement#place} returns and committed whole, for the reason
	 * {@link Founding} carries no links — a link belongs to a pair rather than to a civilization.
	 */
	public SiteLinks links() {
		return links;
	}

	/** Where the world's civilizations can be founded, and how crowded each of those places is. */
	public CivSeats seats() {
		return seats;
	}
}
