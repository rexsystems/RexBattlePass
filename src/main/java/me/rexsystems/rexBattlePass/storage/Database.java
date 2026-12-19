package me.rexsystems.rexBattlePass.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import me.rexsystems.rexBattlePass.config.Settings;

import java.io.File;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The connection pool and the worker threads that run every query, so the server thread never waits on the disk or
 * the network. Writes go through one thread so a player's saves always land in order.
 */
public final class Database {

    @FunctionalInterface
    public interface Call<T> {
        T run(SqlStorage storage) throws SQLException;
    }

    @FunctionalInterface
    public interface Run {
        void run(SqlStorage storage) throws SQLException;
    }

    private final Logger logger;
    private final HikariDataSource pool;
    private final SqlStorage storage;
    private final ExecutorService writer;
    private final ExecutorService readers;

    private Database(Logger logger, HikariDataSource pool, SqlStorage storage, int readThreads) {
        this.logger = logger;
        this.pool = pool;
        this.storage = storage;
        this.writer = Executors.newSingleThreadExecutor(threads("RexBattlePass-DB-write"));
        this.readers = Executors.newFixedThreadPool(readThreads, threads("RexBattlePass-DB-read"));
    }

    public static Database open(Settings.Storage settings, File dataFolder, Logger logger) throws SQLException {
        HikariConfig config = new HikariConfig();
        config.setPoolName("RexBattlePass");
        Dialect dialect;
        int readThreads;
        if (settings.mysql()) {
            dialect = Dialect.MYSQL;
            config.setJdbcUrl("jdbc:mysql://" + settings.host() + ":" + settings.port() + "/" + settings.database());
            config.setUsername(settings.username());
            config.setPassword(settings.password());
            config.setMaximumPoolSize(settings.poolSize());
            config.setMinimumIdle(Math.min(2, settings.poolSize()));
            config.setMaxLifetime(TimeUnit.MINUTES.toMillis(25));
            config.setKeepaliveTime(TimeUnit.MINUTES.toMillis(5));
            for (Map.Entry<String, String> entry : settings.properties().entrySet()) {
                config.addDataSourceProperty(entry.getKey(), entry.getValue());
            }
            if (classExists("com.mysql.cj.jdbc.Driver")) {
                config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            } else if (classExists("org.mariadb.jdbc.Driver")) {
                config.setDriverClassName("org.mariadb.jdbc.Driver");
                config.setJdbcUrl("jdbc:mariadb://" + settings.host() + ":" + settings.port() + "/" + settings.database());
            }
            readThreads = Math.max(1, Math.min(4, settings.poolSize() - 1));
        } else {
            dialect = Dialect.SQLITE;
            if (!dataFolder.exists() && !dataFolder.mkdirs()) {
                throw new SQLException("Could not create " + dataFolder);
            }
            File file = new File(dataFolder, "data.db");
            config.setJdbcUrl("jdbc:sqlite:" + file.getAbsolutePath());
            if (classExists("org.sqlite.JDBC")) {
                config.setDriverClassName("org.sqlite.JDBC");
            }
            // SQLite allows one writer at a time; one connection avoids "database is locked".
            config.setMaximumPoolSize(1);
            config.addDataSourceProperty("journal_mode", "WAL");
            config.addDataSourceProperty("synchronous", "NORMAL");
            config.addDataSourceProperty("busy_timeout", "5000");
            readThreads = 1;
        }
        HikariDataSource pool = new HikariDataSource(config);
        SqlStorage storage = new SqlStorage(pool, dialect, settings.tablePrefix());
        try {
            storage.createTables();
        } catch (SQLException failure) {
            pool.close();
            throw failure;
        }
        return new Database(logger, pool, storage, readThreads);
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    private static ThreadFactory threads(String name) {
        AtomicInteger count = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, name + "-" + count.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    public SqlStorage storage() {
        return storage;
    }

    public Dialect dialect() {
        return storage.dialect();
    }

    /**
     * Runs a query on a reader thread.
     */
    public <T> CompletableFuture<T> read(Call<T> call) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return call.run(storage);
            } catch (SQLException ex) {
                throw new StorageException(ex);
            }
        }, readers);
    }

    /**
     * Runs a change on the writer thread, in the order the changes were asked for.
     */
    public <T> CompletableFuture<T> write(Call<T> call) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return call.run(storage);
            } catch (SQLException ex) {
                throw new StorageException(ex);
            }
        }, writer);
    }

    public CompletableFuture<Void> execute(Run run) {
        return write(storage -> {
            run.run(storage);
            return null;
        });
    }

    public void log(String what, Throwable failure) {
        Throwable cause = failure instanceof java.util.concurrent.CompletionException && failure.getCause() != null
                ? failure.getCause() : failure;
        if (cause instanceof StorageException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        logger.log(Level.WARNING, "Database error while " + what + ": " + cause.getMessage());
    }

    /**
     * Waits for queued writes, then closes the pool. Called on shutdown.
     */
    public void close() {
        writer.shutdown();
        readers.shutdown();
        try {
            if (!writer.awaitTermination(15, TimeUnit.SECONDS)) {
                logger.warning("Some battle pass data was still being saved after 15 seconds.");
            }
            readers.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        pool.close();
    }

    public static final class StorageException extends RuntimeException {
        public StorageException(SQLException cause) {
            super(cause.getMessage(), cause);
        }
    }
}
