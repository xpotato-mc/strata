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
public final class AlpineRenderer extends MobRenderer<AlpineAnimal,AlpineRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:AlpineAnimal.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new AlpineRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private AlpineRenderer(EntityRendererProvider.Context context,AlpineAnimal.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(AlpineAnimal animal) { return texture; }

    static final class Body extends EntityModel<AlpineAnimal> {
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
        Body(AlpineAnimal.Species k) {
            switch(k) {
                case GOLDEN_EAGLE -> {
                    box(0,0,6,0,7,8,10);
                    box(1,0,10,-4,5,5,5);
                    box(3,0,9,-7,2,2,2);
                    box(2,0,5,6,6,2,6);
                    for(int side:new int[]{-1,1}) {
                        box(4,side*2,10.5f,-6.5f,1,1,1);
                        box(3,side*1.6f,1,0,1,2,3);
                    }
                    // The last four parts are the two wings and their dark primaries.
                    for(int side:new int[]{-1,1}) {
                        box(0,side*4,6,1,2,7,9);
                        box(2,side*4,5,5,2,5,4);
                    }
                }
                case PIKA -> {
                    box(0,0,2.3f,0,5,3.6f,6);
                    box(0,0,3,-2.7f,4.2f,3.2f,3);
                    box(1,0,2,-4,2,1,1);
                    for(int side:new int[]{-1,1}) {
                        box(2,side*1.6f,4.8f,-2.4f,1.4f,1.5f,1);
                        box(4,side*1.45f,3.5f,-4.18f,.7f,.7f,.5f);
                    }
                    legs(1.5f,1.9f,1,1);
                }
                case ALPINE_IBEX,REINDEER -> {
                    boolean deer=k==AlpineAnimal.Species.REINDEER;
                    float y=deer?20:15;
                    box(0,0,y-4,0,10,9,17);
                    box(deer?1:0,0,y-1,-7,6,9,6);
                    box(0,0,y,-10,6,6,6);
                    box(2,0,y-1,-14,4,3,3);
                    box(3,0,y-4,9,3,3,3);
                    for(int side:new int[]{-1,1}) {
                        box(4,side*2.9f,y+.5f,-11.5f,1,1,1);
                        box(0,side*3.6f,y+2,-8,2,2,2);
                        if(deer) {
                            box(3,side*2,y+4,-9,1.4f,4,1.4f);
                            box(3,side*4,y+6,-9,5,1.4f,1.4f);
                            box(3,side*6,y+8,-9,1.4f,5,1.4f);
                            box(3,side*4,y+7,-9,1,3,1);
                            box(3,side*6,y+10,-10.5f,1,1,4);
                        } else {
                            for(int i=0;i<5;i++)
                                box(1,side*(1.7f+i*.34f),y+3+Math.min(i,3)*1.4f,-10+i*1.5f,1.6f,2,2);
                        }
                    }
                    legs(3.4f,5.7f,2.3f,y-8);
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
        @Override public void setupAnim(AlpineAnimal animal,float walk,float speed,float age,float yaw,float pitch) {
            if(animal.kind==AlpineAnimal.Species.GOLDEN_EAGLE) {
                boolean spread=animal.gliding();
                for(int i=0;i<4;i++) {
                    var part=moving[i];
                    int side=i<2?-1:1;
                    boolean tip=(i&1)==1;
                    float[] size=scales.get(scales.size()-4+i);
                    part.x=spread?side*(tip?17:9):part.getInitialPose().x;
                    float bank=spread?Mth.sin(age*.12f)*.12f:0;
                    float beat=spread && animal.getDeltaMovement().y>0?Mth.sin(age*.9f)*.18f:0;
                    part.zRot=bank+side*beat;
                    part.y=spread?16+part.x*part.zRot:part.getInitialPose().y;
                    part.z=spread?(tip?2:0):part.getInitialPose().z;
                    part.xScale=spread?(tip?6:11):size[0];
                    part.yScale=spread?1.4f:size[1];
                    part.zScale=spread?(tip?7:9):size[2];
                }
                return;
            }
            for(int i=0;i<count;i++) {
                var leg=moving[i];
                leg.xRot=Mth.cos(walk*.7f)*Math.min(speed,1f)*.6f*(i==0 || i==3?1:-1);
                leg.z=leg.getInitialPose().z+leg.yScale*.5f*Mth.sin(leg.xRot);
                leg.y=leg.getInitialPose().y+leg.yScale*.5f*(Mth.cos(leg.xRot)-1);
            }
        }
        private void legs(float x,float z,float width,float height) {
            for(int i=0;i<4;i++) box(2,(i<2?-x:x),height/2,(i%2==0?-z:z),width,height,width);
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
