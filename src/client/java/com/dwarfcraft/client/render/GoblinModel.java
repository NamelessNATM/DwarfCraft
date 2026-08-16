package com.dwarfcraft.client.render;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/**
 * The goblin's geometry, rebuilt from {@code assets/goblin/Goblin.bbmodel}.
 *
 * <p>Blockbench puts the head group's three cubes on one part and leaves body, arms and legs as
 * loose cubes on the {@code goblin} part; the limbs are split into parts of their own here because a
 * cube cannot be animated without one. Cube positions, texture offsets and per-cube mirroring are
 * otherwise exactly what the export produced. Model coordinates are vanilla's, y running downward
 * from the top of the entity, so the ground is y = 24 and the head reaches y = 4.
 *
 * <p><b>The root pivot is zeroed.</b> The bbmodel's root group sits at {@code (2, 5, 0)} in
 * Blockbench space, which the export emits as {@code PartPose.offset(-2, 19, 0)}. That offset is
 * folded into the children here so {@code goblin} is {@link PartPose#ZERO} and every child pivot
 * below is an absolute model coordinate. Nothing moves: the root carries no rotation, so a
 * translation on it and the same translation on each child are the same transform. It is written
 * this way so the numbers stay readable against the ground plane rather than against a root that
 * happens to sit off-origin.
 *
 * <p><b>The ears are one flat plate</b>, 20 wide and 1 deep, passing straight through the head;
 * the points are cut into it by alpha-0 pixels in the texture rather than by geometry. That fixes
 * the render type to {@link RenderTypes#entityCutout}, the same one the elf's hair needs: it
 * discards fully transparent fragments instead of blending them, so the erased corners write no
 * depth and disappear cleanly against whatever is behind them. It is also a no-cull type in 26.2,
 * which a one-deep plate seen from both sides needs.
 */
public class GoblinModel extends EntityModel<LivingEntityRenderState> {
	private static final float LIMB_SWING_SCALE = 0.6662F;

	private final ModelPart head;
	private final ModelPart body;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;

	public GoblinModel(ModelPart root) {
		super(root, RenderTypes::entityCutout);

		ModelPart goblin = root.getChild("goblin");
		this.head = goblin.getChild("head");
		this.body = goblin.getChild("body");
		this.rightArm = goblin.getChild("right_arm");
		this.leftArm = goblin.getChild("left_arm");
		this.rightLeg = goblin.getChild("right_leg");
		this.leftLeg = goblin.getChild("left_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition goblin = root.addOrReplaceChild("goblin",
				CubeListBuilder.create(),
				PartPose.ZERO);

		// Pivot at the neck (the bottom of the head cube), so head yaw and pitch turn the ear plate
		// and the nose with it.
		goblin.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0)
						.addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
						.texOffs(0, 40)
						.addBox(-10.0F, -6.0F, -1.0F, 20.0F, 4.0F, 1.0F)
						.texOffs(32, 0)
						.addBox(-1.0F, -4.0F, -7.0F, 2.0F, 3.0F, 3.0F),
				PartPose.offset(0.0F, 12.0F, 0.0F));

		goblin.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(0, 16)
						.addBox(-4.0F, 0.0F, -2.0F, 8.0F, 7.0F, 4.0F),
				PartPose.offset(0.0F, 12.0F, 0.0F));

		goblin.addOrReplaceChild("right_arm",
				CubeListBuilder.create().texOffs(32, 16).mirror()
						.addBox(-2.0F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F)
						.mirror(false),
				PartPose.offset(-5.0F, 12.0F, 0.0F));

		goblin.addOrReplaceChild("left_arm",
				CubeListBuilder.create().texOffs(32, 16)
						.addBox(-1.0F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F),
				PartPose.offset(5.0F, 12.0F, 0.0F));

		goblin.addOrReplaceChild("right_leg",
				CubeListBuilder.create().texOffs(0, 32).mirror()
						.addBox(-1.5F, 0.0F, -1.5F, 3.0F, 5.0F, 3.0F)
						.mirror(false),
				PartPose.offset(-2.0F, 19.0F, 0.0F));

		goblin.addOrReplaceChild("left_leg",
				CubeListBuilder.create().texOffs(0, 32)
						.addBox(-1.5F, 0.0F, -1.5F, 3.0F, 5.0F, 3.0F),
				PartPose.offset(2.0F, 19.0F, 0.0F));

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);

		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;

		float walk = state.walkAnimationPos;
		float speed = state.walkAnimationSpeed;

		this.rightArm.xRot = Mth.cos(walk * LIMB_SWING_SCALE + Mth.PI) * 2.0F * speed * 0.5F;
		this.leftArm.xRot = Mth.cos(walk * LIMB_SWING_SCALE) * 2.0F * speed * 0.5F;
		this.rightLeg.xRot = Mth.cos(walk * LIMB_SWING_SCALE) * 1.4F * speed;
		this.leftLeg.xRot = Mth.cos(walk * LIMB_SWING_SCALE + Mth.PI) * 1.4F * speed;
	}
}
