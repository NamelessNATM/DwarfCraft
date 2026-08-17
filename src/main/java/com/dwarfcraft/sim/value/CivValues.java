package com.dwarfcraft.sim.value;

import com.dwarfcraft.sim.id.CivId;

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
 * A civilization's value block, derived rather than stored (§S3.1.1, §S3.1.2).
 *
 * <p>DF's mint is a structure copy containing exactly one RNG call, and this is that call written
 * as a derivation. Per value its people declares:
 *
 * <ul>
 *   <li><b>No band</b> — the strength is the template's base, identical for every civilization of
 *       that people. A racial constant.
 *   <li><b>A band</b> — the strength is drawn uniformly inside it. Per-civ character.
 * </ul>
 *
 * <p>That is one field with an absent state doing both jobs, and it is the mechanism rather than an
 * optimisation of one — see {@link ValueDeclaration}. Nothing here asks whether a value was "rolled":
 * it asks the declaration for its band, which is the only record of the answer.
 *
 * <p><b>Derived because nothing overwrites it (O2).</b> A civ's block is written once at mint from
 * inputs that never change afterwards, so storing it would be storing a function of an id — the same
 * shape as {@link PersonalValues}, the derived natural-death year and
 * {@link com.dwarfcraft.sim.orientation.Orientations}. Two callers in two years get the same
 * answer without having talked to each other, and no save carries a civ's character.
 *
 * <p><b>The input is the {@link CivId} and nothing else.</b> §S3.1.2 names the pair {@code (civId,
 * worldSeed)}, and the seed is already inside the id: a {@link CivId} is derived from the world seed
 * and an ordinal, so the fifth civ of two worlds is two different ids and gets two different draws.
 * Taking the seed as a second parameter would make every caller obtain a value the id already
 * carries, for a distinction it cannot make.
 *
 * <p>The race is not in the digest either, for the same reason: a civilization's id is unique
 * across the world without it, and a people's contribution to what its civs care about is the
 * declarations this reads — not a term in the hash.
 *
 * <p><b>Each type is drawn from its own digest</b>, so a pack adding a value type leaves every
 * existing civilization's existing strengths untouched. A declaration naming a type no pack ships is
 * skipped rather than refused, which is what {@link ValueDeclarations} promises about the two tables
 * being separate reload listeners with no ordering between them.
 *
 * <p>{@link #SCHEME} versions this independently of every other derivation in the mod. Changing it
 * re-draws every civilization in every world, at no migration cost, because none of it was ever
 * written down.
 */
public final class CivValues {
	/** Domain separator and version marker. Changing this re-draws every civilization everywhere. */
	static final String SCHEME = "dwarfcraft:civvalues:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private CivValues() {
	}

	/**
	 * The entity tier of §E4's chain as one civilization fills it, over what {@code declarations} —
	 * its people's template — says about each value.
	 *
	 * <p>The tier is {@link ValueTier#ENTITY} rather than a civ-specific one because a civilization
	 * is one kind of thing to belong to and not a rung: a religion's profile would sit in the same
	 * slot, produced by its own generator, read by the same walk.
	 *
	 * <p>Complete over the declarations rather than sparse, unlike {@link PersonalValues}: this tier
	 * is the baseline a people's members inherit by falling through, so a type the template declares
	 * and this omitted would resolve to neutral for everybody in the civilization.
	 */
	public static ValueProfile derive(Values values, CivId id, ValueDeclarations declarations) {
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(declarations, "declarations");

		Map<Identifier, Integer> held = new LinkedHashMap<>();

		for (Identifier type : declarations.ids()) {
			if (values.type(type).isPresent()) {
				held.put(type, strength(id.uuid(), type, declarations.get(type).orElseThrow()));
			}
		}

		return ValueProfile.of(ValueTier.ENTITY, values, held);
	}

	/**
	 * How strongly this civilization holds one abstraction. Empty means its people declares no
	 * position on the type — or that no pack registers it — and its members inherit one from nowhere,
	 * which §E6 resolves to neutral.
	 */
	public static OptionalInt derive(Values values, CivId id, ValueDeclarations declarations,
			Identifier type) {
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(declarations, "declarations");
		Objects.requireNonNull(type, "type");

		if (values.type(type).isEmpty()) {
			return OptionalInt.empty();
		}

		return declarations.get(type)
				.map(declaration -> OptionalInt.of(strength(id.uuid(), type, declaration)))
				.orElseGet(OptionalInt::empty);
	}

	/**
	 * The base when the declaration bands nothing, and a uniform draw inside the band when it does.
	 *
	 * <p>The unbanded arm hashes nothing at all — a racial constant is not a draw that happens to
	 * land on the base, and computing it as one would make a retune of the scale move values a
	 * template pinned.
	 */
	private static int strength(UUID uuid, Identifier type, ValueDeclaration declaration) {
		return declaration.range()
				.map(band -> band.min()
						+ (int) Long.remainderUnsigned(draw(uuid, type), band.width()))
				.orElseGet(declaration::base);
	}

	/**
	 * The digest for one civilization's position on one abstraction. The type is length-prefixed so
	 * that no two ids can run together into the same bytes.
	 */
	private static long draw(UUID uuid, Identifier type) {
		byte[] typeBytes = type.toString().getBytes(StandardCharsets.UTF_8);

		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8 + 4 + typeBytes.length)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.putInt(typeBytes.length)
				.put(typeBytes)
				.array());

		long value = 0;

		for (int i = 0; i < 8; i++) {
			value = (value << 8) | (digest[i] & 0xFFL);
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
