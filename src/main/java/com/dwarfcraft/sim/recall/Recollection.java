package com.dwarfcraft.sim.recall;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.narrate.EventAccount;
import com.dwarfcraft.sim.narrate.EventNarrator;
import com.dwarfcraft.sim.title.Binding;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One holder's version of an event, assembled out of what they believe (§2.3, §S12).
 *
 * <p><b>This is the door between the record and the page, and it only opens one way.</b> An
 * {@link EventNarrator} renders an {@link EventAccount} and cannot fetch one; this is where an
 * account comes from, and it reads the belief ledger and nothing else. There is no path from a
 * rendered sentence back to what actually happened, which is the property {@code
 * NarratorReadsNoRecordTest} holds in place — DF's legends narrator is omniscient because its
 * renderer reads the event log, and a renderer that cannot reach the log cannot be.
 *
 * <p>It follows that stale, secondhand and mistaken accounts are not features anybody implements.
 * A holder who heard an old version holds an old claim; a holder who has heard nothing composes
 * over the global prior, which is what everyone has heard and is as capable of being wrong as they
 * are (§S12.1b); a holder who was told the wrong name holds the wrong id. Each of those comes out
 * of {@link #recall} as an ordinary account, and the page it produces is wrong in exactly the way
 * its holder is.
 *
 * <h2>The year is the holder's, not the world's</h2>
 *
 * <p>An account is dated by its claim's {@code asOf} — the year that holder believes the thing
 * happened in (D3). Two holders who heard the same news a decade apart are not thereby dated a
 * decade apart; a holder who was told the wrong year is, and their book says so.
 *
 * <h2>What the knowledge pool is not doing here</h2>
 *
 * <p>{@link #recall} does not take a {@link KnowledgePool}, and an account is the same for two
 * holders who believe the same things. The gates ride on the account
 * ({@link EventAccount.Role#requires}) and are applied where the sentence is drawn, so the pool
 * enters once, at narration, rather than twice. Two authors with different pools still write
 * different accounts of one event — the less-read one draws only the lines that name what they can
 * name — and there is one implementation of the rule rather than two that can disagree.
 *
 * <p>Cheap and stateless: it holds the two datapack tables and the resolver, and the ledger arrives
 * per call. Server thread only, like everything that reads a ledger.
 */
public final class Recollection {
	private final EventShapes shapes;
	private final KnowledgeFlags flags;
	private final Subjects subjects;

	/**
	 * @param shapes which slots each event type has, and their gates — the current datapack load
	 * @param flags the knowledge tree of the same load, for resolving those gates
	 * @param subjects how this caller turns a participant id into something nameable
	 */
	public Recollection(EventShapes shapes, KnowledgeFlags flags, Subjects subjects) {
		this.shapes = Objects.requireNonNull(shapes, "shapes");
		this.flags = Objects.requireNonNull(flags, "flags");
		this.subjects = Objects.requireNonNull(subjects, "subjects");
	}

	/**
	 * {@code event} as {@code knower} has it, or empty if they have nothing to say about it.
	 *
	 * <p>Empty is the ordinary answer for most holders about most events: they never witnessed it,
	 * nobody told them, and common knowledge has not reached the subject either. A caller renders
	 * that as an event the author does not write about — not as an empty page, and not by falling
	 * back to the record.
	 *
	 * <p>Pass {@link HolderId#common()} to assemble what everyone has heard, which is the account a
	 * caller wants when nobody in particular is telling it.
	 */
	public Optional<EventAccount> recall(EventId event, HolderId knower, ClaimLedger beliefs) {
		Objects.requireNonNull(event, "event");
		Objects.requireNonNull(knower, "knower");
		Objects.requireNonNull(beliefs, "beliefs");

		Optional<Claim<Testimony>> held = beliefs.belief(knower, ClaimTypes.TESTIMONY.about(event));

		if (held.isEmpty()) {
			return Optional.empty();
		}

		Claim<Testimony> claim = held.get();
		Testimony testimony = claim.asserted();

		return Optional.of(new EventAccount(event, testimony.type(), claim.asOf(),
				rolesOf(testimony)));
	}

	/**
	 * The slots this testimony fills, in the order the event type declares them.
	 *
	 * <p>Walked from the shape rather than from the testimony, so the file that says what a battle
	 * has is the file that decides. A testimony naming a slot the type does not declare is dropped
	 * — a pack renamed or removed it, and the honest reading of a belief about a slot that no longer
	 * exists is an account that does not mention it.
	 */
	private List<EventAccount.Role> rolesOf(Testimony testimony) {
		Optional<EventShape> shape = shapes.shape(testimony.type());

		if (shape.isEmpty()) {
			// A type nothing declares slots for is not an error: the account still carries its year
			// and its type, and the bank's slot-free lines are what tells it.
			return List.of();
		}

		List<EventAccount.Role> roles = new ArrayList<>(shape.get().slots().size());

		for (EventShape.Slot slot : shape.get().slots()) {
			Optional<SimId> who = testimony.who(slot.token());

			if (who.isEmpty()) {
				continue;
			}

			Optional<Binding> binding = subjects.binding(who.get());

			if (binding.isEmpty()) {
				continue;
			}

			role(slot, binding.get()).ifPresent(roles::add);
		}

		return roles;
	}

	/**
	 * One slot as a role, or empty when its gate names a flag this datapack load does not declare.
	 *
	 * <p>Fails closed. An unresolvable gate is a pack that removed the fact this slot was reserved
	 * for, and a teller cannot be said to hold a fact the world no longer has — treating it as
	 * ungated would open a slot that was authored as privileged the moment a pack was uninstalled.
	 * The account names one fewer person, which is the widening every other absence here takes.
	 */
	private Optional<EventAccount.Role> role(EventShape.Slot slot, Binding binding) {
		if (slot.requires().isEmpty()) {
			return Optional.of(EventAccount.Role.of(slot.token(), binding));
		}

		Optional<KnowledgeFlag> gate = flags.flag(slot.requires().get());

		return gate.map(flag -> EventAccount.Role.gated(slot.token(), binding, flag));
	}
}
