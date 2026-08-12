package com.dwarfcraft.sim.knowledge;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * A branch of the knowledge tree — {@code philosophy.metaphysics}, {@code medicine.surgery} (§2.5).
 *
 * <p>A category is not a thing anyone can know. It is the unit a {@link KnowledgeGrant} is
 * addressed to: what a reader holds is a set of bits per category, so the category is what decides
 * which 32 flags one {@code int} is talking about. That is the whole of its job, which is why it is
 * derived from where a flag sits in the tree rather than declared in a file of its own — a
 * separately declared category could disagree with the tree, and there is nothing a category could
 * say that the tree does not already.
 *
 * <p>{@link #CAPACITY} is why the tree has branches at all. A flat namespace would need a bitset
 * per reader and a stable index across every flag ever shipped; a branch of at most 32 keeps the
 * payload an {@code int} and keeps bit stability a local question — adding a flag to
 * {@code medicine.surgery} cannot move a bit in {@code philosophy.logic}.
 */
public record KnowledgeCategory(Identifier id) {
	public static final Codec<KnowledgeCategory> CODEC =
			Identifier.CODEC.xmap(KnowledgeCategory::new, KnowledgeCategory::id);

	/**
	 * How many flags one category can hold: the width of the mask a grant carries.
	 *
	 * <p><b>A documented property of the data format, not an implementation detail that leaked.</b>
	 * The mask is an {@code int} because a branch is bounded; a branch is not bounded because the
	 * mask happens to be an {@code int}. A pack may put 32 flags under one branch and no more, and
	 * the 33rd is refused by name with the fix in the message ({@link KnowledgeFlags}) rather than
	 * dropped — a hard cap on a data-driven registry is one a pack will eventually meet, and meeting
	 * it silently is what would make it a defect.
	 */
	public static final int CAPACITY = Integer.SIZE;

	public KnowledgeCategory {
		Objects.requireNonNull(id, "id");
	}

	/**
	 * The category {@code flag} hangs off: everything above its last path segment.
	 *
	 * @throws IllegalArgumentException if {@code flag} sits at the root. A flag with no branch above
	 *         it has no category to be granted in, and inventing one would give every such flag the
	 *         same 32 bits to fight over.
	 */
	static KnowledgeCategory of(Identifier flag) {
		String path = flag.getPath();
		int split = path.lastIndexOf('/');

		if (split < 0) {
			throw new IllegalArgumentException(flag + " is a knowledge flag at the root of the tree; "
					+ "a flag is granted in a category (§2.5), so it must sit under one — "
					+ "knowledge/<category>/<flag>.json");
		}

		return new KnowledgeCategory(
				Identifier.fromNamespaceAndPath(flag.getNamespace(), path.substring(0, split)));
	}

	/** The dotted form §2.5 writes categories in, for command output and prose. */
	public String token() {
		return id.getPath().replace('/', '.');
	}

	@Override
	public String toString() {
		return token();
	}
}
