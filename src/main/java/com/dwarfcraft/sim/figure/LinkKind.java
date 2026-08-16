package com.dwarfcraft.sim.figure;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * What one figure is to another. The type on a {@link Relationship}, and the thing that decides
 * which way round it is stored.
 *
 * <p><b>An enum rather than an {@link net.minecraft.resources.Identifier} or a datapack registry,
 * against the general preference for data-driven content.</b> A link kind is not content: the
 * marriage gate branches on {@link #MOTHER} and {@link #FATHER} to refuse a sibling, widowhood
 * branches on {@link #SPOUSE}, and the enrolment sweep asks whether a figure holds one. A kind
 * declared in JSON that no code could branch on would be a string nothing reads, and a kind
 * declared in JSON that code did branch on would be a registry whose entries were secretly
 * mandatory. The set is small, closed, and every member exists because something reads it.
 *
 * <h2>Direction, and why {@link #CHILD} is never stored</h2>
 *
 * <p>Some kinds are symmetric — a spouse's spouse is a spouse — and some are not. A symmetric link
 * is canonicalised by uuid order, which is what {@link Relationship} always did and is what makes
 * "A is a friend of B" and "B is a friend of A" one record rather than two that can disagree.
 *
 * <p>An asymmetric link canonicalises by direction instead: parentage is always stored as the child
 * naming the parent, so {@code (from = child, kind = MOTHER, to = mother)} is the only shape on
 * disk. {@link #CHILD} is what that same record reads as from the other end
 * ({@link Relationship#kindSeenBy}), and storing it would be storing the second copy — which could
 * then disagree, and which could not say <em>which</em> parent it inverted anyway. It is a way of
 * reading a link, not a way of writing one, and {@link #stored()} is false so that every write door
 * refuses it.
 *
 * <p>This is §5.2 of the births design: parentage lives in the link and the prose — <em>gave birth
 * to</em>, <em>sired</em>, <em>was born to</em> — is rendered from the kind at read time. One
 * record, three sentences.
 */
public enum LinkKind implements StringRepresentable {
	/** The subject's mother. Stored on the child, naming the parent. */
	MOTHER("mother"),

	/** The subject's father. Stored on the child, naming the parent. */
	FATHER("father"),

	/**
	 * The subject's child. Read-only: it is how a {@link #MOTHER} or {@link #FATHER} link reads from
	 * the parent's end, and never a record of its own.
	 */
	CHILD("child"),

	/** Married, both alive. Symmetric. */
	SPOUSE("spouse"),

	/**
	 * Married until one of them died (§3.4). Symmetric, and the survivor is eligible again — the
	 * widowhood pass converts rather than deletes, so the marriage stays in the record.
	 */
	DECEASED_SPOUSE("deceased_spouse"),

	/** Met and got on. Symmetric (§A4 stage 8). */
	FRIEND("friend"),

	/** Met and did not. Symmetric (§A4 stage 8). */
	RIVAL("rival");

	/** Persisted, so the names are frozen. */
	public static final Codec<LinkKind> CODEC = StringRepresentable.fromEnum(LinkKind::values);

	private final String serializedName;

	LinkKind(String serializedName) {
		this.serializedName = serializedName;
	}

	/**
	 * How this reads from the other end. {@code A's mother is B} inverts to {@code B's child is A}.
	 *
	 * @throws IllegalStateException for {@link #CHILD}, whose inverse is unknowable — a child link
	 *     cannot say whether the parent it points at is the mother or the father, which is exactly
	 *     why that direction is never the one stored
	 */
	public LinkKind inverse() {
		return switch (this) {
			case MOTHER, FATHER -> CHILD;
			case SPOUSE -> SPOUSE;
			case DECEASED_SPOUSE -> DECEASED_SPOUSE;
			case FRIEND -> FRIEND;
			case RIVAL -> RIVAL;
			case CHILD -> throw new IllegalStateException("a child link has no inverse: it cannot say "
					+ "which parent it would invert to, which is why parentage is stored on the child");
		};
	}

	/** Whether both ends read the same, in which case the pair is canonicalised by uuid order. */
	public boolean symmetric() {
		return switch (this) {
			case SPOUSE, DECEASED_SPOUSE, FRIEND, RIVAL -> true;
			case MOTHER, FATHER, CHILD -> false;
		};
	}

	/** Whether a record may be written under this kind. False for {@link #CHILD} alone. */
	public boolean stored() {
		return this != CHILD;
	}

	/** Whether this is a claim about descent, which the marriage gate refuses to marry across. */
	public boolean parental() {
		return this == MOTHER || this == FATHER;
	}

	@Override
	public String getSerializedName() {
		return serializedName;
	}
}
