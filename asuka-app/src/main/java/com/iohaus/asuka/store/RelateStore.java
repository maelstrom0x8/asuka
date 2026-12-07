package com.iohaus.asuka.store;

import ai.relatedb.Database;
import ai.relatedb.QueryType;
import ai.relatedb.RelateException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RelateStore implements AutoCloseable {

    public static final Duration DEFAULT_STATEMENT_TIMEOUT = Duration.ofSeconds(10);
    public static final int DEFAULT_MAX_READ_ROWS = 500;

    private static final Pattern MUTATING_CLAUSE = Pattern.compile(
            "(?i)\\b(CREATE|MERGE|DELETE|DETACH|SET|REMOVE|DROP|ALTER|LOAD\\s+CSV|CALL)\\b");
    private static final Pattern UNION_CLAUSE = Pattern.compile("(?i)\\bUNION\\b");
    private static final Pattern TRAILING_LIMIT = Pattern.compile("(?is)(.*?)\\bLIMIT\\s+(\\d+)\\s*$");

    private final Path storePath;
    private final Database database;
    private final Duration statementTimeout;
    private final int maxReadRows;
    private final ReentrantLock writeLock = new ReentrantLock(true);
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private RelateStore(Path storePath, Database database, Duration statementTimeout, int maxReadRows) {
        this.storePath = storePath;
        this.database = database;
        this.statementTimeout = statementTimeout;
        this.maxReadRows = maxReadRows;
    }

    public static RelateStore open(Path storePath) {
        return open(storePath, DEFAULT_STATEMENT_TIMEOUT, DEFAULT_MAX_READ_ROWS);
    }

    public static RelateStore open(Path storePath, Duration statementTimeout, int maxReadRows) {
        Objects.requireNonNull(storePath, "storePath must not be null");
        Objects.requireNonNull(statementTimeout, "statementTimeout must not be null");
        if (statementTimeout.isNegative() || statementTimeout.isZero()) {
            throw new IllegalArgumentException("statementTimeout must be positive");
        }
        if (maxReadRows <= 0) {
            throw new IllegalArgumentException("maxReadRows must be positive");
        }
        try {
            Database db = Database.open(storePath.toAbsolutePath().normalize().toString());
            return new RelateStore(storePath.toAbsolutePath().normalize(), db, statementTimeout, maxReadRows);
        } catch (RelateException e) {
            throw new StoreException("Failed to open Relate store at " + storePath, e);
        }
    }

    public Path storePath() {
        return storePath;
    }

    public <T> T writeTransaction(Function<Database.Connection, T> action) {
        Objects.requireNonNull(action, "action must not be null");
        ensureOpen();
        writeLock.lock();
        try {
            ensureOpen();
            try (Database.Connection conn = database.connect()) {
                conn.setStatementTimeout(statementTimeout);
                conn.begin();
                try {
                    T result = action.apply(conn);
                    conn.commit();
                    return result;
                } catch (RuntimeException e) {
                    safeRollback(conn, e);
                    if (e instanceof RelateException) {
                        throw new StoreException("Write transaction failed: " + e.getMessage(), e);
                    }
                    throw e;
                }
            } catch (RelateException e) {
                throw new StoreException("Failed to open Relate connection for write transaction", e);
            }
        } finally {
            writeLock.unlock();
        }
    }

    public <T> T read(Function<Database.Connection, T> action) {
        Objects.requireNonNull(action, "action must not be null");
        ensureOpen();
        try (Database.Connection conn = database.connect()) {
            conn.setStatementTimeout(statementTimeout);
            return action.apply(conn);
        } catch (RelateException e) {
            throw new StoreException("Read query failed: " + e.getMessage(), e);
        }
    }

    public QueryResult executeReadOnlyCypher(String cypher, Map<String, Object> params, int requestedLimit) {
        if (cypher == null || cypher.isBlank()) {
            throw new IllegalArgumentException("Cypher query must not be blank");
        }
        Objects.requireNonNull(params, "params must not be null");
        if (requestedLimit <= 0) {
            throw new IllegalArgumentException("requestedLimit must be positive");
        }
        if (MUTATING_CLAUSE.matcher(cypher).find()) {
            throw new ReadOnlyViolationException("Write or schema Cypher clauses are forbidden in read-only mode");
        }
        ensureOpen();
        int effectiveLimit = Math.min(requestedLimit, maxReadRows);
        String boundedCypher = applyDatabaseRowLimit(cypher, effectiveLimit);

        try (Database.Connection conn = database.connect()) {
            conn.setStatementTimeout(statementTimeout);
            conn.begin();
            try {
                Database.Result result = conn.query(boundedCypher, params);
                if (result.getQueryType() != QueryType.READ) {
                    throw new ReadOnlyViolationException(
                            "Expected READ query type, got " + result.getQueryType());
                }
                List<List<Object>> allRows = result.rows();
                boolean truncated = allRows.size() > effectiveLimit;
                List<List<Object>> boundedRows = truncated ? allRows.subList(0, effectiveLimit) : allRows;
                return new QueryResult(result.columns(), boundedRows, truncated);
            } finally {
                conn.rollback();
            }
        } catch (RelateException e) {
            throw new StoreException("Read-only Cypher execution failed: " + e.getMessage(), e);
        }
    }

    static String applyDatabaseRowLimit(String cypher, int effectiveLimit) {
        String trimmed = cypher.trim();
        while (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        int dbLimit = effectiveLimit + 1;
        Matcher limitMatcher = TRAILING_LIMIT.matcher(trimmed);
        if (limitMatcher.matches()) {
            long requested = Long.parseLong(limitMatcher.group(2));
            if (requested <= effectiveLimit) {
                return trimmed;
            }
            return limitMatcher.group(1).trim() + " LIMIT " + dbLimit;
        }
        if (UNION_CLAUSE.matcher(trimmed).find()) {
            throw new IllegalArgumentException(
                    "Read-only UNION queries are not permitted without bounded subqueries");
        }
        return trimmed + " LIMIT " + dbLimit;
    }

    public void checkpoint() {
        ensureOpen();
        writeLock.lock();
        try {
            ensureOpen();
            database.checkpoint();
        } catch (RelateException e) {
            throw new StoreException("Failed to checkpoint Relate store", e);
        } finally {
            writeLock.unlock();
        }
    }

    @Override
    public void close() {
        writeLock.lock();
        try {
            if (closed.compareAndSet(false, true)) {
                database.close();
            }
        } catch (RelateException e) {
            throw new StoreException("Failed to close Relate store", e);
        } finally {
            writeLock.unlock();
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new StoreException("RelateStore is already closed");
        }
    }

    private static void safeRollback(Database.Connection conn, RuntimeException original) {
        try {
            conn.rollback();
        } catch (RuntimeException rollbackEx) {
            original.addSuppressed(rollbackEx);
        }
    }
}
