package com.orlandomo.wallet.repository;

import com.orlandomo.wallet.domain.Transaction;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @Query("""
            SELECT t FROM Transaction t
            LEFT JOIN FETCH t.sourceAccount
            LEFT JOIN FETCH t.targetAccount
            WHERE (t.sourceAccount.id = :accountId OR t.targetAccount.id = :accountId)
              AND t.createdAt >= :from
              AND t.createdAt <= :to
            """)
    Page<Transaction> findAccountHistory(
            @Param("accountId") Long accountId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable
    );
}
