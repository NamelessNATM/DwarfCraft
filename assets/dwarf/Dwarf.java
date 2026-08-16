// Made with Blockbench 5.1.6
// Exported for Minecraft version 1.17+ for Yarn
// Paste this class into your mod and generate all required imports
public class Dwarf extends EntityModel<Entity> {
	private final ModelPart Dwarf;
	public Dwarf(ModelPart root) {
		this.Dwarf = root.getChild("Dwarf");
	}
	public static TexturedModelData getTexturedModelData() {
		ModelData modelData = new ModelData();
		ModelPartData modelPartData = modelData.getRoot();
		ModelPartData Dwarf = modelPartData.addChild("Dwarf", ModelPartBuilder.create().uv(16, 32).cuboid(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new Dilation(0.0F))
		.uv(0, 0).cuboid(-6.0F, -18.0F, -4.0F, 8.0F, 8.0F, 8.0F, new Dilation(0.0F))
		.uv(0, 16).cuboid(-7.0F, -10.0F, -3.0F, 10.0F, 10.0F, 6.0F, new Dilation(0.0F))
		.uv(0, 32).cuboid(-11.0F, -9.0F, -2.0F, 4.0F, 11.0F, 4.0F, new Dilation(0.0F))
		.uv(32, 0).cuboid(3.0F, -9.0F, -2.0F, 4.0F, 11.0F, 4.0F, new Dilation(0.0F))
		.uv(32, 15).cuboid(-6.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, new Dilation(0.0F)), ModelTransform.pivot(2.0F, 18.0F, 0.0F));
		return TexturedModelData.of(modelData, 64, 64);
	}
	@Override
	public void setAngles(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
	}
	@Override
	public void render(MatrixStack matrices, VertexConsumer vertexConsumer, int light, int overlay, float red, float green, float blue, float alpha) {
		Dwarf.render(matrices, vertexConsumer, light, overlay, red, green, blue, alpha);
	}
}