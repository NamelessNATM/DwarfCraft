package com.dwarfcraft.sim.sex;

import com.dwarfcraft.sim.id.FigureId;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import java.util.UUID;

/**
 * Derivation of sex from identity against a people's declared odds (§C1b).
 *
 * <p>A figure's sex is a pure function of their {@link FigureId} and their race's {@link SexOdds}.
 * Nothing is written at mint, nothing is written the first time the answer is asked for, and no
 * save contains one — the same shape as {@link com.dwarfcraft.sim.personality.Personalities},
 * {@link com.dwarfcraft.sim.orientation.Orientations} and the derived natural-death year. Two
 * callers asking in different years get the same answer without having talked to each other, and a
 * figure evicted and realised again gets theirs back.
 *
 * <p><b>Sex is a separate system from orientation on purpose.</b> §C1 stated orientation relative
 * to the figure — same-sex and other-sex rather than male and female — precisely so that it did not
 * need this. What that leaves is the half sex is actually needed for: the marriage gate compares a
 * <em>pair</em> and cannot tell which axis it is on without both sexes, birth enrolment tests that
 * a spouse is male, and a newborn has to be given one. Each of those reads this and nothing reads
 * the other way round; there is no correlation between a figure's sex and their orientation, and
 * nothing here or in {@code orientation} could introduce one.
 *
 * <p><b>The world seed is already inside the identity.</b> A {@link FigureId} is derived beneath a
 * region id, which is derived from the world seed and the region's coordinates, so the same person
 * in two worlds is two different figures and gets two different draws.
 *
 * <p><b>Odds are an input, so editing them re-draws.</b> A pack that changes a race's distribution
 * changes the sex of every existing figure of that race in every world — the exposure orientation
 * accepted for the same reason, that this <em>is</em> a statement about a people and has nowhere
 * else to live. Nothing breaks when it happens: a marriage already made is a link in the ledger and
 * is not re-validated against the gate, and a birth already recorded is history.
 *
 * <p>{@link #SCHEME} versions this independently of the id scheme and of every other derived fact.
 * Changing it re-draws every figure everywhere — which changes no save, because no save holds one.
 */
public final class Sexes {
	/** Domain separator and version marker. Changing this re-draws every figure everywhere. */
	static final String SCHEME = "dwarfcraft:sex:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private Sexes() {
	}

	/**
	 * The sex of the figure {@code id} names, given the odds their people declares.
	 *
	 * <p>One digest: cheap enough to ask at realisation or at a marriage gate, not cheap enough to
	 * ask per tick.
	 */
	public static Sex derive(FigureId id, SexOdds odds) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(odds, "odds");

		return odds.pick((int) Long.remainderUnsigned(draw(id.uuid()), odds.total()));
	}

	private static long draw(UUID uuid) {
		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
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
