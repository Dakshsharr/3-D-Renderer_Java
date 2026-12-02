package scene;

import java.io.IOException;

/** Reports malformed OBJ input with its source file and line. */
public class ObjParseException extends IOException {

    private static final long serialVersionUID = 1L;

    private final String fileName;
    private final int lineNumber;
    private final String reason;

    public ObjParseException(String fileName, int lineNumber, String message) {
        super(fileName + ":" + lineNumber + ": " + message);
        this.fileName = fileName;
        this.lineNumber = lineNumber;
        this.reason = message;
    }

    public ObjParseException(String fileName, int lineNumber, String message, Throwable cause) {
        super(fileName + ":" + lineNumber + ": " + message, cause);
        this.fileName = fileName;
        this.lineNumber = lineNumber;
        this.reason = message;
    }

    public String getFileName() { return fileName; }

    /** The 1-based line that failed, or 0 when the problem is not tied to a line. */
    public int getLineNumber() { return lineNumber; }

    /** The problem itself, without the "file:line:" prefix. */
    public String getReason() { return reason; }
}
