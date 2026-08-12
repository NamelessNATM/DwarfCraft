package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * The noun tables of one reference class, as data (§2.2): the words for what a thing <em>is</em>,
 * when a title is not going to use what it is called.
 *
 * <p>A class is a directory of authored sets under {@code dwarfcraft/text}, one file per type, named
 * by that type's id — so {@code dwarfcraft:fortress} in the {@code site_noun} class reads
 * {@code data/dwarfcraft/dwarfcraft/text/site_noun/fortress.txt}. The namespace comes from the type
 * rather than from the mod, so a datapack that adds a site type ships that type's nouns beside it
 * and never edits a DwarfCraft file.
 *
 * <p><b>Adding a type's nouns is adding a file.</b> There is no registry of tables here, nothing
 * validates that a type has one, and nothing in Java names a single table — that is the same
 * property {@code sim.text}'s loader has, held one level up.
 *
 * <p><b>A type with no file has no noun</b>, and that absence is meaningful rather than an error:
 * §2.2 hangs behaviour on it. Most event types have no noun of their own and are therefore
 * <em>certain</em> to delegate to a participant, which is exactly "ship no file for them".
 *
 * <p>A picked noun is stored as the set plus a key for the line, never as its text and never as
 * its position — see {@link Binding.OfNoun}.
 */
public record NounTables(String referenceClass, TextSets sets) {
	public NounTables {
		Objects.requireNonNull(referenceClass, "referenceClass");
		Objects.requireNonNull(sets, "sets");

		// A class is a path segment on disk. Validated because a bad one resolves to a set nobody
		// ships and would surface as "this type has no nouns" — the one absence that is legal here,
		// and so the one that must not be reachable by typo.
		if (!referenceClass.matches("[a-z0-9_]+")) {
			throw new IllegalArgumentException("noun table class '" + referenceClass
					+ "' is not a lowercase path segment");
		}
	}

	public static NounTables forClass(String referenceClass, TextSets sets) {
		return new NounTables(referenceClass, sets);
	}

	/** Where {@code type}'s nouns live, whether or not anybody ships that file. */
	public Identifier setFor(Identifier type) {
		return Identifier.fromNamespaceAndPath(type.getNamespace(),
				referenceClass + "/" + type.getPath());
	}

	/**
	 * A noun for {@code type}, uniform over its table, or empty if no pack ships one.
	 *
	 * <p>The pick happens before the caller decides whether it wants one — §2.2 has an event derive
	 * its own noun and then discard it on delegating. Cheap: a bounded draw and an index.
	 */
	public Optional<Binding> noun(Identifier type, RandomSource random) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(random, "random");

		return sets.get(setFor(type))
				.map(table -> new Binding.OfNoun(table.name(), key(table, random)));
	}

	/** Uniform over the table, stored by what the line says rather than by where it sits. */
	private static int key(TextSet table, RandomSource random) {
		return table.keyAt(random.nextInt(table.size()));
	}
}
