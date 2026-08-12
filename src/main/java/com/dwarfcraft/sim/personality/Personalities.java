package com.dwarfcraft.sim.personality;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIds;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import java.util.UUID;

/**
 * Derivation of personality from identity (§S8.2).
 *
 * <p>A figure's temperament is a pure function of their {@link FigureId} and nothing else — not the
 * world seed, not the year, not what has happened to them. Nothing is stored and nothing is
 * allocated from a counter, exactly as in {@link SimIds} and
 * {@link com.dwarfcraft.sim.seed.RegionSeeds}: two callers asking about the same figure get the
 * same answer without talking to each other, a figure realised, evicted and realised again gets
 * their personality back, and a tombstone still has one because its id survived the stripping.
 *
 * <p><b>Each facet is derived independently</b>, from its own {@link Facet#key()}. Adding a facet
 * to the enum therefore leaves every existing facet of every existing figure untouched — the new
 * one simply starts having an answer. A derivation that drew all facets from one stream would
 * re-roll everybody's whole personality the day someone added a ninth axis, which would make the
 * enum effectively frozen.
 *
 * <p>{@link #SCHEME} versions this independently of the id scheme and the region seed scheme, so a
 * change to one does not invalidate the others. Changing it re-rolls every figure in every world.
 */
public final class Personalities {
	/** Domain separator and version marker. Changing this re-rolls every figure everywhere. */
	static final String SCHEME = "dwarfcraft:personality:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	/** {@link Facet#MAX} - {@link Facet#MIN} + 1: the number of values a facet can take. */
	private static final int RANGE = Facet.MAX - Facet.MIN + 1;

	private Personalities() {
	}

	/**
	 * The personality of the figure {@code id} names. Cheap enough to call at realisation and not
	 * cheap enough to call per tick: it is a handful of digests, so callers that need it every tick
	 * should hold it on the realised instance rather than re-deriving.
	 */
	public static Personality derive(FigureId id) {
		Objects.requireNonNull(id, "id");

		Facet[] facets = Facet.values();
		int[] values = new int[facets.length];

		for (int i = 0; i < facets.length; i++) {
			values[i] = facetValue(id.uuid(), facets[i]);
		}

		return new Personality(values);
	}

	/** One facet in isolation, for callers that need a single axis and not the whole temperament. */
	public static int derive(FigureId id, Facet facet) {
		Objects.requireNonNull(id, "id");
		return facetValue(id.uuid(), Objects.requireNonNull(facet, "facet"));
	}

	private static int facetValue(UUID uuid, Facet facet) {
		byte[] key = facet.key().getBytes(StandardCharsets.US_ASCII);
		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8 + key.length)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.put(key)
				.array());

		long draw = 0;

		for (int i = 0; i < 8; i++) {
			draw = (draw << 8) | (digest[i] & 0xFFL);
		}

		return Facet.MIN + (int) Long.remainderUnsigned(draw, RANGE);
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
