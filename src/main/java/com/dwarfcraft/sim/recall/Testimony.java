package com.dwarfcraft.sim.recall;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.narrate.EventAccount;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * One event as somebody has it: what kind of thing happened, and who they think filled which slot.
 *
 * <p>The asserted value of a {@link ClaimTypes#TESTIMONY} claim, and so an ordinary belief in every
 * respect (§S12.1) — it may be right, stale, secondhand or a lie, nothing here says which, and the
 * ledger will compose it over what everyone has heard the same way it composes a rumoured location.
 * That is the whole of why the narrator can be made fallible without anything implementing
 * fallibility: an account assembled from one of these is wrong exactly when the claim is.
 *
 * <p><b>There is no year in this record.</b> The year is the claim's {@code asOf} — the year of the
 * state of the world being asserted, which for an event is the year the holder believes it happened
 * in (D3). Putting one here would be a second date beside it, and a reader downstream would have to
 * decide which of the two an account was dated by. A holder who is wrong about when a battle was is
 * a claim with a wrong {@code asOf} and needs nothing else.
 *
 * <p><b>The roles are ids, not bindings.</b> What a participant is <em>called</em> is resolved at
 * display, per observer, by {@link Subjects} — the same discipline that keeps a title's subject
 * stored as meaning rather than as text (§S10.1). A testimony that named people in words would bake
 * one language into every belief in the world.
 *
 * <p>Which slots an event type has is not stated here either: that is {@link EventShape}, which is
 * authored. This record says only who a holder puts in the slots, so a pack that renames a slot
 * leaves old testimony pointing at a name nothing reaches, which narrates as an account that names
 * less — the same widening every other absence in this layer takes (§S10.4).
 *
 * @param type what kind of event the holder thinks it was, which is what selects the sentence bank
 * @param roles who they put in each slot, by the {@code [TOKEN]} a line reaches it through
 */
public record Testimony(Identifier type, Map<String, SimId> roles) {
	public static final Codec<Testimony> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("type").forGetter(Testimony::type),
			Named.CODEC.listOf().validate(Testimony::wellFormed).optionalFieldOf("roles", List.of())
					.forGetter(Testimony::named))
			.apply(instance, Testimony::of));

	public Testimony {
		Objects.requireNonNull(type, "type");
		roles = Map.copyOf(Objects.requireNonNull(roles, "roles"));
		roles.forEach((token, who) -> {
			EventAccount.requireRoleToken(token);
			Objects.requireNonNull(who, "who");
		});
	}

	/** An event somebody knows happened and can name nobody in. The commonest thing to hold. */
	public static Testimony of(Identifier type) {
		return new Testimony(type, Map.of());
	}

	/** This testimony with {@code who} in {@code role}, replacing whoever was in it. */
	public Testimony naming(String role, SimId who) {
		Map<String, SimId> named = new LinkedHashMap<>(roles);
		named.put(EventAccount.requireRoleToken(role), Objects.requireNonNull(who, "who"));

		return new Testimony(type, named);
	}

	/** Who this holder puts in {@code role}, or empty — which is most slots for most holders. */
	public Optional<SimId> who(String role) {
		return Optional.ofNullable(roles.get(Objects.requireNonNull(role, "role")));
	}

	/**
	 * This testimony as {@code holder}'s claim about {@code event}, dated by the year they believe
	 * it happened in.
	 *
	 * <p>The only way one of these reaches the world: filed first-hand through
	 * {@code ClaimLedger.hear}, or handed to {@code Hearing.hear} to be told to somebody, which is
	 * the door that also writes down who told them (§2.5). There is no store here and there must not
	 * be one — a second place testimony lived would be a belief the claim ledger could not compose.
	 */
	public Claim<Testimony> heldBy(EventId event, HolderId holder, int year) {
		Objects.requireNonNull(event, "event");
		Objects.requireNonNull(holder, "holder");

		return new Claim<>(ClaimTypes.TESTIMONY.about(event), this, year, holder);
	}

	@Override
	public String toString() {
		return "Testimony[" + type + ", " + new TreeMap<>(roles) + "]";
	}

	/** The roles as they go on disk: sorted, so an unchanged belief always encodes to like bytes. */
	private List<Named> named() {
		List<Named> named = new ArrayList<>(roles.size());

		new TreeMap<>(roles).forEach((role, who) -> named.add(new Named(role, who)));

		return named;
	}

	private static Testimony of(Identifier type, List<Named> named) {
		Map<String, SimId> roles = new LinkedHashMap<>(named.size());

		for (Named role : named) {
			roles.put(role.role(), role.who());
		}

		return new Testimony(type, roles);
	}

	/**
	 * Refused on the way in rather than fixed up: a slot named twice is a file two writers disagreed
	 * about, and keeping whichever was read second would put somebody in a battle on the strength of
	 * list order.
	 */
	private static DataResult<List<Named>> wellFormed(List<Named> named) {
		Set<String> seen = new HashSet<>(named.size());

		for (Named role : named) {
			if (!seen.add(role.role())) {
				return DataResult.error(() -> "testimony names the slot [" + role.role() + "] twice");
			}
		}

		return DataResult.success(named);
	}

	/** One slot, as it is written down. A pair rather than a map so the file has a stable order. */
	private record Named(String role, SimId who) {
		static final Codec<Named> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				RoleTokens.CODEC.fieldOf("role").forGetter(Named::role),
				SimIdCodecs.ANY.fieldOf("who").forGetter(Named::who))
				.apply(instance, Named::new));
	}
}
