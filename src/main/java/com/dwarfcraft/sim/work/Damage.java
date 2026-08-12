package com.dwarfcraft.sim.work;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/**
 * What a physical object has lost of the volume it holds (§2.1).
 *
 * <p><b>This replaces a stored page range, and is not a smaller version of one.</b> A range said
 * <em>pages 40 through 52</em>, which is a claim about a complete work someone sliced — and it went
 * wrong the moment that work was narrated to a different length, because the numbers in it were
 * coordinates into a text that no longer ran that far. What a torn book actually is, is this volume
 * with its front missing. That composes with a derived split: the ordinal says which volume, this
 * says what is gone, and the two answer correctly however long the narration currently runs.
 *
 * <p>It is also the more expressive of the two. A range cannot distinguish a book somebody tore
 * from a passage somebody chose to copy out, and those are different things a reader should be able
 * to tell apart (§2.5 — every state a player is affected by is inspectable). Nothing composes a
 * deliberate excerpt yet, so there is no kind here for one; when something does, it arrives as its
 * own kind rather than as damage that happens to be tidy.
 *
 * <p>How <em>much</em> is missing is not stored either. It is drawn from the work, the volume and
 * the end that is gone, so a given torn book loses the same pages every time it is opened without
 * anything having written the number down.
 */
public enum Damage implements StringRepresentable {
	/** Intact. The overwhelmingly common case, and what binding produces. */
	NONE("none"),

	/** The front is gone. On a first volume that takes the title page with it (§2.6). */
	OPENING("opening"),

	/** The end is gone: the work stops mid-account and does not resume. */
	ENDING("ending"),

	/** Both ends are gone, which is what survives of most things found in a ruin. */
	BOTH("both");

	public static final Codec<Damage> CODEC = StringRepresentable.fromEnum(Damage::values);

	// Over the wire only, where both ends are the same build: an ordinal is fine here and would not
	// be on disk, where reordering the constants would silently repair every torn book in the world.
	public static final StreamCodec<ByteBuf, Damage> STREAM_CODEC =
			ByteBufCodecs.VAR_INT.map(ordinal -> values()[ordinal], Damage::ordinal);

	private final String id;

	Damage(String id) {
		this.id = id;
	}

	/** Whether the front of this volume is missing. */
	public boolean lostOpening() {
		return this == OPENING || this == BOTH;
	}

	/** Whether the end of this volume is missing. */
	public boolean lostEnding() {
		return this == ENDING || this == BOTH;
	}

	public boolean isDamaged() {
		return this != NONE;
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
