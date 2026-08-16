package com.dwarfcraft.sim.event;

import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.SimId;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Something that happened, as the world records it (§S6.2).
 *
 * <p>Global rather than region-scoped, for the reason everything else in §S6.2's table is: an event
 * is referenceable — a book is about one, an ethic shift is caused by one, a testimony is a belief
 * about one — and resolving a work's subject must never force-load the region the battle was fought
 * in.
 *
 * <h2>This is the record, not the account</h2>
 *
 * <p>What actually happened, once, with no holder attached. {@link com.dwarfcraft.sim.recall
 * .Testimony} is the other thing and is somebody's version of this one; the two are separate types
 * because the whole of §2.3's fallibility rests on a renderer that can reach the second and not the
 * first. Nothing on the narration path may name this package, and
 * {@code NarratorReadsNoRecordTest} is what refuses it.
 *
 * <h2>Related objects are a flat list, and that is the gate</h2>
 *
 * <p>Whoever was in it, wherever it happened, whichever civilization it happened to: figures, sites,
 * civs and artifacts in one list rather than a field per kind. §2.4's affiliation gate is three
 * membership tests over this list — the author's own id, an entity id, a site id — and a record with
 * a field per kind would make that three different questions asked three different ways, each able
 * to drift from the others.
 *
 * <p>The list carries no roles. Which slot of a battle somebody filled is {@link
 * com.dwarfcraft.sim.recall.EventShape}'s and is asked per believer, because a role is something
 * people disagree about and being present is not.
 *
 * <h2>Not persisted here</h2>
 *
 * <p><b>There is no codec on this record and no store behind it.</b> A persisted record carries a
 * {@code dataVersion} and a migration path, and both belong to the ledger that writes it — which
 * does not exist yet, and which nothing in this build produces events for. Shipping a codec now
 * would fix a disk layout before anything has written a byte to it, and shipping a version number
 * beside it would be a field nothing reads. The seam ({@link EventLog}) is what composition talks
 * to, so the store lands behind it without this record's readers noticing.
 *
 * @param id what points at this event: a work's subject, a shift's cause, a claim's topic
 * @param type what kind of thing happened — the id of an authored event shape, and what selects a
 *             noun table when this becomes a title
 * @param year when it happened. <b>Nothing in subject choice reads it</b>, deliberately: §2.4's gate
 *             is affiliation and not attendance, so an author writes about their people's wars from
 *             before they were born without anything permitting it
 * @param importance how much it mattered, as the ledger scores it. Composition ranks by this and
 *                   never computes it: what happened is the record's business, and a second scorer
 *                   would be a second opinion about the same event
 * @param related everyone and everywhere the event touched, in the order the ledger holds them
 */
public record Event(EventId id, Identifier type, int year, int importance, List<SimId> related) {
	public Event {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(type, "type");

		// Deduplicated in declaration order rather than sorted: a figure listed twice is one
		// participant, and the order is the ledger's own — a harvested cast list is drawn from it and
		// a shuffled list would retitle the same work on the next load (§S10.1).
		related = List.copyOf(new LinkedHashSet<>(Objects.requireNonNull(related, "related")));

		if (related.contains(id)) {
			throw new IllegalArgumentException(id.display() + " lists itself among the objects it "
					+ "touched; harvesting that list would make the event a character in its own "
					+ "story and, through a title that delegates to a participant, name it after "
					+ "itself");
		}
	}

	/** An event nothing was recorded as being part of. Ordinary: most of what happens touches noone. */
	public static Event of(EventId id, Identifier type, int year, int importance) {
		return new Event(id, type, year, importance, List.of());
	}

	/** Whether this event touched {@code object} — one of §2.4's three relatedness tests. */
	public boolean touched(SimId object) {
		return related.contains(Objects.requireNonNull(object, "object"));
	}

	@Override
	public String toString() {
		return "Event[" + id.display() + ", " + type + ", year " + year + ", importance " + importance
				+ ", " + related.size() + " related]";
	}
}
