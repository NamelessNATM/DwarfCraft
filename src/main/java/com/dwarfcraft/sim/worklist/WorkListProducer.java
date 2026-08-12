package com.dwarfcraft.sim.worklist;

import java.util.Collection;

/**
 * What fills one named list for one scope in one year (§A3).
 *
 * <p>A producer is registered against a list and is the only thing that fills it. It is asked once
 * per rebuild and answers from the scope and the durable state the scope exposes — never from a
 * membership set it kept from last year, because a remembered set is a set something has to be
 * removed from, and §A3's whole point is that nothing removes.
 *
 * <p>{@code year} is passed rather than read (§A2). A region catching up in year 40 must be told 40
 * while global history sits at 300, so a producer that consulted a current-year global would put
 * everyone promoted in the intervening 260 years onto a year-40 list.
 */
public interface WorkListProducer<T> {
	/** The list this fills. Two producers for one list is a registration error. */
	WorkListKey<T> produces();

	/**
	 * The members of that list in {@code scope} as of {@code year}. Order is the caller's to shuffle
	 * (§A5); duplicates and foreign types are rejected when the list is built.
	 */
	Collection<T> produce(WorkListScope scope, int year);
}
