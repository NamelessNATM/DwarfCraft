package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.name.Name;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * A civilization, and the years it stood (§A8.1).
 *
 * <p>Founding and fall are two dates on one record rather than a "fallen" flag, so "did this
 * civilization exist in year 40" is a comparison against the same record that answers "does it
 * exist now". A flag would answer only the second question, and answer it wrongly for every region
 * still catching up.
 */
public record Civilization(CivId id, Name name, Span span) {
	public static final Codec<Civilization> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.CIV.fieldOf("id").forGetter(Civilization::id),
			Name.CODEC.fieldOf("name").forGetter(Civilization::name),
			Span.CODEC.forGetter(Civilization::span))
			.apply(instance, Civilization::new));

	public Civilization {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(span, "span");
	}

	/** A civilization founded in {@code year} and still standing. */
	public static Civilization founded(CivId id, Name name, int year) {
		return new Civilization(id, name, Span.opened(year));
	}

	/** Whether it stood in {@code year}. */
	public boolean stoodIn(int year) {
		return span.contains(year);
	}

	/** This civilization, fallen in {@code year}. The record gains a date; nothing is deleted. */
	public Civilization fallen(int year) {
		return new Civilization(id, name, span.ending(year));
	}
}
