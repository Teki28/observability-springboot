package com.example.stock.service;

import com.example.stock.model.InventoryResponse;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final Map<String, AtomicInteger> inventory = new ConcurrentHashMap<>(Map.of(
            "APPLE",  new AtomicInteger(100),
            "BANANA", new AtomicInteger(200),
            "ORANGE", new AtomicInteger(150)
    ));

    private final MeterRegistry meterRegistry;

    public StockService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        inventory.forEach((itemId, qty) -> {
            List<Tag> tags = List.of(Tag.of("itemId", itemId));
            meterRegistry.gauge("stock.inventory.quantity", tags, qty);
            Counter.builder("stock.add.count").description("Number of stock addition operations").tags(tags).register(meterRegistry);
            Counter.builder("stock.add.units").description("Total units added to stock").tags(tags).register(meterRegistry);
            Counter.builder("stock.remove.count").description("Number of stock removal operations").tags(tags).register(meterRegistry);
            Counter.builder("stock.remove.units").description("Total units removed from stock").tags(tags).register(meterRegistry);
        });
    }

    public InventoryResponse add(String itemId, int quantity) {
        AtomicInteger current = getItem(itemId);
        int updated = current.addAndGet(quantity);
        log.info("Added {} units of {}. New quantity: {}", quantity, itemId, updated);
        meterRegistry.counter("stock.add.count", "itemId", itemId).increment();
        meterRegistry.counter("stock.add.units", "itemId", itemId).increment(quantity);
        return new InventoryResponse(itemId, updated);
    }

    public InventoryResponse remove(String itemId, int quantity) {
        AtomicInteger current = getItem(itemId);
        int updated = current.updateAndGet(q -> {
            if (q < quantity) throw new InsufficientStockException(itemId, q, quantity);
            return q - quantity;
        });
        log.info("Removed {} units of {}. New quantity: {}", quantity, itemId, updated);
        meterRegistry.counter("stock.remove.count", "itemId", itemId).increment();
        meterRegistry.counter("stock.remove.units", "itemId", itemId).increment(quantity);
        return new InventoryResponse(itemId, updated);
    }

    public InventoryResponse getInventory(String itemId) {
        return new InventoryResponse(itemId, getItem(itemId).get());
    }

    private AtomicInteger getItem(String itemId) {
        AtomicInteger qty = inventory.get(itemId);
        if (qty == null) throw new ItemNotFoundException(itemId);
        return qty;
    }

    public static class InsufficientStockException extends RuntimeException {
        public InsufficientStockException(String itemId, int available, int requested) {
            super("Insufficient stock for %s: available=%d, requested=%d".formatted(itemId, available, requested));
        }
    }

    public static class ItemNotFoundException extends RuntimeException {
        public ItemNotFoundException(String itemId) {
            super("Item not found in inventory: " + itemId);
        }
    }
}
