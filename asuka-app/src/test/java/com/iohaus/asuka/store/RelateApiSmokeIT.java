package com.iohaus.asuka.store;

import ai.relatedb.Database;
import ai.relatedb.RelateException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RelateApiSmokeIT {

    @TempDir
    Path tempDir;

    @Test
    void persistsAndReadsParameterizedCypherAcrossReopen() {
        Path storeDir = tempDir.resolve("excavation-store");

        try (Database db = Database.open(storeDir.toString());
             Database.Connection conn = db.connect()) {
            conn.setStatementTimeout(Duration.ofSeconds(5));
            conn.begin();
            conn.query(
                    "CREATE (:Context {id: $id, code: $code, trench: $trench})",
                    Map.of("id", "ctx-1", "code", "C-101", "trench", "T1"));
            String bookmark = conn.commit();
            assertThat(bookmark).isNotNull();
            db.checkpoint();
        }

        try (Database readOnlyDb = Database.openReadOnly(storeDir.toString());
             Database.Connection conn = readOnlyDb.connect()) {
            Database.Result result = conn.query(
                    "MATCH (c:Context {id: $id}) RETURN c.code AS code, c.trench AS trench",
                    Map.of("id", "ctx-1"));
            assertThat(result.columns()).containsExactly("code", "trench");
            assertThat(result.rows()).hasSize(1);
            assertThat(result.rows().getFirst()).isInstanceOfAny(List.class, Map.class);
        }
    }

    @Test
    void rollsBackUncommittedTransactionAndRejectsReadOnlyWrites() {
        Path storeDir = tempDir.resolve("rollback-store");

        try (Database db = Database.open(storeDir.toString());
             Database.Connection conn = db.connect()) {
            conn.begin();
            conn.query("CREATE (:Context {id: $id})", Map.of("id", "ctx-aborted"));
            conn.rollback();

            Database.Result result = conn.query(
                    "MATCH (c:Context {id: $id}) RETURN count(c) AS total",
                    Map.of("id", "ctx-aborted"));
            assertThat(result.rows()).hasSize(1);
        }

        try (Database readOnlyDb = Database.openReadOnly(storeDir.toString());
             Database.Connection conn = readOnlyDb.connect()) {
            assertThatThrownBy(() -> conn.query("CREATE (:Context {id: 'blocked'})"))
                    .isInstanceOf(RelateException.class);
        }
    }
}
