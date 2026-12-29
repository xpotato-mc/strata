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
public final class RainforestRenderer extends MobRenderer<RainforestAnimal,RainforestRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:RainforestAnimal.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new RainforestRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private RainforestRenderer(EntityRendererProvider.Context context,RainforestAnimal.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(RainforestAnimal animal) { return texture; }

    static final class Body extends EntityModel<RainforestAnimal> {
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
        Body(RainforestAnimal.Species k) {
            switch(k) {
                case TOUCAN -> {
                    box(0,0,5,0,5,6,7);
                    box(0,0,8,-2,5,5,5);
                    box(1,0,6,-3.4f,4,4,2);
                    box(3,0,8,-7,3,3,6);
                    box(4,0,7.6f,-10,2.8f,2.7f,1.5f);
                    box(2,0,4,5,3,1,5);
                    for(int side:new int[]{-1,1}) {
                        box(3,side*2.5f,8,-3,1,1,1);
                        box(2,side,1,0,1,2,2);
                    }
                    for(int side:new int[]{-1,1}) {
                        box(2,side*2.7f,5,0,1,5,6);
                        box(0,side*2.7f,4,3,1,3,3);
                    }
                }
                case BLUE_MORPHO -> {
                    box(3,0,1,0,1,1,5);
                    for(int side:new int[]{-1,1}) {
                        box(2,side*.7f,1.5f,-2.7f,.3f,.5f,2);
                        box(4,side*.7f,1.5f,-3.7f,.4f,.4f,.4f);
                    }
                    for(int side:new int[]{-1,1}) {
                        box(0,side*2.5f,1,-1,4.5f,.45f,4);
                        box(1,side*2,1,1.9f,3,.4f,2);
                    }
                }
                case SLOTH -> {
                    box(0,0,6,1,7,10,6);
                    box(1,0,10,-1,7,5,5);
                    box(3,0,9,-3.6f,1.4f,1,1);
                    for(int side:new int[]{-1,1}) {
                        box(2,side*2,10,-3.5f,2.8f,1.4f,.6f);
                        box(3,side*1.6f,10,-3.9f,.8f,.8f,.4f);
                        box(4,side*3,10,-5,.9f,.8f,2);
                    }
                    for(int side:new int[]{-1,1}) {
                        box(2,side*3,9,-2,1.8f,2,7);
                        box(0,side*3,2,-2,2,2.5f,6);
                    }
                }
                case TAPIR -> {
                    box(0,0,10,-5,12,10,10);
                    box(1,0,10,3,12.5f,10.2f,7);
                    box(0,0,10,9,12,10,6);
                    box(0,0,12,-12,8,8,8);
                    box(2,0,10,-17,5,4,5);
                    box(0,0,8,-19,4,4,2);
                    for(int side:new int[]{-1,1}) {
                        box(4,side*3.9f,13,-14,1,1,1);
                        box(3,side*3,17,-11,2,3,2);
                        box(2,side*3,16,-11,2.2f,2.5f,2.2f);
                    }
                    for(int i=0;i<4;i++) box(2,i<2?-4:4,3,(i&1)==0?-6:7,3.1f,6,3.3f);
                }
                case POISON_DART_FROG -> {
                    box(0,0,1.5f,0,3,2,4);
                    box(1,0,1.9f,-1.8f,3.4f,2,2.3f);
                    for(int side:new int[]{-1,1}) {
                        box(3,side*1.2f,2.8f,-2,.9f,1,1);
                        box(4,side*1.2f,3,-2.5f,.35f,.35f,.2f);
                        box(2,side*.7f,2.5f,side*.6f,.65f,.3f,.7f);
                    }
                    for(int side:new int[]{-1,1}) {
                        box(2,side*1.65f,.65f,-1,.65f,1.3f,1.5f);
                        box(0,side*2,.8f,1,1.2f,1.5f,2.6f);
                    }
                }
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
        @Override public void setupAnim(RainforestAnimal animal,float walk,float speed,float age,float yaw,float pitch) {
            for(int i=0;i<count;i++) {
                var limb=moving[i];
                var pose=limb.getInitialPose();
                int side=i<2?-1:1;
                boolean tip=(i&1)==1;
                switch(animal.kind) {
                    case TOUCAN,BLUE_MORPHO -> {
                        boolean bird=animal.kind==RainforestAnimal.Species.TOUCAN;
                        boolean active=animal.suspended();
                        float beat=active?.62f*Mth.sin(age*(bird?.95f:1.35f)):bird?0:-1.15f;
                        if(bird) {
                            var size=scales.get(scales.size()-4+i);
                            limb.xScale=active?(tip?4:6):size[0];
                            limb.yScale=active?1:size[1];
                            limb.z=active?(tip?1:0):pose.z;
                        }
                        float arm=bird?(tip?11:6):Math.abs(pose.x);
                        limb.x=bird && !active?pose.x:side*arm*Mth.cos(beat);
                        limb.y=bird && !active?pose.y:(bird?19:23)+arm*Mth.sin(beat);
                        limb.zRot=side*beat;
                    }
                    case SLOTH -> limb.xRot=animal.suspended()?side*(tip?-.25f:.25f)*Mth.sin(age*.12f):-.55f;
                    case POISON_DART_FROG -> limb.xRot=animal.onGround()?0:tip?.8f:-.35f;
                    case TAPIR -> {
                        limb.xRot=Mth.cos(walk*.7f)*Math.min(speed,1f)*.6f*(i==0 || i==3?1:-1);
                        limb.z=pose.z+3*Mth.sin(limb.xRot);
                        limb.y=pose.y+3*(Mth.cos(limb.xRot)-1);
                    }
                }
            }
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
