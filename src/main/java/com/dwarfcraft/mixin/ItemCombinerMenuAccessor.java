package com.dwarfcraft.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.ItemCombinerMenu;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the input container shared by every item-combiner menu, so {@link SmithingMenuMixin} can
 * read what went into a smithing table. If this silently stops applying, the build fails at the call
 * site rather than at runtime — it is an accessor, not an injection, so there is nothing to silently
 * not apply.
 *
 * <p><b>Why it exists at all:</b> {@code inputSlots} is declared on {@link ItemCombinerMenu} and
 * inherited by {@code SmithingMenu}, and {@code @Shadow} resolves a field against the target class
 * alone — it does not walk the superclass chain the way method resolution does. A shadow of it from
 * a {@code SmithingMenu} mixin therefore fails at class-load with "was not located in the target
 * class", which is a startup crash rather than anything a player could see. Accessing the field on
 * the class that declares it is the fix; the alternative — making the mixin extend
 * {@code ItemCombinerMenu} to inherit the field for real — buys the same access at the price of a
 * constructor the mixin does not otherwise need.
 *
 * <p>An {@code @Accessor} rather than an {@code @Inject} on purpose (mixins.md's second question):
 * nothing about vanilla's behaviour changes here, and which container the inputs live in stays
 * vanilla's business rather than being re-derived from menu slot indices in our code, which would
 * quietly disagree with it the next time the slot layout moves.
 */
@Mixin(ItemCombinerMenu.class)
public interface ItemCombinerMenuAccessor {
	@Accessor("inputSlots")
	Container dwarfcraft$inputSlots();
}
