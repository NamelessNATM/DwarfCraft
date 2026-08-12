package com.dwarfcraft.sim.title;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

/**
 * One implementation per nameable type. Returns the binding for a {@code [NAME]} slot (§2.2).
 *
 * <p><b>This interface is the whole of what A3 buys.</b> The property §2.2 puts above all others is
 * that adding a nameable type costs one method and adding a title style costs no code at all; the
 * second half is the text sets, and this is the first. Whatever generates a title asks a
 * {@code TitleSubject} for a {@link Binding} and never learns whether it was handed a person, a
 * place or a battle — so a caller that switches on the kind of thing it is naming, or that reaches
 * past this interface for a name it knows is in there, has spent the property.
 *
 * <p>{@code form} is the content form being titled ({@code dwarfcraft:book_art} and friends —
 * an {@link Identifier}, because forms are data). No shipped subject reads it yet. It is in the
 * signature because register is a property of the pairing and not of the subject: an instruction
 * manual and a poem about the same fortress have every reason to name it differently, and adding
 * that later must not be a change to every implementation's signature.
 *
 * <p>Implementations draw from {@code random} and from nothing else, so the same seed rebuilds the
 * same title. They may also delegate to another subject entirely — see {@link EventSubject}.
 */
@FunctionalInterface
public interface TitleSubject {
	/** The binding for the {@code [NAME]} slot of a work of {@code form}. Never null. */
	Binding titleSubject(Identifier form, RandomSource random);
}
