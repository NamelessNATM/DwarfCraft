package com.dwarfcraft.sim.seed;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Derivation of per-region simulation seeds.
 *
 * <p>A region's seed is a pure function of {@code (worldSeed, regionX, regionZ)}. Like
 * {@link com.dwarfcraft.sim.id.SimIds}, nothing is allocated from a counter and nothing is stored:
 * two workers asking for the same region get the same seed without talking to each other, and a
 * region that is generated, discarded and generated again gets its seed back.
 *
 * <p>Derived seeds are never persisted — they are recomputed on load. The only seed state that is
 * saved is the override map in {@link RegionSeedData}.
 *
 * <p>{@link #SCHEME} versions the derivation independently of the id scheme, so a change to one
 * does not invalidate the other. Changing it re-rolls every unpinned region in every existing save.
 */
public final class RegionSeeds {
	/** Domain separator and version marker. Changing this re-rolls every unpinned region. */
	static final String SCHEME = "dwarfcraft:regionseed:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private RegionSeeds() {
	}

	/**
	 * The seed for the region at {@code (regionX, regionZ)}, ignoring any override. Callers that
	 * must honour pins go through {@link RegionSeedData#seedFor}.
	 */
	public static long derive(long worldSeed, int regionX, int regionZ) {
		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 4 + 4)
				.put(SCHEME_BYTES)
				.putLong(worldSeed)
				.putInt(regionX)
				.putInt(regionZ)
				.array());

		long seed = 0;

		for (int i = 0; i < 8; i++) {
			seed = (seed << 8) | (digest[i] & 0xFFL);
		}

		return seed;
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
