package fi.jyu.ties4520.cottage.mediator;

/** An error returned by or encountered while communicating with a remote SSWAP service. */
public class MediatorException extends Exception {
    private static final long serialVersionUID = 1L;

    private final int httpStatus;

    public MediatorException(int httpStatus, String message) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public MediatorException(int httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
