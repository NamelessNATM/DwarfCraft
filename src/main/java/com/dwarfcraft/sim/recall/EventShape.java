package com.dwarfcraft.sim.recall;

import com.dwarfcraft.sim.narrate.EventAccount;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Which slots an event type has, and what a teller must know before they may speak each one.
 *
 * <p>Authored data, one file per event type, beside the sentence bank that reaches these slots by
 * name (§2.3). Until now the convention was a comment at the top of {@code event_prose/battle.txt}
 * saying which of {@code [NAME]}, {@code [FOE]} and {@code [SITE]} an account of a battle may bind;
 * a comment cannot be checked, and a bank whose lines reach for a fourth slot loses those lines in
 * silence. This is that comment made into something a loader can refuse.
 *
 * <p><b>The gate is why a knowledge pool changes what an author writes.</b> A slot with
 * {@code requires} is one only a teller holding that fact can name — war annals to name the other
 * side of a battle, lineage to name a king — so two scholars with the same belief about one event
 * write different accounts of it, and the less-read one writes the vaguer. Nothing implements that:
 * {@link EventAccount.Role} carries the flag and the narrator declines to draw a line reaching for a
 * slot the teller cannot fill.
 *
 * <p>An ungated slot is the ordinary case. A gate on every slot would make an unlearned teller
 * silent rather than vague, which is the failure §2.3 spends its bank depth avoiding.
 *
 * @param type the event type, taken from the file's own id — a type declared inside the file could
 *     disagree with where it lives, the way a declared knowledge tree could disagree with its
 *     directories (§2.5)
 */
public record EventShape(Identifier type, List<Slot> slots) {
	public EventShape {
		Objects.requireNonNull(type, "type");
		slots = List.copyOf(Objects.requireNonNull(slots, "slots"));
	}

	/** The layout of one file. The id comes from the path, so it is not a field. */
	public static Codec<EventShape> codec(Identifier type) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Slot.CODEC.listOf().validate(EventShape::wellFormed).optionalFieldOf("roles", List.of())
						.forGetter(EventShape::slots))
				.apply(instance, slots -> new EventShape(type, slots)));
	}

	/** The slot reached by {@code token}, or empty if this type has no such slot. */
	public Optional<Slot> slot(String token) {
		Objects.requireNonNull(token, "token");

		for (Slot slot : slots) {
			if (slot.token().equals(token)) {
				return Optional.of(slot);
			}
		}

		return Optional.empty();
	}

	/**
	 * Refused on the way in: a slot declared twice is a file that cannot say which gate it meant,
	 * and the second declaration would silently be the one that counted.
	 */
	private static DataResult<List<Slot>> wellFormed(List<Slot> slots) {
		Set<String> seen = new HashSet<>(slots.size());

		for (Slot slot : slots) {
			if (!seen.add(slot.token())) {
				return DataResult.error(() -> "event type declares the slot [" + slot.token()
						+ "] twice");
			}
		}

		return DataResult.success(slots);
	}

	/**
	 * One slot: the {@code [TOKEN]} a sentence reaches it through, and the fact a teller needs
	 * before they may name whoever is in it.
	 *
	 * @param requires the id of a knowledge flag (§2.5), or empty for a slot anybody who knows the
	 *     event happened can speak. An id rather than the flag itself because this is loaded by its
	 *     own listener, and reload listeners have no ordering between them — the tree is resolved
	 *     where the account is assembled, against the load that is actually current
	 */
	public record Slot(String token, Optional<Identifier> requires) {
		static final Codec<Slot> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				RoleTokens.CODEC.fieldOf("token").forGetter(Slot::token),
				Identifier.CODEC.optionalFieldOf("requires").forGetter(Slot::requires))
				.apply(instance, Slot::new));

		public Slot {
			EventAccount.requireRoleToken(token);
			Objects.requireNonNull(requires, "requires");
		}

		/** An ungated slot: everyone who has heard of the event can name whoever filled it. */
		public static Slot of(String token) {
			return new Slot(token, Optional.empty());
		}

		/** A slot only a teller holding the flag {@code requires} can speak. */
		public static Slot gated(String token, Identifier requires) {
			return new Slot(token, Optional.of(Objects.requireNonNull(requires, "requires")));
		}
	}
}
