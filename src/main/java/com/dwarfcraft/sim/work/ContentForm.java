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
 * lines from. Absent is legal and load-bearing: a form with no set gets no title at all, and letter
 * — the one shipped form declaring none — is shipped that way deliberately. It is a set
 * <em>name</em>, not lines: the lines are the text loader's business and are read on first use.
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
 *
 * <h2>The other thing a form decides, and the one it decides about writing</h2>
 *
 * <p>{@link #carriesValuesAgenda()} is §2.4's row: for 11 of the 26 forms an even coin adds a
 * second reference arguing the author's own strongest value. It sits here rather than in a Java set
 * beside the composer for the reason the registry exists at all — a pack adding a twenty-seventh
 * form has to be able to say whether works in it argue, and a set in code is a place it cannot
 * reach.
 *
 * <p>It says <em>whether</em> a work in this form may argue, never <em>what</em> it argues: the
 * value is the author's and is drawn from them (§2.4, {@link Agendas}). A field here naming a value
 * would make every essay in the world argue the same one.
 *
 * <p><b>False unless a pack says otherwise.</b> Eleven of the shipped 26 declare it, and the eleven
 * are DF's: its composer holds the membership as a 26-bit mask tested against the drawn form, and
 * the mask is short_story, novel, biography, autobiography, play, letter, essay,
 * comparative_biography, cultural_history, cultural_comparison and alternate_history. Read out
 * rather than reasoned about — the set is not the forms that read as argumentative (dialog is
 * outside it and letter is inside), so it was never a thing to infer from what a form is for.
 */
public record ContentForm(Identifier id, Optional<Identifier> titleSet, boolean readership,
		boolean valuesAgenda) {
	public ContentForm {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(titleSet, "titleSet");
	}

	/** The codec for the file declaring {@code id}. The id is the filename, never the body. */
	public static Codec<ContentForm> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.optionalFieldOf("title_set").forGetter(ContentForm::titleSet),
				Codec.BOOL.optionalFieldOf("readership", true).forGetter(ContentForm::readership),
				Codec.BOOL.optionalFieldOf("values_agenda", false).forGetter(ContentForm::valuesAgenda))
				.apply(instance, (titleSet, readership, valuesAgenda) ->
						new ContentForm(id, titleSet, readership, valuesAgenda)));
	}

	/**
	 * Whether reading a work of this form is recorded as a readership (§2.5). Never a statement
	 * about what was learned — that is carried by the work's references and is not gated here.
	 */
	public boolean bookkeepsReadership() {
		return readership;
	}

	/**
	 * Whether a work in this form may argue a value — one of §2.4's 11, or not (§2.4).
	 *
	 * <p>Permission, not certainty: the coin is the composer's and so is the value. A form this
	 * answers false for never carries a {@link ReferenceRole#VALUE_AGENDA} reference at all, which is
	 * what makes the row a property of the form rather than of how often anyone happened to roll.
	 */
	public boolean carriesValuesAgenda() {
		return valuesAgenda;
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
				+ (readership ? "" : " (unread)") + (valuesAgenda ? " (argues)" : "");
	}
}
