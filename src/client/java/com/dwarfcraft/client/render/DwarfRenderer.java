package com.dwarfcraft.client.render;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.entity.DwarfEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class DwarfRenderer
		extends MobRenderer<DwarfEntity, LivingEntityRenderState, DwarfModel> {
	private static final Identifier TEXTURE = DwarfCraft.id("textures/entity/dwarf.png");

	public DwarfRenderer(EntityRendererProvider.Context context) {
		super(context, new DwarfModel(context.bakeLayer(ModModelLayers.DWARF)), 0.4F);
	}

	@Override
	public LivingEntityRenderState createRenderState() {
		return new LivingEntityRenderState();
	}

	@Override
	public Identifier getTextureLocation(LivingEntityRenderState state) {
		return TEXTURE;
	}
}
