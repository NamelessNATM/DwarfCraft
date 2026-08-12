package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

/**
 * Serialization for statements.
 *
 * <p>The asserted value's type is not known until the aspect has been read, so the whole record
 * dispatches on it: read the aspect, and the aspect supplies the codec for everything else. That
 * is the same mechanism that lets one ledger hold a position claim next to an identity claim
 * without either one knowing the other exists.
 */
public final class ClaimCodecs {
	/** The date field as of {@link ClaimLedgerData#DATA_VERSION} 2 — the year of the believed event. */
	private static final String YEAR_KEY = "asOf";

	/**
	 * What version 1 called the same field, when it meant the year the belief formed. Frozen: these
	 * bytes are on disk. The upgrade reads the old number as an event year, which is what it was in
	 * every case the sim actually wrote — the ethics log dated its claim by the shift inside it, and
	 * a first-hand claim's two dates are the same year.
	 */
	private static final String YEAR_KEY_V1 = "yearFormed";

	public static final Codec<HolderId.Kind> HOLDER_KIND =
			StringRepresentable.fromEnum(HolderId.Kind::values);

	public static final Codec<HolderId> HOLDER = RecordCodecBuilder.create(instance -> instance.group(
			HOLDER_KIND.fieldOf("kind").forGetter(HolderId::kind),
			UUIDUtil.CODEC.fieldOf("uuid").forGetter(HolderId::uuid))
			.apply(instance, HolderId::new));

	/**
	 * Any claim, of any aspect. Decoding yields a {@code Claim<?>} whose asserted value is already
	 * of the aspect's type — callers recover the parameter by asking for a subject they name
	 * themselves, which is what {@link ClaimLedger#belief} does.
	 */
	public static final Codec<Claim<?>> CLAIM = claimCodec(YEAR_KEY);

	/** The version 1 layout, frozen. Read only; nothing writes it. */
	public static final Codec<Claim<?>> CLAIM_V1 = claimCodec(YEAR_KEY_V1);

	/**
	 * A withdrawal. No aspect dispatch, because there is no value to type — which is exactly why a
	 * retraction is a separate record rather than a claim holding an empty one.
	 */
	public static final Codec<Retraction> RETRACTION = RecordCodecBuilder.create(instance -> instance.group(
			HOLDER.fieldOf("holder").forGetter(Retraction::holder),
			SimIdCodecs.ANY.fieldOf("about").forGetter(Retraction::about),
			Identifier.CODEC.fieldOf("aspect").forGetter(Retraction::aspectId),
			Codec.INT.fieldOf(YEAR_KEY).forGetter(Retraction::asOf))
			.apply(instance, Retraction::new));

	private ClaimCodecs() {
	}

	private static Codec<Claim<?>> claimCodec(String yearKey) {
		return ClaimTypes.CODEC.dispatch("aspect", Claim::aspect, aspect -> forAspect(aspect, yearKey));
	}

	/**
	 * The layout of a claim of one known aspect. Generic so that {@code asserted} is typed by the
	 * aspect's own codec rather than by a cast — this method is the single place the wildcard from
	 * {@link ClaimTypes#CODEC} is turned back into a type parameter, and it is sound because the
	 * aspect that supplied the codec is the aspect stored in the subject.
	 */
	private static <T> MapCodec<Claim<T>> forAspect(ClaimType<T> aspect, String yearKey) {
		return RecordCodecBuilder.mapCodec(instance -> instance.group(
				SimIdCodecs.ANY.fieldOf("about").forGetter(claim -> claim.subject().about()),
				aspect.codec().fieldOf("asserted").forGetter(Claim::asserted),
				Codec.INT.fieldOf(yearKey).forGetter(Claim::asOf),
				HOLDER.fieldOf("holder").forGetter(Claim::holder))
				.apply(instance, (about, asserted, asOf, holder) ->
						new Claim<>(aspect.about(about), asserted, asOf, holder)));
	}
}
