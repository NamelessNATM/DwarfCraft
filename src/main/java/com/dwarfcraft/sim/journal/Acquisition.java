package com.dwarfcraft.sim.journal;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimCodecs;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One thing somebody was told, by whom, and as of when (§2.5).
 *
 * <p>This is the journal's unit. It is the answer to <em>where did I learn this</em>, which is a
 * different question from <em>what do I know</em> ({@link KnowledgePool}) and from <em>is this work
 * well known</em> ({@link com.dwarfcraft.sim.work.Readership}). Those two are states; this is a
 * thing that was said, and it keeps its source and its date because a source and a date are what
 * §2.6 asks the player to weigh a claim by.
 *
 * <h2>There is no way to change one</h2>
 *
 * <p>A record with no mutator, no id of its own to address it by, and no state field. That is the
 * whole of the journal's central rule made structural rather than promised: <b>learning something
 * contradictory appends a second acquisition and cannot edit the first</b>, because nothing
 * anywhere can edit the first. A journal that corrected itself would be an oracle — it would answer
 * what is true rather than what you were told, and every signal in §2.6 is a comparison between
 * sources that an oracle has already made for you. {@code JournalNeverClosesTest} is the structural
 * half, in the shape {@code Proxied} and {@code Judgement} use.
 *
 * <p>It follows that there is no completed state, no read flag, no greyed-out entry and nothing
 * that resolves two rows into one. Two sources sit side by side and the player decides.
 *
 * <h2>{@code asOf} is the source's date, never the learner's</h2>
 *
 * <p>The year on an acquisition is the year of the <em>thing being asserted</em> — the year the
 * chronicle was composed, the year of the state of the world a speaker is describing — exactly as
 * it is on {@link Claim}. The year the learner came by it is not stored anywhere, and that is the
 * same rule D3 already enforces: acquisition time is a gate that decides whether news has
 * propagated far enough to be usable, and it is discarded once it has done that job (§S12.4). A
 * journal dated by when you read things would sort your library by your own history instead of by
 * how close each source stood to the events it describes, which is the one comparison the entries
 * exist to support.
 */
public sealed interface Acquisition permits Acquisition.Taught, Acquisition.Asserted {
	Codec<Acquisition> CODEC = Kind.CODEC.dispatch("kind", Acquisition::kind, Kind::codec);

	/** Whose journal this belongs in — the reader, or the listener. Never the source. */
	FigureId learner();

	/**
	 * Who said it: the work that carries it, or the figure who spoke. A holder rather than a figure
	 * id because a book asserts things as surely as a person does (§S12.3), and the journal draws no
	 * distinction between a fact read and a fact heard — one channel, each entry carrying its source.
	 */
	HolderId source();

	/** The year of what is being asserted. See above: never the year the learner came by it. */
	int asOf();

	Kind kind();

