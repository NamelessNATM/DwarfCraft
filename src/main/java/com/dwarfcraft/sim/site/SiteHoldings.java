package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.vacancy.Holdings;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The production {@link Holdings}: an entity's settlements read off the link book, and each one's
 * people read off the pool (§59.9, §7.3).
 *
 * <p><b>Derived on every ask, never stored.</b> An entity's settlements are its live links, read off
 * the book every time they are asked for. A cached list would be the stored owner column
 * {@link SiteData} refuses, one map further out.
 *
 * <p><b>It is not {@link EntitySiteLink#holding()}, and the difference is the whole of whether tier
 * 3 can run.</b> That predicate is <em>ownership</em> — {@code ALL} plus {@link
 * SiteLinkFlag#RESIDENCE} — and at year 1 it is the site government that carries it, while the
 * civilization that founded the place carries {@link SiteLinkFlag#CAPITAL} and, where its template
 * declares a land-holder, {@link SiteLinkFlag#LAND_FOR_HOLDING} (§59.11). So a holdings built on
 * ownership answers <em>nothing</em> for every civilization in the world, which reads from the
 * outside exactly like a cascade whose third tier is broken: every seat above a population threshold
 * of zero stays inactive, and the one that is active is filled from the roster or not at all. What
 * §7.3 draws over is the entity's own site vector, which is this list.
 *
 * <p><b>Both entity kinds, by construction rather than by branch</b> — the government's residence
 * tie and the civilization's capital tie are two links in one book, and the cascade is typed on an
 * {@link EntityId} because the seat it is filling may belong to either.
 *
 * <p><b>The lapsed links are excluded and the drained sites are not.</b> A claim that lapsed is a
 * link whose flags have all moved into its archive word (§59.13), and a place this entity no longer
 * has any tie to is not a place it can draw a stranger out of. A place it does have a tie to that has
 * nobody left in it <em>is</em> one — it is the case §7.3 is about, and filtering it here would move
 * tier 3's retry one layer down where no test of the tier could see it ({@link Holdings}).
 */
public final class SiteHoldings implements Holdings {
	private final SiteData sites;
	private final PopulationPoolData pools;

	public SiteHoldings(SiteData sites, PopulationPoolData pools) {
		this.sites = Objects.requireNonNull(sites, "sites");
		this.pools = Objects.requireNonNull(pools, "pools");
	}

	/** The holdings of {@code server}'s world. Cheap: both stores are already resident (§S6.2). */
	public static SiteHoldings forServer(MinecraftServer server) {
		return new SiteHoldings(SiteStorage.sites(server),
				PopulationPoolStorage.get(server));
	}

	@Override
	public List<SiteId> of(EntityId entity) {
		Objects.requireNonNull(entity, "entity");

		List<SiteId> held = new ArrayList<>();

		for (EntitySiteLink link : sites.links().of(entity)) {
			if (!link.flags().isEmpty()) {
				held.add(link.site());
			}
		}

		return List.copyOf(held);
	}

	@Override
	public Optional<Identifier> peopleOf(SiteId site) {
		return pools.race(Objects.requireNonNull(site, "site"));
	}

	@Override
	public String toString() {
		return "SiteHoldings[" + sites.size() + " settlements]";
	}
}
