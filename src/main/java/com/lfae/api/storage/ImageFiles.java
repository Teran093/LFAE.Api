package com.lfae.api.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;

/**
 * Saves and deletes image files in step with the database transaction, so a file and its row live
 * and die together. Storage can't take part in the transaction, so each method registers what to do
 * when it ends.
 */
@Component
public class ImageFiles {
    private static final Logger log = LoggerFactory.getLogger(ImageFiles.class);

    private final ImageStorage storage;

    public ImageFiles(ImageStorage storage) {
        this.storage = storage;
    }

    /** Saves the file now; if the transaction rolls back, deletes it again, so no file is left without its row. */
    public void saveInTransaction(String key, byte[] content, String contentType) {
        requireTransaction();
        storage.save(key, content, contentType);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                // Only a sure rollback: if the outcome is unknown, a file without a row beats a row without a file
                if (status == STATUS_ROLLED_BACK) {
                    deleteQuietly(key);
                }
            }
        });
    }

    /**
     * Copies a file to a new key, with the same care as saveInTransaction. False if the original is
     * missing, which the weekly sweep also reports.
     */
    public boolean copyInTransaction(String fromKey, String toKey, String contentType) {
        Optional<byte[]> content = storage.read(fromKey);
        if (content.isEmpty()) {
            log.warn("Couldn't copy the image file {}: it is missing", fromKey);
            return false;
        }
        saveInTransaction(toKey, content.get(), contentType);
        return true;
    }

    /** Deletes the file once the transaction has committed: if it rolls back, the row is back and needs it. */
    public void deleteAfterCommit(String key) {
        requireTransaction();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteQuietly(key);
            }
        });
    }

    // Runs after the database has decided: a file that can't be deleted is left behind and logged, never an error
    private void deleteQuietly(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Couldn't delete the image file {}", key, e);
        }
    }

    // Without a transaction nothing would ever run the registered steps
    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Image files are saved and deleted inside a transaction");
        }
    }
}
