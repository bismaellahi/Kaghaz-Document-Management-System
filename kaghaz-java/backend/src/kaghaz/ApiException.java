package kaghaz;

import java.util.LinkedHashMap;
import java.util.Map;

/** Error raised by API handlers. Carries HTTP status, error code and extra fields. */
public class ApiException extends RuntimeException {
    public final int status;
    public final String errorCode;
    public final Map<String, Object> extra;

    public ApiException(String message, int status, String errorCode) { this(message, status, errorCode, null); }

    public ApiException(String message, int status, String errorCode, Map<String, Object> extra) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.extra = extra == null ? new LinkedHashMap<>() : extra;
    }
}
