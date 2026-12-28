package com.iiitbasar.placement.security;

import org.slf4j.MDC;

import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * One id for everything that belongs to a request. It is in every log line (see logging.pattern.correlation),
 * in the X-Request-Id header and in the body of an unexpected error, so a report from a user leads to its log lines.
 */
public final class RequestId {

    public static final String HEADER = "X-Request-Id";

    /** The name in the logging context (MDC), which belongs to one thread. */
    static final String KEY = "requestId";

    /** Nothing else is accepted from outside: a line break or a long text could fake or flood the log. */
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private RequestId() {
    }

    /** The id of the current request, or null outside of one. */
    public static String current() {
        return MDC.get(KEY);
    }

    static String acceptOrCreate(String received) {
        return received != null && SAFE.matcher(received).matches() ? received : UUID.randomUUID().toString();
    }

    /**
     * Takes the logging context along into another thread. That thread is used again for other requests, so it
     * gets its own context back afterwards, also when the task fails.
     */
    public static Runnable carry(Runnable task) {

        Map<String, String> context = MDC.getCopyOfContextMap();

        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            replaceContext(context);
            try {
                task.run();
            } finally {
                replaceContext(previous);
            }
        };
    }

    private static void replaceContext(Map<String, String> context) {
        if (context == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(context);
        }
    }
}
