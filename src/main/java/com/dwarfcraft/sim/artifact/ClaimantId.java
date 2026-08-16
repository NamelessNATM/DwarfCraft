package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.util.StringRepresentable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Who holds a claim: one of the three kinds of claimant (Artifacts §4.1), as a key.
 *
 * <p>The kind is stored beside the uuid rather than derived from it, for the reason
 * {@link com.dwarfcraft.sim.id.SimIdCodecs#ANY} stores one: ids are hashes and a bare uuid does not
 * say which ledger it belongs to. Here it says something extra — <b>a family is keyed by its head</b>
 * (Artifacts §4.4), so a family claimant and a figure claimant hold the same uuid and differ in
 * nothing else. Which kind it is is what tells them apart, and it is the whole of what
 * {@link Claimants} encodes by having three lists instead of one.
 *
 * <p>Not a {@link com.dwarfcraft.sim.id.SimId}: that hierarchy is one type per ledger, and there is
 * no family ledger to be the third — minting a {@code FamilyId} would be deciding what the races
 * rework decides. This is the same posture {@link com.dwarfcraft.sim.claim.HolderId} takes for the
 * same reason, a step wider than the id types because the thing being named is not always a record.
 *
 * <h2>This is the one place the three lists are a switch</h2>
 *
 * <p>{@link #addedTo}, {@link #removedFrom} and {@link #of(Claimants)} are the whole mapping between
 * a claimant and the mirror on the record, and they are exhaustive over {@link Kind} — so a fourth
 * kind of claimant is a compile error in three places rather than a list somewhere that quietly
 * stops being read. Everything else asks these rather than reaching into a list by name.
 *
 * <p><b>It resolves nothing.</b> A claimant that is dead, culled or sitting in an unloaded region is
 * an ordinary claimant, and the id here answers the same either way (Artifacts §3.2, §3.3).
 */
public record ClaimantId(Kind kind, UUID uuid) {
	public static final Codec<Kind> KIND = StringRepresentable.fromEnum(Kind::values);

	public static final Codec<ClaimantId> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			KIND.fieldOf("kind").forGetter(ClaimantId::kind),
			UUIDUtil.CODEC.fieldOf("uuid").forGetter(ClaimantId::uuid))
			.apply(instance, ClaimantId::new));

	public ClaimantId {
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(uuid, "uuid");
	}

	/** A civilization: the claimant of regalia, and of anything it sanctifies. */
	public static ClaimantId of(CivId civilization) {
		return new ClaimantId(Kind.CIVILIZATION, civilization.uuid());
	}

	/** A figure, personally. */
	public static ClaimantId of(FigureId figure) {
		return new ClaimantId(Kind.FIGURE, figure.uuid());
	}

	/**
	 * The family {@code head} heads (Artifacts §4.4). Expressible and unproduced: no writer files a
	 * family claim, because deciding what a family is is the races rework's answer and not this
	 * system's. It exists here so that the mapping onto {@link Claimants#families()} is written down
	 * once, in the same switch as the other two, rather than invented later beside them.
	 */
	public static ClaimantId family(FigureId head) {
		return new ClaimantId(Kind.FAMILY, head.uuid());
	}

	/** Every claimant named by {@code mirror}, in the order the lists hold them. */
	public static List<ClaimantId> of(Claimants mirror) {
		Objects.requireNonNull(mirror, "mirror");
		List<ClaimantId> claimants = new ArrayList<>(mirror.size());

		for (CivId civilization : mirror.civilizations()) {
			claimants.add(of(civilization));
		}

		for (FigureId head : mirror.families()) {
			claimants.add(family(head));
		}

		for (FigureId figure : mirror.figures()) {
			claimants.add(of(figure));
		}

		return List.copyOf(claimants);
	}

	/** {@code mirror} with this claimant in it. Idempotent, because the lists are sets. */
	public Claimants addedTo(Claimants mirror) {
		Objects.requireNonNull(mirror, "mirror");

		return switch (kind) {
			case CIVILIZATION -> mirror.withCivilization(CivId.fromUuid(uuid));
			case FAMILY -> mirror.withFamily(FigureId.fromUuid(uuid));
			case FIGURE -> mirror.withFigure(FigureId.fromUuid(uuid));
		};
	}

	/**
	 * {@code mirror} without this claimant. What renouncing does to the record's side (Artifacts
	 * §3.2): the mirror is who wants the thing, and that somebody once did and stopped is on the
	 * claimant, which is where the whole account of a claim lives.
	 */
	public Claimants removedFrom(Claimants mirror) {
		Objects.requireNonNull(mirror, "mirror");

		return switch (kind) {
			case CIVILIZATION -> mirror.withoutCivilization(CivId.fromUuid(uuid));
			case FAMILY -> mirror.withoutFamily(FigureId.fromUuid(uuid));
			case FIGURE -> mirror.withoutFigure(FigureId.fromUuid(uuid));
		};
	}

	/** Whether {@code mirror} names this claimant — the record's half of the outward walk. */
	public boolean isIn(Claimants mirror) {
		return of(mirror).contains(this);
	}

	@Override
	public String toString() {
		return kind.getSerializedName() + ":" + uuid;
	}

	/** The three kinds of claimant, which are the three lists on {@link Claimants} (Artifacts §4.1). */
	public enum Kind implements StringRepresentable {
		CIVILIZATION("civilization"),
		/** A family, keyed by its head figure — see {@link ClaimantId#family}. */
		FAMILY("family"),
		FIGURE("figure");

		private final String name;

		Kind(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
