package com.dwarfcraft.sim.knowledge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * What reading something teaches: some flags of one category (§2.5).
 *
 * <p>A mask rather than a list of flag ids because this is the payload a reference carries and a
 * reader's pool stores — one {@code int} per category, OR-ed in on read. Knowledge is discrete and
 * a category holds {@link KnowledgeCategory#CAPACITY} flags, so a list would be the same
 * information at several times the size, in a record that will exist once per granting reference in
 * the world.
 *
 * <p>One category per grant, and no cross-category union: a reference that teaches surgery and
 * geometry carries two grants. Merging them would need a map, and a map is the pool's shape, not a
 * payload's — a grant is one addressed set of bits and stays that.
 *
 * <p>A grant that teaches nothing is rejected rather than tolerated. Reading is what makes a
 * reference count, and an empty payload on a granting role is a reference that means to teach
 * something and does not, which is indistinguishable from a role gate that failed.
 *
 * <p>Bits with no flag behind them are ordinary: a pack that removes a flag leaves books that grant
 * a bit nothing resolves, and that is a book about something nobody remembers rather than a defect
 * (§2.1). {@link KnowledgeFlags#granted} answers with what still exists.
 */
public record KnowledgeGrant(KnowledgeCategory category, int mask) {
	public static final Codec<KnowledgeGrant> CODEC = RecordCodecBuilder.create(instance -> instance
			.group(KnowledgeCategory.CODEC.fieldOf("category").forGetter(KnowledgeGrant::category),
					Codec.INT.fieldOf("mask").forGetter(KnowledgeGrant::mask))
			.apply(instance, KnowledgeGrant::new));

	public KnowledgeGrant {
		Objects.requireNonNull(category, "category");

		if (mask == 0) {
			throw new IllegalArgumentException(category + " grant carries no flags; a reference in a "
					+ "granting role teaches something (§2.5), and an empty payload cannot be told "
					+ "apart from a gate that never fired");
		}
	}

	/** Every flag named, which must share a category. */
	public static KnowledgeGrant of(KnowledgeFlag first, KnowledgeFlag... rest) {
		KnowledgeGrant grant = Objects.requireNonNull(first, "first").grant();

		for (KnowledgeFlag flag : rest) {
			grant = grant.union(flag.grant());
		}

		return grant;
	}

	/** Whether this grant teaches {@code flag}. */
	public boolean contains(KnowledgeFlag flag) {
		return category.equals(Objects.requireNonNull(flag, "flag").category())
				&& (mask & flag.mask()) != 0;
	}

	/**
	 * Both grants, which must address the same category.
	 *
	 * @throws IllegalArgumentException across categories. Two categories are two grants; see above.
	 */
	public KnowledgeGrant union(KnowledgeGrant other) {
		Objects.requireNonNull(other, "other");

		if (!category.equals(other.category())) {
			throw new IllegalArgumentException("cannot merge a " + category + " grant with a "
					+ other.category() + " one; a grant addresses one category (§2.5)");
		}

		return new KnowledgeGrant(category, mask | other.mask());
	}

	/** How many flags this grant teaches, whether or not the tree still declares them. */
	public int size() {
		return Integer.bitCount(mask);
	}

	@Override
	public String toString() {
		return category + " " + Integer.toBinaryString(mask);
	}
}
