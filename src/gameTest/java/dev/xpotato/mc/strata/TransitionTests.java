package dev.xpotato.mc.strata;

import net.minecraft.gametest.framework.GameTestHelper;
import static dev.xpotato.mc.strata.Landform.*;

final class TransitionTests {
    static void check(GameTestHelper h) {
        var peak=new Point(.35,-.68,.67);
        var beach=new Point(-.35,.4,.5);
        int last=66,bed=62;
        for(int i=1;i<=48;i++) {
            int y=66+i;
            var ridge=shape(peak,y,62,true,true);
            var next=transition(peak,ridge,y,62);
            h.assertTrue(ridge.floor()==y+55 && next.floor()>=last && next.floor()-last<=4
                    && !next.wet() && (i<40 || next.equals(ridge)),"mountain foot "+i);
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
