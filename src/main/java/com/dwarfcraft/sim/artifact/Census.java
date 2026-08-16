package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * Where the world thinks an object is: one snapshot, written once, never updated again
 * (Artifacts §6.1).
 *
 * <p>At the instant the founding ends and play begins the world writes down where every named
 * object is, and then stops. On the first day of play this is accurate — it is a snapshot of the
 * final state of history, not an early one — and it degrades from there as things move that nobody
 * wrote down. That degradation is the feature: an army marching on an empty ruin because the last
 * thing anyone heard was wrong is a correct outcome (Artifacts §4.3).
 *
 * <p><b>This is a floor, not an answer</b> (Artifacts §6.3). Nobody's belief may be staler than the
 * shared prior; anyone may be more current, if they saw the thing or heard from somebody who did.
 * A knower's actual answer is composed at ask time over this, and composed answers are never stored
 * — there is one snapshot here and per-knower pools elsewhere, and no table of what everyone
 * believes about everything.
 *
 * <h2>A site, never a slot copy</h2>
 *
 * <p>The obvious implementation copies {@link Whereabouts} across, and it is wrong in a way that
 * shows up as absence rather than as an error: an object being <em>carried</em> at that instant
 * would record as being nowhere, and stay permanently unfindable by anyone, because no rumour can
 * make a belief staler and there is nothing under it to be more current than. So this stamps the
 * last <em>site</em> the object was known to be at, and an object that was never at one has no
 * entry at all rather than an entry saying nothing.
 *
 * <p>The year is when the object was there, not when the snapshot was taken (Artifacts §6.5): the
 * world says <em>it was last seen at the fortress in the autumn of year 112</em>, and that refers to
 * when it was there. Learning-time exists only as a gate on whether a rumour is usable yet and is
 * discarded after, so nothing here carries one. No sub-year resolution, because the whole census is
 * written at one instant and the dates in it are the dates of events, not of the writing
 * (Artifacts §11).
 */
public record Census(SiteId site, int year) {
	public static final Codec<Census> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.SITE.fieldOf("site").forGetter(Census::site),
			Codec.INT.fieldOf("year").forGetter(Census::year))
			.apply(instance, Census::new));

	public Census {
		Objects.requireNonNull(site, "site");
	}

	/**
	 * A reference like every other: the site may no longer resolve, and a belief about a place that
	 * has since been unrealised or destroyed is an ordinary belief rather than a broken one.
	 */
	@Override
	public String toString() {
		return "last known at " + site.display() + " in year " + year;
	}
}
