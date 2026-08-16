package com.dwarfcraft.sim.claim;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.ethics.EthicShifts;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.recall.Testimony;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every aspect the world can hold a belief about, in one table.
 *
 * <p>Java rather than JSON because a claim type is a codec, and a datapack cannot supply one. It is
 * still one naming site: a type declared anywhere else would be a type the ledger cannot decode,
 * which surfaces as a save that will not load rather than as a missing feature.
 *
 * <p>A rumoured location, a mistaken identity and a figure's ethical history are the same record
 * with a different aspect, and not one of the three holds storage of its own (§S12.3). The third is
 * the primitive being used by a system that was not written with it in mind, which is the test the
 * first two could not give it.
 */
public final class ClaimTypes {
	/**
	 * Populated by {@link #register} during class init and never written to afterwards. Declared
	 * first because the constants below fill it as they initialise.
	 */
	private static final Map<Identifier, ClaimType<?>> BY_ID = new LinkedHashMap<>();

	/**
	 * Where something is. The classic stale claim: correct when it formed, wrong the moment the
	 * thing moved, and unchanged either way until something physically carries the news (§S12.4).
	 */
	public static final ClaimType<Place> LOCATION = register("location", Place.CODEC);

	/**
	 * Where a named object was last seen, by site (Artifacts §6.2). The census seeds this aspect and
	 * every rumour about an artifact's whereabouts refines it, which is why it is filed against the
	 * artifact rather than the work it carries — where a famous book lies is a question about the
	 * object, and who wrote it is a question about the text ({@link #AUTHORSHIP}).
	 *
	 * <p><b>A site, not a {@link Place}.</b> The two are not the same question at a different
	 * precision: the census, every mover and every claim about an object name a settlement, and
	 * where inside one a thing lies is decided when the place is realised and decided again the next
	 * time (§S6.2). A block position here would be region state in a belief, and it would be a
	 * belief nothing could ever produce.
	 */
	public static final ClaimType<SiteId> LAST_SEEN_AT = register("last_seen_at", SimIdCodecs.SITE);

	/**
	 * Who someone is — which figure the holder thinks a subject actually is. Mistaken identity is
	 * this claim naming the wrong figure, which no system has to model specially: the wrongness is
	 * the ordinary case of an asserted value disagreeing with the record.
	 */
	public static final ClaimType<FigureId> IDENTITY = register("identity", SimIdCodecs.FIGURE);

	/**
	 * Who wrote a work — which figure the holder thinks composed the text they are talking about
	 * (§2.6). Misattribution is this claim naming somebody other than the composer, and it is error
	 * rather than deception: a work credited to the wrong hand for two centuries is what the world
	 * has heard, and the content record goes on knowing who actually wrote it the whole time.
	 *
	 * <p>Distinct from {@link #IDENTITY} even though both assert a figure. That one is about a
	 * person and asks which one they are; this is about a text and asks whose hand made it, so one
	 * holder can be right about the author and wrong about who the author was.
	 *
	 * <p><b>Filed against the work, but only ever for a work that has a locatable proxy.</b> The
	 * subject is the text because authorship is a fact about the text, and the bound is enforced at
	 * the one door that files these ({@code ArtifactLedger.attribute}): only famous books have
	 * contested authorship, and nobody argues about who wrote a village ledger.
	 */
	public static final ClaimType<FigureId> AUTHORSHIP = register("authorship", SimIdCodecs.FIGURE);

	/**
	 * What somebody has of an event: the kind of thing it was and who they put in it (§2.3). The
	 * claim's own year is when they believe it happened, so a whole account of a battle is one
	 * statement about one subject and needs no store of its own.
	 *
	 * <p><b>Filed against the event, and it is what a narrated page is made of.</b> A book's prose
	 * is assembled from its author's testimony ({@code Recollection}) and never from the record, so
	 * an author who heard an old version writes an old account by the ordinary path. The prior —
	 * this aspect held by {@link HolderId#common()} — is what everyone has heard, which anybody with
	 * no version of their own composes down to.
	 */
	public static final ClaimType<Testimony> TESTIMONY = register("testimony", Testimony.CODEC);

	/**
	 * What has happened to a figure's conscience — their own dated, attributed account of it
	 * (§E5.2). Filed here rather than on the figure because a {@code Figure} does not change after
	 * mint, and because a second store for the same shape of record is the thing §S12.3 exists to
	 * make unnecessary.
	 */
	public static final ClaimType<EthicShifts> ETHIC_SHIFT =
			register("ethic_shift", EthicShifts.CODEC);

	/**
	 * A type by name, for the ledger's dispatch. Unknown ids fail the decode: a claim whose aspect
	 * this build does not know is a claim whose asserted value it cannot read, and guessing would
	 * mean loading a location as an identity.
	 */
	public static final Codec<ClaimType<?>> CODEC = Identifier.CODEC
			.comapFlatMap(ClaimTypes::byId, ClaimType::id);

	private ClaimTypes() {
	}

	/**
	 * Every declared type, in declaration order. Ordered rather than {@code Map.copyOf}, whose
	 * iteration order is unspecified: a report that walks every aspect would otherwise list them
	 * differently from one run to the next.
	 */
	public static Map<Identifier, ClaimType<?>> all() {
		return Collections.unmodifiableMap(new LinkedHashMap<>(BY_ID));
	}

	private static DataResult<ClaimType<?>> byId(Identifier id) {
		ClaimType<?> type = BY_ID.get(id);

		return type != null
				? DataResult.success(type)
				: DataResult.error(() -> "unknown claim aspect " + id
						+ "; this build knows " + BY_ID.keySet());
	}

	private static <T> ClaimType<T> register(String path, Codec<T> codec) {
		ClaimType<T> type = new ClaimType<>(DwarfCraft.id(path), codec);

		// A subject-wide withdrawal is filed under this id, in the same key space. An aspect sharing
		// it would be an aspect every such withdrawal silently overwrote.
		if (type.id().equals(Retraction.EVERYTHING)) {
			throw new IllegalStateException("claim aspect " + type.id() + " is reserved for "
					+ "subject-wide retractions");
		}

		if (BY_ID.putIfAbsent(type.id(), type) != null) {
			throw new IllegalStateException("claim aspect " + type.id() + " is declared twice");
		}

		return type;
	}
}
