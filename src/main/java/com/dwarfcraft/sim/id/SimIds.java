package com.dwarfcraft.sim.id;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/**
 * Derivation of simulation ids.
 *
 * <p>An id is a pure function of the tuple that names it — a kind tag plus a parent id plus a local
 * ordinal — hashed with SHA-256. Nothing consults a counter, a registry or another
 * worker, so two workers generating figure 7 of the same region independently produce the same
 * {@link FigureId}, in any order, with no coordination and no merge step. Ordinals are local to a
 * region: each region owner counts from 0 in its own space.
 *
 * <p>{@link #SCHEME} is the derivation's data version. Any change to the hashed bytes changes every
 * id in every existing save, so it is a save-breaking migration, not a refactor: bump the scheme
 * string and write the migration.
 */
public final class SimIds {
	/** Domain separator and version marker for the derivation. Changing this invalidates all ids. */
	static final String SCHEME = "dwarfcraft:simid:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private SimIds() {
	}

	/**
	 * The id of {@code kind} with this uuid. Does not verify that anything ever derived it: an id is
	 * a hash and cannot be checked without the tuple behind it, so this rebuilds a reference someone
	 * else already holds rather than minting one.
	 *
	 * <p>The one place the kind byte is turned back into a type. Callers that know the kind at
	 * compile time name the concrete {@code fromUuid} instead — this exists for the two that
	 * genuinely do not, the {@link SimIdCodecs#ANY} decode and the debug command's argument.
	 */
	public static SimId of(IdKind kind, UUID uuid) {
		return switch (kind) {
			case REGION -> RegionId.fromUuid(uuid);
			case FIGURE -> FigureId.fromUuid(uuid);
			case SITE -> SiteId.fromUuid(uuid);
			case WORK -> WorkId.fromUuid(uuid);
			case EVENT -> EventId.fromUuid(uuid);
			case CIV -> CivId.fromUuid(uuid);
			case WAR -> WarId.fromUuid(uuid);
			case ARTIFACT -> ArtifactId.fromUuid(uuid);
			case GOVERNMENT -> GovernmentId.fromUuid(uuid);
			case DEITY -> DeityId.fromUuid(uuid);
			case SEAT -> SeatId.fromUuid(uuid);
		};
	}

	/**
	 * Derives the id of the {@code ordinal}-th record of {@code kind} owned by {@code parent}.
	 *
	 * <p><b>The parent is any id, not only a {@link RegionId}.</b> It was a region for as long as
	 * every derived record was a region's — a figure, a site, a piece of work all count from zero in
	 * their region's own space. A site government does not: it is minted with one founding of one
	 * site and numbered by how many governments that site has had, so the site is what names it
	 * ({@link GovernmentId}). Widening the parameter changes no bytes for any existing kind, because
	 * what is hashed was always the parent's uuid rather than the fact that it was a region's.
	 */
	static UUID derive(IdKind kind, SimId parent, long ordinal) {
		if (parent == null) {
			throw new IllegalArgumentException("a parent id is required to derive a " + kind);
		}

		if (ordinal < 0) {
			throw new IllegalArgumentException("local ordinal must be non-negative, got " + ordinal);
		}

		UUID owner = parent.uuid();
		return hash(ByteBuffer.allocate(SCHEME_BYTES.length + 1 + 8 + 8 + 8)
				.put(SCHEME_BYTES)
				.put(kind.tag())
				.putLong(owner.getMostSignificantBits())
				.putLong(owner.getLeastSignificantBits())
				.putLong(ordinal)
				.array());
	}

	/**
	 * Derives the id of the {@code ordinal}-th record of {@code kind} that {@code parent} holds under
	 * the name {@code qualifier}.
	 *
	 * <p><b>The qualifier is for the one thing a counter cannot name: a record whose identity comes
	 * partly out of a datapack.</b> A seat is one of an office of an entity (§60.1), and the office is
	 * an {@link net.minecraft.resources.Identifier} a roster declared — so no ordinal space over the
	 * parent alone can name it without a table saying which number the office was given, which is the
	 * stored counter this derivation exists to avoid.
	 *
	 * <p>The bytes are unambiguous without a length prefix because the qualifier is the only
	 * variable-width field and it sits between two fixed ones: sixteen bytes of parent uuid before
	 * it, eight bytes of ordinal after. Two different (parent, qualifier, ordinal) triples therefore
	 * cannot lay down the same buffer.
	 */
	static UUID derive(IdKind kind, SimId parent, String qualifier, long ordinal) {
		if (parent == null) {
			throw new IllegalArgumentException("a parent id is required to derive a " + kind);
		}

		if (qualifier == null || qualifier.isEmpty()) {
			throw new IllegalArgumentException("a " + kind + " is named by its parent and by a "
					+ "qualifier; an empty one would derive the id of the parent's ordinal space "
					+ "instead");
		}

		if (ordinal < 0) {
			throw new IllegalArgumentException("local ordinal must be non-negative, got " + ordinal);
		}

		UUID owner = parent.uuid();
		byte[] name = qualifier.getBytes(StandardCharsets.UTF_8);
		return hash(ByteBuffer.allocate(SCHEME_BYTES.length + 1 + 8 + 8 + name.length + 8)
				.put(SCHEME_BYTES)
				.put(kind.tag())
				.putLong(owner.getMostSignificantBits())
				.putLong(owner.getLeastSignificantBits())
				.put(name)
				.putLong(ordinal)
				.array());
	}

	/**
	 * Derives a region id, the root of the namespace. Regions cannot hang off a parent region, so
	 * they are named by their place in the world instead: same seed and same coordinates, same id.
	 */
	static UUID deriveRegion(long worldSeed, int regionX, int regionZ) {
		return hash(ByteBuffer.allocate(SCHEME_BYTES.length + 1 + 8 + 4 + 4)
				.put(SCHEME_BYTES)
				.put(IdKind.REGION.tag())
				.putLong(worldSeed)
				.putInt(regionX)
				.putInt(regionZ)
				.array());
	}

	/**
	 * Derives a world-scale id: one that hangs off the world rather than off a region.
	 *
	 * <p>A civilization spans regions and outlives them, so naming it by a region would make its
	 * identity depend on where it happened to be founded — and would break the moment its capital
	 * moved. It is named by the world and an ordinal instead, the same way a region is named by the
	 * world and a coordinate.
	 */
	static UUID deriveWorld(IdKind kind, long worldSeed, long ordinal) {
		if (ordinal < 0) {
			throw new IllegalArgumentException("ordinal must be non-negative, got " + ordinal);
		}

		return hash(ByteBuffer.allocate(SCHEME_BYTES.length + 1 + 8 + 8)
				.put(SCHEME_BYTES)
				.put(kind.tag())
				.putLong(worldSeed)
				.putLong(ordinal)
				.array());
	}

	private static UUID hash(byte[] input) {
		byte[] digest = sha256(input);
		long msb = readLong(digest, 0);
		long lsb = readLong(digest, 8);

		// RFC 9562 version 8 (custom) + IETF variant. Also guarantees a derived id can never equal
		// the nil uuid, so "unset" stays distinguishable from "derived".
		msb = (msb & 0xFFFF_FFFF_FFFF_0FFFL) | 0x0000_0000_0000_8000L;
		lsb = (lsb & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
		return new UUID(msb, lsb);
	}

	private static long readLong(byte[] bytes, int offset) {
		long value = 0;

		for (int i = 0; i < 8; i++) {
			value = (value << 8) | (bytes[offset + i] & 0xFFL);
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
