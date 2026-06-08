package com.example.stock.controller;

import com.example.stock.model.AddStockRequest;
import com.example.stock.model.InventoryResponse;
import com.example.stock.model.RemoveStockRequest;
import com.example.stock.service.StockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/stock")
public class StockController {

    private static final Logger log = LoggerFactory.getLogger(StockController.class);

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    @PostMapping("/add")
    public InventoryResponse add(@RequestBody AddStockRequest request) {
        log.info("Add stock request: itemId={}, quantity={}", request.itemId(), request.quantity());
        return stockService.add(request.itemId(), request.quantity());
    }

    @PostMapping("/remove")
    public InventoryResponse remove(@RequestBody RemoveStockRequest request) {
        log.info("Remove stock request: itemId={}, quantity={}", request.itemId(), request.quantity());
        return stockService.remove(request.itemId(), request.quantity());
    }

    @GetMapping("/inventory/{itemId}")
    public InventoryResponse inventory(@PathVariable String itemId) {
        return stockService.getInventory(itemId);
    }

    @ExceptionHandler(StockService.InsufficientStockException.class)
    public ResponseEntity<Map<String, String>> handleInsufficientStock(StockService.InsufficientStockException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(StockService.ItemNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleItemNotFound(StockService.ItemNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", ex.getMessage()));
    }
}
