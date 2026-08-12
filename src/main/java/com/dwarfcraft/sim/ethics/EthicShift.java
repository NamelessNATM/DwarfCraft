package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One time a figure's position on one act moved, and why (§E5.2).
 *
 * <p>This is the written half of the personal tier. {@link PersonalEthics} says what a figure
 * started out thinking and costs nothing to say; this says what happened to them afterwards, and
 * costs bytes precisely because it is a thing that happened rather than a thing that was rolled.
 *
 * <p><b>{@code cause} is required.</b> A shift with no event behind it is a stance that appeared in
 * the save with nothing in the record to explain it — the player-facing failure "fail forward" is
 * about, and the one an optional field would make representable. History mints the event and then
 * writes the shift; there is no path that produces one without the other, and none should be added.
 *
 * <p><b>{@code trigger} and {@code stance} are ids rather than resolved table entries</b>, because
 * this record outlives the pack that was loaded when it was written. A datapack that drops a trigger
 * does not make history not have happened: the shift stays in the ledger, readable and dated, and
 * simply stops reaching {@link EthicShifts#layer} until something declares that act again. Holding
 * an {@link EthicStance} here would mean either refusing to load such a save or silently dropping
 * the record on read.
 *
 * <p>{@code year} is when the shift happened, which is the simulation year of {@code cause}. It is
 * not carried a second time in the claim wrapper for its own sake — see {@link EthicShiftLedger}.
 *
 * @param trigger the act whose stance moved
 * @param stance what the figure holds afterwards
 * @param year the simulation year it moved
 * @param cause the event that moved it
 */
public record EthicShift(Identifier trigger, Identifier stance, int year, EventId cause) {
	public static final Codec<EthicShift> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("trigger").forGetter(EthicShift::trigger),
			Identifier.CODEC.fieldOf("stance").forGetter(EthicShift::stance),
			Codec.INT.fieldOf("year").forGetter(EthicShift::year),
			SimIdCodecs.EVENT.fieldOf("cause").forGetter(EthicShift::cause))
			.apply(instance, EthicShift::new));

	public EthicShift {
		Objects.requireNonNull(trigger, "trigger");
		Objects.requireNonNull(stance, "stance");
		Objects.requireNonNull(cause, "cause");
	}

	@Override
	public String toString() {
		return "EthicShift[" + trigger + " -> " + stance + " in year " + year
				+ " by " + cause.display() + "]";
	}
}
