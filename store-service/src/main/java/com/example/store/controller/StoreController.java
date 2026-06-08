package com.example.store.controller;

import com.example.store.model.BuyRequest;
import com.example.store.model.CatalogItem;
import com.example.store.model.OrderResponse;
import com.example.store.model.SellRequest;
import com.example.store.service.StoreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.Map;

@RestController
@RequestMapping("/store")
public class StoreController {

    private static final Logger log = LoggerFactory.getLogger(StoreController.class);

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @GetMapping("/catalog")
    public Collection<CatalogItem> catalog() {
        return storeService.getCatalog();
    }

    @PostMapping("/buy")
    public OrderResponse buy(@RequestBody BuyRequest request) {
        log.info("Buy request received: {}", request);
        return storeService.buy(request);
    }

    @PostMapping("/sell")
    public OrderResponse sell(@RequestBody SellRequest request) {
        log.info("Sell request received: {}", request);
        return storeService.sell(request);
    }

    @ExceptionHandler(StoreService.StoreException.class)
    public ResponseEntity<Map<String, String>> handleStoreException(StoreService.StoreException ex) {
        log.warn("Store operation failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("error", ex.getMessage()));
    }
}
