package com.groupproject.hardwareapi.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/**
 * Runs several DAO calls as one database transaction, so an admin action and its audit-log entry are saved
 * together or not at all. The in-memory profile has no database, so there the work simply runs.
 */
@Component
public class Transactions {

    private final TransactionTemplate template;

    public Transactions(ObjectProvider<PlatformTransactionManager> transactionManager) {
        PlatformTransactionManager manager = transactionManager.getIfAvailable();
        this.template = manager == null ? null : new TransactionTemplate(manager);
    }

    public <T> T run(Supplier<T> work) {
        return template == null ? work.get() : template.execute(status -> work.get());
    }
}
