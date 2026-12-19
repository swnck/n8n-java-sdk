package dev.swnck;

public class N8nException extends RuntimeException {
    private final int status;

    public N8nException(int status, String message) {
        super(message);
        this.status = status;
    }

    public N8nException(String message, Throwable cause) {
        super(message, cause);
        this.status = -1;
    }

    /** HTTP status, or -1 if no response was received. */
    public int status() { return status; }
}
