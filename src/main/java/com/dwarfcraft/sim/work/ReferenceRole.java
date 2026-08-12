package com.dwarfcraft.sim.work;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * In what capacity a work refers to something (§2.1). Ten roles, adopted from DF whole.
 *
 * <p><b>This enum is what makes a Chronicle not a data structure.</b> A chronicle is one work
 * referencing many events, each tagged {@link #CHAPTER}; a biography is one work with a
 * {@link #SUBJECT}. Neither is a class, a subtype or a flag on the record — the shape of a work is
 * the roles its references carry, which is why adding a kind of book costs no code.
 *
 * <p>An enum rather than a registry, unlike {@link ContentForm} beside it: a form is content a
 * civilization invents and a pack curates, while a role is the vocabulary the reference machinery
 * itself speaks. A pack adding an eleventh role would be adding one nothing reads.
 *
 * <h2>The role gate</h2>
 *
 * <p>What a work teaches is carried by its references, not by its form, and only references in
 * certain roles count toward the grant (§2.5). {@link #grantsKnowledge()} is that gate, and it is a
 * property of the role rather than a field on the reference for the reason the split exists at all:
 * whether being <em>mentioned in</em> a book teaches you anything is a fact about the capacity, not
 * about the particular book. A per-reference flag would let one composer mark a
 * {@link #CHARACTER} as teaching and another not, and the two works would then disagree about what
 * appearing in a story means.
 *
 * <p>The line is between what a work <em>asserts</em> and who happens to be in it. A work claims its
 * subject, the entries it recounts, the lesson it draws and the value it argues for; it does not
 * claim its narrator, its cast, its addressee, the writers it quotes, or the poem it carries. You
 * learn nothing about swordsmanship from being named in a ballad about a battle.
 */
public enum ReferenceRole implements StringRepresentable {
	/** What the work is about. */
	SUBJECT("subject", true),

	/** Who tells it. Not the author: an account may be narrated by someone who did not write it. */
	NARRATOR("narrator", false),

	/** Someone who appears in it. */
	CHARACTER("character", false),

	/** A writer the work refers to as a writer — quoted, answered, or disputed. */
	WRITER("writer", false),

	/** Who it is addressed to. A letter's whole point, and the one role a letter always carries. */
	RECIPIENT("recipient", false),

	/**
	 * One entry of a work that is a sequence of them. A chronicle's events and an anthology's poems
	 * are the same role: the work is a container and this is what is in it.
	 *
	 * <p>Grants, and it is the role that makes a chronicle worth reading: each chapter is an event
	 * the work asserts happened, which is exactly the shape of a thing you can come away believing.
	 */
	CHAPTER("chapter", true),

	/** What it says you should learn from it. Grants, since saying so is the whole of the role. */
	MORAL_LESSON("moral_lesson", true),

	/** A poem the work carries or is written around. */
	ASSOCIATED_POEM("associated_poem", false),

	/** A musical composition, likewise. */
	ASSOCIATED_MUSICAL_COMPOSITION("associated_musical_composition", false),

	/**
	 * A value the work argues for. The reference target of this role is a token rather than an
	 * entity (§2.1) — a work can be <em>about</em> an abstraction, and that is not a special case
	 * here but the ordinary reading of {@link ReferenceTarget.OfTopic}.
	 */
	VALUE_AGENDA("value_agenda", true);

	public static final Codec<ReferenceRole> CODEC = StringRepresentable.fromEnum(ReferenceRole::values);

	private final String id;
	private final boolean grantsKnowledge;

	ReferenceRole(String id, boolean grantsKnowledge) {
		this.id = id;
		this.grantsKnowledge = grantsKnowledge;
	}

	/**
	 * Whether a reference in this role counts toward what reading the work grants (§2.5).
	 *
	 * <p>The payload a granting reference carries lands with the knowledge tree, not here: a
	 * persisted field nothing reads is the defect §2.4 asks to be asserted against. This gate is
	 * derived from the role and persisted nowhere, so it can precede its payload without becoming
	 * one — and it is answerable for every role today, which is what the grant loop needs.
	 */
	public boolean grantsKnowledge() {
		return grantsKnowledge;
	}

	@Override
	public String getSerializedName() {
		return id;
	}
}
