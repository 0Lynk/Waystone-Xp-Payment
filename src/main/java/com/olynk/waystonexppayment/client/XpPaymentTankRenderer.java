package com.olynk.waystonexppayment.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.olynk.waystonexppayment.block.entity.XpPaymentTankBlockEntity;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
//? if modern {
/*import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
*///?} else if <1.21.11 {
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.inventory.InventoryMenu;
//?} else {
/*import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.phys.Vec3;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//? if <26.1 {
import net.minecraft.resources.ResourceLocation;
//?}
import net.minecraft.world.level.block.entity.BlockEntity;
//? if legacy {
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
//?} else {
import net.neoforged.neoforge.fluids.FluidStack;
//?}
//? if !legacy && <26.1 {
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
//?}

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws the fluid the tank holds, so its level is visible through the glass.
 *
 * <p>Ender IO draws five faces (top plus the four sides) from the fluid's still sprite, and Create does the same with
 * a smoothed level; a single-block tank needs no more than that, because Create's extra machinery exists to stitch
 * several tank blocks into one multi-block.
 */
//? if <1.21.11 {
public final class XpPaymentTankRenderer implements BlockEntityRenderer<XpPaymentTankBlockEntity> {
//?} else {
/*public final class XpPaymentTankRenderer
        implements BlockEntityRenderer<XpPaymentTankBlockEntity, XpPaymentTankRenderer.State> {

    // Per-frame snapshot handed to the submit stage on 1.21.11+.
    public static final class State extends BlockEntityRenderState {
        private FluidStack fluid = FluidStack.EMPTY;
        private int capacity;
        private float level;
    }
*///?}

    /** Inner face of the glass panes in model units; 1 unit is 1/16 block. */
    private static final float PANE_NEAR = 1.02F;
    private static final float PANE_FAR = 14.98F;
    private static final float UNIT = 1F / 16F;

    /** Keeps the fluid clear of the glass so the two surfaces do not fight over the same depth. */
    private static final float LEVEL_INSET = 0.25F;

    // FULL_BRIGHT's packed value; 26.2 removed the helper class, but the coordinate is vanilla's.
    private static final int FULL_BRIGHT = 0xF000F0;

    /** Below this the surface is thinner than a pixel and reads as a stray line rather than as liquid. */
    private static final float LOWEST_VISIBLE = 0.004F;

