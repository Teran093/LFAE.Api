package com.lfae.api.storage;

import com.lfae.api.support.InMemoryImageStorage;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Files follow the transaction: a saved file goes on rollback, a deleted one only goes on commit. */
class ImageFilesTest {
    private static final byte[] CONTENT = {1, 2, 3};

    private final InMemoryImageStorage storage = new InMemoryImageStorage();
    private final ImageFiles imageFiles = new ImageFiles(storage);
    // Real begin, commit and rollback, with no database: only the steps registered by ImageFiles run
    private final TransactionTemplate transaction = new TransactionTemplate(new NoResourceTransactionManager());

    @Test
    void aSavedFileStaysWhenTheTransactionCommits() {
        transaction.executeWithoutResult(status -> imageFiles.saveInTransaction("churches/a.webp", CONTENT, "image/webp"));

        assertThat(storage.keys()).containsExactly("churches/a.webp");
    }

    @Test
    void aSavedFileGoesWhenTheTransactionRollsBack() {
        transaction.executeWithoutResult(status -> {
            imageFiles.saveInTransaction("churches/a.webp", CONTENT, "image/webp");
            // Saved at once, so the row's insert can follow
            assertThat(storage.keys()).containsExactly("churches/a.webp");
            status.setRollbackOnly();
        });

        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void aFileIsDeletedOnlyAfterTheCommit() {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        transaction.executeWithoutResult(status -> {
            imageFiles.deleteAfterCommit("churches/a.webp");
            assertThat(storage.keys()).containsExactly("churches/a.webp");
        });

        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void aFileIsKeptWhenTheDeletionRollsBack() {
        storage.save("churches/a.webp", CONTENT, "image/webp");

        transaction.executeWithoutResult(status -> {
            imageFiles.deleteAfterCommit("churches/a.webp");
            status.setRollbackOnly();
        });

        assertThat(storage.keys()).containsExactly("churches/a.webp");
    }

    @Test
    void aCopiedFileGoesWhenTheTransactionRollsBackAndTheOriginalStays() {
        storage.save("events/a.webp", CONTENT, "image/webp");

        transaction.executeWithoutResult(status -> {
            assertThat(imageFiles.copyInTransaction("events/a.webp", "events/b.webp", "image/webp")).isTrue();
            assertThat(storage.get("events/b.webp")).isEqualTo(CONTENT);
            status.setRollbackOnly();
        });

        assertThat(storage.keys()).containsExactly("events/a.webp");
    }

    @Test
    void copyingAMissingFileSaysSo() {
        transaction.executeWithoutResult(status ->
                assertThat(imageFiles.copyInTransaction("events/a.webp", "events/b.webp", "image/webp")).isFalse());

        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void refusesToWorkOutsideATransaction() {
        assertThatThrownBy(() -> imageFiles.saveInTransaction("churches/a.webp", CONTENT, "image/webp"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> imageFiles.deleteAfterCommit("churches/a.webp"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(storage.keys()).isEmpty();
    }

    /** A transaction manager with nothing to manage, so the test needs no database. */
    private static class NoResourceTransactionManager extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }
}
