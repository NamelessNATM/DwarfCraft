package com.dwarfcraft.sim.ethics;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One act a society can hold a position on — THEFT, TREASON, EAT_SAPIENT_OTHER (§E1.2).
 *
 * <p>A trigger is a name and nothing else. Everything a consumer wants to know about an act is the
 * {@link EthicStance} some chain resolves it to, so a field here would be a fact about the act that
 * no culture could disagree with — and there is no such fact. In particular the punishment-severity
 * table is not here: it is crime's, deferred, and data (§E7).
 *
 * <p>The id is the filename, so a trigger's key is fixed by where it is declared. Triggers and
 * {@link com.dwarfcraft.sim.value.ValueType value types} occupy disjoint key spaces, which
 * {@link EthicsLoader} enforces at load rather than leaving to authorial care.
 */
public record EthicTrigger(Identifier id) {
	public EthicTrigger {
		Objects.requireNonNull(id, "id");
	}

	/**
	 * The codec for the file declaring {@code id}. Takes the id from the filename rather than the
	 * body: a body that could name itself could name something else, and then two files could claim
	 * one trigger.
	 */
	public static Codec<EthicTrigger> codec(Identifier id) {
		return MapCodec.unit(new EthicTrigger(id)).codec();
	}

	/** For tooltips and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.ethic_trigger." + id.getNamespace() + "." + id.getPath();
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