    private final Map<BlockEntity, FillAnimation> animations = new WeakHashMap<>();

//? if <1.21.11 {
    @Override
    public void render(XpPaymentTankBlockEntity tank, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int packedLight, int packedOverlay) {
        FluidStack fluid = tank.getTank().getFluid();
        int capacity = tank.getTank().getCapacity();
        if (fluid.isEmpty() || capacity <= 0) {
            return;
        }
        float level = animationFor(tank).advance(fluid.getAmount() / (float) capacity, Util.getMillis());
        if (level < LOWEST_VISIBLE) {
            return;
        }
        //? if legacy {
        IClientFluidTypeExtensions properties = IClientFluidTypeExtensions.of(fluid.getFluid().getFluidType());
        //?} else {
        IClientFluidTypeExtensions properties = IClientFluidTypeExtensions.of(fluid.getFluidType());
        //?}
        ResourceLocation still = properties.getStillTexture(fluid);
        if (still == null) {
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(still);
        // The block casts light for the same fluids, so drawing the surface dim here would make it disagree with the
        // glow the tank gives off.
        //? if legacy {
        int light = TankLight.packed(packedLight, fluid.getFluid().getFluidType().getLightLevel(fluid),
                FULL_BRIGHT);
        //?} else {
        int light = TankLight.packed(packedLight, fluid.getFluidType().getLightLevel(fluid),
                FULL_BRIGHT);
        //?}
        // RenderType.translucent() does not cull, which is why water is visible from below and why a winding mistake
        // here cannot make the fluid vanish; Create makes the same choice for its tanks.
        draw(pose.last(), buffers.getBuffer(RenderType.translucent()), sprite, properties.getTintColor(fluid), level,
                light);
    }
//?} else if !modern {
    /*@Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(XpPaymentTankBlockEntity tank, State state, float partialTick, Vec3 origin,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(tank, state, partialTick, origin, crumbling);
        state.fluid = tank.getTank().getFluid();
        state.capacity = tank.getTank().getCapacity();
        state.level = state.fluid.isEmpty() || state.capacity <= 0 ? 0F
                : animationFor(tank).advance(state.fluid.getAmount() / (float) state.capacity, Util.getMillis());
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        FluidStack fluid = state.fluid;
        if (fluid.isEmpty() || state.capacity <= 0 || state.level < LOWEST_VISIBLE) {
            return;
        }
        IClientFluidTypeExtensions properties = IClientFluidTypeExtensions.of(fluid.getFluidType());
        Identifier still = properties.getStillTexture(fluid);
        if (still == null) {
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getAtlasManager()
                .get(new Material(TextureAtlas.LOCATION_BLOCKS, still));
        int light = TankLight.packed(state.lightCoords, fluid.getFluidType().getLightLevel(fluid), FULL_BRIGHT);
        int tint = properties.getTintColor(fluid);
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS),
                (entry, buffer) -> draw(entry, buffer, sprite, tint, state.level, light));
    }
*///?} else {
    /*@Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(XpPaymentTankBlockEntity tank, State state, float partialTick, Vec3 origin,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(tank, state, partialTick, origin, crumbling);
        state.fluid = tank.getTank().getFluid();
        state.capacity = tank.getTank().getCapacity();
        state.level = state.fluid.isEmpty() || state.capacity <= 0 ? 0F
                : animationFor(tank).advance(state.fluid.getAmount() / (float) state.capacity, Util.getMillis());
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        FluidStack fluid = state.fluid;
        if (fluid.isEmpty() || state.capacity <= 0 || state.level < LOWEST_VISIBLE) {
            return;
        }
        FluidState fluidState = fluid.getFluid().defaultFluidState();
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluidState);
        TextureAtlasSprite sprite = model == null ? null : model.stillMaterial().sprite();
        if (sprite == null) {
            return;
        }
        int light = TankLight.packed(state.lightCoords, fluid.getFluidType().getLightLevel(fluid),
                FULL_BRIGHT);
        FluidTintSource tintSource = model.fluidTintSource();
        // -1 is the renderer's "no tint" input; a fluid type without a tint source keeps its own colours.
        int tint = tintSource != null ? tintSource.colorAsStack(fluid) : -1;
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS),
                (entry, buffer) -> draw(entry, buffer, sprite, tint, state.level, light));
    }
*///?}

    /**
     * One renderer serves every tank of this type, so the easing is kept per tank instead of on the renderer.
     *
     * <p>Weak keys let a tank that unloads take its animation with it.
     */
    private FillAnimation animationFor(BlockEntity tank) {
        return animations.computeIfAbsent(tank, ignored -> new FillAnimation());
    }

    private static void draw(PoseStack.Pose entry, VertexConsumer buffer, TextureAtlasSprite sprite, int tint,
            float level,
            int light) {
        float red = (tint >> 16 & 0xFF) / 255F;
        float green = (tint >> 8 & 0xFF) / 255F;
        float blue = (tint & 0xFF) / 255F;
        float near = (PANE_NEAR + LEVEL_INSET) * UNIT;
        float far = (PANE_FAR - LEVEL_INSET) * UNIT;
        float top = near + level * (far - near);

        // The sides keep the sprite at its own scale, anchored at the bottom: a half-full tank shows the lower half of
        // the texture instead of squashing all of it into the visible band (which is what makes Ender IO's cheap
        // fluids look like they are boiling).
        float u0 = sprite.getU(0F);
        float u1 = sprite.getU(1F);
        float bottom = sprite.getV(1F);
        float bandTop = sprite.getV(1F - level);
        for (TankFaces.Side side : TankFaces.Side.values()) {
            boolean isTop = side == TankFaces.Side.TOP;
            put(buffer, entry, light, red, green, blue,
                    TankFaces.of(side, near, far, top, u0, u1, bottom, isTop ? sprite.getV(0F) : bandTop));
        }
    }

    private static void put(VertexConsumer buffer, PoseStack.Pose pose, int light, float red, float green, float blue,
            TankFaces.Quad quad) {
        for (TankFaces.Corner corner : quad.corners()) {
            //? if legacy {
            buffer.vertex(pose.pose(), corner.x(), corner.y(), corner.z())
                    .color(red, green, blue, 1F)
                    .uv(corner.u(), corner.v())
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light)
                    .normal(pose.normal(), quad.normalX(), quad.normalY(), quad.normalZ())
                    .endVertex();
            //?} else {
            buffer.addVertex(pose, corner.x(), corner.y(), corner.z())
                    .setColor(red, green, blue, 1F)
                    .setUv(corner.u(), corner.v())
                    .setLight(light)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setNormal(pose, quad.normalX(), quad.normalY(), quad.normalZ());
            //?}
        }
    }
}
