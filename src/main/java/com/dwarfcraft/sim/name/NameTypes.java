package com.dwarfcraft.sim.name;

import com.dwarfcraft.DwarfCraft;

import net.minecraft.resources.Identifier;

/**
 * The name type ids this project has objects for (§S10.7).
 *
 * <p>Ids only. What each one <em>does</em> is {@link NameType}, loaded from
 * {@code dwarfcraft/name_type} — these constants exist so the code that asks for a kind of name
 * spells it in one place, the way {@code Deeds} does for counters. A pack may declare more; nothing
 * here is a closed set.
 *
 * <p><b>DF has 55 name types and we adopt its classes, not its roster (§S10.7).</b> Monument, vault,
 * dungeon and the rest are objects this game does not have, and a row for one would be a rate nobody
 * draws.
 *
 * <p><b>A name type is not a category (§S10.7).</b> The two are independent ids: this one selects the
 * grammar body, and the category — played here by {@code PaletteSet} — selects which word table a
 * slot draws from and never a probability. Neither derives from the other, which is why no constant
 * here names a palette.
 */
public final class NameTypes {
	/**
	 * What a person's name is a name of. Frozen: it is stored on every figure record, and interned
	 * per row in the tombstone ledger, so this is a save-compatibility constant and not a label.
	 * Class A — the object is a figure, the id is {@code person}, and the mismatch stays.
	 */
	public static final Identifier PERSON = DwarfCraft.id("person");

	/**
	 * A settlement's own name. Class A, which is §S10.7's correction: a site takes the bare compound —
	 * <em>Ironfist</em> — and the descriptive form belongs to the polity that owns it, never to the
	 * settlement. Every place-name example written before that correction reads the wrong way round.
	 */
	public static final Identifier SITE = DwarfCraft.id("site");

	/** Class B: either shape, and both together, a third of the time each. */
	public static final Identifier ARTIFACT = DwarfCraft.id("artifact");

	/** Class C: the full descriptive form — <em>The Lost Door</em>. */
	public static final Identifier REGION = DwarfCraft.id("region");

	/**
	 * What a monster's name is a name of (§S10.7, §S10.10).
	 *
	 * <p><b>The one id here with no row in the grammar table, deliberately.</b> A beast's shape comes
	 * from {@link Epithets}, which draws a compound first and then layers the descriptive form onto it
	 * or wipes it — §S10.10's second grammar. A row would answer the same question a second time and
	 * quietly disagree; {@code NameGrammarLoaderTest} asserts the absence rather than leaving it to
	 * whoever next adds a file to the directory.
	 */
	public static final Identifier BEAST = DwarfCraft.id("beast");

	/**
	 * Class C, and its flagship object. <b>The live consumer is {@code CivFounder}</b> (T3.1): every
	 * founding civilization is named through this row, in the tongue of the people that founded it.
	 * §S10.17's note that class C could not be exercised by the object it was written for is closed.
	 */
	public static final Identifier CIVILIZATION = DwarfCraft.id("civilization");

	private NameTypes() {
	}
}
