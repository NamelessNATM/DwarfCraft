package com.dwarfcraft.mixin;

import com.dwarfcraft.sim.artifact.SmithingHook;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks {@link SmithingMenu#onTake} so that a named item upgraded at a smithing table keeps its name
 * <em>and</em> its record (Artifacts §8.2). If this silently stops applying, the name still rides
 * across on vanilla's component copy and the ledger goes on describing the object as what it used to
 * be — a wrong answer nothing throws about — which is why {@code require = 1} makes a missed
 * injection a crash.
 *
 * <p>No Fabric API event covers taking a result out of an item-combiner menu, and an
 * {@code @Accessor} cannot observe a call, so an injection is the first of mixins.md's three options
 * that works. HEAD is the injection point because the hook needs the base stack, which this method
 * is about to shrink away: vanilla's own body awards the recipe and then calls
 * {@code shrinkStackInSlot} on all three inputs. It reads state and decides nothing about the call,
 * so it chains with any other mod injecting here.
 *
 * <p>The result is the argument rather than a slot read: by the time this runs the player has it,
 * and the stack passed in is the one they are holding.
 *
 * <p>The base stack comes through {@link ItemCombinerMenuAccessor} rather than a {@code @Shadow}
 * here, because {@code inputSlots} is inherited rather than declared on {@code SmithingMenu} and a
 * field shadow does not search the superclass chain. See that class for the whole of it.
 */
@Mixin(SmithingMenu.class)
abstract class SmithingMenuMixin {
	@Inject(method = "onTake", at = @At("HEAD"), require = 1)
	private void dwarfcraft$carryTheNameAcross(Player player, ItemStack result,
			CallbackInfo callback) {
		Container inputSlots = ((ItemCombinerMenuAccessor) (Object) this).dwarfcraft$inputSlots();
		SmithingHook.onResultTaken(player, inputSlots.getItem(SmithingMenu.BASE_SLOT), result);
	}
}
