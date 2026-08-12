package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.ethics.EthicTrigger;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.value.ValueType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.Objects;

/**
 * What a {@link ContentReference} points at (§2.1).
 *
 * <p>Two shapes, because a work is not always about a thing the world can name. A biography refers
 * to a figure; an essay refers to <em>duty</em>, which is a value token and has no id in any ledger.
 * §2.1 says so directly — targets include ethic and value tokens and knowledge flags, not only
 * figure, site and event ids — and a record that could only hold entities would have to encode the
 * abstract half as a fake entity somewhere.
 *
 * <p>Both shapes are references, never objects (§S2.1). An id may resolve to an expanded record, to
 * a tombstone stub, or to nothing at all, and a token may name a value type a pack has since
 * dropped. All three are ordinary and none is repaired: a reference that no longer resolves is a
 * book about something nobody remembers, which is a thing books are for.
 */
public sealed interface ReferenceTarget {
	/** Tagged on disk rather than inferred from which field is present, as {@code Binding} is. */
	Codec<ReferenceTarget> CODEC = Kind.CODEC.dispatch("kind", ReferenceTarget::kind, Kind::codec);

	Kind kind();

	/** A work about a figure, a site, an event, another work, a civilization. */
	static ReferenceTarget of(SimId id) {
		return new OfEntity(id);
	}

	/**
	 * A work about a value — <em>duty</em>, <em>truth</em>, <em>craftsmanship</em>. The token comes
	 * off the loaded type (§7) rather than being written out at the call site, so a work cannot be
	 * about a value the tables do not declare through simple mistyping.
	 */
	static ReferenceTarget of(ValueType value) {
		return new OfTopic(Objects.requireNonNull(value, "value").id());
	}

	/** A work about an act a society holds a position on — theft, treason, oath-breaking. */
	static ReferenceTarget of(EthicTrigger trigger) {
		return new OfTopic(Objects.requireNonNull(trigger, "trigger").id());
	}

	/**
	 * A work about a fact — {@code mathematics.geometry.geometric_mean_theorem} (§2.5). The flag
	 * comes off the loaded tree for the same reason a value does, and pointing at one directly is
	 * what lets a book <em>be</em> the mechanism that carries a specific piece of knowledge rather
	 * than a work its form implies something about.
	 */
	static ReferenceTarget of(KnowledgeFlag flag) {
		return new OfTopic(Objects.requireNonNull(flag, "flag").id());
	}

	/** Something the world named: a figure, a site, an event, another work, a civilization. */
	record OfEntity(SimId id) implements ReferenceTarget {
		public OfEntity {
			Objects.requireNonNull(id, "id");
		}

		@Override
		public Kind kind() {
			return Kind.ENTITY;
		}

		@Override
		public String toString() {
			return id.display();
		}
	}

	/**
	 * An abstraction: a value type, an ethic trigger, a knowledge flag. An {@link Identifier}
	 * because all three are registry keys and none of them is the other's business here — this
	 * record does not resolve what it points at, and nothing about a work changes if it turns out
	 * to be a flag rather than a value.
	 */
	record OfTopic(Identifier token) implements ReferenceTarget {
		public OfTopic {
			Objects.requireNonNull(token, "token");
		}

		@Override
		public Kind kind() {
			return Kind.TOPIC;
		}

		@Override
		public String toString() {
			return token.toString();
		}
	}

	/** The two shapes, as they are tagged on disk. */
	enum Kind implements StringRepresentable {
		ENTITY("entity", RecordCodecBuilder.<OfEntity>mapCodec(instance -> instance.group(
				SimIdCodecs.ANY.fieldOf("id").forGetter(OfEntity::id))
				.apply(instance, OfEntity::new))),

		TOPIC("topic", RecordCodecBuilder.<OfTopic>mapCodec(instance -> instance.group(
				Identifier.CODEC.fieldOf("token").forGetter(OfTopic::token))
				.apply(instance, OfTopic::new)));

		static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		private final String id;
		private final MapCodec<? extends ReferenceTarget> codec;

		Kind(String id, MapCodec<? extends ReferenceTarget> codec) {
			this.id = id;
			this.codec = codec;
		}

		MapCodec<? extends ReferenceTarget> codec() {
			return codec;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}
}
