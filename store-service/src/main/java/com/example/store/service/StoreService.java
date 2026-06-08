package com.example.store.service;

import com.example.store.model.BuyRequest;
import com.example.store.model.CatalogItem;
import com.example.store.model.OrderResponse;
import com.example.store.model.SellRequest;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Service
public class StoreService {

    private static final Logger log = LoggerFactory.getLogger(StoreService.class);

    // Price in cents: APPLE=$1.50, BANANA=$0.75, ORANGE=$2.00
    private static final Map<String, CatalogItem> CATALOG = Map.of(
            "APPLE",  new CatalogItem("APPLE",  "Apple",  150),
            "BANANA", new CatalogItem("BANANA", "Banana",  75),
            "ORANGE", new CatalogItem("ORANGE", "Orange", 200)
    );

    private final RestClient bankClient;
    private final RestClient stockClient;
    private final MeterRegistry meterRegistry;

    public StoreService(
            @Qualifier("bankRestClient") RestClient bankClient,
            @Qualifier("stockRestClient") RestClient stockClient,
            MeterRegistry meterRegistry) {
        this.bankClient = bankClient;
        this.stockClient = stockClient;
        this.meterRegistry = meterRegistry;
        CATALOG.keySet().forEach(itemId -> {
            List<Tag> tags = List.of(Tag.of("itemId", itemId));
            Counter.builder("store.buy.count").description("Number of successful buy operations").tags(tags).register(meterRegistry);
            Counter.builder("store.buy.failure").description("Number of failed buy operations").tags(tags).register(meterRegistry);
            Counter.builder("store.sell.count").description("Number of successful sell operations").tags(tags).register(meterRegistry);
            Counter.builder("store.sell.failure").description("Number of failed sell operations").tags(tags).register(meterRegistry);
        });
    }

    public Collection<CatalogItem> getCatalog() {
        return CATALOG.values();
    }

    public OrderResponse buy(BuyRequest request) {
        CatalogItem item = resolveItem(request.itemId());
        long totalCents = item.priceCents() * request.quantity();

        log.info("Processing buy: accountId={}, itemId={}, quantity={}, totalCents={}",
                request.accountId(), request.itemId(), request.quantity(), totalCents);

        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            // 1. Deduct money from bank
            bankClient.post()
                    .uri("/bank/debit")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new BankRequest(request.accountId(), totalCents))
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(),
                            (req, resp) -> { throw new StoreException("Bank rejected debit: " + resp.getStatusCode()); })
                    .toBodilessEntity();

            // 2. Remove from stock
            stockClient.post()
                    .uri("/stock/remove")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new StockRequest(request.itemId(), request.quantity()))
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(),
                            (req, resp) -> { throw new StoreException("Stock rejected removal: " + resp.getStatusCode()); })
                    .toBodilessEntity();

            meterRegistry.counter("store.buy.count", "itemId", request.itemId()).increment();
            log.info("Buy completed: accountId={}, itemId={}, quantity={}",
                    request.accountId(), request.itemId(), request.quantity());

            return new OrderResponse("SUCCESS",
                    "Bought %d x %s for $%.2f".formatted(request.quantity(), item.name(), totalCents / 100.0));

        } catch (StoreException e) {
            meterRegistry.counter("store.buy.failure", "itemId", request.itemId()).increment();
            throw e;
        } finally {
            sample.stop(meterRegistry.timer("store.buy.duration", "itemId", request.itemId()));
        }
    }

    public OrderResponse sell(SellRequest request) {
        CatalogItem item = resolveItem(request.itemId());
        long totalCents = item.priceCents() * request.quantity();

        log.info("Processing sell: accountId={}, itemId={}, quantity={}, totalCents={}",
                request.accountId(), request.itemId(), request.quantity(), totalCents);

        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            // 1. Return stock
            stockClient.post()
                    .uri("/stock/add")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new StockRequest(request.itemId(), request.quantity()))
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(),
                            (req, resp) -> { throw new StoreException("Stock rejected addition: " + resp.getStatusCode()); })
                    .toBodilessEntity();

            // 2. Credit money to account
            bankClient.post()
                    .uri("/bank/credit")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new BankRequest(request.accountId(), totalCents))
                    .retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(),
                            (req, resp) -> { throw new StoreException("Bank rejected credit: " + resp.getStatusCode()); })
                    .toBodilessEntity();

            meterRegistry.counter("store.sell.count", "itemId", request.itemId()).increment();
            log.info("Sell completed: accountId={}, itemId={}, quantity={}",
                    request.accountId(), request.itemId(), request.quantity());

            return new OrderResponse("SUCCESS",
                    "Sold %d x %s for $%.2f".formatted(request.quantity(), item.name(), totalCents / 100.0));

        } catch (StoreException e) {
            meterRegistry.counter("store.sell.failure", "itemId", request.itemId()).increment();
            throw e;
        } finally {
            sample.stop(meterRegistry.timer("store.sell.duration", "itemId", request.itemId()));
        }
    }

    private CatalogItem resolveItem(String itemId) {
        CatalogItem item = CATALOG.get(itemId);
        if (item == null) throw new StoreException("Unknown item: " + itemId);
        return item;
    }

    // Internal client-side DTOs (mirror the server-side contracts)
    record BankRequest(String accountId, long amount) {}
    record StockRequest(String itemId, int quantity) {}

    public static class StoreException extends RuntimeException {
        public StoreException(String message) {
            super(message);
        }
    }
}
