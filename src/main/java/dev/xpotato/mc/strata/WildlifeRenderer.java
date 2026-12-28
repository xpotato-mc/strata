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
public final class WildlifeRenderer extends MobRenderer<Wildlife,WildlifeRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:Wildlife.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new WildlifeRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private WildlifeRenderer(EntityRendererProvider.Context context,Wildlife.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override public ResourceLocation getTextureLocation(Wildlife animal) { return texture; }

    static final class Body extends EntityModel<Wildlife> {
        private final ModelPart root;
        private final MeshDefinition mesh=new MeshDefinition();
        private final java.util.List<float[]> scales=new java.util.ArrayList<>();
        private final ModelPart[] moving=new ModelPart[12];
        private int count;
        // One palette cell per cuboid. Model space uses 16 units per block.
        private void box(int c,float x,float y,float z,float w,float h,float d) {
            mesh.getRoot().addOrReplaceChild("p"+scales.size(),CubeListBuilder.create()
                    .texOffs((c%4)*4,(c/4)*2).addBox(-.5f,-.5f,-.5f,1,1,1),PartPose.offset(x,24-y,z));
            scales.add(new float[]{w,h,d});
        }
        Body(Wildlife.Species k) {
            switch(k) {
                case FIDDLER_CRAB, VENT_CRAB -> {
                    boolean large=k==Wildlife.Species.FIDDLER_CRAB;
                    box(0,0,2.5f,0,6,2.5f,4);
                    for(int side:new int[]{-1,1}) {
                        box(3,side*1.6f,4,-1.6f,.8f,1.2f,.8f);
                        float r=large && side==1?3:1.4f;
                        box(1,side*3,2.8f,-3,r,r,2);
                        box(2,side*3,3.6f,-4,r*.65f,r*.45f,1);
                    }
                    for(int side:new int[]{-1,1}) for(int i=0;i<4;i++)
                        box(4,side*3.4f,1,i-1.5f,2.6f,1.1f,.55f);
                    count=8;
                }
                case MUDSKIPPER -> {
                    box(0,0,1.4f,0,3,2.5f,7);
                    box(1,0,2,.5f,1,2.7f,3);
                    for(int side:new int[]{-1,1}) {
                        box(3,side*.95f,3,-2.7f,1,1.3f,1);
                        for(int i=0;i<3;i++) box(2,side*1.5f,1.7f,i*1.5f-1,.25f,.55f,.5f);
                    }
                    box(4,0,1.3f,4.3f,.55f,2.1f,2);
                    for(int side:new int[]{-1,1}) box(1,side*2,.6f,-1,2,.7f,2);
                    count=3;
                }
                case RED_SQUIRREL -> {
                    box(0,0,3,0,4,5,5);
                    box(2,0,3,-2,3,3.6f,2);
                    box(1,0,6,-2,4,3.6f,4);
                    for(int side:new int[]{-1,1}) {
                        box(0,side*1.45f,8,-1.6f,1,2,1);
                        box(3,side*1.28f,6.5f,-4,.7f,.8f,.45f);
                        box(4,side*1.5f,.7f,0,1,1.4f,3);
                    }
                    box(1,0,4,3.5f,3,5,3);
                    box(0,0,7,4.5f,3.7f,5,3.5f);
                    box(2,0,9.3f,3.8f,3.2f,1.4f,3);
                    count=3;
                }
                case SIKA_DEER, JAPANESE_SEROW -> {
                    boolean deer=k==Wildlife.Species.SIKA_DEER;
                    float head=deer?19:16;
                    box(0,0,11,0,8,deer?7:9,14);
                    box(2,0,11,6.6f,5,5,1.2f);
                    box(1,0,head-4,-5,5,deer?8:6,5);
                    box(1,0,head,-7,5,5,6);
                    box(2,0,head-1,-10,4,2.5f,3);
                    box(3,0,head-1,-11.5f,3,1.5f,1);
                    for(int side:new int[]{-1,1}) {
                        box(3,side*2.5f,head+.4f,-8,.5f,1,1);
                        box(0,side*3,head+3,-6,2,3,1);
                        if(deer) {
                            for(int i=0;i<5;i++) box(2,side*4,12+i%2,i*2-3,.5f,1,1);
                        } else box(4,side*1.4f,head+3,-7,1,3,1);
                    }
                    for(int side:new int[]{-1,1}) for(int end:new int[]{-1,1})
                        box(4,side*2.6f,4,end*5,deer?1.7f:2.5f,8,2);
                    count=4;
                }
                case SEA_URCHIN -> {
                    box(0,0,2,0,4,3,4);
                    for(int i=0;i<12;i++) {
                        float a=i*.523599f;
                        box(i%3,2.2f*Mth.cos(a),2,2.2f*Mth.sin(a),.55f,2+i%3,.55f);
                    }
                    box(1,0,4,0,.6f,2,.6f);
                }
            }
            root=LayerDefinition.create(mesh,16,16).bakeRoot();
            for(int i=0;i<scales.size();i++) {
                var part=root.getChild("p"+i);
                float[] size=scales.get(i);
                part.xScale=size[0]; part.yScale=size[1]; part.zScale=size[2];
                int index=i-scales.size()+count;
                if(index>=0) moving[index]=part;
            }
            scales.clear();
        }
        @Override public void setupAnim(Wildlife animal,float walk,float speed,float age,float yaw,float pitch) {
            for(int i=0;i<count;i++) {
                var part=moving[i];
                float wave=Mth.sin(age*.3f+i*1.4f);
                if(animal.kind==Wildlife.Species.RED_SQUIRREL) part.x=wave*.35f;
                else if(animal.kind.woodland()) {
                    part.xRot=Mth.cos(walk*.66f)*Math.min(speed,1f)*.7f*(i==0 || i==3?1:-1);
                    part.z=(i%2==0?-5:5)+4*Mth.sin(part.xRot);
                }
                else part.yRot=wave*.26f;
            }
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
