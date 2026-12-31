package dev.xpotato.mc.strata;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import static net.minecraft.world.level.block.Blocks.*;

@EventBusSubscriber(modid="strata",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class MillRenderer implements BlockEntityRenderer<MillHub> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(MillHub.type.get(),MillRenderer::new);
    }
    private final BlockRenderDispatcher blocks;
    private MillRenderer(BlockEntityRendererProvider.Context c) { blocks=c.getBlockRenderDispatcher(); }
    @Override public int getViewDistance() { return 160; }
    @Override public AABB getRenderBoundingBox(MillHub hub) { return new AABB(hub.getBlockPos()).inflate(5,8,5); }
    @Override public void render(MillHub hub,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        if(hub.getLevel()==null) return;
        var facing=hub.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        int sky=net.minecraft.client.renderer.LevelRenderer.getLightColor(hub.getLevel(),hub.getBlockPos().relative(facing));
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.pushPose();
        pose.translate(0,0,.95);
        boolean wheel=hub.getBlockState().getValue(MillHub.WATER);
        float angle=MillHub.degrees(hub.getLevel().getGameTime(),partial);
        pose.mulPose(Axis.ZP.rotationDegrees(wheel?(hub.connected()?-angle:0):angle));
        int inner=net.minecraft.client.renderer.LevelRenderer.getLightColor(hub.getLevel(),hub.getBlockPos().relative(facing.getOpposite(),2).below(5));
        class Sail {
            boolean indoor;
            void piece(Block material,float x,float y,float z,float width,float height,float depth) {
                pose.pushPose();
                pose.translate(x,y,z);
                pose.scale(width,height,depth);
                blocks.renderSingleBlock(material.defaultBlockState(),pose,buffers,indoor?inner:sky,overlay);
                pose.popPose();
            }
        }
        var sail=new Sail();
        sail.piece(DARK_OAK_PLANKS,-.4f,-.4f,-.52f,.8f,.8f,.83f);
        sail.piece(STRIPPED_OAK_LOG,-.22f,-.22f,.31f,.44f,.44f,.12f);
        if(wheel) {
            for(int i=0;i<16;i++) {
                if(i%2==0) sail.piece(STRIPPED_OAK_LOG,-.09f,.27f,-.09f,.18f,1.65f,.18f);
                for(float z:new float[]{-.36f,.24f}) sail.piece(DARK_OAK_PLANKS,-.39f,1.76f,z,.78f,.18f,.12f);
                sail.piece(SPRUCE_PLANKS,-.07f,1.75f,-.36f,.14f,.52f,.72f);
                pose.mulPose(Axis.ZP.rotationDegrees(22.5f));
            }
            pose.popPose();
            pose.popPose();
            return;
        }
        for(int i=0;i<4;i++) {
            sail.piece(SPRUCE_PLANKS,-.14f,.39f,-.13f,.28f,4.32f,.26f);
            sail.piece(WHITE_WOOL,.14f,1.52f,-.05f,1.04f,3.03f,.1f);
            sail.piece(OAK_PLANKS,1.18f,1.44f,-.08f,.09f,3.2f,.16f);
            for(int k=0;k<4;k++) sail.piece(SPRUCE_PLANKS,.14f,1.44f+k*1.04f,-.09f,1.05f,.08f,.18f);
            pose.mulPose(Axis.ZP.rotationDegrees(90));
        }
        pose.popPose();
        if(hub.connected()) {
            sail.indoor=true;
            // Turn the horizontal drive through a crown wheel to the spindle.
            pose.translate(0,0,-2);
            pose.mulPose(Axis.YP.rotationDegrees(-MillHub.degrees(hub.getLevel().getGameTime(),partial)));
            sail.piece(STRIPPED_OAK_LOG,-.14f,-7.04f,-.14f,.28f,6.72f,.28f);
            sail.piece(DARK_OAK_PLANKS,-.37f,-.54f,-.37f,.74f,.18f,.74f);
            for(int i=0;i<8;i++) {
                sail.piece(OAK_PLANKS,-.07f,-.5f,.33f,.14f,.23f,.14f);
                pose.mulPose(Axis.YP.rotationDegrees(45));
            }
            sail.piece(POLISHED_ANDESITE,-.34f,-7.12f,-.34f,.68f,.19f,.68f);
            sail.piece(DARK_OAK_PLANKS,-.065f,-6.94f,-.33f,.13f,.07f,.66f);
        }
        pose.popPose();
    }
}
