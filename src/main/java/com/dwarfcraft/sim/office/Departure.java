package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * One entry on an entity's succession queue: the seat somebody left, and who left it (§4.3, §5).
 *
 * <h2>The entry carries the figure, and the seat's own field is not what the drain reads</h2>
 *
 * <p>{@link Seat#lastHolder()} names the same person today and is <b>carried for parity rather than
 * read</b>: it is a field of DF's seat record with no traced reader, and a model that let the drain
 * read it would be sourcing the heir arm's whole input from a field nothing else in either tree
 * consults. What the drain reads is this, written by {@link Polity#vacate} at the moment the tenure
 * ended, because that is the moment the pair is known to be about one event — the seat was written
 * empty and this figure is who was in it.
 *
 * <p>The distinction is the arm switch's (§6). The heir arm needs somebody to gather child links
 * from; the by-position arm needs nobody. Reading the departing holder off the seat would make
 * "the seat has been sat in at some point" the bit, and that is a different question from "a tenure
 * ended and here is whose" — they agree until something writes a seat empty without an entry, which
 * is exactly what the one vacate exists to make unbuildable (V2.1).
 *
 * @param seat the seat that fell empty. Always one of the enqueuing entity's own: the queue is the
 *        entity's and a drain that met somebody else's id refuses it rather than dropping it, since
 *        nothing deletes a seat (§4.3)
 * @param departing the figure who was sitting in it. Never absent — a vacate refuses an empty seat,
 *        so an entry with nobody on it is not a state the one instruction can produce. Whether the
 *        world can still <em>produce</em> them is a separate question the drain asks and degrades
 *        on, and that degrade is what sends a forgotten holder's seat to the by-position arm (§S2.3)
 */
public record Departure(SeatId seat, FigureId departing) {
	/**
	 * What goes on disk. Both halves, because a queue entry is the pair: a stored seat with the
	 * figure dropped would send every reloaded vacancy to the by-position arm, which is the arm
	 * switch reading a file's omission rather than a tenure's shape (§6).
	 */
	public static final Codec<Departure> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.SEAT.fieldOf("seat").forGetter(Departure::seat),
			SimIdCodecs.FIGURE.fieldOf("departing").forGetter(Departure::departing))
			.apply(instance, Departure::new));

	public Departure {
		Objects.requireNonNull(seat, "seat");
		Objects.requireNonNull(departing, "departing");
	}

	@Override
	public String toString() {
		return departing.display() + " leaves " + seat.display();
	}
}
