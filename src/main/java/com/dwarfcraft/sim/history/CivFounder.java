package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.territory.TerritoryStamp;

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
 * <li><b>A founding site</b>: a seat out of {@link CivSeats}, which is a civilized region rather than
 *     a settlement, for the reason that class gives. <b>The site government is not minted</b> — see
 *     below.
 * <li><b>Territory</b>: the influence disc at {@link TerritoryStamp#RADIUS_REGIONS} and the
 *     ownership tile, both stamped at the seat and clipped to the civilized extent (§S3.4) — see
 *     below.
 * <li><b>A ruler</b>, seated in the office the backwards scan chose (§S3.1) — see below.
 * </ol>
 *
 * <h2>Territory, and why a seat can carry these stamps when it cannot carry a site government</h2>
 *
 * <p>§S3.4 stamps per founded site and this build founds none a civilization owns — the same absence
 * that puts §S3.5 out of reach. It does not put this out of reach, because the two need different
 * things from the site: a government takes it as an <em>object</em> to govern, and a stamp takes it
 * as a <em>position</em> to be centred on. A civilization has such a position from year 1 and it is
 * its seat, so the pair lands here in step 5's own place in the order, at a radius measured in
 * regions rather than ported from DF's world tiles. {@link TerritoryStamp} carries the argument, what
 * the substitution costs, and the measurement.
 *
 * <p><b>This is the caller §59.11 means, and it is temporary in one respect only.</b> The stamp is an
 * epilogue the founding door runs immediately after the site exists, never something the allocator
 * does; here the door has a seat and not yet a site record, so the position is read off the seat.
 * When the door that founds civ-owned sites lands (D1) the position is read off the {@code Site}
 * instead and nothing else on this line changes — the seat is where that site stands.
 *
 * <h2>What is out of reach, and why it is not a line</h2>
 *
 * <p><b>The site government (§S3.5).</b> A separate entity derived from the civilization, which needs
 * an entity kind, a registry to mint it into, and the eight-field snapshot with its opt-in flag mask.
 * It is also conditional on the site type — the raws {@code default_site_type} path is governed and
 * the seventeen hardcoded ones are not — and {@link com.dwarfcraft.sim.race.CivTemplate#defaultSiteType}
 * is an id no table resolves yet.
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
	 * <p>Five values rather than one because they land in five stores, and none of them lands anywhere
	 * until the attempt is accepted. {@link CivPlacement.Founder} can only hand back the civilization,
	 * so the rest are collected here and read off {@link #founded()} afterwards.
	 *
	 * @param ruler still a draft: minting is a write, and nothing an attempt does may outlive a
	 *        rejected attempt (§S3.2.4)
	 * @param office the one seat of this civilization that is not vacant (§S3.2), and the reign's
	 *        other half — the reign says they led it, this says which office they led it from
	 * @param claim what this civilization holds and reaches (§S3.4). A pure function of the seat, the
	 *        radius and the extent, so it is carried rather than recomputed at commit only to keep
	 *        the mint the one place that says what a founding civilization gets
	 */
	public record Founding(Civilization civilization, FigureDraft ruler, Reign reign,
			Incumbency office, TerritoryStamp.Stamp claim) {
		public Founding {
			Objects.requireNonNull(civilization, "civilization");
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
	private final Lexicon lexicon;
	private final NameGrammar grammar;
	private final RandomScope stream;

	private final List<Founding> founded = new ArrayList<>();

	private CivFounder(long worldSeed, int firstOrdinal, int year, CivSeats seats,
			CivilizedExtent extent, Lexicon lexicon, NameGrammar grammar, RandomScope stream) {
		this.worldSeed = worldSeed;
		this.firstOrdinal = firstOrdinal;
		this.year = year;
		this.seats = seats;
		this.extent = extent;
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
			CivilizedExtent extent, Lexicon lexicon, NameGrammar grammar, RandomScope stream) {
		Objects.requireNonNull(seats, "seats");
		Objects.requireNonNull(extent, "extent");
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(grammar, "grammar");
		Objects.requireNonNull(stream, "stream");

		if (firstOrdinal < 0) {
			throw new IllegalArgumentException("a founding numbered from " + firstOrdinal
					+ "; the ordinal is a position in a derivation and counts from zero");
		}

		return new CivFounder(worldSeed, firstOrdinal, year, seats, extent, lexicon, grammar, stream);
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

			// Step 4. The one step that can fail, and failing costs the drawn pair and nothing else:
			// the countdown, the quota and the ordinal are all still where they were (§S3.2.3).
			Optional<RegionPos> seat = seats.take();

			if (seat.isEmpty()) {
				return Optional.empty();
			}

			Civilization civilization = Civilization.founded(id, placement.template().id(),
					people.id(), name, seat.get(), year);

			// Step 5, and it is two stamps rather than one: the disc it influences and the region it
			// holds (§59.11). Drawless and deterministic on purpose — both are a function of the
			// position, the radius and the extent, so stamping here costs the founding no random
			// numbers and cannot move what any civilization founded after this one gets (§S3.4).
			TerritoryStamp.Stamp claim = TerritoryStamp.of(seat.get(), extent);

			// Step 6, and it is unconditional: a civilization is never headless (§S3.1). Nothing on
			// this line reads a population, a requirement or a claim — see the class note.
			FigureDraft ruler = ruler(id, people, ordinal, random);
			Identifier office = placement.template().lawMakingOffice();

			founded.add(new Founding(civilization, ruler, Reign.acceded(id, ruler.id(), year),
					Incumbency.seated(id, office, ruler.id(), year), claim));

			return Optional.of(civilization);
		}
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

	/** How many seats the world has left. What §S3.2.4's re-rollable reason runs out of. */
	public CivSeats seats() {
		return seats;
	}
}
