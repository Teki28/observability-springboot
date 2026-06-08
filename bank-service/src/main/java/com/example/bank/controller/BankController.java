package com.example.bank.controller;

import com.example.bank.model.AccountResponse;
import com.example.bank.model.CreditRequest;
import com.example.bank.model.DebitRequest;
import com.example.bank.service.BankService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/bank")
public class BankController {

    private static final Logger log = LoggerFactory.getLogger(BankController.class);

    private final BankService bankService;

    public BankController(BankService bankService) {
        this.bankService = bankService;
    }

    @PostMapping("/debit")
    public AccountResponse debit(@RequestBody DebitRequest request) {
        log.info("Debit request: accountId={}, amount={}", request.accountId(), request.amount());
        return bankService.debit(request.accountId(), request.amount());
    }

    @PostMapping("/credit")
    public AccountResponse credit(@RequestBody CreditRequest request) {
        log.info("Credit request: accountId={}, amount={}", request.accountId(), request.amount());
        return bankService.credit(request.accountId(), request.amount());
    }

    @GetMapping("/balance/{accountId}")
    public AccountResponse balance(@PathVariable String accountId) {
        return bankService.getBalance(accountId);
    }

    @ExceptionHandler(BankService.InsufficientFundsException.class)
    public ResponseEntity<Map<String, String>> handleInsufficientFunds(BankService.InsufficientFundsException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(BankService.AccountNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleAccountNotFound(BankService.AccountNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", ex.getMessage()));
    }
}
