package com.example.bank.service;

import com.example.bank.model.AccountResponse;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class BankService {

    private static final Logger log = LoggerFactory.getLogger(BankService.class);

    // Balances stored in cents to avoid floating-point issues
    private final Map<String, AtomicLong> balances = new ConcurrentHashMap<>(Map.of(
            "ACC001", new AtomicLong(100_000), // $1,000.00
            "ACC002", new AtomicLong(50_000)   // $500.00
    ));

    private final MeterRegistry meterRegistry;

    public BankService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        balances.forEach((accountId, bal) -> {
            List<Tag> tags = List.of(Tag.of("accountId", accountId));
            meterRegistry.gauge("bank.balance.cents", tags, bal);
            Counter.builder("bank.debit.count").description("Number of debit operations").tags(tags).register(meterRegistry);
            Counter.builder("bank.debit.cents").description("Total cents debited").tags(tags).register(meterRegistry);
            Counter.builder("bank.credit.count").description("Number of credit operations").tags(tags).register(meterRegistry);
            Counter.builder("bank.credit.cents").description("Total cents credited").tags(tags).register(meterRegistry);
        });
    }

    public AccountResponse debit(String accountId, long amountCents) {
        AtomicLong balance = getAccount(accountId);
        long updated = balance.updateAndGet(current -> {
            if (current < amountCents) throw new InsufficientFundsException(accountId, current, amountCents);
            return current - amountCents;
        });
        log.info("Debited {} cents from account {}. New balance: {}", amountCents, accountId, updated);
        meterRegistry.counter("bank.debit.count", "accountId", accountId).increment();
        meterRegistry.counter("bank.debit.cents", "accountId", accountId).increment(amountCents);
        return new AccountResponse(accountId, updated);
    }

    public AccountResponse credit(String accountId, long amountCents) {
        AtomicLong balance = getAccount(accountId);
        long updated = balance.addAndGet(amountCents);
        log.info("Credited {} cents to account {}. New balance: {}", amountCents, accountId, updated);
        meterRegistry.counter("bank.credit.count", "accountId", accountId).increment();
        meterRegistry.counter("bank.credit.cents", "accountId", accountId).increment(amountCents);
        return new AccountResponse(accountId, updated);
    }

    public AccountResponse getBalance(String accountId) {
        return new AccountResponse(accountId, getAccount(accountId).get());
    }

    private AtomicLong getAccount(String accountId) {
        AtomicLong bal = balances.get(accountId);
        if (bal == null) throw new AccountNotFoundException(accountId);
        return bal;
    }

    public static class InsufficientFundsException extends RuntimeException {
        public InsufficientFundsException(String accountId, long balance, long requested) {
            super("Insufficient funds for account %s: balance=%d, requested=%d".formatted(accountId, balance, requested));
        }
    }

    public static class AccountNotFoundException extends RuntimeException {
        public AccountNotFoundException(String accountId) {
            super("Account not found: " + accountId);
        }
    }
}
