package com.iohaus.asuka.store;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RelateStoreIT {

    @TempDir
    Path tempDir;

    @Test
    void persistsAcrossReopenAndEnforcesReadOnlyAndRowLimits() {
        Path storeDir = tempDir.resolve("relate-store-it");

        try (RelateStore store = RelateStore.open(storeDir, Duration.ofSeconds(5), 2)) {
            store.writeTransaction(conn -> {
                for (int i = 1; i <= 5; i++) {
                    conn.query("CREATE (:Item {id: $id})", Map.of("id", "item-" + i));
                }
                return null;
            });
            store.checkpoint();

            QueryResult bounded = store.executeReadOnlyCypher(
                    "MATCH (n:Item) RETURN n.id ORDER BY n.id",
                    Map.of(),
                    10);
            assertThat(bounded.rows()).hasSize(2);
            assertThat(bounded.truncated()).isTrue();

            assertThatThrownBy(() -> store.executeReadOnlyCypher(
                    "CREATE (:Item {id: 'bad'})",
                    Map.of(),
                    10)).isInstanceOf(ReadOnlyViolationException.class);
        }

        try (RelateStore reopened = RelateStore.open(storeDir)) {
            QueryResult all = reopened.executeReadOnlyCypher(
                    "MATCH (n:Item) RETURN count(n) AS total",
                    Map.of(),
                    10);
            assertThat(ExcavationStore.asLong(all.rows().getFirst().getFirst())).isEqualTo(5L);
        }
    }

    @Test
    void serializesConcurrentWriteTransactions() throws Exception {
        Path storeDir = tempDir.resolve("concurrent-store");

        try (RelateStore store = RelateStore.open(storeDir);
             ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                final int idx = i;
                tasks.add(() -> {
                    store.writeTransaction(conn -> {
                        conn.query("CREATE (:Worker {idx: $idx})", Map.of("idx", idx));
                        return null;
                    });
                    return null;
                });
            }
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> future : futures) {
                future.get();
            }

            QueryResult count = store.executeReadOnlyCypher("MATCH (w:Worker) RETURN count(w)", Map.of(), 10);
            assertThat(ExcavationStore.asLong(count.rows().getFirst().getFirst())).isEqualTo(12L);
        }
    }
}
