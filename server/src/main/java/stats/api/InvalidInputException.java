package stats.api;

/**
 * Invalid input of a client. For backward compatibility with the Python server (ValueError) this is a 500 with the
 * message, see {@link ApiExceptionHandler}.
 */
public class InvalidInputException extends RuntimeException {

    public InvalidInputException(String message) {
        super(message);
    }
}