	/**
	 * What a work taught, as the flags it granted (§2.5).
	 *
	 * <p><b>One row per act of reading, not one per flag.</b> A work that teaches surgery and
	 * geometry is one thing consulted on one occasion, and splitting it would make a single source
	 * look like two agreeing ones — which is precisely the corroboration signal §2.6 asks the player
	 * to read.
	 *
	 * <p>Knowledge cannot contradict knowledge: flags are monotone bits, so two of these never
	 * disagree, they only ever corroborate. Contradiction lives in {@link Asserted}, which is where
	 * anything with a truth value lives.
	 *
	 * @param asOf the work's composition year — the date on the title page, which is the date §2.6
	 *     asks the player to weigh recency by
	 */
	record Taught(FigureId learner, WorkId work, int asOf, List<KnowledgeGrant> taught)
			implements Acquisition {
		static final MapCodec<Taught> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("learner").forGetter(Taught::learner),
				SimIdCodecs.WORK.fieldOf("work").forGetter(Taught::work),
				Codec.INT.fieldOf("asOf").forGetter(Taught::asOf),
				KnowledgeGrant.CODEC.listOf().fieldOf("taught").forGetter(Taught::taught))
				.apply(instance, Taught::new));

		public Taught {
			Objects.requireNonNull(learner, "learner");
			Objects.requireNonNull(work, "work");
			Objects.requireNonNull(taught, "taught");

			// Normalised through a pool, which is the type whose job this already is: one entry per
			// branch, in id order. Two rows that taught the same things are then equal, and the
			// journal's own dedup can absorb a re-read without comparing set contents by hand.
			taught = KnowledgePool.of(taught).grants();

			if (taught.isEmpty()) {
				throw new IllegalArgumentException(work.display() + " taught " + learner.display()
						+ " nothing; the journal records claims (§2.5), and a source that asserted "
						+ "nothing has no entry to make — the reading path does not call this");
			}
		}

		@Override
		public HolderId source() {
			return HolderId.of(work);
		}

		@Override
		public Kind kind() {
			return Kind.TAUGHT;
		}

		@Override
		public String toString() {
			return "Taught[" + learner.display() + " read " + work.display() + " of year " + asOf
					+ ", " + taught + "]";
		}
	}

	/**
	 * Something a source stated: a rumoured location, an attribution, an identity (§2.6).
	 *
	 * <p>The claim is stored whole and frozen, holder and date and all, rather than pointed at in the
	 * belief ledger. That is the difference between this and a view over {@link
	 * com.dwarfcraft.sim.claim.ClaimLedger}: a holder's belief is <em>replaced</em> when they are
	 * told something fresher, so a journal that read the ledger live would lose the older statement
	 * at the exact moment the contradiction it exists to show up arrived. What the ledger holds is
	 * what you now believe; what this holds is what you were told, and the second never changes.
	 *
	 * <p>{@code learner} is separate from {@code claim.holder()} and they are rarely the same
	 * figure: the holder is the source, and the learner is whose journal it is. Filing the listener's
	 * own adopted copy is {@link Hearing}'s other half.
	 */
	record Asserted(FigureId learner, Claim<?> claim) implements Acquisition {
		static final MapCodec<Asserted> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
				SimIdCodecs.FIGURE.fieldOf("learner").forGetter(Asserted::learner),
				ClaimCodecs.CLAIM.fieldOf("claim").forGetter(Asserted::claim))
				.apply(instance, Asserted::new));

		public Asserted {
			Objects.requireNonNull(learner, "learner");
			Objects.requireNonNull(claim, "claim");

			if (claim.holder().equals(HolderId.of(learner))) {
				throw new IllegalArgumentException(learner.display() + " is journalling a claim they "
						+ "hold themselves; an entry records what a source said (§2.5), and filing "
						+ "the learner's own adopted copy would make the journal cite the reader as "
						+ "the authority for everything in it");
			}
		}

		@Override
		public HolderId source() {
			return claim.holder();
		}

		@Override
		public int asOf() {
			return claim.asOf();
		}

		@Override
		public Kind kind() {
			return Kind.ASSERTED;
		}

		/** What the claim is about, for the entries-about-one-thing query the player reads. */
		public SimId about() {
			return claim.about();
		}

		@Override
		public String toString() {
			return "Asserted[" + learner.display() + " was told " + claim + "]";
		}
	}

	/** What was said: a payload with no truth value, or a statement with one. */
	enum Kind implements StringRepresentable {
		TAUGHT("taught"),
		ASSERTED("asserted");

		static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		private final String name;

		Kind(String name) {
			this.name = name;
		}

		MapCodec<? extends Acquisition> codec() {
			return switch (this) {
				case TAUGHT -> Taught.CODEC;
				case ASSERTED -> Asserted.CODEC;
			};
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	/** This as a statement, for the callers that only handle the half with a truth value. */
	default Optional<Claim<?>> claimed() {
		return this instanceof Asserted asserted ? Optional.of(asserted.claim()) : Optional.empty();
	}
}
