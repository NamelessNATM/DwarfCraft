package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.Objects;
import java.util.Optional;

/**
 * What a record names: a text, or an ordinary thing (Artifacts §1).
 *
 * <p>An artifact is an ordinary item that something happened to. It has no stats and no powers, and
 * physically it is exactly the item it was before — so the only thing a record has to keep about the
 * object is <b>enough to say what it is when nothing is loaded</b>. The belief layer answers "the
 * crown is thought to be at that ruin" from this and from the slot beside it, with no chunk, no
 * stack and no region in memory.
 *
 * <h2>Two cases, because a book already had one</h2>
 *
 * <p>{@link Text} is the literature system's shape, unchanged: {@link WorkCarrier} <em>is</em> the
 * item's whole simulation state, and {@link com.dwarfcraft.sim.work.BookProjection} regenerates the
 * physical object from it on demand. That is why a book's record holds a carrier rather than an item
 * — storing a projection would bake one language's cover into the save.
 *
 * <p>{@link Thing} is everything else, and it holds a bare {@link Identifier} rather than an
 * {@link net.minecraft.world.item.Item}. <b>The store has to be readable without a world</b>: the
 * artifact ledger is resident from load and is parsed before any item registry is guaranteed to
 * mean anything, so what a named thing is travels as an id and resolves at use time — the same rule
 * every other reference in the simulation follows (§S2.1). A crown whose item was removed by a
 * datapack is a record naming something this build does not have, which is a resolve that fails and
 * a clause a reader drops, not a save that will not load.
 *
 * <p><b>No stack and no count.</b> An artifact is one object, so there is nothing to hold a size,
 * and a stack cannot be built before a world loads anyway. Damage, enchantments and the rest are the
 * item's own business and are not copied here: this says what the thing <em>is</em>, and the thing
 * itself is wherever {@link Whereabouts} says it is.
 */
public sealed interface Named {
	/**
	 * Tagged on disk rather than inferred from which field is present, for {@link Whereabouts}'s
	 * reason: a reader inferring the case from presence would have to decide what a record carrying
	 * both meant, and there is no answer.
	 */
	Codec<Named> CODEC = Kind.CODEC.dispatch("kind", Named::kind, Kind::codec);

	Kind kind();

	/** A text the world named — the volume carrying it, which is the object a player finds. */
	static Named text(WorkCarrier carrier) {
		return new Text(carrier);
	}

	/** An ordinary item the world named, by the id of what it is. */
	static Named thing(Identifier item) {
		return new Thing(item);
	}

	/**
	 * The work this names, if it names one. Empty for a thing, and that is the ordinary case for
	 * everything the artifact system will mint that is not a book.
	 */
	Optional<WorkId> work();

	/**
	 * The carrier this names, if it names a text — what a shelf lays out and what a projection turns
	 * back into an item.
	 */
	Optional<WorkCarrier> carried();

	/** A written work, held as the volume that carries its title page. */
	record Text(WorkCarrier carrier) implements Named {
		public Text {
			Objects.requireNonNull(carrier, "carrier");
		}

		@Override
		public Kind kind() {
			return Kind.TEXT;
		}

		/**
		 * The first excerpt's work. A carrier can in principle hold several, but a proxy is minted
		 * for one object naming one work, and which one is decided at the mint rather than here.
		 */
		@Override
		public Optional<WorkId> work() {
			return Optional.of(carrier.excerpts().getFirst().work());
		}

		@Override
		public Optional<WorkCarrier> carried() {
			return Optional.of(carrier);
		}

		@Override
		public String toString() {
			return work().map(WorkId::display).orElse("a text");
		}
	}

	/** Any other item, by what it is rather than by what it holds. */
	record Thing(Identifier item) implements Named {
		public Thing {
			Objects.requireNonNull(item, "item");
		}

		@Override
		public Kind kind() {
			return Kind.THING;
		}

		@Override
		public Optional<WorkId> work() {
			return Optional.empty();
		}

		@Override
		public Optional<WorkCarrier> carried() {
			return Optional.empty();
		}

		@Override
		public String toString() {
			return item.toString();
		}
	}

	/** The two cases, as they are tagged on disk. Never rename one: saves carry the string. */
	enum Kind implements StringRepresentable {
		TEXT("text", WorkCarrier.CODEC.fieldOf("carrier").xmap(Text::new, Text::carrier)),
		THING("thing", Identifier.CODEC.fieldOf("item").xmap(Thing::new, Thing::item));

		static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		private final String id;
		private final MapCodec<? extends Named> codec;

		Kind(String id, MapCodec<? extends Named> codec) {
			this.id = id;
			this.codec = codec;
		}

		MapCodec<? extends Named> codec() {
			return codec;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}
}
