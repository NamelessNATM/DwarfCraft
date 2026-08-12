package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * One thing a work is about, and in what capacity (§2.1).
 *
 * <p>References are the whole of a work's aboutness. There is no subject field, no chapter list and
 * no "is a biography" flag: a biography is a work carrying a {@link ReferenceRole#SUBJECT}, and a
 * chronicle is one carrying many {@link ReferenceRole#CHAPTER}s. That is what lets a form be
 * content rather than code (§2.1) and what will let a work teach something specific rather than
 * something its form implies (§2.5).
 *
 * <h2>The knowledge payload</h2>
 *
 * <p>{@code grant} is what reading this reference teaches (§2.5), and it lands here rather than on
 * the work because <b>what a work teaches is carried by its references, not by its form</b>. That
 * is the sentence the whole grant mechanism rests on, and it is what makes two Manuals about
 * different subjects grant different things — a field on {@link ContentForm} saying what Manuals
 * teach would delete it.
 *
 * <p>Absent is the ordinary case and is not a defect. A biography's {@link ReferenceRole#SUBJECT}
 * usually teaches nothing anyone can name a flag for; a work carries a payload when it is
 * <em>about</em> something the tree declares, which is what lets a book be the mechanism that
 * carries a specific piece of knowledge rather than one its form implies something about.
 *
 * <h2>The role gate is enforced twice, in two different senses</h2>
 *
 * <p>A payload on a role that does not grant is <b>rejected here</b>: it is a composer teaching
 * through the cast list, which is a bug at the moment the reference is built, and persisting it
 * would be the field-nothing-reads defect §2.4 asks to be asserted against. {@link #taught()} is the
 * other sense — the gate as a reader asks it, answering nothing for a reference whose role does not
 * assert what it names. The constructor makes one of its branches unreachable through this class's
 * own front door; it stays because a reference can also arrive off disk, where a pack's hand edit
 * is not this process's mistake to have prevented.
 */
public record ContentReference(ReferenceTarget target, ReferenceRole role,
		Optional<KnowledgeGrant> grant) {
	public static final Codec<ContentReference> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ReferenceTarget.CODEC.fieldOf("target").forGetter(ContentReference::target),
			ReferenceRole.CODEC.fieldOf("role").forGetter(ContentReference::role),
			KnowledgeGrant.CODEC.optionalFieldOf("grant").forGetter(ContentReference::grant))
			.apply(instance, ContentReference::new));

	public ContentReference {
		Objects.requireNonNull(target, "target");
		Objects.requireNonNull(role, "role");
		Objects.requireNonNull(grant, "grant");

		if (grant.isPresent() && !role.grantsKnowledge()) {
			throw new IllegalArgumentException(role.getSerializedName() + " reference to " + target
					+ " carries " + grant.get() + ", and that role does not grant (§2.5). A work "
					+ "teaches what it asserts, not who happens to be in it — move the payload to "
					+ "the role that claims the subject, or drop it");
		}
	}

	/** A reference that teaches nothing in particular: what it is about, and in what capacity. */
	public ContentReference(ReferenceTarget target, ReferenceRole role) {
		this(target, role, Optional.empty());
	}

	/**
	 * A reference that teaches {@code grant} to whoever reads the work.
	 *
	 * @throws IllegalArgumentException if {@code role} does not grant knowledge; see above
	 */
	public static ContentReference teaching(ReferenceTarget target, ReferenceRole role,
			KnowledgeGrant grant) {
		return new ContentReference(target, role,
				Optional.of(Objects.requireNonNull(grant, "grant")));
	}

	/**
	 * What reading this reference actually grants: its payload if its role asserts what it names,
	 * and nothing at all otherwise (§2.5).
	 *
	 * <p>The gate the reading path asks through, so that "only references in certain roles count"
	 * is one method rather than a condition every caller has to remember to write.
	 */
	public Optional<KnowledgeGrant> taught() {
		return role.grantsKnowledge() ? grant : Optional.empty();
	}

	@Override
	public String toString() {
		return role.getSerializedName() + " " + target + grant.map(g -> " (" + g + ")").orElse("");
	}
}
