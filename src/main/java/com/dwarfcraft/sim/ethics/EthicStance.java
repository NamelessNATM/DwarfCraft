package com.dwarfcraft.sim.ethics;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One position on the single continuum of social response, from ACCEPTABLE through informal
 * sanction to UNTHINKABLE (§E2).
 *
 * <p>{@code position} is what makes "continuum" true of the loaded data rather than of the prose:
 * the registry is a map, and a map of stances with no order cannot answer "is this the harsher
 * response" — the question reaction and history both ask. It is an ordering, not a severity: what a
 * PUNISH_* stance costs an offender is crime's table, deferred, and lives nowhere in this class
 * (§E7).
 *
 * <p>{@code formalSanction} is the one thing crime needs before its table exists — whether the
 * response is the law's or the street's. It is not a second axis (§E2); it is a property of a point
 * on the one axis, and it is here so that crime can select the PUNISH_* group by asking rather than
 * by matching on id text, which would break the moment a pack added a sanction of its own.
 */
public record EthicStance(Identifier id, int position, boolean formalSanction) {
	public EthicStance {
		Objects.requireNonNull(id, "id");
	}

	/** The codec for the file declaring {@code id}. The id is the filename (see EthicTrigger). */
	public static Codec<EthicStance> codec(Identifier id) {
		return RecordCodecBuilder.create(instance -> instance.group(
				Codec.INT.fieldOf("position").forGetter(EthicStance::position),
				Codec.BOOL.optionalFieldOf("formal_sanction", false)
						.forGetter(EthicStance::formalSanction))
				.apply(instance, (position, formalSanction) ->
						new EthicStance(id, position, formalSanction)));
	}

	/**
	 * Whether this is the harsher of the two responses. Total, because positions are unique across
	 * the loaded table ({@link Ethics}) — a tie would be two stances the continuum cannot order.
	 */
	public boolean harsherThan(EthicStance other) {
		return position > other.position();
	}

	/** For tooltips and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.ethic_stance." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
