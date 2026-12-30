package dev.xpotato.mc.strata;

import static dev.xpotato.mc.strata.FieldAnimal.Species.*;

// Parts share the 8-colour FieldRenderer palette. Dimensions in sixteenths.
final class BankModel {
    interface Mesh { void cube(String name,int colour,float x,float y,float z,float w,float h,float d); }
    static void build(FieldAnimal.Species k,Mesh m) {
        if(k==GREATER_FLAMINGO) {
            m.cube("body",0,0,12,0,6,5,10);
            m.cube("tail",4,0,12,5,4,2,3);
            m.cube("neck",1,0,17,-4,2,11,2);
            m.cube("head",2,0,23,-5,3.6f,3.5f,4);
            m.cube("bill",5,0,22,-8,2,2,3);
            m.cube("tip",4,0,21,-9.5f,2,2,1.5f);
            for(int i:new int[]{-1,1}) {
                m.cube("eye"+i,4,i*1.8f,23,-6,.4f,.7f,.7f);
                m.cube("wing"+i,3,i*3,13,1,9,.8f,6);
                m.cube("foot"+i,7,i,5,0,.7f,10,.8f);
            }
            return;
        }
        boolean croc=k==SALTWATER_CROCODILE,cap=k==CAPYBARA;
        float y=croc?4:cap?10:7,z=croc?-13:cap?-9:-7;
        m.cube("body",0,0,croc?4:cap?7:5,0,croc?11:cap?10:8,croc?5:cap?9:7,croc?21:cap?16:13);
        m.cube("head",2,0,y,z,croc?8:6,croc?4:6,croc?8:7);
        m.cube("jaw",1,0,y-1.5f,z-(croc?7:4),croc?6:5,2,croc?10:3);
        m.cube("muzzle",croc?0:3,0,y,z-(croc?7:4),croc?6:5,2,croc?10:3);
        m.cube("nose",5,0,y+.7f,z-(croc?11:5),croc?4:3,1,1.5f);
        if(croc) {
            m.cube("tail",0,0,4,14,8,5,9);
            m.cube("tailEnd",2,0,3,22,5,4,8);
            m.cube("tailTip",3,0,2,29,2,3,7);
        } else if(!cap) {
            m.cube("tail",3,0,2,10,5,1.5f,10);
            m.cube("branch",7,0,5,-13,16,1,1);
            m.cube("tooth",6,0,5,-12,2,2,1);
        }
        for(int i:new int[]{-1,1}) {
            if(croc) {
                for(int j=0;j<9;j++) m.cube("scute"+i+j,3,i*2,7,j*3-9,2,2,2);
                for(int j=0;j<4;j++) m.cube("tooth"+i+j,6,i*3,3,-17-j*2,.6f,1,.8f);
            } else m.cube("ear"+i,3,i*2.2f,y+3,z+1,1.6f,1.5f,1.5f);
            m.cube("eye"+i,4,i*(croc?3:2.8f),y+(croc?2:1),z-2,1,1,1.4f);
            for(int j:new int[]{-1,1}) m.cube("leg"+i+j,7,i*(croc?6:3),cap?2:1.5f,j*(croc?7:cap?5:4),croc?4:2,cap?4:3,3);
        }
    }
}
