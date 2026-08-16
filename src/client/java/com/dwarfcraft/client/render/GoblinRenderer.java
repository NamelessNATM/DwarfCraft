package com.dwarfcraft.client.render;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.entity.GoblinEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class GoblinRenderer
		extends MobRenderer<GoblinEntity, LivingEntityRenderState, GoblinModel> {
	private static final Identifier TEXTURE = DwarfCraft.id("textures/entity/goblin.png");

	public GoblinRenderer(EntityRendererProvider.Context context) {
		super(context, new GoblinModel(context.bakeLayer(ModModelLayers.GOBLIN)), 0.35F);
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
