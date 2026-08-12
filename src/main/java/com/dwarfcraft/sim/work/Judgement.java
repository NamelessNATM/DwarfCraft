package com.dwarfcraft.sim.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What a composition came out as: how well it was written (§S9.1).
 *
 * <p><b>This type exists so that an unjudged work cannot be built.</b> Quality was a loose int on
 * {@link WrittenContent}, and the one thing composing works supplied for it was zero — a quality
 * indistinguishable from <em>judged worthless</em>. Zero is a legal judgement, so no validation
 * could have caught that; the only fix that holds is to make the absence of a judgement
 * unrepresentable, which is what being a component rather than a field buys. A record's canonical
 * constructor cannot be made less accessible than the record, so there is no other way to close
 * that door.
 *
 * <p><b>Length is not here, and cannot be.</b> A work's length is how much its author had to say:
 * it is the count of pages {@link Pages} narrates out of that author's knowledge pool, measured at
 * display. A rolled page count stored beside quality was a second answer to that question, and the
 * two disagreed the moment a bank was deepened — a book whose stored length said forty pages while
 * its narration ran to sixty. §2.3 makes the body the author's belief, so the length has to follow
 * the belief rather than a number rolled before a word of it existed.
 *
 * <p><b>Quality is the result of a roll, not a property of the writer.</b> DF rolls against the
 * author's skill at the moment of writing and stores the outcome — a scribe's three books are three
 * rolls and spread, rather than three readings of one fixed temperament. That distinction is the
 * whole reason quality is worth putting on a title page: §2.6 asks a player to weigh it as a signal
 * about the <em>work</em>, and a number derived from who wrote it would only ever teach them about
 * the author. {@link Judge} owns the roll.
 *
 * <p>The codec is a {@link MapCodec} flattening into {@link WrittenContent}'s own map rather than
 * nesting, so the record's fields sit where they always have. Dropping {@code pages} is a real
 * migration and does move {@link ContentLedgerData#DATA_VERSION}; {@link #LEGACY_CODEC} is what
 * reads the files that still carry it.
 */
public record Judgement(int quality) {
	/** The bottom of the scale: judged, and judged worthless. Distinct from never having been. */
	public static final int MIN_QUALITY = 0;

	/**
	 * The top of it. The same 0..100 range {@link com.dwarfcraft.sim.personality.Facet} uses, on
	 * purpose — a second percentile scale under its own name is a number every reader has to check
	 * the units of.
	 */
	public static final int MAX_QUALITY = 100;

	public static final MapCodec<Judgement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.intRange(MIN_QUALITY, MAX_QUALITY).fieldOf("quality").forGetter(Judgement::quality))
			.apply(instance, Judgement::new));

	/**
	 * Frozen, and kept forever: the layout written while length was rolled and stored.
	 *
	 * <p>{@code pages} is read and discarded rather than ignored by absence, because a reader that
	 * merely did not ask for the field would accept a file written by a build that meant something
	 * by it without ever saying so. The number it held was a roll against nothing — no narration
	 * existed to measure — so there is nothing in it to carry forward, and a work upgraded from such
	 * a file is exactly as long as its author turns out to have had something to say.
	 *
	 * <p>Read-only in practice: {@link ContentLedgerData} writes the current layout, and this is
	 * reached only decoding an older file. The page getter therefore returns a constant nothing ever
	 * observes — a frozen reader cannot encode a field the record no longer has.
	 */
	public static final MapCodec<Judgement> LEGACY_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.intRange(MIN_QUALITY, MAX_QUALITY).fieldOf("quality").forGetter(Judgement::quality),
			Codec.intRange(1, Integer.MAX_VALUE).fieldOf("pages").forGetter(judgement -> 1))
			.apply(instance, (quality, discardedPages) -> new Judgement(quality)));

	public Judgement {
		if (quality < MIN_QUALITY || quality > MAX_QUALITY) {
			throw new IllegalArgumentException("a work judged at quality " + quality + ", outside "
					+ MIN_QUALITY + ".." + MAX_QUALITY);
		}
	}

	@Override
	public String toString() {
		return "Judgement[quality " + quality + "]";
	}
}
