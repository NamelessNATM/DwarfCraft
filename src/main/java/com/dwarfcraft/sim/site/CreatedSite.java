package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventTypes;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.SimId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The created-site event: what the world records when a settlement is founded (§59.11).
 *
 * <h2>Inside the founding transaction, after the links and before the stamps</h2>
 *
 * <p>DF's year-1 placement mints {@code history_event_created_sitest} and runs the influence disc
 * and the territory tile in the next four instructions — one straight-line block with the site, the
 * government and the two links above it. <b>The position in that block is not a detail of DF's
 * codegen; it is what makes this mint possible at all</b>, because the event's owner is read off
 * the link list and the link list is written two steps earlier. An event minted before the links
 * records a settlement nobody holds, and it records it forever — nothing re-derives a logged event.
 *
 * <p>So the order is load-bearing and this class refuses to be called out of it: see
 * {@link #of(EventId, Site, SiteLinks)}.
 *
 * <h2>Provenance is stored, ownership is derived — and the event carries both</h2>
 *
 * <p>The payload is DF's three fields: the entity that built the site, the entity that holds it, and
 * the site. <b>They come from two different places and that is the entry's sharpest line.</b> The
 * builder is {@link Site#maker()} — one integer, stamped once at creation, never rewritten on
 * conquest, and the only entity-facing scalar a site carries. The holder is
 * {@link SiteLinks#holders(SiteId)}, the ownership predicate evaluated over the link list at the
 * moment the event is minted (§59.10, D12). <b>There is no owner parameter here and there must not
 * be one</b>: a caller passing an owner is a caller holding a scalar, and the scalar DF declared for
 * exactly this and wired to nothing is the field this project does not add.
 *
 * <p><b>Recording the answer is not storing the field.</b> An event says what was true when it
 * happened, so the holder it names is a snapshot and stays true of that year after the site changes
 * hands — which is the difference between a history and a cache. What would be wrong is deriving the
 * <em>site's</em> present owner from an event, and nothing can: ownership is asked of the links, and
 * a site conquered a century later answers the new holder with no event rewritten anywhere.
 *
 * <h2>What is not a parameter</h2>
 *
 * <p><b>No year and no builder.</b> Both are on the site — {@link Site#foundedYear()} and
 * {@link Site#maker()} — and a parameter for either would be a second answer to a question the
 * record already answers, free to disagree with it the first time a caller passes the wrong one.
 * The event dates itself from the thing it is about.
 *
 * <p><b>No importance.</b> See {@link #IMPORTANCE}.
 *
 * <p><b>Nothing calls this yet, and the reason narrowed to one.</b> There were two: no site a
 * civilization owned, and nowhere to put the event. F1.2 landed the first — the year-1 pass secures a
 * site, derives its government and writes the two links, which is this event's whole block minus the
 * mint. What is still missing is the ledger: {@link com.dwarfcraft.sim.event.EventLog} is a read seam
 * and every shipped scope answers {@code none()}, so a founding that minted here would build a record
 * and drop it. This returns the record, and the store that lands behind the seam is what will hold
 * it; the call site is the line under {@code CivFounder}'s links, where DF's is.
 */
public final class CreatedSite {
	/**
	 * What a founding scores, and every founding scores the same.
	 *
	 * <p>Importance is ours rather than DF's — its history events carry no such field — and it exists
	 * for one reader: the retention rule that decides what an author's subject pool keeps when it is
	 * full (§S6.2). <b>Nothing this build records distinguishes one founding from another.</b> A site
	 * has no size and no population at creation, so a scorer here would be reading fields that do not
	 * exist yet and inventing a spread from them.
	 *
	 * <p>The value's only job is to be identical for every founding, and no reader may attach meaning
	 * to the number: with one event type in the world every score ties, ties are won by the sitting
	 * entry, and pool retention is therefore insertion order. The scale is set by the second type
	 * that lands, against this one.
	 */
	public static final int IMPORTANCE = 1;

	private CreatedSite() {
	}

	/**
	 * The event that {@code site} was founded, as {@code links} says who holds it.
	 *
	 * <p>The related list is DF's field order — builder, holder, site — deduplicated by {@link Event}
	 * where a civilization holds the site it built. A site with no maker lists no builder, which is
	 * the normal state of the seven creators that leave the field unset.
	 *
	 * @throws IllegalArgumentException if {@code site} names a maker and nothing holds it. That pair
	 *     is unrepresentable at a founding — every door that stamps a maker mints the site's
	 *     government and its {@code residence} link in the same block — so it means this was called
	 *     before the links were written, and the event that came out would name a builder and no
	 *     owner. A site nobody holds is otherwise an ordinary state (a ruin, a prehistoric cave), and
	 *     one with no maker is minted here without complaint
	 */
	public static Event of(EventId id, Site site, SiteLinks links) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(links, "links");

		List<EntityId> holders = links.holders(site.id());

		if (holders.isEmpty() && site.maker().isPresent()) {
			throw new IllegalArgumentException(site.id().display() + " was built by "
					+ site.maker().get().display() + " and nothing holds it, so its creation cannot "
					+ "be recorded yet: the founding writes the links before it mints the event, and "
					+ "an event minted above them names a builder and no owner forever (§59.11)");
		}

		List<SimId> related = new ArrayList<>(holders.size() + 2);
		site.maker().ifPresent(related::add);
		related.addAll(holders);
		related.add(site.id());

		return new Event(id, EventTypes.CREATED_SITE, site.foundedYear(), IMPORTANCE, related);
	}
}
