package dev.xpotato.mc.strata;

import java.util.ArrayList;
import java.util.List;

// Geometry in sixteenths of a block. Y up from the ground, nose towards negative Z.
final class LargeModel {
    record Box(int color,float x,float y,float z,float w,float h,float d) {}
    final List<Box> body=new ArrayList<>(),head=new ArrayList<>(),legs=new ArrayList<>();
    final float pivotY,pivotZ,reach;
    private void body(int c,float x,float y,float z,float w,float h,float d) {
        body.add(new Box(c,x,y,z,w,h,d));
    }
    private void head(int c,float x,float y,float z,float w,float h,float d) {
        head.add(new Box(c,x,y,z,w,h,d));
    }
    private void legs(int c,float x,float h,float z,float w,float d) {
        for(int a:new int[]{-1,1}) for(int b:new int[]{-1,1}) legs.add(new Box(c,a*x,h/2,b*z,w,h,d));
    }
    LargeModel(LargeAnimal.Species k) {
        switch(k) {
            case BROWN_BEAR -> {
                pivotY=15; pivotZ=-8; reach=1.01f;
                body(0,0,13,1,16,14,26);
                body(3,0,18,-6,15,8,13);
                body(1,0,12,13,12,9,4);
                head(0,0,17,-13,11,10,11);
                head(2,0,15,-20,7,5,5);
                head(4,0,16.5f,-22.6f,4,2,1);
                for(int s:new int[]{-1,1}) {
                    head(1,4*s,22,-12,3,4,2);
                    head(4,3.5f*s,18,-18.6f,1.4f,1.4f,.6f);
                }
                legs(1,5,9,8,5,7);
            }
            case MOOSE -> {
                pivotY=24; pivotZ=-9; reach=.86f;
                body(0,0,20,1,13,13,26);
                body(1,0,25,-7,12,7,12);
                body(1,0,21,14,3,5,3);
                head(0,0,27,-12,8,10,11);
                head(0,0,31,-18,8,8,9);
                head(1,0,28,-24,7,7,7);
                head(4,0,29,-27.5f,6,2,1);
                head(1,0,23,-18,3,6,3);
                for(int s:new int[]{-1,1}) {
                    head(4,s*4,32,-20,1,1.5f,1.5f);
                    head(0,s*5,34,-15,5,2,3);
                    head(3,s*6,35,-18,8,2,2);
                    head(3,s*11,37,-18,6,3,9);
                    for(int i=-1;i<=1;i++) head(3,s*14,39,-18+i*3,2,5-Math.abs(i),1.6f);
                }
                legs(2,4,15,9,3.4f,4);
            }
            case EUROPEAN_BISON -> {
                pivotY=17; pivotZ=-10; reach=.94f;
                body(0,0,17,1,16,14,27);
                body(1,0,19,-7,18,17,15);
                body(2,0,26,-7,15,7,10);
                body(1,0,13,15,2,13,2);
                head(1,0,17,-17,12,13,11);
                head(0,0,15,-23,8,6,5);
                head(4,0,15,-25.5f,7,3,1);
                head(1,0,10,-18,6,6,5);
                for(int s:new int[]{-1,1}) {
                    head(4,s*4,19,-22.5f,1.4f,1.4f,1);
                    head(3,s*7,21,-17,5,2,2.5f);
                    head(3,s*9,23,-17,2,5,2.5f);
                }
                legs(2,5,12,9,4,5);
            }
            case MUSK_OX -> {
                pivotY=15; pivotZ=-9; reach=.84f;
                body(0,0,15,0,17,17,26);
                body(2,0,22,1,12,4,22);
                body(1,0,8,0,18,7,27);
                head(1,0,14,-16,11,12,10);
                head(0,0,12,-21,8,5,4);
                head(4,0,12,-23,6,3,1);
                for(int s:new int[]{-1,1}) {
                    head(4,s*4,15,-21,1.4f,1.5f,1);
                    head(3,s*4,20,-17,8,3,5);
                    head(3,s*8,17,-17,2,7,3);
                    head(3,s*10,14,-17,5,2,3);
                    head(3,s*12,16,-17,1.5f,5,2);
                    for(int i=-2;i<=2;i++) body(0,s*9,10,i*5,1,10+(i&1)*3,4);
                }
                legs(1,5,8,9,4,5);
            }
            case ARCTIC_FOX -> {
                pivotY=7; pivotZ=-5; reach=0;
                body(0,0,6,0,6,6,12);
                body(2,0,4,-3,5,3,5);
                body(3,0,6,8,4,4,6);
                body(0,0,4,12,5,5,6);
                body(2,0,4,16,4,4,3);
                head(0,0,7,-7,6,5,5);
                head(2,0,6,-10,4,2,3);
                head(4,0,6.6f,-11.5f,1.5f,1,1);
                for(int s:new int[]{-1,1}) {
                    head(4,s*1.7f,7.6f,-9.6f,1,1,.5f);
                    head(0,s*2,9.7f,-6,2,2.4f,2);
                    head(1,s*2,9.8f,-7,1,1,.4f);
                }
                legs(1,1.8f,4,4,1.6f,2);
            }
            case CHAMOIS -> {
                pivotY=13; pivotZ=-6; reach=1.22f;
                body(0,0,11,0,8,8,16);
                body(3,0,15,0,3,1,16);
                body(2,0,11,7,7,6,3);
                body(1,0,13,9,2,5,2);
                head(0,0,15,-7,6,8,5);
                head(2,0,17,-10,6,5,6);
                head(1,0,16,-14,4,3,3);
                for(int s:new int[]{-1,1}) {
                    head(1,s*3,17,-10,1,2,6);
                    head(4,s*2,17,-13,1,1,1);
                    head(0,s*4,19,-8,3,2,2);
                    head(4,s*2,21,-10,1,6,1);
                    head(4,s*2,23.5f,-9,1,1,3);
                    head(4,s*2,23,-8,1,2,1);
                }
                legs(1,2.6f,9,5,2,2.4f);
            }
            case LEOPARD, SNOW_LEOPARD -> {
                pivotY=10; pivotZ=-7; reach=0;
                body(0,0,9,0,7,7,21);
                body(2,0,6,0,6,2,16);
                if(k==LargeAnimal.Species.SNOW_LEOPARD) {
                    body(3,0,10,13,4,4,8);
                    body(1,0,8,17,4,6,4);
                    body(0,0,6,21,4,4,8);
                    body(4,0,6,25,4,4,2);
                    body(2,0,7,27,4,5,3);
                    body(4,0,9,28,4,3,3);
                    head(2,0,9,-10,8,4,6);
                } else {
                    body(0,0,10,13,2,2,7);
                    body(1,0,8,16,2,6,2);
                    body(0,0,5,19,2,2,7);
                    body(4,0,6,22,2,4,2);
                }
                head(0,0,11,-11,7,6,7);
                head(2,0,10,-15,5,3,3);
                head(4,0,11,-16.5f,2,1,1);
                for(int s:new int[]{-1,1}) {
                    head(4,s*2,12,-14.6f,1,1,.5f);
                    head(1,s*2,14,-10,2,2,2);
                    for(int j=0;j<3;j++) for(int i=0;i<5;i++) {
                        float z=-8+i*3.8f+(j%2);
                        body(4,s*3.5f,7+j*2.1f,z,.2f,1.55f,2.1f);
                        body(3,s*3.64f,7+j*2.1f,z,.16f,.65f,1.1f);
                    }
                }
                legs(0,2.25f,6.5f,7.5f,2.5f,3);
            }
            default -> throw new IllegalArgumentException(k.id);
        }
    }
}
