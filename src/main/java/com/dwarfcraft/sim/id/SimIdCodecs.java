package com.dwarfcraft.sim.id;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;
import java.util.function.Function;

/**
 * Serialization for simulation ids.
 *
 * <p>Kept apart from the id types themselves so that {@link SimId} and its implementations stay
 * plain Java: they are exercised by unit tests and by tools that never boot a game.
 */
public final class SimIdCodecs {
	public static final Codec<RegionId> REGION = codec(RegionId::fromUuid);
	public static final Codec<FigureId> FIGURE = codec(FigureId::fromUuid);
	public static final Codec<SiteId> SITE = codec(SiteId::fromUuid);
	public static final Codec<WorkId> WORK = codec(WorkId::fromUuid);
	public static final Codec<EventId> EVENT = codec(EventId::fromUuid);
	public static final Codec<CivId> CIV = codec(CivId::fromUuid);
	public static final Codec<WarId> WAR = codec(WarId::fromUuid);
	public static final Codec<ArtifactId> ARTIFACT = codec(ArtifactId::fromUuid);

	public static final StreamCodec<ByteBuf, RegionId> REGION_STREAM = streamCodec(RegionId::fromUuid);
	public static final StreamCodec<ByteBuf, FigureId> FIGURE_STREAM = streamCodec(FigureId::fromUuid);
	public static final StreamCodec<ByteBuf, SiteId> SITE_STREAM = streamCodec(SiteId::fromUuid);
	public static final StreamCodec<ByteBuf, WorkId> WORK_STREAM = streamCodec(WorkId::fromUuid);
	public static final StreamCodec<ByteBuf, EventId> EVENT_STREAM = streamCodec(EventId::fromUuid);

	/** Synchronised because a named item travels to the client that renders it (Artifacts §1). */
	public static final StreamCodec<ByteBuf, ArtifactId> ARTIFACT_STREAM = streamCodec(ArtifactId::fromUuid);

	/** Written by name rather than by tag byte: a save is read by people as well as by parsers. */
	public static final Codec<IdKind> KIND = Codec.stringResolver(Enum::name, SimIdCodecs::kindByName);

	/**
	 * Any id, kind and all. For the few places that genuinely hold a reference to "something the
	 * world can name" — a claim's subject, a debug command's argument — and would otherwise need
	 * one field per kind.
	 *
	 * <p>The kind is written because the uuid does not carry it: ids are hashes, and a bare uuid
	 * that decoded as the wrong kind would be a reference into the wrong ledger. Prefer the typed
	 * codecs above everywhere the kind is known at compile time.
	 */
	public static final Codec<SimId> ANY = RecordCodecBuilder.create(instance -> instance.group(
			KIND.fieldOf("kind").forGetter(SimId::kind),
			UUIDUtil.CODEC.fieldOf("uuid").forGetter(SimId::uuid))
			.apply(instance, SimIds::of));

	/**
	 * Any {@link EntityId}: what a figure's primary-entity slot persists through.
	 *
	 * <p><b>Kind-dispatched rather than a bare uuid, and that is a decision about the future rather
	 * than about today.</b> A civilization is the only thing that can occupy the slot now, so
	 * {@link #CIV} would round-trip every save this build writes — and the day a religion can occupy
	 * it, every one of those saves would decode a religion's uuid as a civ id, or force a format
	 * version to say which kind the field held. The kind is written now, into saves whose slot is
	 * always a civ, so that it never has to be added.
	 *
	 * <p>An id of a non-entity kind is a decode error rather than a throw: the file is what is
	 * wrong, and §S6.5 stops the server over a save it cannot read rather than guessing.
	 */
	public static final Codec<EntityId> ENTITY = ANY.flatXmap(
			id -> id instanceof EntityId entity
					? DataResult.success(entity)
					: DataResult.error(() -> id.display() + " is not an entity anyone can be affiliated "
							+ "with; the primary-entity slot holds " + IdKind.CIV + " and nothing else "
							+ "this build knows about"),
			entity -> DataResult.success(entity));

	private SimIdCodecs() {
	}

	/** Null rather than a throw: {@code stringResolver} turns that into the codec's own error. */
	private static IdKind kindByName(String name) {
		for (IdKind kind : IdKind.values()) {
			if (kind.name().equals(name)) {
				return kind;
			}
		}

		return null;
	}

	private static <T extends SimId> Codec<T> codec(Function<UUID, T> factory) {
		return UUIDUtil.CODEC.xmap(factory, SimId::uuid);
	}

	private static <T extends SimId> StreamCodec<ByteBuf, T> streamCodec(Function<UUID, T> factory) {
		return UUIDUtil.STREAM_CODEC.map(factory, SimId::uuid);
	}
}
