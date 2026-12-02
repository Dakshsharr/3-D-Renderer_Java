package db;

/** One row of the error_log table. */
public final class ErrorEntry {

    private final long id;
    private final String occurredAt;
    private final String operation;
    private final String fileName;      // may be null
    private final Integer lineNumber;   // null when the error is not tied to a line
    private final String message;

    public ErrorEntry(long id, String occurredAt, String operation, String fileName,
                      Integer lineNumber, String message) {
        this.id = id;
        this.occurredAt = occurredAt;
        this.operation = operation;
        this.fileName = fileName;
        this.lineNumber = lineNumber;
        this.message = message;
    }

    public long getId() { return id; }
    public String getOccurredAt() { return occurredAt; }
    public String getOperation() { return operation; }
    public String getFileName() { return fileName; }
    public Integer getLineNumber() { return lineNumber; }
    public String getMessage() { return message; }
}
