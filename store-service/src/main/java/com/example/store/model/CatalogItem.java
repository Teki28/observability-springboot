package com.example.store.model;

public record CatalogItem(String itemId, String name, long priceCents) {
    public double priceDollars() {
        return priceCents / 100.0;
    }
}
