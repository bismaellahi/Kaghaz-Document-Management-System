package kaghaz;

import java.util.Map;

/** Per-request context: auth token, client info and cookie to set on the response. */
public class Ctx {
    public String token;
    public String ip = "127.0.0.1";
    public String userAgent = "unknown";
    public String setCookie;
    public boolean resolved;
    public Map<String, Object> user;
    public boolean currentUserSet;
}
