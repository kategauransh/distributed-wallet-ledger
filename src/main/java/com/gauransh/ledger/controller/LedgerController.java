package com.gauransh.ledger.controller;

import com.gauransh.ledger.model.Wallet;
import com.gauransh.ledger.repository.WalletRepository;
import com.gauransh.ledger.service.LedgerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/ledger")
@RequiredArgsConstructor
@Slf4j
public class LedgerController {

    private final LedgerService ledgerService;
    private final WalletRepository walletRepository;

    @PostMapping("/setup")
    public ResponseEntity<?> setupInitialWallets() {
        walletRepository.deleteAll();
        
        Wallet source = Wallet.builder()
                .accountNumber("ACCT-SOURCE")
                .balance(new BigDecimal("10000.00"))
                .build();
                
        Wallet dest = Wallet.builder()
                .accountNumber("ACCT-DEST")
                .balance(new BigDecimal("0.00"))
                .build();

        walletRepository.save(source);
        walletRepository.save(dest);

        return ResponseEntity.ok("Sample Wallets Seeded: ACCT-SOURCE ($10000), ACCT-DEST ($0)");
    }

    @GetMapping("/wallets")
    public ResponseEntity<?> getWallets() {
        return ResponseEntity.ok(walletRepository.findAll());
    }

    /**
     * Triggers 50 concurrent transfer requests transferring $10 each from ACCT-SOURCE to ACCT-DEST.
     * Demonstrates lock consistency.
     */
    @PostMapping("/concurrency-test")
    public ResponseEntity<?> triggerConcurrencyTest() throws InterruptedException {
        // Confirm wallets exist and reset balances
        setupInitialWallets();

        int numberOfThreads = 50;
        BigDecimal transferAmount = new BigDecimal("10.00");
        ExecutorService executor = Executors.newFixedThreadPool(numberOfThreads);

        log.info("Firing {} concurrent debit threads against ACCT-SOURCE...", numberOfThreads);
        long startTime = System.currentTimeMillis();

        for (int i = 0; i < numberOfThreads; i++) {
            executor.submit(() -> {
                ledgerService.transferFundsWithRetry("ACCT-SOURCE", "ACCT-DEST", transferAmount, 10);
            });
        }

        executor.shutdown();
        executor.awaitTermination(30, TimeUnit.SECONDS);
        long duration = System.currentTimeMillis() - startTime;

        Wallet source = walletRepository.findByAccountNumber("ACCT-SOURCE").orElseThrow();
        Wallet dest = walletRepository.findByAccountNumber("ACCT-DEST").orElseThrow();

        Map<String, Object> report = new HashMap<>();
        report.put("durationMs", duration);
        report.put("transfersAttempted", numberOfThreads);
        report.put("sourceBalanceFinal", source.getBalance());
        report.put("destinationBalanceFinal", dest.getBalance());
        report.put("expectedDestinationBalance", transferAmount.multiply(new BigDecimal(numberOfThreads)));
        report.put("balanceDrift", dest.getBalance().subtract(transferAmount.multiply(new BigDecimal(numberOfThreads))));

        log.info("Concurrency test finished in {}ms. Drift is {}", duration, report.get("balanceDrift"));

        return ResponseEntity.ok(report);
    }
}
