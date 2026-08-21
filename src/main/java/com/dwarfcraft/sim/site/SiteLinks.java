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

		EntitySiteLink stamped = link(entity, site).stamped(type, setOf(flags));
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

	private static Set<SiteLinkFlag> setOf(SiteLinkFlag... flags) {
		EnumSet<SiteLinkFlag> set = EnumSet.noneOf(SiteLinkFlag.class);

		for (SiteLinkFlag flag : flags) {
			set.add(Objects.requireNonNull(flag, "flag"));
		}

		return set;
	}
}
