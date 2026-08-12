package com.dwarfcraft.sim.narrate;

import com.dwarfcraft.sim.knowledge.KnowledgePool;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Renders one event as sentences, as one knower held it, in one register (§2.3).
 *
 * <h2>Not a book feature</h2>
 *
 * <p>An event-to-sentence renderer is wanted by rumours, dialogue, legends and books alike, so
 * nothing book-shaped appears in this signature and nothing in this package may import
 * {@code sim.work}. §2.3 sketches the register as a {@code ContentForm}; it is an
 * {@link Identifier} here for the same reason {@code TitleSubject}'s is — a form is data, a
 * dialogue register is not a form at all, and a narrator that took one could not be called by the
 * three consumers that have no books in them. Books do not ship until this does, and they do not
 * own it.
 *
 * <h2>The narrator is not omniscient</h2>
 *
 * <p>DF's legends narrator reads the event log. This one reads an {@link EventAccount} — one
 * knower's version — and a {@link KnowledgePool} that decides which of its slots that knower can
 * speak. Stale and secondhand wrongness are then not features anybody implements: they are what
 * comes out of the ordinary path when the account handed in is stale or thin.
 */
@FunctionalInterface
public interface EventNarrator {
	/**
	 * {@code account} as sentences, one {@link Component} per sentence.
	 *
	 * <p><b>Empty is a legal answer</b>, and callers must render it as silence rather than as a
	 * blank line: an event type no pack ships a bank for has nothing to say about itself, exactly
	 * as a form matching no title set gets no title (§2.2). A caller that turns absence into
	 * {@code ""} has deleted that.
	 *
	 * @param account the event as this knower holds it, already resolved (see {@link EventAccount})
	 * @param knower what they know, which decides which slots of the account they can speak
	 * @param year the year they are speaking in, never a global (§A2). Together with the account's
	 *     own year this is how long ago it was to them
	 * @param register the register to speak in — a content form, a dialogue mood, a rumour's tone
	 * @throws IllegalArgumentException if {@code year} precedes the year the account is of; nobody
	 *     narrates an event they believe has not happened yet
	 */
	List<Component> narrate(EventAccount account, KnowledgePool knower, int year,
			Identifier register);
}
