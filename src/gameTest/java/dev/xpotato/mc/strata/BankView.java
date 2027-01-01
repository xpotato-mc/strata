package dev.xpotato.mc.strata;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import static dev.xpotato.mc.strata.OutletSurvey.Pos;

/** Top view sampled from actual worldgen columns, using schematic colours. */
final class BankView {
    static void draw(AtlasBlocks writer,AtlasTerrain terrain,LevelHeightAccessor bounds,Highlands.Ridge r,long seed) {
        int n=128,w=56,s=10;
        var image=new BufferedImage(n*s+48,w*s+114,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x13272e));g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,24));
        var start=r.at(r.footLip()+1,0);
        g.drawString("STRATA   /   V17.2     +     STREAM BANKS",24,39);
        g.setFont(new Font("SansSerif",Font.PLAIN,17));
        g.drawString("Seed "+seed+"     X "+start.x()+"    Z "+start.z()+"     /     Flow to the right",660,39);
        for(int i=0;i<n;i++)for(int j=0;j<w;j++) {
            int u=r.footLip()+i+1,v=j-w/2;
            var p=r.at(u,v);var c=terrain.column(p.x(),p.z());
            var blocks=writer.column(p.x(),p.z(),bounds);
            int k=blocks.length-1;
            while(k>0 && blocks[k].isAir())k--;
            var state=blocks[k];
            int x=24+i*s,y=62+j*s;
            int rgb=color(state,c);
            var q=r.at(u-1,v-1);
            int delta=c.bed()-terrain.column(q.x(),q.z()).bed();
            var tint=new Color(rgb);
            if(state.getBlock() instanceof LeavesBlock)tint=(k%3==0?tint.brighter():tint);
            else if(!c.river() && delta<0)tint=tint.darker();
            g.setColor(tint);g.fillRect(x,y,s,s);
            if(state.is(Strata.PEBBLES.get())) {
                g.setColor(new Color(0x58554c));g.fillOval(x+1,y+2,5,4);g.fillOval(x+6,y+6,3,3);
            }
        }
        g.setColor(Color.WHITE);
        g.drawString("128 x 56 blocks      /      Blue: water      Green: canopy & moss      Brown: fallen wood      Dots: pebbles      Grey: exposed rock",24,657);
        g.dispose();
        try {ImageIO.write(image,"png",new File("banks-"+seed+".png"));}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static int color(BlockState b,AtlasTerrain.Column c) {
        if(b.is(Blocks.WATER))return !b.getFluidState().isSource()?0xc3f4ff:
                c.top()-c.bed()<=1?0x66cbd1:c.top()-c.bed()<4?0x28839e:0x154661;
        if(b.getBlock() instanceof LeavesBlock)return 0x296348;
        if(b.is(Blocks.OAK_LOG))return 0x894f2b;
        if(b.is(Blocks.MOSS_CARPET) || b.is(Blocks.MOSSY_COBBLESTONE))return 0x749142;
        if(b.is(Strata.PEBBLES.get()))return 0xc8bda1;
        if(b.is(Blocks.GRASS_BLOCK))return 0xa1b577;
        if(b.is(Geology.VOLCANIC.block.get()))return 0x857c76;
        if(b.is(Geology.KARST.block.get()))return 0xccc6b6;
        return 0x999e99;
    }
}
