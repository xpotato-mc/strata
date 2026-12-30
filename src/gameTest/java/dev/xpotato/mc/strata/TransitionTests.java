package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import static dev.xpotato.mc.strata.Landform.*;

final class TransitionTests {
    static void check(GameTestHelper h) {
        var cliff=new HangingValley(-32,64,-1,0,41,10,1);
        var ocean=new Shape(Kind.SEA,30,62);
        for(int u=48;u<60;u++) for(int v=-30;v<=30;v++) {
            int x=cliff.a(u,v),z=cliff.b(u,v);
            var before=cliff.apply(x,z,ocean,62);
            var after=cliff.apply(x,z,ocean,62,true);
            if(Math.abs(v)<=3 || Math.abs(v)>=27 || u==48)
                h.assertTrue(before.equals(after),"coastal plunge and perimeter");
            if(Math.abs(v)==9 && u==59) h.assertTrue(after.floor()>62,"coastal buttress");
        }
        var peak=new Point(.35,-.68,.67);
        var beach=new Point(-.35,.4,.5);
        int last=66,bed=62;
        for(int i=1;i<=48;i++) {
            int y=66+i;
            var ridge=shape(peak,y,62,true,true);
            var next=transition(peak,ridge,y,62);
            h.assertTrue(ridge.floor()==y+55 && next.floor()>=last && next.floor()-last<=4
                    && next.kind()==Kind.RIDGE && !next.wet() && (i<40 || next.equals(ridge)),"mountain foot "+i);
            last=next.floor();
            int floor=62-i;
            var old=Coasts.profile(beach,shape(beach,floor,62,true,true),62,0,0,true);
            var shelf=transition(beach,old,floor,62);
            h.assertTrue(shelf.floor()<=floor && shelf.floor()>=old.floor() && bed>=shelf.floor()
                    && bed-shelf.floor()<=3 && shelf.water()==62 && (i<16 || shelf.equals(old)),"shore "+i);
            bed=shelf.floor();
            h.assertTrue(transition(new Point(-.35,-.5,.5),old,floor,62)==old
                    && transition(new Point(-.42,.4,.5),old,floor,62)==old,"cliffs and ocean");
        }
    }
}
