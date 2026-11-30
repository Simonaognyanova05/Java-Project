package com.smartshipment.logging;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

public final class TransactionLog {
    private TransactionLog() {
    }

    public static void afterCommit(Runnable entry) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            entry.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                entry.run();
            }
        });
    }
}
