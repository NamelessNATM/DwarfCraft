package com.dwarfcraft.sim.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * A people: what a site's headcount is made of (§S3.1) and what tongue the names of its members are
 * composed in (§S10.1).
 *
 * <p><b>A registry entry rather than an enum, for the reason {@link
 * com.dwarfcraft.sim.work.ContentForm} is one.</b> Race is already an {@link Identifier} everywhere
 * it is stored — in a population pool, in a figure record, in the digest personality and ethics are
 * derived from — and nothing in Java branches on which race a thing is. An enum would be a Java-side
 * list of peoples a pack could not extend, standing behind ids that were never going to be closed.
 *
 * <p>The id is the resource path the entry was loaded from ({@code
 * data/<ns>/dwarfcraft/race/dwarf.json} is {@code <ns>:dwarf}) and is not a field, so a generated
 * race pack is indistinguishable from this one downstream (§S11.1).
 *
 * <p>{@link #language} is a name, not a table: the language may be one no pack ships, in which case
 * names in it render through the English fallback (§S10.4). That is why nothing here checks it — a
 * missing tongue is a legal, degrading state, and refusing to load over one would take out
 * population generation for the whole world.
 */
public record Race(Identifier id, Identifier language) {
	public Race {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(language, "language");
	}

	/** The codec for the file declaring {@code id}. The id is the filename, never the body. */
	public static Codec<Race> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("language").forGetter(Race::language))
				.apply(instance, language -> new Race(id, language)));
	}

	/** For tooltips, figure sheets and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.race." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id + " (" + language + ")";
	}
}
