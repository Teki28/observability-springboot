package com.example.store.model;

public record BuyRequest(String accountId, String itemId, int quantity) {}
