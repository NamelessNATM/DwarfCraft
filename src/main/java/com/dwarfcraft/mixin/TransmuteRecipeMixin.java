package com.dwarfcraft.mixin;

import com.dwarfcraft.sim.artifact.ArtifactMint;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.crafting.TransmuteRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hooks {@link TransmuteRecipe}'s shared assembler so that <b>no recipe result inherits an input's
 * name</b> (Artifacts §8.3). If this silently stops applying, cloning a named book produces a second
 * item pointing at the one record, and the world starts multiplying named objects at the rate players
 * craft — which is why {@code require = 1} makes a missed injection a crash.
 *
 * <p><b>This is the class rather than three recipes.</b> {@code createWithOriginalComponents} is the
 * one place in the game where an input's component patch is applied to a recipe's template, and every
 * result that inherits anything comes through it: book cloning, banner duplication, shield
 * decoration, firework star fading, map extending, dyeing, crafting transmutes and the smithing
 * upgrade. A recipe Mojang adds tomorrow inherits through the same call and is cut by the same line.
 * Everything else assembles from a bare template and never had anything to inherit.
 *
 * <p>Ruling out mixins.md's first two options: no Fabric API event sees a recipe assembling a result,
 * and an {@code @Accessor} cannot change a value. The value being changed is a patch on its way into
 * an object that does not exist yet — the flag is never taken off a living item, which is what keeps
 * §11.2's latch a latch. {@code @ModifyExpressionValue} is chosen over {@code @Redirect} for
 * mixins.md's reason: two mods redirecting one call is a crash, and this one only narrows a value.
 *
 * <p>The transformations §8.2 <em>does</em> preserve are named again afterwards by the doors that
 * know about them ({@code SmithingHook}), so a recipe that keeps a name is a decision somebody wrote
 * down rather than an accident of which vanilla helper it happens to call.
 */
@Mixin(TransmuteRecipe.class)
abstract class TransmuteRecipeMixin {
	@ModifyExpressionValue(
			method = "createWithOriginalComponents(Lnet/minecraft/world/item/ItemStackTemplate;"
					+ "Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/ItemStack;",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/item/ItemStack;getComponentsPatch()"
							+ "Lnet/minecraft/core/component/DataComponentPatch;"),
			require = 1)
	private static DataComponentPatch dwarfcraft$cutInheritance(DataComponentPatch carried) {
		return ArtifactMint.uninherited(carried);
	}
}
