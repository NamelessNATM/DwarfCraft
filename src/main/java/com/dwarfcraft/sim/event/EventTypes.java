package com.dwarfcraft.sim.event;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;

/**
 * The event type ids this project mints events under (§S6.2).
 *
 * <p>Ids only, in the shape {@link com.dwarfcraft.sim.site.SiteTypes} and
 * {@link com.dwarfcraft.sim.name.NameTypes} use, and <b>not a closed set</b>: {@link Event#type()}
 * is an {@link Identifier} resolved against no table, so a pack may narrate a type nothing here
 * names. These constants exist because a type a <em>mint</em> writes has to be spelled in one
 * place — the shape file, the noun table and the sentence bank are all keyed on it, and a literal
 * repeated at the mint is a fifth spelling that nothing checks.
 *
 * <p><b>An id here is not a promise that the type can be narrated.</b> Narration needs an authored
 * {@code event_shape} file and a sentence bank beside it, which is authoring work and is done per
 * type; a type with neither is minted, logged and referenced, and a narrator asked for an account
 * of one declines rather than inventing (§2.3). That is the ordinary state of a type whose mint
 * lands before its prose.
 */
public final class EventTypes {
	/**
	 * That a settlement was founded — DF's {@code history_event_created_sitest}, and the event every
	 * one of its seventeen founding paths mints in the same transaction as the site (§59.11).
	 *
	 * <p>Minted by {@link com.dwarfcraft.sim.site.CreatedSite}, which is the only thing that writes
	 * this id. No shape and no bank is authored for it yet — see the class note.
	 */
	public static final Identifier CREATED_SITE = DwarfCraft.id("created_site");

	private EventTypes() {
	}
}
