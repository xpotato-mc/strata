package dev.xpotato.mc.strata;

public interface FlightBias {
    record Heading(int x,int z,int dx,int dz,long time,long turned) {
        public Heading(int x,int z,int dx,int dz,long time){this(x,z,dx,dz,time,0);}
    }
    void strata$heading(Heading value);

    // Server-thread only. Sample actual movement, including turns inside one chunk.
    final class Motion {
        private int id;
        private double x,z;
        private long last;
        private Heading heading;

        public Heading update(int player,double px,double pz,long now){
            double vx=px-x,vz=pz-z;
            double speed=Math.max(Math.abs(vx),Math.abs(vz));
            if(last==0 || id!=player || now-last>=850_000_000L || speed>16){
                heading=null;
            }else if(speed<0.8){
                return heading;
            }else{
                int dx=Math.abs(vx)<speed*0.414214?0:vx>0?1:-1;
                int dz=Math.abs(vz)<speed*0.414214?0:vz>0?1:-1;
                long turn=heading==null?0:heading.turned();
                if(heading!=null && dx*heading.dx()+dz*heading.dz()<=0)turn=now;
                heading=new Heading((int)Math.floor(px/16),(int)Math.floor(pz/16),dx,dz,now,turn);
            }
            x=px;z=pz;last=now;id=player;
            return heading;
        }
    }
}
