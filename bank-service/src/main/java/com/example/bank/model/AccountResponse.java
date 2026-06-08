package com.example.bank.model;

public record AccountResponse(String accountId, long balanceCents) {
    public double balanceDollars() {
        return balanceCents / 100.0;
    }
}
