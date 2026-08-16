package com.dwarfcraft.sim.gene;

import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The mixer: one trait's value for one figure, with two parents or with none (§6, §D2).
 *
 * <p><b>One mixer, two entry conditions.</b> {@link #derive(FigureId, Identifier, Trait, Gene,
 * Gene)} is a child of two figures; {@link #derive(FigureId, Identifier, Trait)} is everybody else
 * — a quota-minted founder, a figure whose parents were statistical rather than recorded (§S3.2).
 * Which one a caller is in is not a policy decision: a birth has two parents in hand and every
 * other producer has none. Nothing here consults a lineage — the parents' genomes arrive as
 * arguments, which is what lets a child be mixed in a scratch buffer whose parents may never become
 * records at all (§D3).
 *
 * <p><b>The race declaration is the gene pool, so there is no poolless case.</b> DF rolls a
 * parentless figure against its civilisation's abstract population and falls back to an unbounded
 * roll when there is none. Here the statistical population is empty world-wide and permanently so
 * (§7), which would make that fallback the only live path and hand every minted figure an
 * appearance drawn from nothing in particular. {@link Trait}'s band <em>is</em> the distribution.
 *
 * <p><b>Run once, at the birth, and the answer is stored</b> — unlike {@link
 * com.dwarfcraft.sim.personality.Personalities}, {@link com.dwarfcraft.sim.sex.Sexes} and the
 * natural-death year, which are functions of identity and are re-derived at every realisation
 * (§D3). Those cost a hash. A gene is a function of ancestry, so re-deriving one would be a walk up
 * a line whose length is the depth of the family — over a record that drops six figures in seven at
 * the notability cut, so the walk would stop at whichever ancestor happened to be committed and roll
 * fresh from there. {@link Genome} is what the walk was for, held on the figure.
 *
 * <p><b>So both entry points take genomes, never ids.</b> There is no ledger here, nothing to
 * resolve and nothing to load: mixing a child needs the two values in front of it, and the caller
 * holding two parents already has them. That is what makes the cost of a birth constant.
 *
 * <p><b>Each trait is keyed by its own id</b>, for the reason each facet of a personality is: a
 * pack adding a trait to a race leaves every existing trait of every existing figure alone, rather
 * than re-rolling a world's appearance because a row was appended. Within one trait the draws are
 * slices of a single digest, indexed by role, so the same trait always reads the same bytes for the
 * same purpose.
 *
 * <p><b>Changing a trait's mixing model changes its genes.</b> Blend and allele read the digest
 * differently and answer differently by construction — that is not a bug to be smoothed over, it is
 * what editing race data means, the same exposure {@link com.dwarfcraft.sim.sex.SexOdds} accepts.
 *
 * <p>{@link #SCHEME} versions this independently of every other derived fact. Changing it changes
 * what the mixer answers from the day it changes and nothing before: genes already rolled are on
 * disk, so a world keeps the faces it has and only children born after the change are drawn from
 * the new scheme. That is a weaker guarantee than the one a derived fact gets, and it is the one
 * storage buys — the old and the new coexist rather than the world re-rolling underneath a player.
 */
public final class Genes {
	/** Domain separator and version marker. Changing this re-rolls every gene everywhere. */
	static final String SCHEME = "dwarfcraft:gene:1";

	private static final byte[] SCHEME_BYTES = SCHEME.getBytes(StandardCharsets.US_ASCII);

	/** Digest slices are 8 bytes; SHA-256 gives four, which is more roles than either model has. */
	private static final int DRAWS = 4;

	private Genes() {
	}

	/**
	 * Everything a child of {@code mother} and {@code father} carries, mixed once and handed to the
	 * caller to store on them (§D3).
	 *
	 * <p>The child's own people declares which traits they have, so {@code traits} is the child's
	 * table and not either parent's. Walking it in {@link Traits#ids()} order is what keeps two
	 * machines agreeing about the same birth.
	 *
	 * <p><b>A trait neither parent carries a gene for rolls as though the child had no parents.</b>
	 * Two ways in: a parent of another people whose race never declared this trait, and a parent born
	 * before a pack added it. Both are the same situation — there is nothing to inherit — and the
	 * alternative to rolling is refusing a birth because somebody edited a JSON file. Where exactly
	 * one parent carries it, that one is used for both sides: a value from the line that has one
	 * beats a value from nowhere.
	 */
	public static Genome mix(FigureId child, Traits traits, Genome mother, Genome father) {
		Objects.requireNonNull(child, "child");
		Objects.requireNonNull(traits, "traits");
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");

		if (traits.isEmpty()) {
			return Genome.EMPTY;
		}

		Map<Identifier, Gene> genes = new HashMap<>(traits.size());

		for (Identifier traitId : traits.ids()) {
			Trait trait = traits.get(traitId).orElseThrow();
			Optional<Gene> maternal = mother.get(traitId);
			Optional<Gene> paternal = father.get(traitId);

			genes.put(traitId, maternal.isEmpty() && paternal.isEmpty()
					? derive(child, traitId, trait)
					: derive(child, traitId, trait, maternal.orElseGet(paternal::orElseThrow),
							paternal.orElseGet(maternal::orElseThrow)));
		}

		return Genome.of(genes);
	}

	/**
	 * Everything a figure with no recorded parents carries: each of their people's traits drawn
	 * uniformly across the band it declares.
	 *
	 * <p>This is the founding stock — a quota-minted actor, a beast out of the wilds, anyone whose
	 * parents were statistical rather than recorded (§S3.2) — and it is where a line begins, so it
	 * is also where the recursion that {@link #mix} no longer performs used to end.
	 */
	public static Genome roll(FigureId id, Traits traits) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(traits, "traits");

		if (traits.isEmpty()) {
			return Genome.EMPTY;
		}

		Map<Identifier, Gene> genes = new HashMap<>(traits.size());

		for (Identifier traitId : traits.ids()) {
			genes.put(traitId, derive(id, traitId, traits.get(traitId).orElseThrow()));
		}

		return Genome.of(genes);
	}

	/**
	 * The value the figure {@code child} names carries for {@code traitId}, given both parents'.
	 *
	 * <p>Which parent is which matters: swapping the arguments gives a different child under
	 * {@link Mixing#ALLELE}, so callers pass mother then father and stay consistent with §5's
	 * copy-from-the-mother rule.
	 *
	 * <p>A parent's value outside the child's declared band is folded to the nearest end rather than
	 * refused. Parents of the child's own people cannot produce one — a blend of two in-band values
	 * is in band and an allele pick is a value one of them already carried — so this is only
	 * reachable across peoples with different bands, and a birth is not a thing to fail over an
	 * appearance.
	 */
	public static Gene derive(FigureId child, Identifier traitId, Trait trait, Gene mother,
			Gene father) {
		Objects.requireNonNull(child, "child");
		Objects.requireNonNull(trait, "trait");
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");

		long[] draws = draws(child.uuid(), traitId);

		return switch (trait.mixing()) {
			// The middle of the two, which is what makes a child visibly the child of both (§5.1).
			// Only meaningful because a blending trait is declared on an ordered scale (§6.0a).
			case BLEND -> {
				int blended = (fold(trait, mother.expressed()) + fold(trait, father.expressed())) / 2;
				yield Gene.of(blended);
			}

			// One slot from each parent, then a coin flip for which of the two is on show. Without
			// that flip the expressed value would always be the maternal one and an allele trait
			// would render as single-parent inheritance, with the paternal line permanently
			// recessive.
			case ALLELE -> {
				int fromMother = fold(trait, mother.slot(slot(draws[0])));
				int fromFather = fold(trait, father.slot(slot(draws[1])));

				yield slot(draws[2]) == 0 ? new Gene(fromMother, fromFather)
						: new Gene(fromFather, fromMother);
			}
		};
	}

	/**
	 * The value the figure {@code id} names carries for {@code traitId} with no recorded parents:
	 * uniform across the band their people declares.
	 *
	 * <p>A blending trait draws once and shows what it carries. An allele trait draws twice, so a
	 * founder carries a recessive value from the start — otherwise the second slot would be dead
	 * weight for a generation and every founding line would begin homozygous.
	 */
	public static Gene derive(FigureId id, Identifier traitId, Trait trait) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(trait, "trait");

		long[] draws = draws(id.uuid(), traitId);
		int first = trait.at(band(draws[0], trait));

		return switch (trait.mixing()) {
			case BLEND -> Gene.of(first);
			case ALLELE -> new Gene(first, trait.at(band(draws[1], trait)));
		};
	}

	/** Which slot of a parent's pair a draw takes. */
	private static int slot(long draw) {
		return (int) (draw & 1L);
	}

	/** Where a draw lands in a trait's band, both ends included. */
	private static int band(long draw, Trait trait) {
		return (int) Long.remainderUnsigned(draw, trait.width());
	}

	/** A value into the child's own band; see {@link #derive(FigureId, Identifier, Trait, Gene, Gene)}. */
	private static int fold(Trait trait, int value) {
		return Math.clamp(value, trait.min(), trait.max());
	}

	/**
	 * One digest per figure and trait, read as {@value #DRAWS} independent draws. Slices rather
	 * than separate digests because the roles within a trait are fixed and few, and one hash is
	 * cheaper than three at a birth.
	 */
	private static long[] draws(UUID uuid, Identifier traitId) {
		byte[] key = Objects.requireNonNull(traitId, "traitId").toString()
				.getBytes(StandardCharsets.UTF_8);
		byte[] digest = sha256(ByteBuffer.allocate(SCHEME_BYTES.length + 8 + 8 + key.length)
				.put(SCHEME_BYTES)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.put(key)
				.array());
		long[] draws = new long[DRAWS];

		for (int i = 0; i < DRAWS; i++) {
			long draw = 0;

			for (int b = 0; b < 8; b++) {
				draw = (draw << 8) | (digest[i * 8 + b] & 0xFFL);
			}

			draws[i] = draw;
		}

		return draws;
	}

	private static byte[] sha256(byte[] input) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(input);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is required by the JRE spec but is missing", e);
		}
	}
}
