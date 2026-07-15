package com.gauransh.ledger.service;

import com.gauransh.ledger.model.Transaction;
import com.gauransh.ledger.model.Wallet;
import com.gauransh.ledger.repository.TransactionRepository;
import com.gauransh.ledger.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class LedgerService {

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;

    /**
     * Executes transaction transfer with safety retries in case of concurrent modifications (Optimistic Locking).
     */
    public Transaction transferFundsWithRetry(String source, String dest, BigDecimal amount, int maxRetries) {
        int attempts = 0;
        while (attempts < maxRetries) {
            try {
                attempts++;
                return executeTransfer(source, dest, amount);
            } catch (ObjectOptimisticLockingFailureException | org.hibernate.StaleObjectStateException e) {
                log.warn("Concurrency collision detected on attempt {} for transfer from {} to {}. Retrying...", attempts, source, dest);
                try {
                    // Small backing off delay to decouple concurrent threads
                    Thread.sleep(50 + (long) (Math.random() * 50));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Transaction interrupted", ie);
                }
            }
        }
        log.error("Exceeded maximum retry attempts ({}) transferring from {} to {}.", maxRetries, source, dest);
        return recordTransaction(source, dest, amount, "FAILED (EXCEEDED RETRIES)");
    }

    @Transactional
    public Transaction executeTransfer(String sourceAccount, String destAccount, BigDecimal amount) {
        Wallet source = walletRepository.findByAccountNumber(sourceAccount)
                .orElseThrow(() -> new IllegalArgumentException("Source account not found: " + sourceAccount));
        Wallet dest = walletRepository.findByAccountNumber(destAccount)
                .orElseThrow(() -> new IllegalArgumentException("Destination account not found: " + destAccount));

        if (source.getBalance().compareTo(amount) < 0) {
            log.error("Insufficient balance in account {}. Available: {}, Required: {}", sourceAccount, source.getBalance(), amount);
            return recordTransaction(sourceAccount, destAccount, amount, "FAILED_INSUFFICIENT_FUNDS");
        }

        source.setBalance(source.getBalance().subtract(amount));
        dest.setBalance(dest.getBalance().add(amount));

        walletRepository.save(source);
        walletRepository.save(dest);

        return recordTransaction(sourceAccount, destAccount, amount, "SUCCESS");
    }

    private Transaction recordTransaction(String source, String dest, BigDecimal amount, String status) {
        Transaction tx = Transaction.builder()
                .transactionRef(UUID.randomUUID().toString())
                .sourceAccount(source)
                .destinationAccount(dest)
                .amount(amount)
                .status(status)
                .timestamp(LocalDateTime.now())
                .build();
        return transactionRepository.save(tx);
    }
}
