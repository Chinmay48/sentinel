package com.paycore.demo.repository;

import com.paycore.demo.model.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    List<LedgerEntry> findByUserIdentifierOrderByCreatedAtDesc(String userIdentifier);
}