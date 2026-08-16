package com.dwarfcraft.sim.gene;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * How a trait's value is arrived at when a child has two parents (§6).
 *
 * <p>One mixer, two models, declared per trait by race data. Which model a trait uses is a
 * statement about the trait and not about the pair — hair colour inherits the way hair colour
 * inherits in every family — so it is declared once beside the range rather than chosen at the
 * point of a birth.
 *
 * <p>An enum rather than a registry, unlike the traits themselves: a trait is content a pack
 * invents, while a mixing model is the vocabulary the mixer speaks. A pack naming a third model
 * would be naming one no code could apply, and the failure would be a child whose appearance came
 * out of nowhere in particular.
 *
 * <p>{@link #getSerializedName()} is frozen: it is what a race file writes and, once the mixer
 * lands, an input to a derivation that must give the same child on every machine.
 */
public enum Mixing implements StringRepresentable {
	/**
	 * The average of the two parents' values. The default, and the only model shipped content should
	 * need — a blended trait makes a child visibly the child of both parents, which is the whole
	 * point of making appearance heritable (§5.1).
	 */
	BLEND("blend"),

	/**
	 * A pair of values carried side by side, one of which is passed on. DF stores colour genes this
	 * way, so a recessive value can skip a generation and resurface. Declarable and shipped by
	 * nothing, as in DF: the model exists so that a pack wanting it does not need Java.
	 */
	ALLELE("allele");

	public static final Codec<Mixing> CODEC = StringRepresentable.fromEnum(Mixing::values);

	private final String key;

	Mixing(String key) {
		this.key = key;
	}

	@Override
	public String getSerializedName() {
		return key;
	}

	/** For figure sheets and command output (legibility). */
	public String translationKey() {
		return "dwarfcraft.mixing." + key;
	}
}
