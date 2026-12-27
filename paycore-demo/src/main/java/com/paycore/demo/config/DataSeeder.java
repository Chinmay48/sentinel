package com.paycore.demo.config;

import com.paycore.demo.model.LedgerEntry;
import com.paycore.demo.model.Wallet;
import com.paycore.demo.repository.LedgerEntryRepository;
import com.paycore.demo.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {
    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    @Override
    public void run(String... args){
        seedWallet("user_42", new BigDecimal("50000.00"), "INIT_DEPOSIT_USER_42");
        seedWallet("user_99", new BigDecimal("25000.00"), "INIT_DEPOSIT_USER_99");
    }

    public void seedWallet(String userId, BigDecimal initialBalance,String refId){
        if(walletRepository.findByUserIdentifier(userId).isPresent()) return;
        walletRepository.save(Wallet.builder().userIdentifier(userId)
                .balance(initialBalance)
                .frozen(false)
                .build()
        );
        ledgerEntryRepository.save(LedgerEntry.builder()
                        .userIdentifier(userId)
                        .entryType("CREDIT")
                        .amount(initialBalance)
                        .referenceId(refId)
                .build());
        log.info(">>> [DataSeeder] Created wallet for {} with balance {}", userId, initialBalance);
    }
}
