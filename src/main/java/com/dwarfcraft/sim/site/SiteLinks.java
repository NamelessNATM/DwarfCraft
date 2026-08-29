package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SiteId;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The one door an entity-site link comes through, and the only thing that files one (§59.9).
 *
 * <h2>One writer, get-or-create</h2>
 *
 * <p>DF has a single link creator with 123 callers. It looks the pair up, mints only if there is no
 * link yet, and files the object it made into <b>both</b> vectors — the entity's and the site's.
 * Everything else in the founding path is caller-side stamping on top of what it returns.
 *
 * <p>Copying the writer is the point of this class. <b>A second minting door is not a duplicate
 * function, it is a link that exists on one side of the world and not the other</b> — the entity
 * lists it and the site does not, or the reverse, and neither side can see that anything is wrong.
 * So {@link EntitySiteLink} cannot be constructed outside this package, and every stamp goes back
 * through the map here rather than being applied to a value the caller happens to be holding.
 *
 * <p><b>Get-or-create is also the two-link invariant.</b> At year 1 the government's link is made
 * first, the civilization's land-holder link second, and the capital stamp third — and the third
 * call is a <em>get</em>, because the civilization already has a link. Where the founder template
 * has no land-holder flag, the capital stamp is instead the call that creates it. Either way a
 * founding ends with exactly two link objects; three means something appended instead of looking up.
 *
 * <h2>Two indexes over one object, and they hold keys</h2>
 *
 * <p>The links live in one map keyed by {@link EntitySiteLink.Bond}; the per-entity and per-site
 * indexes hold bonds rather than links. <b>An index that held link objects would hold copies</b> —
 * records are values, so re-stamping a flag makes a new one, and an implementation that updated the
 * map and one index would leave the other side reading a link whose capital bit was cleared
 * centuries ago. Resolving through the map at read time makes that failure unrepresentable.
 *
 * <p><b>Insertion order on both sides, and no sorted insert.</b> DF sorts the entity's vector
 * because a binary search over it <em>is</em> its get-or-create; ours is the map, so a sort here
 * would be an order maintained for no reader. Founding passes are reproducible from a seed, so
 * insertion order is stable for the same reason every other pass's is.
 *
 * <h2>Nothing is removed</h2>
 *
 * <p>There is no {@code unlink} and there will not be one. A claim that lapsed is a link whose flags
 * moved into its archive word ({@link #clear}), which keeps <em>who once held this</em> answerable
 * forever and costs one word (§59.13). The read that wants only live ties is {@link #holders}.
 *
 * <h2>The seat is a bit here, and this class is what makes that safe (D14)</h2>
 *
 * <p>A civilization's capital is {@link SiteLinkFlag#CAPITAL} on its link to a site. Neither end
 * carries a scalar: not the civilization, not the settlement. So the two things a scalar gave for
 * free have to be bought back here, and both are — {@link #seatOf} is the read, single-valued
 * because {@link #tie} refuses to stamp a second capital rather than because it picks a winner, and
 * {@link #seat} is the only write, a clear across the whole list followed by one set.
 *
 * <p>What that buys is that moving a capital touches no site record and recomputes no territory: the
 * seat was never copied anywhere for a move to have to chase. What it costs is the guard, and the
 * guard is why the cost is one place rather than every caller's.
 */
public final class SiteLinks {
	private final Map<EntitySiteLink.Bond, EntitySiteLink> links = new LinkedHashMap<>();

	private final Map<EntityId, List<EntitySiteLink.Bond>> byEntity = new LinkedHashMap<>();

	private final Map<SiteId, List<EntitySiteLink.Bond>> bySite = new LinkedHashMap<>();

	/**
	 * A book holding {@code filed}, in the order given — <b>the load door, and the merge door</b>.
	 *
	 * <p><b>Not a second minting door, which is the thing this class exists to prevent.</b> Nothing
	 * here builds a link: it takes links that already exist and files each of them in both indexes,
	 * which is exactly what {@link #stamp} does with the one it makes. The failure the single-writer
	 * rule guards against is a link filed on one side of the world and not the other, and a link that
	 * came through here is filed on both or on neither.
	 *
	 * <p>Later entries replace earlier ones for the same pair rather than being appended beside them,
	 * so reading a save and then folding a founding's book into it is idempotent — the same founding
	 * committed twice leaves one link object per pair, which is what {@code CivFounding}'s restartable
	 * commit needs.
	 */
	public static SiteLinks restored(List<EntitySiteLink> filed) {
		Objects.requireNonNull(filed, "links");

		SiteLinks book = new SiteLinks();

		for (EntitySiteLink link : filed) {
			Objects.requireNonNull(link, "link");
			book.link(link.entity(), link.site());
			book.links.put(link.bond(), link);
		}

		for (EntityId entity : book.byEntity.keySet()) {
			book.refuseASecondSeat(entity, null);
		}

		return book;
	}

	/**
	 * The link between {@code entity} and {@code site}, minted and filed in both indexes if this is
	 * the first time the pair has been asked for, then given {@code type} and {@code flags}.
	 *
	 * <p>The mint itself stamps nothing: what a tie means is the caller's, which is why this one
	 * method serves the government mint, the land-holder arm and the seat. Stamping is additive —
	 * flags already carried stay carried, and the only way one comes off is {@link #clear}.
	 *
	 * <p><b>Named for the thing rather than for §59.9's verb</b>, which would be {@code stamp}. That
	 * name belongs to the artifact ledger's belief writer and {@code OneCensusTest} holds it to one
	 * caller by scanning the source for it — the same reason {@code TerritoryData.claim} is not called
	 * {@code stamp} either. A second {@code stamp} in the tree does not break that guard loudly; it
	 * makes it fail on a file that has nothing to do with censuses.
	 *
	 * @throws IllegalArgumentException if the pair already has a link of a different type
	 */
	public EntitySiteLink tie(EntityId entity, SiteId site, SiteLinkType type,
			SiteLinkFlag... flags) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(flags, "flags");

		Set<SiteLinkFlag> stamping = setOf(flags);

		if (stamping.contains(SiteLinkFlag.CAPITAL)) {
			refuseASecondSeat(entity, site);
		}

		EntitySiteLink stamped = link(entity, site).stamped(type, stamping);
		links.put(stamped.bond(), stamped);
		return stamped;
	}

	/**
	 * Clears {@code flags} off the link between {@code entity} and {@code site}, <b>archiving each
	 * one it actually clears</b>. The link stays in both indexes and its target is untouched.
	 *
	 * <p>Which flags a given ending clears is the caller's: worldgen destruction takes the capital
	 * bit alone and leaves {@link SiteLinkFlag#RESIDENCE} set, so a ruined site still has an owner,
	 * while a fortress ending sweeps the lot. What is not the caller's is whether the cleared flag
	 * survives as history — it always does.
	 *
	 * @throws IllegalArgumentException if the pair has no link. Clearing a flag off a tie that does
	 *     not exist is a caller that has lost track of which entity it is holding, and answering it
	 *     with a silent no-op would archive nothing and report success
	 */
	public EntitySiteLink clear(EntityId entity, SiteId site, SiteLinkFlag... flags) {
		Objects.requireNonNull(flags, "flags");

		EntitySiteLink held = links.get(new EntitySiteLink.Bond(entity, site));

		if (held == null) {
			throw new IllegalArgumentException(entity.display() + " has no link to " + site.display()
					+ ", so there is nothing to clear. Links are never deleted, so an absent link "
					+ "means one was never made rather than that one lapsed (§59.13)");
		}

		EntitySiteLink cleared = held.cleared(setOf(flags));
		links.put(cleared.bond(), cleared);
		return cleared;
	}

	/**
	 * Moves {@code entity}'s seat to {@code site}: <b>one clear across every link it holds, then one
	 * set</b> (D14). The door that exists so that nothing else has to know the seat is a bit.
	 *
	 * <p>There is no scalar seat on either end to rewrite — not on the civilization, not on the site
	 * — so a capital move touches no site record and recomputes no territory. What it touches is two
	 * link objects, and where the entity is already seated at {@code site} it touches one: the clear
	 * takes the bit off and the set puts it back, which is why the archive word ends up carrying
	 * {@link SiteLinkFlag#CAPITAL} on a move to where it already was. That is a true history — it was
	 * the seat then and it is the seat now — and it is the same shape a seat regained gets.
	 *
	 * <p><b>The clear sweeps the whole list rather than the link the seat was last known to be on.</b>
	 * A caller that cleared the one it remembered would leave a second capital bit behind wherever its
	 * memory was stale, and the resulting two-seated entity reads as correct from either link alone.
	 * Sweeping is what makes {@link #seatOf} single-valued rather than merely usually single-valued.
	 *
	 * <p>{@link SiteLinkType#ALL} because that is the tie a seat is: the founding path stamps the
	 * capital onto an {@code all} link and this is the same bit on the same kind of tie. A move onto a
	 * pair already linked as something else is refused by {@link EntitySiteLink#stamped}, loudly,
	 * because a seat at a site the entity relates to some other way is a question nobody has answered.
	 */
	public EntitySiteLink seat(EntityId entity, SiteId site) {
		Objects.requireNonNull(entity, "entity");
		Objects.requireNonNull(site, "site");

		for (SiteId seated : seats(entity)) {
			clear(entity, seated, SiteLinkFlag.CAPITAL);
		}

		return tie(entity, site, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);
	}

	/**
	 * Where {@code entity} is seated now, or an absence.
	 *
	 * <p><b>Absence is an ordinary answer and every caller must read it as one.</b> A civilization
	 * that has not been founded yet, a nomadic group that never had a capital, one whose seat was
	 * sacked and whose link now carries the bit only in its archive word — all three are seatless, and
	 * none of them is an error. That is the whole reason the seat is a bit rather than a field: a
	 * scalar would have had to invent a value for each of them.
	 *
	 * <p>Derived at every ask over the entity's own link list, in the manner of {@link #holders}
	 * (D12). Single-valued because {@link #tie} refuses the second bit, not because the read picks a
	 * winner among several.
	 */
	public Optional<SiteId> seatOf(EntityId entity) {
		Objects.requireNonNull(entity, "entity");

		for (EntitySiteLink link : of(entity)) {
			if (link.carries(SiteLinkFlag.CAPITAL)) {
				return Optional.of(link.site());
			}
		}

		return Optional.empty();
	}

	/**
	 * Every site {@code entity} has ever been seated at, live or lapsed, in the order the links were
	 * made — <b>the archive word's reader, and the query that makes seatlessness two states rather
	 * than one</b> (§59.13).
	 *
	 * <p>{@link #seatOf} answers a civilization that never had a capital and one whose capital was
	 * sacked with the same empty. They are different worlds and a report that could not tell them
	 * apart would be printing a blank where a history is (§S3.6.2), so this is the other half: a
	 * seatless entity that answers non-empty here <em>was</em> seated, and the years it was are
	 * recoverable from nothing yet — the archive word says that a bit lapsed, never when.
	 *
	 * <p>Not single-valued, and that is not the same laxity {@link #seatOf} refuses. A capital that
	 * moved three times leaves the bit archived on three links, all of them true; what at most one
	 * link may carry is the <em>live</em> bit, and that invariant is asserted at the writer where it
	 * belongs.
	 */
	public List<SiteId> everSeatedAt(EntityId entity) {
		Objects.requireNonNull(entity, "entity");

		List<SiteId> seated = new ArrayList<>(1);

		for (EntitySiteLink link : of(entity)) {
			if (link.everCarried(SiteLinkFlag.CAPITAL)) {
				seated.add(link.site());
			}
		}

		return List.copyOf(seated);
	}

	/** The link between the two, or an absence if the pair has never been linked. */
	public Optional<EntitySiteLink> between(EntityId entity, SiteId site) {
		return Optional.ofNullable(links.get(new EntitySiteLink.Bond(entity, site)));
	}

	/** Every link {@code entity} holds, live and lapsed, in the order they were made. */
	public List<EntitySiteLink> of(EntityId entity) {
		Objects.requireNonNull(entity, "entity");
		return resolve(byEntity.get(entity));
	}

	/** Every link to {@code site}, live and lapsed, in the order they were made. */
	public List<EntitySiteLink> at(SiteId site) {
		Objects.requireNonNull(site, "site");
		return resolve(bySite.get(site));
	}

	/**
	 * Who holds {@code site} now — the derived ownership predicate, evaluated over the link list
	 * every time it is asked (§59.10, D12).
	 *
	 * <p>A list rather than one holder, and not because ties are expected: two entities may hold a
	 * site at once without either being wrong, and that is the state DF's shape can express with no
	 * null anywhere. A site nobody holds answers empty, which is a ruin's normal state and not an
	 * error.
	 */
	public List<EntityId> holders(SiteId site) {
		List<EntityId> holding = new ArrayList<>();

		for (EntitySiteLink link : at(site)) {
			if (link.holding()) {
				holding.add(link.entity());
			}
		}

		return List.copyOf(holding);
	}

	/** Every link in the world, in the order they were made. */
	public List<EntitySiteLink> all() {
		return List.copyOf(links.values());
	}

	/** How many link objects exist. The number a year-1 founding must leave at two. */
	public int size() {
		return links.size();
	}

	@Override
	public String toString() {
		return "SiteLinks[" + links.size() + " links over " + bySite.size() + " sites]";
	}

	/** Get-or-create. The mint is here and nowhere else, and it is what files both indexes. */
	private EntitySiteLink link(EntityId entity, SiteId site) {
		EntitySiteLink.Bond bond = new EntitySiteLink.Bond(entity, site);
		EntitySiteLink held = links.get(bond);

		if (held != null) {
			return held;
		}

		EntitySiteLink minted = EntitySiteLink.fresh(entity, site);
		links.put(bond, minted);
		byEntity.computeIfAbsent(entity, key -> new ArrayList<>()).add(bond);
		bySite.computeIfAbsent(site, key -> new ArrayList<>()).add(bond);
		return minted;
	}

	/** Bonds to links, at read time. The indexes hold no link objects, so none can go stale. */
	private List<EntitySiteLink> resolve(List<EntitySiteLink.Bond> bonds) {
		if (bonds == null) {
			return List.of();
		}

		List<EntitySiteLink> resolved = new ArrayList<>(bonds.size());

		for (EntitySiteLink.Bond bond : bonds) {
			resolved.add(links.get(bond));
		}

		return List.copyOf(resolved);
	}

	/**
	 * The invariant behind {@link #seatOf}: <b>at most one of an entity's links carries the capital
	 * bit</b> (D14). Checked before the stamp lands rather than after, so a refused seat leaves the
	 * book exactly as it was.
	 *
	 * <p>Asserted at the writer instead of trusted at the callers, because the failure it catches is
	 * the one a seat-as-flag design invites: a stamp that sets without clearing. Two capital links
	 * read as correct from either one alone, {@link #seatOf} answers whichever was filed first, and
	 * the wrong answer is stable across saves. {@link #seat} is the door that cannot do it; this is
	 * why a caller reaching {@link #tie} directly cannot either.
	 *
	 * @param onto the site being stamped, or {@code null} when checking a book that has just been
	 *     read — a seat already on {@code onto} is not a second seat, it is this one
	 */
	private void refuseASecondSeat(EntityId entity, SiteId onto) {
		List<SiteId> seated = seats(entity);

		if (seated.size() > 1) {
			throw new IllegalStateException(entity.display() + " is seated at " + seated.size()
					+ " sites at once, among them " + seated.get(0).display() + " and "
					+ seated.get(1).display() + ". A capital is one bit on one link and there is no "
					+ "scalar seat anywhere (D14); moving one is SiteLinks.seat, which clears across "
					+ "every link before it sets");
		}

		if (onto != null && !seated.isEmpty() && !seated.getFirst().equals(onto)) {
			throw new IllegalStateException(entity.display() + " is already seated at "
					+ seated.getFirst().display() + " and cannot also be seated at " + onto.display()
					+ ". Moving a capital is one clear plus one set (D14) — call SiteLinks.seat, "
					+ "which does both in that order");
		}
	}

	/** Every site {@code entity} currently carries the capital bit for. One, or none, or a bug. */
	private List<SiteId> seats(EntityId entity) {
		List<SiteId> seated = new ArrayList<>(1);

		for (EntitySiteLink link : of(entity)) {
			if (link.carries(SiteLinkFlag.CAPITAL)) {
				seated.add(link.site());
			}
		}

		return seated;
	}

	private static Set<SiteLinkFlag> setOf(SiteLinkFlag... flags) {
		EnumSet<SiteLinkFlag> set = EnumSet.noneOf(SiteLinkFlag.class);

		for (SiteLinkFlag flag : flags) {
			set.add(Objects.requireNonNull(flag, "flag"));
		}

		return set;
	}
}
