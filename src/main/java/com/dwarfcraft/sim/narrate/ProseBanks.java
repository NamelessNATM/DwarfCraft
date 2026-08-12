package com.dwarfcraft.sim.narrate;

import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * The sentence banks of §2.3, as data: a bank per event type <b>and</b> per register, one file each,
 * and nothing in Java naming one.
 *
 * <p>Same shape as {@code NounTables} one package over — a directory of authored sets under
 * {@code dwarfcraft/text}, namespaced by the <em>type</em> so a pack adding an event type ships its
 * prose beside it and never edits a DwarfCraft file.
 *
 * <table>
 *   <caption>Where a bank lives</caption>
 *   <tr><td>{@code event_prose/battle/book_art.txt}</td><td>battles, as an art book tells them</td></tr>
 *   <tr><td>{@code event_prose/battle.txt}</td><td>battles, told any other way</td></tr>
 * </table>
 *
 * <p><b>The register-specific bank wins; the type's own bank is what it widens to</b> (§S10.4). A
 * register with no bank of its own is the ordinary case — no pack will ever ship 26 forms times
 * every event type — and it is why "two accounts of one battle must not read identically" is
 * authoring depth rather than a requirement that every pairing exist. A type with no bank at all
 * has nothing to say, which the narrator renders as no sentences rather than as a placeholder.
 *
 * <p>A register is matched by its path alone, so {@code foo:chronicle} and {@code dwarfcraft:
 * chronicle} would read the same bank under a given type. Deliberate: the alternative folds a
 * namespace into a filename, and a pack that wants its own register can name it something of its
 * own.
 */
public record ProseBanks(String bankClass, TextSets sets) {
	/** The bank class for events: {@code dwarfcraft/text/event_prose/...}. */
	public static final String EVENT_CLASS = "event_prose";

	public ProseBanks {
		Objects.requireNonNull(bankClass, "bankClass");
		Objects.requireNonNull(sets, "sets");

		// A class is a path segment on disk, and a bad one resolves to a set nobody ships — which
		// is the one absence that is legal here, so it must not be reachable by typo.
		if (!bankClass.matches("[a-z0-9_]+")) {
			throw new IllegalArgumentException("prose bank class '" + bankClass
					+ "' is not a lowercase path segment");
		}
	}

	/** The event banks over {@code sets}. */
	public static ProseBanks forEvents(TextSets sets) {
		return new ProseBanks(EVENT_CLASS, sets);
	}

	/** Where {@code type}'s register-agnostic bank lives, whether or not anybody ships that file. */
	public Identifier setFor(Identifier type) {
		return Identifier.fromNamespaceAndPath(type.getNamespace(),
				bankClass + "/" + type.getPath());
	}

	/** Where {@code type}'s bank for {@code register} lives, whether or not anybody ships it. */
	public Identifier setFor(Identifier type, Identifier register) {
		return Identifier.fromNamespaceAndPath(type.getNamespace(),
				bankClass + "/" + type.getPath() + "/" + register.getPath());
	}

	/**
	 * The lines to narrate a {@code type} event in {@code register}, or empty if no pack ships
	 * either bank.
	 */
	public Optional<TextSet> bank(Identifier type, Identifier register) {
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(register, "register");

		return sets.get(setFor(type, register)).or(() -> sets.get(setFor(type)));
	}
}
