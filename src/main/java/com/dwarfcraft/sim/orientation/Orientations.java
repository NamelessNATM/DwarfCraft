package com.dwarfcraft.sim.orientation;

import com.dwarfcraft.sim.id.FigureId;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import java.util.UUID;

/**
 * Derivation of orientation from identity against a people's declared odds (§C1).
 *
 * <p>A figure's orientation is a pure function of their {@link FigureId} and their race's
 * {@link OrientationOdds}. Nothing is written at mint, nothing is written the first time the answer
 * is asked for, and no save contains one — the same shape as
 * {@link com.dwarfcraft.sim.personality.Personalities} and the derived natural-death year. Two
 * callers asking in different years get the same answer without having talked to each other, and a
 * figure evicted and realised again gets theirs back.
 *
 * <p><b>The world seed is already inside the identity.</b> A {@link FigureId} is derived beneath a
 * region id, which is derived from the world seed and the region's coordinates, so the same person
 * in two worlds is two different figures and gets two different draws. Hashing the seed in again
 * separately would add a parameter every caller would have to obtain for a property the id has.
 *
 * <p><b>Each axis is drawn independently</b>, from its own {@link Attraction#key()}. Same-sex and
 * other-sex are therefore uncorrelated within a people, which is the point: a figure who marries on
 * both axes and one who marries on neither both arise from the distribution rather than from a
 * branch, and no code has to name either case.
 *
 * <p><b>Odds are an input, so editing them re-draws.</b> A pack that changes a race's distribution
 * changes the orientation of every existing figure of that race in every world — the same exposure
 * datapack-driven personality was rejected for, accepted here because orientation <em>is</em> a
 * statement about a people and there is nowhere else for it to live. Nothing breaks when it
 * happens: a marriage already made is a link in the ledger and is not re-validated against the
 * gate, so the population's future pairings shift and its past does not.
 *
 * <p>{@link #SCHEME} versions this independently of the id scheme and of every other derived fact.
 * Changing it re-draws every figure everywhere — which changes no save, because no save holds one.
 */
public final class Orientations {
	/** Domain separator and version marker. Changing this re-draws every figure everywhere. */
	static final String SCHEME = "dwarfcraft:orientation:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private Orientations() {
	}

	/**
	 * The orientation of the figure {@code id} names, given the odds their people declares.
	 *
	 * <p>A couple of digests: cheap enough to ask at realisation or at a marriage gate, not cheap
	 * enough to ask per tick.
	 */
	public static Orientation derive(FigureId id, OrientationOdds odds) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(odds, "odds");

		return new Orientation(derive(id, odds, Attraction.SAME_SEX),
				derive(id, odds, Attraction.OTHER_SEX));
	}

	/** One axis in isolation, for a caller that knows which one it is comparing. */
	public static Interest derive(FigureId id, OrientationOdds odds, Attraction axis) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(odds, "odds");
		Objects.requireNonNull(axis, "axis");

		OrientationOdds.Split split = odds.on(axis);
		return split.pick((int) Long.remainderUnsigned(draw(id.uuid(), axis), split.total()));
	}

	private static long draw(UUID uuid, Attraction axis) {
		byte[] key = axis.key().getBytes(StandardCharsets.US_ASCII);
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

		return draw;
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
