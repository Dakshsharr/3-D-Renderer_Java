package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Owns the JDBC connection to the SQLite database and creates the schema.
 *
 * The whole database is one file (renderer.db by default), so there is no
 * server to install. Tests pass "jdbc:sqlite::memory:" for a throwaway database.
 */
public final class Database implements AutoCloseable {

    public static final String DEFAULT_URL = "jdbc:sqlite:renderer.db";

    private static final String[] SCHEMA = {
        "CREATE TABLE IF NOT EXISTS models ("
            + " id                 INTEGER PRIMARY KEY AUTOINCREMENT,"
            + " name               TEXT    NOT NULL,"
            + " original_file_name TEXT    NOT NULL,"
            + " file_hash          TEXT    NOT NULL UNIQUE,"
            + " vertex_count       INTEGER NOT NULL CHECK (vertex_count > 0),"
            + " triangle_count     INTEGER NOT NULL CHECK (triangle_count > 0),"
            + " color              INTEGER NOT NULL DEFAULT 13421772,"   // 0xCCCCCC grey
            + " uploaded_at        TEXT    NOT NULL,"
            + " last_opened_at     TEXT,"
            + " open_count         INTEGER NOT NULL DEFAULT 0"
            + ")",

        "CREATE TABLE IF NOT EXISTS model_vertices ("
            + " model_id INTEGER NOT NULL REFERENCES models(id) ON DELETE CASCADE,"
            + " idx      INTEGER NOT NULL,"
            + " x        REAL    NOT NULL,"
            + " y        REAL    NOT NULL,"
            + " z        REAL    NOT NULL,"
            + " PRIMARY KEY (model_id, idx)"
            + ")",

        "CREATE TABLE IF NOT EXISTS model_triangles ("
            + " model_id INTEGER NOT NULL REFERENCES models(id) ON DELETE CASCADE,"
            + " idx      INTEGER NOT NULL,"
            + " v0       INTEGER NOT NULL,"
            + " v1       INTEGER NOT NULL,"
            + " v2       INTEGER NOT NULL,"
            + " PRIMARY KEY (model_id, idx)"
            + ")",

        "CREATE TABLE IF NOT EXISTS error_log ("
            + " id          INTEGER PRIMARY KEY AUTOINCREMENT,"
            + " occurred_at TEXT    NOT NULL,"
            + " operation   TEXT    NOT NULL CHECK (operation IN ('UPLOAD', 'OPEN', 'EXPORT', 'DELETE')),"
            + " file_name   TEXT,"
            + " line_number INTEGER,"
            + " message     TEXT    NOT NULL"
            + ")"
    };

    private final Connection connection;

    private Database(Connection connection) {
        this.connection = connection;
    }

    /** Opens (or creates) the database at the JDBC URL and makes sure every table exists. */
    public static Database open(String url) throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            // SQLite ignores foreign keys unless they are switched on for each connection.
            statement.execute("PRAGMA foreign_keys = ON");
            for (String sql : SCHEMA) {
                statement.execute(sql);
            }
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return new Database(connection);
    }

    Connection connection() {
        return connection;
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            System.err.println("Could not close the database: " + e.getMessage());
        }
    }
}
