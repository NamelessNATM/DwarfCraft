package com.dwarfcraft.sim.lexicon;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * A culture's palettes, one per name slot (§S10.3). Slots are ids ({@code dwarfcraft:front_compound},
 * {@code dwarfcraft:of_x}, …) so adding a slot is a data change.
 *
 * <p>The interesting behaviour is the absent key: a slot with no palette resolves to
 * {@link Palette#UNRESTRICTED}, which draws from the whole lexicon. That is §S10.4's rule stated
 * once, in the one place that answers "what is this slot allowed to use" — a culture that specifies
 * only its noun palette gets the full lexicon for its modifiers, not nothing.
 *
 * <p>This is the shape a culture resource embeds when cultures land; it is deliberately not a
 * resource of its own, because a palette set has no meaning apart from the culture that holds it.
 */
public record PaletteSet(Map<Identifier, Palette> bySlot) {
	/** Every slot unrestricted. What a culture that specifies no palettes at all behaves as. */
	public static final PaletteSet UNRESTRICTED = new PaletteSet(Map.of());

	public static final Codec<PaletteSet> CODEC =
			Codec.unboundedMap(Identifier.CODEC, Palette.CODEC).xmap(PaletteSet::new, PaletteSet::bySlot);

	public PaletteSet {
		bySlot = Map.copyOf(bySlot);
	}

	/** The palette for {@code slot}, widening to the whole lexicon if the culture omits it. */
	public Palette forSlot(Identifier slot) {
		return bySlot.getOrDefault(slot, Palette.UNRESTRICTED);
	}

	/**
	 * Every slot's resolution against {@code lexicon}. Intended for a load-time check or a debug
	 * command: any entry reporting {@link Palette.Resolution#widened()} names a group nothing is in.
	 * Only slots this set actually specifies appear — an omitted slot cannot be misconfigured.
	 */
	public Map<Identifier, Palette.Resolution> resolveAll(Lexicon lexicon) {
		Map<Identifier, Palette.Resolution> resolved = new HashMap<>(bySlot.size());
		bySlot.forEach((slot, palette) -> resolved.put(slot, palette.resolve(lexicon)));
		return Map.copyOf(resolved);
	}
}
