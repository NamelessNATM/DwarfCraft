package com.dwarfcraft.sim.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * One literary form — a Chronicle, a Manual, a Letter (§2.1).
 *
 * <p><b>A registry entry rather than an enum, because a form is discoverable knowledge.</b> A
 * civilization has to invent the concept of a Chronicle before anyone in it can write one, so the
 * set of forms is content: 26 shipped from DF's own taxonomy, and a pack adds more by adding files.
 * An enum would put that taxonomy in Java, where a pack cannot reach it and where curating it down
 * is a code change.
 *
 * <p>What a form <em>is</em> lives here. What a work of that form <em>teaches</em> does not, and
 * must not: knowledge is carried by a work's references, never by its form (§2.5). Two Manuals
 * grant different things, and a field here saying otherwise would delete that.
 *
 * <p>{@link #titleSet()} is the flag match of §2.2 — which authored set this form draws its title
 * lines from. Absent is legal and load-bearing: a form with no set gets no title at all, and
 * letters and dialogs are shipped that way deliberately. It is a set <em>name</em>, not lines: the
 * lines are the text loader's business and are read on first use.
 *
 * <h2>The one thing a form decides about reading</h2>
 *
 * <p>{@link #bookkeepsReadership()} is the whole of it (§2.5). A form says whether having read
 * something in it is a fact the world writes down — and nothing else. It does not say what reading
 * one teaches, how much, or to whom: the payload is on the references, so two Manuals grant
 * different things and a Manual and a Chronicle about the same subject grant the same thing.
 *
 * <p>True unless a pack says otherwise, because the readable case is the ordinary one. False is for
 * writing nobody has a reading public for — a letter is addressed to one person and a dialog is a
 * record of a conversation, so counting their readers would put rows in the table for every scrap
 * anyone ever opened and would let a private note enter a civilization's canon.
 */
public record ContentForm(Identifier id, Optional<Identifier> titleSet, boolean readership) {
	public ContentForm {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(titleSet, "titleSet");
	}

	/** The codec for the file declaring {@code id}. The id is the filename, never the body. */
	public static Codec<ContentForm> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.optionalFieldOf("title_set").forGetter(ContentForm::titleSet),
				Codec.BOOL.optionalFieldOf("readership", true).forGetter(ContentForm::readership))
				.apply(instance, (titleSet, readership) -> new ContentForm(id, titleSet, readership)));
	}

	/**
	 * Whether reading a work of this form is recorded as a readership (§2.5). Never a statement
	 * about what was learned — that is carried by the work's references and is not gated here.
	 */
	public boolean bookkeepsReadership() {
		return readership;
	}

	/** A form nothing written in it is titled (§2.2). Not a defect and not an empty string. */
	public boolean isUntitled() {
		return titleSet.isEmpty();
	}

	/** For tooltips, title pages and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.content_form." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id + titleSet.map(set -> " (" + set + ")").orElse(" (untitled)")
				+ (readership ? "" : " (unread)");
	}
}
