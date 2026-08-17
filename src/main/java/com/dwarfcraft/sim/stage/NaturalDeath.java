package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Race;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;
import java.util.UUID;

/**
 * The year age alone would kill a figure (§A7.2).
 *
 * <p><b>Derived, never stored.</b> A figure's age at death is a pure function of their
 * {@link FigureId} and the range their race declares — the same shape as
 * {@link com.dwarfcraft.sim.personality.Personalities} and
 * {@link com.dwarfcraft.sim.seed.RegionSeeds}. Nothing is written at mint, nothing is written when
 * the answer is first asked for, and two callers asking in different years get the same year back
 * without having talked to each other.
 *
 * <p><b>The world seed is already inside the identity.</b> A {@link FigureId} is derived beneath a
 * {@link com.dwarfcraft.sim.id.RegionId}, which is derived from the world seed and the region's
 * coordinates ({@link com.dwarfcraft.sim.id.SimIds}), so the same person in two worlds is two
 * different figures and gets two different years. Hashing the seed in again separately would add a
 * parameter the universal pass has no way to obtain — {@link StageContext} deliberately hands a
 * stage no world — for a property the id already has.
 *
 * <p><b>This is not a ceiling, and this class is why (§A7.2).</b> The year answers <em>when would
 * age alone kill this figure</em>. Nothing else consults it, nothing writes it back, and nothing
 * reconciles it with a death that happened for another reason — a figure speared at 34 simply
 * stops being asked. There is no path here that records a prediction about anybody, because there
 * is no path here that records anything.
 *
 * <p><b>Package-private on purpose.</b> The natural-death check in {@link AgingAndDeathStage} is the
 * only caller there may be, and the compiler is the first of the two guards that says so: prose, a
 * command, a planner or a tooltip in another package cannot reach a derived death year even by
 * accident. {@code DeathYearIsDerivedTest} is the second, and catches a second caller inside this
 * package.
 *
 * <p>{@link #SCHEME} versions the derivation independently of the id scheme and of every other
 * derived fact. Changing it re-draws every figure's natural death in every world — which changes no
 * save, because no save contains one.
 */
final class NaturalDeath {
	/** Domain separator and version marker. Changing this re-draws every figure everywhere. */
	static final String SCHEME = "dwarfcraft:naturaldeath:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private NaturalDeath() {
	}

	/**
	 * The year {@code figure}, of {@code race} and born in {@code birthYear}, would die of age.
	 *
	 * <p>Only meaningful for somebody still alive: asking it of the dead is asking what would have
	 * happened, which is not a question the simulation has (§A7.2), and the pass never does.
	 */
	static int yearOf(FigureId figure, Race race, int birthYear) {
		return birthYear + ageOf(figure, race);
	}

	/**
	 * The age {@code figure} would reach, drawn uniformly across {@code race}'s declared range and
	 * inclusive at both ends — {@code MAXAGE:150:170} means 150 and 170 are both reachable.
	 *
	 * <p><b>Asking this of a people that declares no lifespan is a bug, and it throws (§A7.3).</b>
	 * There is no answer to return: not a very large number, which is the sentinel the absent band
	 * exists to avoid, and not "never", which would be a year the caller then has to compare
	 * against. The caller's obligation is to skip the figure entirely, and this is the guard that
	 * says a caller who did not is broken rather than lucky.
	 */
	static int ageOf(FigureId figure, Race race) {
		Objects.requireNonNull(figure, "figure");
		Objects.requireNonNull(race, "race");

		Race.Lifespan band = race.lifespan().orElseThrow(() -> new IllegalStateException(
				"the year age would kill somebody was asked of " + race.id() + ", which declares no "
						+ "lifespan; age kills nobody of that people, so the draw is not made at "
						+ "all and the universal pass skips them before reaching here (§A7.3)"));

		UUID uuid = figure.uuid();
		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.array());

		long draw = 0;

		for (int i = 0; i < 8; i++) {
			draw = (draw << 8) | (digest[i] & 0xFFL);
		}

		// The band is validated to have width where it is constructed, so the span is at least 2 and
		// the remainder is a real draw rather than a constant.
		return band.min() + (int) Long.remainderUnsigned(draw, band.width());
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
