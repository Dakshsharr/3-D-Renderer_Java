package scene;

import java.io.IOException;

/** Reports malformed OBJ input with its source file and line. */
public class ObjParseException extends IOException {

    private static final long serialVersionUID = 1L;

    public ObjParseException(String fileName, int lineNumber, String message) {
        super(fileName + ":" + lineNumber + ": " + message);
    }

    public ObjParseException(String fileName, int lineNumber, String message, Throwable cause) {
        super(fileName + ":" + lineNumber + ": " + message, cause);
    }
}
