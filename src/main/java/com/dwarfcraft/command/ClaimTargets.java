package com.dwarfcraft.command;

import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.IdKind;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SimIds;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Reading the two halves of {@code /dwarfcraft claims} back from what an admin typed.
 *
 * <p>Both are round trips of a {@code toString}: {@link HolderId} prints {@code figure:<uuid>} and
 * {@link SimId#display()} prints {@code FIG:<uuid>}, which is the text that appears in logs and in
 * the other subcommands' output. Accepting exactly that means the holder named in a log line can be
 * pasted straight back in — the alternative is an admin hand-translating a form the mod itself
 * chose.
 *
 * <p><b>The prefix is required on a subject and is not decoration.</b> Ids are hashes and a uuid
 * does not carry its kind, so a bare uuid would have to be guessed at across eight kinds — and a
 * wrong guess is a reference into the wrong ledger rather than a miss. A holder is the same fact
 * from the other side: {@code figure:<uuid>} and {@code work:<uuid>} are different holders even when
 * the uuid is identical, which is what lets what a book says differ from what its author believes.
 */
public final class ClaimTargets {
	private ClaimTargets() {
	}

	/**
	 * A holder, as {@code kind:uuid} — or bare {@code common}, since there is exactly one of those
	 * and asking for its uuid would be asking for a constant.
	 *
	 * <p>An absence means the text does not name a holder. Nothing here consults the ledger: a holder
	 * nobody has recorded a belief for is a perfectly good holder who has said nothing, and refusing
	 * it at the parse would report that as a typo.
	 */
	public static Optional<HolderId> parseHolder(String text) {
		Objects.requireNonNull(text, "text");
		String trimmed = text.trim();
		String common = HolderId.Kind.COMMON.getSerializedName();

		if (trimmed.equalsIgnoreCase(common)) {
			return Optional.of(HolderId.common());
		}

		int separator = trimmed.indexOf(':');

		if (separator < 0) {
			return Optional.empty();
		}

		Optional<HolderId.Kind> kind = holderKind(trimmed.substring(0, separator));
		Optional<UUID> uuid = uuid(trimmed.substring(separator + 1));

		if (kind.isEmpty() || uuid.isEmpty()) {
			return Optional.empty();
		}

		// Common knowledge is one holder with one fixed uuid (§S12.3). Rebuilding it from whatever
		// uuid was typed would mint a second global prior that composes into nobody's beliefs.
		if (kind.get() == HolderId.Kind.COMMON) {
			return uuid.get().equals(HolderId.common().uuid())
					? Optional.of(HolderId.common())
					: Optional.empty();
		}

		return Optional.of(new HolderId(kind.get(), uuid.get()));
	}

	/**
	 * A subject, as the {@code FIG:<uuid>} display form. Rebuilds the reference; it does not check
	 * that anything was ever recorded under it, because an id nothing has recorded is exactly the
	 * case a claim report has an honest answer for.
	 */
	public static Optional<SimId> parseSubject(String text) {
		Objects.requireNonNull(text, "text");
		String trimmed = text.trim();
		int separator = trimmed.indexOf(':');

		if (separator < 0) {
			return Optional.empty();
		}

		Optional<IdKind> kind = idKind(trimmed.substring(0, separator));
		Optional<UUID> uuid = uuid(trimmed.substring(separator + 1));

		if (kind.isEmpty() || uuid.isEmpty()) {
			return Optional.empty();
		}

		return Optional.of(SimIds.of(kind.get(), uuid.get()));
	}

	/** Every holder kind, as they may be typed. For the failure message, so it lists the real set. */
	public static String holderKinds() {
		StringBuilder kinds = new StringBuilder();

		for (HolderId.Kind kind : HolderId.Kind.values()) {
			kinds.append(kinds.isEmpty() ? "" : ", ").append(kind.getSerializedName());
		}

		return kinds.toString();
	}

	/** Every subject prefix, as they may be typed. */
	public static String subjectPrefixes() {
		StringBuilder prefixes = new StringBuilder();

		for (IdKind kind : IdKind.values()) {
			prefixes.append(prefixes.isEmpty() ? "" : ", ").append(kind.prefix());
		}

		return prefixes.toString();
	}

	private static Optional<HolderId.Kind> holderKind(String name) {
		for (HolderId.Kind kind : HolderId.Kind.values()) {
			if (kind.getSerializedName().equalsIgnoreCase(name)) {
				return Optional.of(kind);
			}
		}

		return Optional.empty();
	}

	private static Optional<IdKind> idKind(String prefix) {
		for (IdKind kind : IdKind.values()) {
			if (kind.prefix().equalsIgnoreCase(prefix)) {
				return Optional.of(kind);
			}
		}

		return Optional.empty();
	}

	private static Optional<UUID> uuid(String text) {
		try {
			return Optional.of(UUID.fromString(text.trim()));
		} catch (IllegalArgumentException notAUuid) {
			return Optional.empty();
		}
	}
}
