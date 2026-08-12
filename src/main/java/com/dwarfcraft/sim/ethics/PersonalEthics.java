package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A figure's initial personal ethical overrides, derived rather than stored (§E5.1).
 *
 * <p>Same trade as {@link com.dwarfcraft.sim.personality.Personalities}: a pure function of the
 * figure's identity, so nothing is written down, nothing is allocated from a counter, and two
 * callers asking about the same person get the same answer without talking to each other. §E5's
 * "sparseness is real, not nominal" is what makes it worth doing — nearly every figure overrides
 * nothing, and the ones who do cost the same zero bytes as the ones who do not.
 *
 * <p><b>The inputs are {@code (id, race, worldSeed)} and there is nothing else in the digest.</b>
 * Not birth year, not home site, not profession: all three change over a figure's life or across a
 * migration, and a derivation that read one would silently rewrite someone's conscience the day
 * they moved house. Race is in because a species may be an outlier on acts its neighbours are not;
 * the world seed is in because two worlds should not hand the same-numbered figure the same views.
 *
 * <p><b>Each trigger is drawn from its own digest.</b> Adding an ethic trigger to the registry
 * therefore leaves every existing figure's position on every existing trigger untouched — the new
 * act simply starts having an answer. A derivation that drew the whole layer from one stream would
 * re-roll everyone's conscience the day a datapack added a twenty-third act.
 *
 * <p>Whether a figure is an outlier at all is independent of the loaded stance table, and only
 * <em>which</em> stance they land on is not: a pack that adds a stance changes what the world's
 * existing outliers think, not who they are. That is the weaker of the two guarantees and it is the
 * one worth having, because the set of outliers is what §E5's sparseness claim is about.
 *
 * <p>This is the <em>initial</em> layer. Events write on top of it as claims (§E5.2), which is a
 * separate store and a separate concern; nothing here reads them, and no result of this class is
 * cached on a {@link com.dwarfcraft.sim.figure.Figure} — that record is immutable after mint and
 * the day it holds a stance is the day everything holding a {@code FigureId} loses that guarantee.
 *
 * <p>{@link #SCHEME} versions this independently of every other derivation in the mod. Changing it
 * re-rolls every figure's conscience in every world — which costs no save migration, because none
 * of it was ever written down.
 */
public final class PersonalEthics {
	/** Domain separator and version marker. Changing this re-rolls every figure everywhere. */
	static final String SCHEME = "dwarfcraft:personalethics:1";

	/**
	 * One trigger in this many draws an override. §E5: a figure who overrode nothing is the common
	 * case, so this has to be low enough that "most figures have an empty personal layer" survives
	 * a registry with twenty-odd triggers in it — not merely low enough that any one act is rare.
	 */
	public static final int OVERRIDE_ODDS = 64;

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	private PersonalEthics() {
	}

	/**
	 * The personal layer of §E3's chain for the figure {@code id} names, usually empty. Cheap enough
	 * to call at realisation and not cheap enough to call per tick: it is a digest per registered
	 * trigger, so a caller that needs it repeatedly should hold it for as long as it holds the
	 * figure — in a map keyed by id, never on the figure itself.
	 */
	public static EthicLayer derive(Ethics ethics, FigureId id, Identifier race, long worldSeed) {
		Objects.requireNonNull(ethics, "ethics");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");

		List<EthicStance> outliers = null;
		Map<Identifier, Identifier> overrides = new LinkedHashMap<>();

		for (Identifier trigger : ethics.triggers()) {
			byte[] draw = draw(id.uuid(), race, worldSeed, trigger);

			if (!overrides(draw)) {
				continue;
			}

			if (outliers == null) {
				outliers = outlierStances(ethics);
			}

			overrides.put(trigger, stance(outliers, draw).id());
		}

		return EthicLayer.of(EthicTier.PERSONAL, ethics, overrides);
	}

	/**
	 * This figure's own position on one act, for callers that have a trigger in hand and no use for
	 * the other twenty. Empty means they hold no position of their own — the usual answer, and also
	 * the answer for a trigger no pack registered.
	 */
	public static Optional<EthicStance> derive(Ethics ethics, FigureId id, Identifier race,
			long worldSeed, Identifier trigger) {
		Objects.requireNonNull(ethics, "ethics");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(trigger, "trigger");

		if (ethics.trigger(trigger).isEmpty()) {
			return Optional.empty();
		}

		byte[] draw = draw(id.uuid(), race, worldSeed, trigger);

		return overrides(draw)
				? Optional.of(stance(outlierStances(ethics), draw))
				: Optional.empty();
	}

	/** Byte 0..7 of the digest decides whether there is an override at all. */
	private static boolean overrides(byte[] draw) {
		return Long.remainderUnsigned(word(draw, 0), OVERRIDE_ODDS) == 0;
	}

	/** Byte 8..15 decides which one, from the same digest — one hash per trigger, not two. */
	private static EthicStance stance(List<EthicStance> outliers, byte[] draw) {
		return outliers.get((int) Long.remainderUnsigned(word(draw, 8), outliers.size()));
	}

	/**
	 * Every stance a figure can hold as their own, in continuum order.
	 *
	 * <p>{@link Ethics#NOT_APPLICABLE} is excluded because it is the bottom of §E6's walk rather
	 * than an opinion: a personal layer resolving to it would answer "this act does not register"
	 * from the PERSONAL tier, which reads identically to a chain that had nothing to say and is a
	 * sentence no tooltip can write.
	 */
	private static List<EthicStance> outlierStances(Ethics ethics) {
		List<EthicStance> outliers = new ArrayList<>(ethics.continuum().size());

		for (EthicStance stance : ethics.continuum()) {
			if (!stance.id().equals(Ethics.NOT_APPLICABLE)) {
				outliers.add(stance);
			}
		}

		if (outliers.isEmpty()) {
			throw new IllegalArgumentException("the only loaded stance is " + Ethics.NOT_APPLICABLE
					+ "; §E2's continuum has no position for a figure to hold, so no override can be "
					+ "derived");
		}

		return outliers;
	}

	/**
	 * The digest for one figure's position on one act. Strings are length-prefixed so that no two
	 * distinct {@code (race, trigger)} pairs can concatenate to the same bytes.
	 */
	private static byte[] draw(UUID uuid, Identifier race, long worldSeed, Identifier trigger) {
		byte[] raceBytes = race.toString().getBytes(StandardCharsets.UTF_8);
		byte[] triggerBytes = trigger.toString().getBytes(StandardCharsets.UTF_8);

		return sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8 + 8 + 4 + raceBytes.length
				+ 4 + triggerBytes.length)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.putLong(worldSeed)
				.putInt(raceBytes.length)
				.put(raceBytes)
				.putInt(triggerBytes.length)
				.put(triggerBytes)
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
