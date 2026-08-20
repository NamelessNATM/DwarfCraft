package com.dwarfcraft.sim.site;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;

/**
 * The site type ids this project has objects for (§59.4).
 *
 * <p>Ids only, in the shape {@link com.dwarfcraft.sim.name.NameTypes} uses: a site's type is
 * whatever its founder's {@link com.dwarfcraft.sim.race.CivTemplate#defaultSiteType} says, and there
 * is deliberately no table behind it. <b>Nothing here is a closed set</b> — a pack may declare a
 * type none of these names, and the allocator will mint it. These constants exist because the two
 * places that have to <em>recognise</em> a type — the terrain arm below and the cave refusal — must
 * spell it in one place.
 *
 * <p><b>Mapping DF's eleven types onto vanilla's village/outpost/stronghold is not done here and
 * must not be improvised here.</b> The changelog gives it its own entry pass; this entry records
 * DF's type and stops.
 *
 * <p><b>Race does not decide a type and never did (D9).</b> Entry 34's five-row race-to-type mapping
 * is a coincidence in vanilla's data — nine of DF's animal-person races share one template and all
 * found Towns. The template decides; the race is who founded it.
 */
public final class SiteTypes {
	/**
	 * What the dwarves found, as {@code civ_template/mountain.json} declares it. The one shipped type
	 * the allocator's terrain arm reads: a hall is the only site whose ground changes what it is
	 * (§59.4).
	 */
	public static final Identifier MOUNTAIN_HALL = DwarfCraft.id("mountain_hall");

	/** What the elves found, as {@code civ_template/forest.json} declares it. */
	public static final Identifier FOREST_RETREAT = DwarfCraft.id("forest_retreat");

	/** What the goblins found, as {@code civ_template/evil.json} declares it. */
	public static final Identifier DARK_FORTRESS = DwarfCraft.id("dark_fortress");

	/**
	 * The type no shipped template declares, and the only id here with no founder.
	 *
	 * <p><b>It exists so that reaching it fails loudly rather than quietly.</b> DF's cave arm is the
	 * kobold and animal-people adoption path — hidden, size 0, an added size drawn per site — and
	 * that arm is held with its trigger named. A pack that declares this type is asking for a
	 * mechanic that is not built, and {@link SiteAllocator} refuses rather than minting a cave-shaped
	 * nothing. Delete this constant when the adoption arm lands, not before.
	 */
	public static final Identifier CAVE = DwarfCraft.id("cave");

	/**
	 * A castle: DF's type 8, and the one type a site government reads (§59.8, §S3.5.1).
	 *
	 * <p><b>No shipped template declares it and the type-8 birth is out of scope for this entry</b> —
	 * it is a hardcoded-constant path alongside monuments, and the door that founds one is not built.
	 * The constant is here anyway because the arm that reads it is <em>not</em> out of scope: the
	 * government mint suppresses its position copy for a fortress seat, and that conditional belongs
	 * to the mint whatever built the site under it. Reproducing it now is the entry's instruction —
	 * the fortress arm is its own arm and is not to be smoothed into the general one — and a mint
	 * written without it is a mint that has to be reopened rather than called.
	 *
	 * <p>Unlike {@link #CAVE} this is not a refusal: a pack may declare it, {@link SiteAllocator}
	 * will mint it, and what it gets is a government with no offices.
	 */
	public static final Identifier FORTRESS = DwarfCraft.id("fortress");

	private SiteTypes() {
	}

	/**
	 * Whether a site of {@code type} is a fortress — the single bit a site contributes to the
	 * government derived over it (§59.8).
	 *
	 * <p><b>{@link #DARK_FORTRESS} is not one, and the name is the trap.</b> DF's DarkFortress is
	 * type 1 and its Fortress is type 8; the position copy is suppressed on 8 alone, so a goblin
	 * civilization's dark fortress inherits the full roster — warlord, lasher, snatcher, demon —
	 * exactly as a mountain hall does. A predicate written against the word rather than the type
	 * would quietly leave every goblin site government headless.
	 */
	public static boolean isFortress(Identifier type) {
		return FORTRESS.equals(type);
	}
}
