package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.save.SaveFormat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What everyone believes, in one always-loaded map (§S6.2).
 *
 * <p>Keyed by (holder, subject, aspect): one holder has one statement about one aspect of one thing
 * at a time. Hearing something new replaces what was there — that is what changing your mind is —
 * and the superseded statement is not kept. Nothing in the design asks what a figure used to think,
 * and a ledger that remembered every version of every rumour would grow with the number of times
 * gossip was repeated rather than with the number of things believed.
 *
 * <p>Withdrawals share the key space with claims, filed under the aspect they withdraw or under
 * {@link Retraction#EVERYTHING} when they cover a whole subject. They are stored in their own list
 * on disk only because they have no asserted value to dispatch on; nothing else treats them apart.
 *
 * <p>Global rather than region-scoped for the same reason the work ledger is: the holder may be a
 * book in a player's inventory, and a belief that needed its holder's region loaded to be read
 * would make an unloaded region into a form of amnesia the design does not want (§S12.4 is about
 * messages not arriving, not about beliefs evaporating while nobody looks).
 */
public class ClaimLedgerData extends SavedData {
	public static final int DATA_VERSION = 2;

	/** Frozen (§S6.5): v1 dated a claim by the year the belief formed and had no withdrawals. */
	private static final MapCodec<ClaimLedgerData> V1 = RecordCodecBuilder.<Loaded>mapCodec(instance -> instance.group(
			ClaimCodecs.CLAIM_V1.listOf().optionalFieldOf("claims", List.of()).forGetter(Loaded::claims))
			.apply(instance, claims -> new Loaded(claims, List.of())))
			.flatXmap(Loaded::build, ClaimLedgerData::unload);

	private static final MapCodec<ClaimLedgerData> V2 = RecordCodecBuilder.<Loaded>mapCodec(instance -> instance.group(
			ClaimCodecs.CLAIM.listOf().optionalFieldOf("claims", List.of()).forGetter(Loaded::claims),
			ClaimCodecs.RETRACTION.listOf().optionalFieldOf("retractions", List.of())
					.forGetter(Loaded::retractions))
			.apply(instance, Loaded::new))
			.flatXmap(Loaded::build, ClaimLedgerData::unload);

	public static final SaveFormat<ClaimLedgerData> FORMAT = SaveFormat.writing(DATA_VERSION, V2)
			.alsoReading(1, V1)
			.build();

	public static final Codec<ClaimLedgerData> CODEC = FORMAT.codec();

	private final Map<Held, Statement> statements = new HashMap<>();

	public ClaimLedgerData() {
	}

	private ClaimLedgerData(List<? extends Statement> entries) {
		for (Statement entry : entries) {
			statements.put(Held.of(entry), entry);
		}
	}

	Optional<Statement> find(Held held) {
		return Optional.ofNullable(statements.get(Objects.requireNonNull(held, "held")));
	}

	void put(Statement statement) {
		statements.put(Held.of(statement), statement);
		setDirty();
	}

	/** How many statements are on the record — claims and withdrawals alike. */
	public int size() {
		return statements.size();
	}

	/** Every statement, ordered so an unchanged ledger always encodes to identical bytes. */
	public List<Statement> entries() {
		List<Statement> entries = new ArrayList<>(statements.values());
		entries.sort(Comparator.<Statement, java.util.UUID>comparing(entry -> entry.holder().uuid())
				.thenComparing(entry -> entry.about().uuid())
				.thenComparing(entry -> entry.aspectId().toString()));
		return entries;
	}

	/** Everything held by one holder, or everything said about one subject. Linear scans. */
	List<Statement> filter(java.util.function.Predicate<Statement> match) {
		List<Statement> found = new ArrayList<>();

		for (Statement entry : entries()) {
			if (match.test(entry)) {
				found.add(entry);
			}
		}

		return found;
	}

	private static DataResult<Loaded> unload(ClaimLedgerData data) {
		List<Claim<?>> claims = new ArrayList<>();
		List<Retraction> retractions = new ArrayList<>();

		for (Statement entry : data.entries()) {
			switch (entry) {
				case Claim<?> claim -> claims.add(claim);
				case Retraction retraction -> retractions.add(retraction);
			}
		}

		return DataResult.success(new Loaded(claims, retractions));
	}

	/** One holder's one statement about one aspect of one thing — the ledger's key, not a record. */
	record Held(HolderId holder, SimId about, Identifier aspect) {
		static Held of(Statement statement) {
			return new Held(statement.holder(), statement.about(), statement.aspectId());
		}
	}

	/**
	 * The file's two lists, before they become one map. Exists so the duplicate check can see both
	 * at once: a holder who both claims and withdraws the same aspect is a file two writers
	 * disagreed about, and the map would silently keep whichever list was read second.
	 */
	private record Loaded(List<Claim<?>> claims, List<Retraction> retractions) {
		DataResult<ClaimLedgerData> build() {
			List<Statement> all = new ArrayList<>(claims.size() + retractions.size());
			all.addAll(claims);
			all.addAll(retractions);

			Map<Held, Statement> seen = new HashMap<>(all.size());

			for (Statement entry : all) {
				Statement clash = seen.putIfAbsent(Held.of(entry), entry);

				if (clash != null) {
					return DataResult.error(() -> entry.holder() + " holds two statements about "
							+ entry.aspectId() + " of " + entry.about().display());
				}
			}

			return DataResult.success(new ClaimLedgerData(all));
		}
	}
}
