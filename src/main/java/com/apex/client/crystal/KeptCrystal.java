package com.apex.client.crystal;

public interface KeptCrystal {
    void apex$keep(long keptAt, int sequence);
    void apex$release();
    boolean apex$isKept();
    long apex$keptAt();
    int apex$sequence();
}
