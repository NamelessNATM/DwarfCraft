package com.dwarfcraft.sim.value;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * A figure's initial personal value profile, derived rather than stored (§E5.1).
 *
 * <p>Parallel to {@link com.dwarfcraft.sim.ethics.PersonalEthics} and derived from nothing it
 * derives from: a separate scheme, a separate key space (§E1.2), and no line of this class reads a
 * stance or is read by one. The two look alike because they answer the same storage problem, not
 * because either is computed from the other — a method here that took an ethic would be the defect
 * §E1 names.
 *
 * <p><b>The inputs are {@code (id, race, worldSeed)} and there is nothing else in the digest</b>,
 * for the reasons given on {@code PersonalEthics}: everything else about a figure changes over
 * their life, and what they care about is not allowed to change because they changed jobs.
 *
 * <p><b>The profile is sparse, and that is the design rather than a saving.</b> Values are personal
 * (§E1.3), so a figure holds a handful of their own — but a personal profile covering every
 * registered type would sit above the culture tier for all of them, and §E6's chain would never
 * again report a cultural or civic answer for anybody. What is derived here is where this person
 * departs from the people around them; the rest of what they care about, they inherit by falling
 * through.
 *
 * <p><b>Each type is drawn from its own digest</b>, so adding a value type leaves every existing
 * figure's existing strengths untouched. Strengths come off {@link ValueStrength}'s fixed scale
 * rather than out of the loaded table, so nothing a datapack declares re-rolls a figure who already
 * had an answer.
 *
 * <p>This is the <em>initial</em> profile. Events write on top of it as claims (§E5.2); nothing
 * here reads them, and no result of this class is cached on a
 * {@link com.dwarfcraft.sim.figure.Figure}.
 *
 * <p>{@link #SCHEME} versions this independently of every other derivation in the mod. Changing it
 * re-rolls what everybody cares about in every world, at no migration cost, because none of it was
 * ever written down.
 */
public final class PersonalValues {
	/** Domain separator and version marker. Changing this re-rolls every figure everywhere. */
	static final String SCHEME = "dwarfcraft:personalvalues:1";

	/**
	 * One type in this many is held personally. Higher than
	 * {@link com.dwarfcraft.sim.ethics.PersonalEthics#OVERRIDE_ODDS} on purpose: an ethical
	 * override is a departure from what a figure's society sanctions and is meant to be rare, while
	 * having a few convictions of one's own is ordinary (§E1.3).
	 */
	public static final int HELD_ODDS = 8;

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	/** The number of strengths the scale can express, ends included. */
	private static final int RANGE = ValueStrength.MAX - ValueStrength.MIN + 1;

	private PersonalValues() {
	}

	/**
	 * The personal profile of §E4's chain for the figure {@code id} names. Cheap enough to call at
	 * realisation and not cheap enough to call per tick: it is a digest per registered value type,
	 * so a caller that needs it repeatedly should hold it for as long as it holds the figure — in a
	 * map keyed by id, never on the figure itself.
	 */
	public static ValueProfile derive(Values values, FigureId id, Identifier race, long worldSeed) {
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");

		Map<Identifier, Integer> held = new LinkedHashMap<>();

		for (Identifier type : values.ids()) {
			byte[] draw = draw(id.uuid(), race, worldSeed, type);

			if (holds(draw)) {
				held.put(type, strength(draw));
			}
		}

		return ValueProfile.of(ValueTier.PERSONAL, values, held);
	}

	/**
	 * How strongly this figure cares about one abstraction in their own right. Empty means they
	 * hold no position of their own and inherit one — which is the answer for most types, and also
	 * the answer for a type no pack registered.
	 */
	public static OptionalInt derive(Values values, FigureId id, Identifier race, long worldSeed,
			Identifier type) {
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(type, "type");

		if (values.type(type).isEmpty()) {
			return OptionalInt.empty();
		}

		byte[] draw = draw(id.uuid(), race, worldSeed, type);

		return holds(draw) ? OptionalInt.of(strength(draw)) : OptionalInt.empty();
	}

	/** Byte 0..7 of the digest decides whether this figure holds the type at all. */
	private static boolean holds(byte[] draw) {
		return Long.remainderUnsigned(word(draw, 0), HELD_ODDS) == 0;
	}

	/**
	 * Byte 8..15 decides how strongly, from the same digest — one hash per type, not two.
	 *
	 * <p>Uniform over the whole scale, {@link ValueStrength#NEUTRAL} included. A figure who holds a
	 * type personally at zero is not the same as one who never considered it: both resolve to
	 * indifference, from different tiers, and the tier is what legibility renders (see
	 * {@link ValueProfile}).
	 */
	private static int strength(byte[] draw) {
		return ValueStrength.MIN + (int) Long.remainderUnsigned(word(draw, 8), RANGE);
	}

	/**
	 * The digest for one figure's position on one abstraction. Strings are length-prefixed so that
	 * no two distinct {@code (race, type)} pairs can concatenate to the same bytes.
	 */
	private static byte[] draw(UUID uuid, Identifier race, long worldSeed, Identifier type) {
		byte[] raceBytes = race.toString().getBytes(StandardCharsets.UTF_8);
		byte[] typeBytes = type.toString().getBytes(StandardCharsets.UTF_8);

		return sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8 + 8 + 4 + raceBytes.length
				+ 4 + typeBytes.length)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.putLong(worldSeed)
				.putInt(raceBytes.length)
				.put(raceBytes)
				.putInt(typeBytes.length)
				.put(typeBytes)
				.array());
	}

	private static long word(byte[] digest, int offset) {
		long value = 0;

		for (int i = 0; i < 8; i++) {
			value = (value << 8) | (digest[offset + i] & 0xFFL);
		}

		return value;
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
