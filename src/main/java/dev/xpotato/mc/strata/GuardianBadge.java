package dev.xpotato.mc.strata;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.IronGolemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// Cosmetic only: no synced data, spawning, drops or AI changes.
@EventBusSubscriber(modid="strata",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class GuardianBadge extends RenderLayer<IronGolem,IronGolemModel<IronGolem>> {
    private GuardianBadge(IronGolemRenderer renderer) { super(renderer); }
    @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers e) {
        Object renderer=e.getRenderer(EntityType.IRON_GOLEM);
        if(renderer instanceof IronGolemRenderer iron) iron.addLayer(new GuardianBadge(iron));
    }
    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,IronGolem golem,
            float walk,float speed,float partial,float age,float yaw,float pitch) {
        if(golem.isInvisible() || golem.isPlayerCreated() || golem.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>1024) return;
        var biome=golem.level().getBiome(golem.blockPosition());
        var stone=biome.is(Region.MONTANE)?Blocks.POLISHED_GRANITE:biome.is(Region.WOODS)?Blocks.CHISELED_STONE_BRICKS:
                biome.is(Region.MARSH) || biome.is(Region.DELTA)?Blocks.PRISMARINE_BRICKS:null;
        if(stone==null) return;
        pose.pushPose();
        pose.translate(-.1875,-.30,-.44);
        pose.scale(.375f,.375f,.085f);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(stone.defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
