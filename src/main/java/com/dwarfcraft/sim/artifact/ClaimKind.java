package com.dwarfcraft.sim.artifact;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.Objects;

/**
 * Why somebody wants an object: the four claim types (Artifacts §4.1), and nothing else.
 *
 * <p>A claim is not ownership. Anyone can pick up any artifact whoever claims it, and a claim
 * produces motivation and nothing more — so this type has no rights on it, no strength and no
 * precedence between two claimants who want the same crown.
 *
 * <h2>Sealed, because "exactly one of four" is the property</h2>
 *
 * <p>Four permitted cases and a tag per case, so the partition is what the type <em>is</em> rather
 * than a rule a test restates. {@link Tag} carries the disk name, the codec and the row of §4.1's
 * table saying which kind of claimant may hold it, which is what makes
 * {@link ArtifactClaim}'s check on that one comparison against one table.
 *
 * <p>An interface rather than an enum because <b>{@link Symbol} takes an office</b> and the others
 * take nothing. An enum with a nullable office field would be the wide-field-plus-convention shape
 * this project keeps refusing: it admits a treasure that names an office and a symbol that names
 * none, and every reader would have to know which combinations were real.
 *
 * <h2>The type is read once and discarded (Artifacts §4.2)</h2>
 *
 * <p>It exists to answer one question at the instant a motivation is created — repatriation for a
 * treasure, a theft plot for a treasure or an heirloom, <b>nothing at all for a symbol or a holy
 * relic</b> — and the goal that results holds only the object's id. Nothing downstream carries it,
 * which is why it lives on the claimant's side of the claim and never on the record: the record
 * mirrors bare ids, and the type would be a second, staler answer to a question the claimant has
 * already answered (Artifacts §3.2).
 *
 * <p><b>No motivation producer exists yet</b>, so today the read has no caller. That is a missing
 * consumer rather than a missing field: repatriation and theft plots are the founding's, and this is
 * the half of the claim they will ask for.
 *
 * <h2>Two of the four are unreachable, and deliberately not removed</h2>
 *
 * <p>{@link Heirloom} is held on the races rework (Artifacts §4.4): a claim is an heirloom if the
 * claimant's kind has families, that test is race and caste, and until races land <b>every claim
 * filed is a treasure</b>. Nothing mechanical is lost — both drive theft plots, and the difference
 * is which claimant holds them. It is not closed with a blanket "all figures have families" flag,
 * which is exactly the answer the rework exists to give.
 *
 * <p>{@link HolyRelic} is held on §9.2: the sanctification condition is a threshold of religious
 * infrastructure physically standing at a site, and nothing is on the ground yet to count. A
 * substitute condition — the civ has deities, the site has a temple in its abstract layer — was
 * considered and rejected, because it drops the part that makes the mechanic worth having.
 *
 * <p>Both are expressible and unproduced, which is the state Artifacts §9.1 asks for: deliberately
 * absent and forgotten must stay distinguishable.
 */
public sealed interface ClaimKind {
	/** Which of the four this is. The disk form, and the dispatch key. */
	Tag tag();

	/** Which kind of claimant may hold it (Artifacts §4.1). */
	ClaimantId.Kind heldBy();

	/** Regalia: the crown <em>of the office</em>, not of whoever is wearing it today. */
	static ClaimKind symbol(Identifier office) {
		return new Symbol(office);
	}

	/** Held on the races rework — see the class note. No writer produces one. */
	static ClaimKind heirloom() {
		return Heirloom.INSTANCE;
	}

	/** Mine, because I want it. The only type anything files today (Artifacts §4.4). */
	static ClaimKind treasure() {
		return Treasure.INSTANCE;
	}

	/** Held on §9.2 — see the class note. No writer produces one. */
	static ClaimKind holyRelic() {
		return HolyRelic.INSTANCE;
	}

