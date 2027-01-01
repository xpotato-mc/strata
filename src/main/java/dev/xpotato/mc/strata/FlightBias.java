package dev.xpotato.mc.strata;

public interface FlightBias {
    record Heading(int x,int z,int dx,int dz,long time) {}
    void strata$heading(Heading value);
}
