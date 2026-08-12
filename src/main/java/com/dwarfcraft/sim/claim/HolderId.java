package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.util.StringRepresentable;

import java.util.Objects;
import java.util.UUID;

/**
 * Who holds a belief.
 *
 * <p>Deliberately wider than {@link SimId}: a book holds claims as surely as a person does, a
 * player holds them and is not a simulation record at all, and a settlement can hold an account
 * that outlives everyone who witnessed it. Common knowledge ({@link #common()}) is the fifth and
 * the widest. All of them are the same kind of thing here — a place a claim can live — and treating
 * them alike is what stops "what the book says", "what the mayor says" and "what everyone has heard"
 * from becoming three systems (§S12.3).
 *
 * <p>A separate kind rather than reusing {@code IdKind}: that enum's tags are mixed into id
 * derivation, so a value added for a player — who has no derived id — would be a byte in the
 * derivation scheme that names nothing.
 */
public record HolderId(Kind kind, UUID uuid) {
	/**
	 * The one holder there is exactly one of. Fixed rather than generated: the prior must resolve to
	 * the same key in every world and across every save, and a uuid minted per world would make the
	 * common answer unreadable the moment it was regenerated.
	 */
	private static final HolderId COMMON = new HolderId(Kind.COMMON, new UUID(0L, 0L));

	public HolderId {
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(uuid, "uuid");
	}

	public static HolderId of(FigureId figure) {
		return new HolderId(Kind.FIGURE, figure.uuid());
	}

	/** A work: what a book, song or engraving asserts, which is not what its author believes. */
	public static HolderId of(WorkId work) {
		return new HolderId(Kind.WORK, work.uuid());
	}

	public static HolderId of(SiteId site) {
		return new HolderId(Kind.SITE, site.uuid());
	}

	/** A player, by their Minecraft profile id. Not a simulation record and does not need to be. */
	public static HolderId player(UUID profile) {
		return new HolderId(Kind.PLAYER, profile);
	}

	/**
	 * Nobody in particular: what is commonly known, which every knower's own beliefs are composed
	 * over ({@link ClaimLedger#belief}).
	 *
	 * <p>Not a truth channel (§S12.2). A prior is as capable of being wrong, stale or a forgery as
	 * any other holder's claim — it is the answer somebody gets when they have no answer of their
	 * own, which is what "everyone has heard" means, not what is so. It is a holder rather than a
	 * second store so that the ledger keeps one key space, one codec and one dedup rule: a prior and
	 * a rumour differ in who holds them and in nothing else (§S12.3).
	 */
	public static HolderId common() {
		return COMMON;
	}

	@Override
	public String toString() {
		return kind.getSerializedName() + ":" + uuid;
	}

	public enum Kind implements StringRepresentable {
		FIGURE("figure"),
		WORK("work"),
		SITE("site"),
		PLAYER("player"),
		/** Common knowledge — see {@link HolderId#common()}. Exactly one value ever has this kind. */
		COMMON("common");

		private final String name;

		Kind(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
