package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/** Reads and writes the error_log table. */
public final class ErrorLogRepository {

    private final Connection connection;

    public ErrorLogRepository(Database database) {
        this.connection = database.connection();
    }

    public void insert(String occurredAt, Operation operation, String fileName,
                       Integer lineNumber, String message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO error_log (occurred_at, operation, file_name, line_number, message)"
                + " VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, occurredAt);
            statement.setString(2, operation.name());
            statement.setString(3, fileName);
            if (lineNumber == null) {
                statement.setNull(4, Types.INTEGER);
            } else {
                statement.setInt(4, lineNumber);
            }
            statement.setString(5, message == null || message.isEmpty() ? "Unknown error" : message);
            statement.executeUpdate();
        }
    }

    /** Every logged error, newest first. */
    public List<ErrorEntry> findAll() throws SQLException {
        List<ErrorEntry> result = new ArrayList<>();
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT id, occurred_at, operation, file_name, line_number, message"
                + " FROM error_log ORDER BY id DESC");
             ResultSet rows = query.executeQuery()) {
            while (rows.next()) {
                int line = rows.getInt("line_number");
                Integer lineNumber = rows.wasNull() ? null : line;
                result.add(new ErrorEntry(
                    rows.getLong("id"),
                    rows.getString("occurred_at"),
                    rows.getString("operation"),
                    rows.getString("file_name"),
                    lineNumber,
                    rows.getString("message")));
            }
        }
        return result;
    }

    public int clear() throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM error_log")) {
            return statement.executeUpdate();
        }
    }
}
