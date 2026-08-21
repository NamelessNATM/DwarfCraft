package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The world's settlements on disk: what stands where, and the ties that say who holds what (§59.4,
 * §59.9).
 *
 * <h2>Two lists, one file, because they are one transaction's output</h2>
 *
 * <p>A year-1 founding secures a site and writes two links in a block that has no legal intermediate
 * state (§59.11). Splitting them across two saves would let a load produce one: a settlement nobody
 * holds, or a tie to a site that is not there. They are written together and read together, and the
 * version below covers both.
 *
 * <p><b>Always resident.</b> A site is a world-tier object — its position is a {@link
 * com.dwarfcraft.sim.region.RegionPos}, it is founded before any region has been generated, and
 * "which entity holds the settlement in this region" has to be answerable without a region load. It
 * is the same trade {@link com.dwarfcraft.sim.territory.TerritoryData} makes.
 *
 * <h2>No owner column, here least of all</h2>
 *
 * <p>Who holds a site is {@link SiteLinks#holders} evaluated over the link list, and the one place a
 * stored owner would have looked harmless is a save file — DF's own dead {@code cur_owner_id} is
 * serialized in every one of its saves and read by nothing (D12). What is persisted is the links; the
 * answer is derived from them on every ask, on both sides of a reload.
 *
 * <h2>And no governments, for the reason there is no owner column</h2>
 *
 * <p>A year-1 site government is <b>recomputable and therefore not stored</b>. Everything
 * {@link GovernmentMint} reads is on disk or in the registry: its id is derived from the site's,
 * its fortress arm from {@link Site#type()}, and its template, people and inherited value block from
 * the civilization {@link Site#maker()} names. Store what cannot be recovered, compute what can — the
 * same rule that keeps the seeds off the record (D17) and the disc out of the save (D13).
 *
 * <p><b>Its value block is the half that makes this load-bearing rather than tidy.</b> A civilization
 * holds no stored values at all (§S3.1.2) and this project asserts that no derived block reaches a
 * save; a government's block is a snapshot of its parent's, so persisting one would put the first
 * value block ever written on disk into the newest store in the tree. Re-deriving it runs the same
 * derivation over the same parent rather than re-drawing from the government's own id, which is the
 * mistake {@link SiteGovernment} warns about.
 *
 * <p>The ledger that will have to store one is conquest's: it mints a fresh government whose parent
 * is not the site's maker, so that one is not recoverable from the site (§S3.5).
 */
public class SiteData extends SavedData {
	public static final int DATA_VERSION = 1;

	private static final MapCodec<SiteData> V1 = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Site.CODEC.listOf().optionalFieldOf("sites", List.of()).forGetter(SiteData::sites),
			EntitySiteLink.CODEC.listOf().optionalFieldOf("links", List.of())
					.forGetter(data -> data.links.all()))
			.apply(instance, SiteData::new));

	public static final SaveFormat<SiteData> FORMAT = SaveFormat.writing(DATA_VERSION, V1).build();

	public static final Codec<SiteData> CODEC = FORMAT.codec();

	private final Map<SiteId, Site> sites = new LinkedHashMap<>();

	private SiteLinks links = new SiteLinks();

	public SiteData() {
	}

	private SiteData(List<Site> sites, List<EntitySiteLink> links) {
		for (Site site : sites) {
			this.sites.put(site.id(), site);
		}

		this.links = SiteLinks.restored(links);
	}

	/** Every site in the world, in the order they were founded. */
	public List<Site> sites() {
		return List.copyOf(sites.values());
	}

	/**
	 * The world's link book. Live rather than a copy — a reader asking {@link SiteLinks#holders} is
	 * asking a question of the store, and there is no writer on it a caller could reach: stamping
	 * goes through {@link #record}, which is what marks the save dirty.
	 */
	public SiteLinks links() {
		return links;
	}

	public Optional<Site> site(SiteId id) {
		return Optional.ofNullable(sites.get(Objects.requireNonNull(id, "id")));
	}

	/** Who holds {@code site} now, derived from the link list every time it is asked (D12). */
	public List<EntityId> holders(SiteId site) {
		return links.holders(site);
	}

	/** How many settlements the world has. */
	public int size() {
		return sites.size();
	}

	/**
	 * Writes a founding's sites and links down, and marks the save dirty.
	 *
	 * <p>Server thread only, and idempotent: every site is keyed by a derived id and replaces by it,
	 * and the links are re-filed through {@link SiteLinks#restored}, which keys on the pair. A
	 * founding that was interrupted and restarted therefore commits the same records over the top of
	 * themselves rather than doubling them, which is what {@code PreGeneration} relies on.
	 *
	 * <p>Takes both lists together rather than one call each, because they are one transaction: there
	 * is no legal save holding a settlement whose founding links are missing, and a door that could
	 * write one is a door that will.
	 */
	public void record(Collection<Site> founded, Collection<EntitySiteLink> stamped) {
		Objects.requireNonNull(founded, "sites");
		Objects.requireNonNull(stamped, "links");

		if (founded.isEmpty() && stamped.isEmpty()) {
			return;
		}

		for (Site site : founded) {
			sites.put(site.id(), site);
		}

		List<EntitySiteLink> merged = new ArrayList<>(links.all());
		merged.addAll(stamped);
		links = SiteLinks.restored(merged);

		setDirty();
	}
}
