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
                case FIELD_GRASSHOPPER, MARSH_CRICKET, ALPINE_GRASSHOPPER, DESERT_LOCUST, CAVE_CRICKET -> {
                    boolean cricket=k==Wildlife.Species.CAVE_CRICKET || k==Wildlife.Species.MARSH_CRICKET;
                    box(0,0,1.55f,0,1.6f,1.4f,cricket?3:4);
                    box(1,0,2,-1.6f,1.7f,1.5f,1.5f);
                    box(2,0,2,.6f,1.7f,.45f,3);
                    for(int s:new int[]{-1,1}) {
                        box(3,.7f*s,2.3f,-2.15f,.5f,.6f,.4f);
                        box(4,.55f*s,2.8f,-2.4f,.18f,.2f,cricket?3:1.4f);
                        box(1,s*1.1f,1.8f,1,.6f,1.5f,1.8f);
                    }
                    for(int s:new int[]{-1,1}) for(int n=-1;n<=1;n++)
                        box(4,1.2f*s,.65f,1.5f*n,.55f,1.3f,n==1?2:.6f);
                    count=6;
                }
                case ROCK_PTARMIGAN -> {
                    box(0,0,4,0,5,5,7);
                    box(2,0,6.8f,-2.5f,4,4,4);
                    box(3,0,6,-4.9f,1.5f,1,1.6f);
                    box(3,0,5,4,3,1,2);
                    for(int s:new int[]{-1,1}) {
                        box(1,s*2.6f,4.6f,.4f,1,3,6);
                        box(3,s*1.8f,7,-3.9f,.6f,.7f,.55f);
                        box(4,s*1.8f,7.6f,-3.9f,.8f,.5f,.5f);
                    }
                    for(int s:new int[]{-1,1}) box(2,s*1.3f,1,0,1,2,1);
                    count=2;
                }
                case TREE_FROG, CAVE_SALAMANDER -> {
                    boolean frog=k==Wildlife.Species.TREE_FROG;
                    box(0,0,1.6f,0,3,2,frog?3:5);
                    box(2,0,1,-1,3,.9f,3);
                    box(1,0,2,-1.9f,3.6f,1.8f,2.3f);
                    if(!frog) {
                        box(0,0,1.4f,4.2f,1.4f,1,4);
                        for(int n=-1;n<=1;n++) box(2,n*.62f,2.6f,n+1,.75f,.2f,.6f);
                    }
                    for(int s:new int[]{-1,1}) {
                        box(3,s*1.2f,frog?3:2.45f,-2.6f,.75f,.8f,.7f);
                        box(4,s*1.6f,1.8f,-1,.5f,.55f,2.6f);
                    }
                    for(int s:new int[]{-1,1}) for(int n:new int[]{-1,1})
                        box(0,1.8f*s,.7f,n*1.3f,n>0 && frog?1.5f:.75f,1.4f,1.7f);
                    count=4;
                }
                case FENNEC, STOAT, HEDGEHOG, LEMMING -> {
                    boolean fox=k==Wildlife.Species.FENNEC,stoat=k==Wildlife.Species.STOAT;
                    boolean spines=k==Wildlife.Species.HEDGEHOG;
                    float r=fox?1:stoat?.65f:spines?.8f:.55f;
                    float longBody=stoat?6:3.5f;
                    box(0,0,3.5f*r,0,5*r,4*r,longBody*2*r);
                    box(2,0,2*r,0,4.5f*r,1.4f*r,longBody*1.9f*r);
                    box(1,0,4.6f*r,-longBody*r,4*r,3.8f*r,4*r);
                    box(2,0,4*r,-(longBody+2)*r,2.6f*r,1.8f*r,2*r);
                    box(3,0,4.3f*r,-(longBody+3)*r,r,r,.7f*r);
                    if(fox || stoat) {
                        box(1,0,3*r,(longBody+2)*r,fox?2.6f:1.3f,fox?2.8f:1.2f,5*r);
                        box(3,0,3*r,(longBody+5)*r,1.4f,1.4f,1.5f);
                    }
                    if(spines) for(int n=-2;n<=2;n++) box(4,0,4.4f,n,4,1.6f,.7f);
                    for(int s:new int[]{-1,1}) {
                        box(3,s*1.35f*r,5*r,-(longBody+2)*r,.65f*r,.75f*r,.6f*r);
                        box(0,s*1.6f*r,(fox?7.7f:6.5f)*r,-longBody*r,2*r,(fox?4:1.4f)*r,r);
                        if(fox) box(4,s*1.6f,7.9f,-longBody-.55f,1.2f,2.7f,.25f);
                    }
                    for(int s:new int[]{-1,1}) for(int n:new int[]{-1,1})
                        box(4,s*1.6f*r,1.1f*r,n*(longBody-1)*r,1.1f*r,2.2f*r,1.4f*r);
                    count=4;
                }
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
                case WILD_BOAR, RACCOON_DOG -> {
                    boolean boar=k==Wildlife.Species.WILD_BOAR;
                    float r=boar?1:.68f;
                    box(0,0,9*r,0,10*r,9*r,16*r);
                    box(1,0,13*r,-2*r,8*r,3*r,10*r);
                    box(0,0,9*r,-8*r,8*r,8*r,7*r);
                    box(1,0,7*r,-12*r,5*r,4*r,4*r);
                    box(3,0,7*r,-14*r,4*r,2*r,1*r);
                    if(!boar) {
                        box(1,0,8*r,11*r,5*r,5*r,8*r);
                        box(4,0,8*r,15*r,4*r,4*r,3*r);
                    } else box(4,0,9,9,1,4,1);
                    for(int side:new int[]{-1,1}) {
                        box(4,side*3*r,14*r,-7*r,2*r,3*r,2*r);
                        if(boar) box(2,side*2.7f,7,-12,1,3,1);
                        else {
                            box(2,side*3*r,8*r,-10*r,4*r,3*r,3*r);
                            box(4,side*2.6f*r,10*r,-11.5f*r,4*r,2.5f*r,1*r);
                        }
                        box(3,side*2.5f*r,10*r,-12*r,1*r,1*r,1*r);
                    }
                    for(int side:new int[]{-1,1}) for(int end:new int[]{-1,1})
                        box(4,side*3*r,3*r,end*5*r,2.8f*r,6*r,3*r);
                    count=4;
                }
                case LARGE_JAPANESE_FIELD_MOUSE -> {
                    box(0,0,1.55f,0,3,2.5f,4.3f);
                    box(2,0,.8f,-.2f,2.8f,1.2f,4);
                    box(1,0,2,-2,2.8f,2.4f,2.4f);
                    box(4,0,1.8f,-3.5f,1,.65f,.8f);
                    for(int side:new int[]{-1,1}) {
                        box(4,side*1.1f,3.3f,-1.6f,1.25f,1.5f,.45f);
                        box(3,side*.95f,2.3f,-3.15f,.5f,.55f,.4f);
                    }
                    box(4,0,1,4.4f,.36f,.36f,5);
                    count=1;
                }
                case CAVE_GROUND_BEETLE -> {
                    box(0,0,1,0,2.3f,1.2f,4);
                    box(3,0,1,-2,1.7f,1,1);
                    for(int side:new int[]{-1,1}) {
                        box(1,side*.58f,1.6f,.6f,1,.35f,2.6f);
                        box(2,side*.86f,1,-3.6f,.2f,.25f,2.7f);
                    }
                    for(int side:new int[]{-1,1}) for(int n=-1;n<=1;n++)
                        box(4,side*1.5f,.5f,n*1.3f,2,.38f,.28f);
                    count=6;
                }
                case RHINOCEROS_BEETLE, SAWTOOTH_STAG_BEETLE -> {
                    box(0,0,1.1f,0,2.6f,1.5f,3.8f);
                    box(3,0,1.1f,-1.65f,2.3f,1.3f,1.3f);
                    boolean horn=k==Wildlife.Species.RHINOCEROS_BEETLE;
                    if(horn) box(2,0,1.65f,-2.6f,.5f,.6f,2);
                    for(int side:new int[]{-1,1}) {
                        box(1,side*.65f,1.85f,.5f,1.15f,.3f,2.4f);
                        box(2,side*(horn?.28f:.88f),horn?2:1,-3,.4f,.45f,horn?1.2f:2.3f);
                        if(!horn) box(2,side*.58f,1,-3.9f,.6f,.45f,.5f);
                    }
                    for(int side:new int[]{-1,1}) for(int n=-1;n<=1;n++)
                        box(4,side*1.55f,.45f,n*1.2f,1.5f,.55f,.35f);
                    count=6;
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
                else if(animal.kind==Wildlife.Species.LARGE_JAPANESE_FIELD_MOUSE) {
                    part.yRot=wave*.23f;
                    part.x=wave*.55f;
                } else if(animal.kind.beetle()) part.yRot=Mth.sin(walk*2+i*3.14f)*Math.min(1,speed)*.7f;
                else if(animal.kind.range!=null) {
                    float phase=count==4?(i==0 || i==3?1:-1):i%2==0?1:-1;
                    part.xRot=phase*Mth.cos(walk*(count==6?1.6f:.9f))*Math.min(speed,1f)*.65f;
                    part.z=part.getInitialPose().z+part.yScale*.45f*Mth.sin(part.xRot);
                }
                else if(animal.kind.woodland()) {
                    part.xRot=Mth.cos(walk*.66f)*Math.min(speed,1f)*.7f*(i==0 || i==3?1:-1);
                    float stride=animal.kind==Wildlife.Species.RACCOON_DOG?.68f:1;
                    float swing=animal.kind==Wildlife.Species.SIKA_DEER || animal.kind==Wildlife.Species.JAPANESE_SEROW?4:3;
                    part.z=((i%2==0?-5:5)+swing*Mth.sin(part.xRot))*stride;
                }
                else part.yRot=wave*.26f;
            }
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
