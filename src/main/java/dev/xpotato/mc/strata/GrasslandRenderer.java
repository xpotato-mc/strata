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
public final class GrasslandRenderer extends MobRenderer<GrasslandAnimal,GrasslandRenderer.Body> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e) {
        for(var k:GrasslandAnimal.Species.values()) e.registerEntityRenderer(k.type.get(),ctx->new GrasslandRenderer(ctx,k));
    }
    private final ResourceLocation texture;
    private GrasslandRenderer(EntityRendererProvider.Context context,GrasslandAnimal.Species kind) {
        super(context,new Body(kind),kind.width*.35f);
        texture=ResourceLocation.parse("strata:textures/entity/"+kind.id+".png");
    }
    @Override protected void scale(GrasslandAnimal animal,PoseStack pose,float partial) {
        float scale=animal.getAgeScale();
        pose.scale(scale,scale,scale);
    }
    @Override public ResourceLocation getTextureLocation(GrasslandAnimal animal) { return texture; }

    static final class Body extends EntityModel<GrasslandAnimal> {
        private final ModelPart root;
        private final MeshDefinition mesh=new MeshDefinition();
        private final java.util.List<float[]> scales=new java.util.ArrayList<>();
        private final ModelPart[] moving=new ModelPart[4];
        private int count;
        private final java.util.List<ModelPart> neck=new java.util.ArrayList<>();
        private final float pivotY,pivotZ,tiltScale;
        private final boolean browser;
        private final java.util.Set<Integer> articulated=new java.util.HashSet<>();
        private void upper(int c,float x,float y,float z,float w,float h,float d) {
            articulated.add(scales.size());
            box(c,x,y,z,w,h,d);
        }
        // One palette cell per cuboid. Model space uses 16 units per block.
        private void box(int c,float x,float y,float z,float w,float h,float d) {
            mesh.getRoot().addOrReplaceChild("p"+scales.size(),CubeListBuilder.create()
                    .texOffs((c%4)*4,(c/4)*2).addBox(-.5f,-.5f,-.5f,1,1,1),PartPose.offset(x,24-y,z));
            scales.add(new float[]{w,h,d});
        }
        Body(GrasslandAnimal.Species k) {
            float w=k.width*10,h=k.height*16,d=w*1.6f;
            float legs=h*.36f,b=h*.39f,head=h*.83f;
            switch(k) {
                case GIRAFFE -> { legs=h*.32f; b=h*.21f; head=h*.93f; }
                case EUROPEAN_HARE -> { legs=h*.16f; head=h*.56f; }
                case BISON -> { legs=h*.26f; b=h*.52f; head=h*.58f; }
                case AFRICAN_ELEPHANT -> { legs=h*.32f; b=h*.56f; head=h*.68f; }
                case THOMSONS_GAZELLE -> { legs=h*.42f; b=h*.29f; head=h*.75f; }
                default -> {}
            }
            float y=legs+b/2,z=-d*.56f,s=w*.56f;
            box(0,0,y,0,w,b,d);
            browser=k==GrasslandAnimal.Species.GIRAFFE;
            pivotY=24-y;
            pivotZ=-d*.38f;
            tiltScale=browser?.21f:k==GrasslandAnimal.Species.AFRICAN_ELEPHANT?.30f:1;
            if(head>legs+b) upper(0,0,(head+y)/2,-d*.4f,s*.8f,head-y,s);
            upper(0,0,head,z,s,s*.9f,s);
            upper(2,0,head-s*.18f,z-s*.55f,s*.7f,s*.45f,s*.46f);
            for(int side:new int[]{-1,1}) {
                upper(4,side*s*.35f,head+s*.06f,z-s*.51f,s*.14f,s*.14f,s*.08f);
                upper(0,side*s*.38f,head+s*.51f,z+s*.2f,s*.24f,s*.28f,s*.2f);
                switch(k) {
                    case BISON -> {
                        if(side==1) box(1,0,y+b*.42f,-d*.24f,w*1.04f,b*.57f,d*.46f);
                        upper(3,side*s*.6f,head+s*.35f,z,s*.26f,s*.52f,s*.23f);
                    }
                    case EUROPEAN_HARE -> {
                        upper(0,side*1.1f,8.8f,z,1.4f,4.6f,1.1f);
                        upper(4,side*1.1f,10.8f,z,1.45f,.9f,1.2f);
                    }
                    case ZEBRA -> {
                        for(int i=-3;i<=3;i++) box(1,side*w*.5f,y,i*d*.136f,.35f,b,d*.055f);
                    }
                    case THOMSONS_GAZELLE -> {
                        box(1,side*w*.5f,y-b*.22f,0,.35f,b*.22f,d*.9f);
                        upper(1,side*1.3f,head+3.3f,z,.85f,4,.9f);
                    }
                    case AFRICAN_ELEPHANT -> {
                        upper(1,side*w*.42f,head,z+4,11,21,4);
                        upper(3,side*5,head-7,z-10,2.5f,3,10);
                    }
                    case GIRAFFE,SPOTTED_HYENA,CHEETAH -> {
                        float spot=k==GrasslandAnimal.Species.GIRAFFE?3.6f:1;
                        for(int i=-2;i<=2;i++) for(int j=-1;j<=1;j++)
                            box(1,side*w*.5f,y+j*b*.31f,(i+.3f*(j&1))*d*.175f,.3f,spot,spot);
                        if(k==GrasslandAnimal.Species.GIRAFFE) {
                            for(int i=0;i<5;i++) upper(1,side*s*.4f,39+i*4,-d*.4f,.3f,3,3);
                            upper(1,side*1.7f,head+4,z,1.2f,3,1.2f);
                        }
                    }
                    default -> {}
                }
            }
            switch(k) {
                case RED_FOX -> { box(0,0,y,d*.76f,3,3,6); box(1,0,y,d*1.08f,3,3,2); }
                case AFRICAN_ELEPHANT -> upper(2,0,head-15,z-10,5,26,5);
                case ZEBRA -> upper(1,0,head-3,z+s*.62f,2,11,3);
                case LION -> upper(1,0,head,z+s*.37f,s*1.55f,s*1.45f,s*.83f);
                case EUROPEAN_HARE -> box(1,0,y,d*.53f,2,2,2);
                default -> box(2,0,y-b*.24f,d*.55f,w*.14f,b*.82f,w*.17f);
            }
            count=4;
            float foot=w*(k==GrasslandAnimal.Species.AFRICAN_ELEPHANT?.32f:.2f);
            for(int i=0;i<count;i++) box(2,(i<2?-1:1)*w*.32f,legs/2,(i%2==0?-1:1)*d*.32f,foot,legs,foot);
            root=LayerDefinition.create(mesh,16,16).bakeRoot();
            for(int i=0;i<scales.size();i++) {
                var part=root.getChild("p"+i);
                float[] size=scales.get(i);
                part.xScale=size[0]; part.yScale=size[1]; part.zScale=size[2];
                if(articulated.contains(i)) neck.add(part);
                int index=i-scales.size()+count;
                if(index>=0) moving[index]=part;
            }
            scales.clear();
            articulated.clear();
        }
        @Override public void setupAnim(GrasslandAnimal animal,float walk,float speed,float age,float yaw,float pitch) {
            float angle=animal.tilt(age-animal.tickCount)*tiltScale;
            if(browser && animal.activity()==LandAnimal.Activity.FEED) angle=-angle;
            float sin=Mth.sin(angle),cos=Mth.cos(angle);
            for(int i=0;i<neck.size();i++) {
                var part=neck.get(i);
                var origin=part.getInitialPose();
                float y=origin.y-pivotY,z=origin.z-pivotZ;
                part.y=pivotY+y*cos-z*sin;
                part.z=pivotZ+y*sin+z*cos;
                part.xRot=angle;
            }
            for(int i=0;i<count;i++) {
                var leg=moving[i];
                leg.xRot=Mth.cos(walk*.7f)*Math.min(speed,1f)*.6f*(i==0 || i==3?1:-1);
                float fold=animal.tuck(age-animal.tickCount);
                leg.xRot=leg.xRot*(1-fold)+(i%2==0?1:-1)*fold*1.03f;
                leg.z=leg.getInitialPose().z+leg.yScale*.5f*Mth.sin(leg.xRot);
                leg.y=leg.getInitialPose().y+leg.yScale*.5f*(Mth.cos(leg.xRot)-1);
            }
            root.y=moving[0].yScale*(1-Mth.cos(animal.tuck(age-animal.tickCount)*1.03f));
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer consumer,int light,int overlay,int color) {
            root.render(pose,consumer,light,overlay,color);
        }
    }
}