	/**
	 * Regalia, held by a civilization against a specific office (Artifacts §4.1).
	 *
	 * <p>The office is an {@link Identifier} rather than a reference, because there is no office
	 * record in the world to refer to — offices are a datapack noun today, the way a race and a
	 * profession are, and nothing here reads what one means. That is also the honest shape for what
	 * this claim says: <b>the crown belongs to the throne and not to the king</b>, so a claim that
	 * resolved to whoever currently holds the office would be the one reading §4.1 rules out. Who
	 * sits there in a given year is a {@link com.dwarfcraft.sim.history.Reign} lookup, and it is a
	 * different question asked at a different time.
	 */
	record Symbol(Identifier office) implements ClaimKind {
		static final MapCodec<Symbol> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
				Identifier.CODEC.fieldOf("office").forGetter(Symbol::office))
				.apply(instance, Symbol::new));

		public Symbol {
			Objects.requireNonNull(office, "office");
		}

		@Override
		public Tag tag() {
			return Tag.SYMBOL;
		}

		@Override
		public ClaimantId.Kind heldBy() {
			return ClaimantId.Kind.CIVILIZATION;
		}

		@Override
		public String toString() {
			return "symbol of " + office;
		}
	}

	/** Passes down a line, held by a family. Held on the races rework (Artifacts §4.4). */
	record Heirloom() implements ClaimKind {
		static final Heirloom INSTANCE = new Heirloom();
		static final MapCodec<Heirloom> CODEC = MapCodec.unit(INSTANCE);

		@Override
		public Tag tag() {
			return Tag.HEIRLOOM;
		}

		@Override
		public ClaimantId.Kind heldBy() {
			return ClaimantId.Kind.FAMILY;
		}

		@Override
		public String toString() {
			return "heirloom";
		}
	}

	/** Wanted personally, by a figure. */
	record Treasure() implements ClaimKind {
		static final Treasure INSTANCE = new Treasure();
		static final MapCodec<Treasure> CODEC = MapCodec.unit(INSTANCE);

		@Override
		public Tag tag() {
			return Tag.TREASURE;
		}

		@Override
		public ClaimantId.Kind heldBy() {
			return ClaimantId.Kind.FIGURE;
		}

		@Override
		public String toString() {
			return "treasure";
		}
	}

	/** Sanctified by a civilization. Held on §9.2. */
	record HolyRelic() implements ClaimKind {
		static final HolyRelic INSTANCE = new HolyRelic();
		static final MapCodec<HolyRelic> CODEC = MapCodec.unit(INSTANCE);

		@Override
		public Tag tag() {
			return Tag.HOLY_RELIC;
		}

		@Override
		public ClaimantId.Kind heldBy() {
			return ClaimantId.Kind.CIVILIZATION;
		}

		@Override
		public String toString() {
			return "holy relic";
		}
	}

	/**
	 * The four, as they are written down and dispatched.
	 *
	 * <p>One constant per permitted case, and the pairing is asserted rather than assumed: a fifth
	 * case with no tag would encode as whatever its neighbour did, and a tag with no case would
	 * decode into one that already means something else.
	 */
	enum Tag implements StringRepresentable {
		SYMBOL("symbol", Symbol.CODEC),
		HEIRLOOM("heirloom", Heirloom.CODEC),
		TREASURE("treasure", Treasure.CODEC),
		HOLY_RELIC("holy_relic", HolyRelic.CODEC);

		static final Codec<Tag> CODEC = StringRepresentable.fromEnum(Tag::values);

		private final String name;
		private final MapCodec<? extends ClaimKind> codec;

		Tag(String name, MapCodec<? extends ClaimKind> codec) {
			this.name = name;
			this.codec = codec;
		}

		/** What one of these decodes as. Package-private: the dispatch is the only caller. */
		MapCodec<? extends ClaimKind> codec() {
			return codec;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	/**
	 * Written by name rather than by ordinal, for the reason every other tag in this project is: a
	 * save is read by people as well as by parsers, and an ordinal renumbers itself the day a case is
	 * inserted in the middle.
	 */
	Codec<ClaimKind> CODEC = Tag.CODEC.dispatch("type", ClaimKind::tag, Tag::codec);
}
