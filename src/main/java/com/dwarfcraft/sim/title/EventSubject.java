package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Something that happened, as a title subject — and the one subject that would rather be somebody
 * else (§2.2).
 *
 * <h2>The noun comes from the type</h2>
 * <em>the Attack</em>, <em>the Coup</em>, <em>the Betrayal</em>, <em>the Razing</em>, <em>the
 * Revolt</em>, <em>the Ransom</em> — drawn from this event type's noun table and from nowhere else.
 * <b>Never from however the event was narratively described elsewhere.</b> A sentence bank renders
 * one event as read by one knower in one year (§2.3); reusing its words here would make a title an
 * echo of one account of the event rather than a name for the event, and would make the title
 * change when the narrator did.
 *
 * <h2>Composite subjects delegate to a participant</h2>
 * On delegating, the event <b>discards its own noun entirely</b>, picks one related subject
 * uniformly — a figure who was there, the site it happened at, an artifact carried through it, a
 * faction — and asks that subject instead. Even odds normally, and <em>certain</em> for the many
 * event types with no noun of their own.
 *
 * <p>So a book about a battle is, about half the time, titled after a person who fought in it, the
 * fortress it happened at, or a sword that was there. The title approaches its subject sideways,
 * which is how real titles work and which no amount of template authoring would produce. It costs
 * one recursive call, because a participant is a {@link TitleSubject} like any other.
 *
 * <p><b>Generalise this well past books.</b> Any time something is named after a complex event,
 * naming it after a participant is usually better.
 *
 * <p>Participants are subjects rather than ids: resolving an id needs a ledger, and this class
 * would then need to know which ledger per kind of participant — the branch §2.2 is built to
 * delete. Whoever assembles the list has already resolved them. That list must not contain this
 * event; a cycle of events delegating to each other does not terminate, and nothing here can see
 * one.
 */
public record EventSubject(Identifier type, List<TitleSubject> participants, NounTables nouns)
		implements TitleSubject {
	/** The noun table class for events: {@code dwarfcraft/text/event_noun/<type>.txt}. */
	public static final String NOUN_CLASS = "event_noun";

	/** Percent chance of discarding an own noun in favour of a participant, when one exists. */
	private static final int DELEGATE_CHANCE = 50;

	public EventSubject {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(nouns, "nouns");
		participants = List.copyOf(participants);
	}

	public static EventSubject of(Identifier type, List<TitleSubject> participants, TextSets sets) {
		return new EventSubject(type, participants, NounTables.forClass(NOUN_CLASS, sets));
	}

	@Override
	public Binding titleSubject(Identifier form, RandomSource random) {
		Optional<Binding> own = nouns.noun(type, random);

		if (!participants.isEmpty()
				&& (own.isEmpty() || random.nextInt(100) < DELEGATE_CHANCE)) {
			return participants.get(random.nextInt(participants.size())).titleSubject(form, random);
		}

		// No noun and nobody to hand off to: a random noun, via the token that substitution loops
		// on. An event that leaves no trace of what it was still titles something (§2.2).
		return own.orElse(Binding.FALLBACK);
	}
}
