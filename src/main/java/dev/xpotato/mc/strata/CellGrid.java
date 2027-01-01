package dev.xpotato.mc.strata;

public interface CellGrid {
    void strata$fill(double[] out);
    interface Target { void strata$enableGrid(); }
}
