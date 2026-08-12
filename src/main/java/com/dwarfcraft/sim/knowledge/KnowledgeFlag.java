package com.dwarfcraft.sim.knowledge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One thing that can be known — {@code philosophy.metaphysics.causation} (§2.5).
 *
 * <p><b>Discrete, not graded.</b> A reader either holds a flag or does not; there is no
 * proficiency, no partial understanding and no level. Knowledge in this game is what you can say to
 * someone, and a half-held fact is not a thing a conversation can be about.
 *
 * <p>A registry entry rather than an enum, for the reason {@link
 * com.dwarfcraft.sim.work.ContentForm} is one: what a civilization can know is content a pack
 * curates, and the tree is the shape of the files on disk — {@code knowledge/philosophy/metaphysics/
 * causation.json} <em>is</em> the branch, so no file declares the tree and no file can disagree
 * with it.
 *
 * <h2>Why the bit is written down</h2>
 *
 * <p>{@link #bit} is authored, not assigned at load. A grant persists as a mask (§2.5), so what bit
 * 3 of {@code medicine.surgery} means is a fact saved worlds already depend on. Derived from sort
 * order or file order, adding one flag would renumber the ones after it and silently rewrite what
 * every reader in the world knows and every book in it teaches. Authoring the bit costs a pack one
 * number per file and makes that class of breakage impossible: the loader fails on a bit used
 * twice, and a removed flag leaves a hole rather than shifting its neighbours.
 */
public record KnowledgeFlag(Identifier id, int bit) {
	public KnowledgeFlag {
		Objects.requireNonNull(id, "id");

		if (bit < 0 || bit >= KnowledgeCategory.CAPACITY) {
			throw new IllegalArgumentException(id + " declares bit " + bit + "; a category holds "
					+ KnowledgeCategory.CAPACITY + " flags (§2.5), so bits run 0.."
					+ (KnowledgeCategory.CAPACITY - 1) + ". Split the branch rather than widening it");
		}

		// Not lazy: a flag whose id has no branch above it is not a flag with a missing category, it
		// is a file in the wrong place, and the load is where that is cheap to say.
		KnowledgeCategory.of(id);
	}

	/** The codec for the file declaring {@code id}. The id is the filename, never the body. */
	public static Codec<KnowledgeFlag> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("bit").forGetter(KnowledgeFlag::bit))
				.apply(instance, bit -> new KnowledgeFlag(id, bit)));
	}

	/** The branch this flag hangs off, derived from the tree. */
	public KnowledgeCategory category() {
		return KnowledgeCategory.of(id);
	}

	/** This flag alone, as it sits in a mask. */
	public int mask() {
		return 1 << bit;
	}

	/** What a reference teaching exactly this fact carries (§2.5). */
	public KnowledgeGrant grant() {
		return new KnowledgeGrant(category(), mask());
	}

	/** The dotted form §2.5 writes flags in, for command output and prose. */
	public String token() {
		return id.getPath().replace('/', '.');
	}

	@Override
	public String toString() {
		return token() + " (bit " + bit + ")";
	}
}
