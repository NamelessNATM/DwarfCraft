package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WorkId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One person having read one work (§2.5).
 *
 * <p><b>A membership fact, not an event.</b> There is no year on it and no count: the layer answers
 * "has this person read this work", and reading something twice is the same answer as reading it
 * once. That is the whole difference between this and {@link CopyEvent} beside it — copying is an
 * act the world remembers happening, and readership is a state somebody is in.
 *
 * <p>Both halves are references (§S2.1). A readership whose reader is now a tombstone stub and
 * whose work nothing resolves is still a readership, and is exactly what the canon layer counts: a
 * work is well known in a civilization because a great many people there once read it, most of
 * whom are long dead.
 */
public record Readership(FigureId reader, WorkId work) {
	public static final Codec<Readership> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("reader").forGetter(Readership::reader),
			SimIdCodecs.WORK.fieldOf("work").forGetter(Readership::work))
			.apply(instance, Readership::new));

	public Readership {
		Objects.requireNonNull(reader, "reader");
		Objects.requireNonNull(work, "work");
	}

	@Override
	public String toString() {
		return "Readership[" + reader.display() + " read " + work.display() + "]";
	}
}
