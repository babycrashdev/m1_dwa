package com.example.m1dwa.config;

import lombok.Data;

@Data
public class RPlaceConfig {
    private int gridSize;
    private long initialPrice;
    private long pixelPriceIncrement;
    private long biomeSeed = 42L;
}
