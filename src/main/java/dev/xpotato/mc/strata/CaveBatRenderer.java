package dev.xpotato.mc.strata;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="strata",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class CaveBatRenderer extends MobRenderer<CaveBat,CaveBatRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:CaveBat.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new CaveBatRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private CaveBatRenderer(EntityRendererProvider.Context context,CaveBat.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(CaveBat animal) { return texture; }

    static final class Body extends EntityModel<CaveBat> {
        private final ModelPart root;
        private final MeshDefinition mesh=new MeshDefinition();
        private final java.util.List<float[]> scales=new java.util.ArrayList<>();
        private final ModelPart[] moving=new ModelPart[4];
        private int count;
        // One palette cell per cuboid. Model space uses 16 units per block.
        private void box(int c,float x,float y,float z,float w,float h,float d) {
            mesh.getRoot().addOrReplaceChild("p"+scales.size(),CubeListBuilder.create()
                    .texOffs((c%4)*4,(c/4)*2).addBox(-.5f,-.5f,-.5f,1,1,1),PartPose.offset(x,24-y,z));
            scales.add(new float[]{w,h,d});
        }
        Body(CaveBat.Species k) {
            boolean large=k==CaveBat.Species.GREATER_HORSESHOE_BAT;
            box(0,0,5,0,4,7,4);
            box(1,0,8,-1,5,4,4);
            box(4,0,7.5f,-3.2f,large?2.5f:1,large?2:1,1);
            for(int side:new int[]{-1,1}) {
                box(2,side*1.6f,10.5f,-1,1.5f,3,1);
                box(3,side*1.35f,8.5f,-3,.65f,.65f,.4f);
                box(2,side,1,0,.65f,2,.65f);
            }
            for(int side:new int[]{-1,1}) {
                box(2,side*4,6,0,5,.6f,5);
                box(0,side*9,6,-.6f,5,.4f,3.8f);
            }
            count=4;
            root=LayerDefinition.create(mesh,16,16).bakeRoot();
            for(int i=0;i<scales.size();i++) {
                var part=root.getChild("p"+i);
                float[] size=scales.get(i);
                part.xScale=size[0]; part.yScale=size[1]; part.zScale=size[2];
                int index=i-scales.size()+count;
                if(index>=0) moving[index]=part;
            }
        }
        @Override public void setupAnim(CaveBat animal,float walk,float speed,float age,float yaw,float pitch) {
            for(int i=0;i<count;i++) {
                var limb=moving[i];
                var pose=limb.getInitialPose();
                int side=i<2?-1:1;
                float r=animal.isResting()?(i%2==0?1.5f:4.5f):(i%2==0?2.5f:7.5f);
                limb.xScale=animal.isResting()?3:5;
                float angle=animal.isResting()?1.48f:.72f*Mth.sin(age*1.2f);
                limb.x=side*(2+r*Mth.cos(angle));
                limb.y=pose.y+r*Mth.sin(angle);
                limb.zRot=side*angle;
            }
            float scale=animal.kind.height*16/12f;
            root.xScale=root.yScale=root.zScale=scale;
            root.zRot=animal.isResting()?Mth.PI:0;
            root.y=24+(animal.isResting()?12:-24)*scale;
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
