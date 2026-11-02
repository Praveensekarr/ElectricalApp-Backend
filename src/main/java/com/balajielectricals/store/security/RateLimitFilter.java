package com.balajielectricals.store.security;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.exception.TooManyRequestsException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small per-IP fixed-window limiter for the endpoints an anonymous visitor could abuse: admin login (password
 * guessing) and order placement (junk orders). In-memory, so it is per instance - put a gateway limiter in front
 * if you ever run several instances.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000L;
    private static final int MAX_TRACKED_KEYS = 50_000;

    private record Window(long startMillis, int count) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AppProperties.RateLimit limits;
    private final HandlerExceptionResolver resolver;
    private final Clock clock;

    public RateLimitFilter(AppProperties props,
                           @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver,
                           Clock clock) {
        this.limits = props.rateLimit();
        this.resolver = resolver;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String bucket = bucketFor(request);
        if (bucket != null) {
            int limit = switch (bucket) {
                case "login" -> limits.loginPerMinute();
                case "orders" -> limits.ordersPerMinute();
                default -> limits.ordersPerMinute() * 10;   // "quote": read-only, allow much more
            };
            long retryAfter = tryAcquire(bucket + ":" + request.getRemoteAddr(), limit);
            if (retryAfter > 0) {
                resolver.resolveException(request, response, null, new TooManyRequestsException(retryAfter));
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static String bucketFor(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return null;
        }
        String path = request.getRequestURI();
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return switch (path) {
            case "/api/auth/login" -> "login";
            case "/api/orders" -> "orders";
            case "/api/orders/quote" -> "quote";
            default -> null;
        };
    }

    /** Returns 0 when the request is allowed, otherwise the number of seconds until the window resets. */
    private long tryAcquire(String key, int limit) {
        long now = clock.millis();
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= WINDOW_MILLIS);
        }
        Window w = windows.compute(key, (k, current) ->
                current == null || now - current.startMillis() >= WINDOW_MILLIS
                        ? new Window(now, 1)
                        : new Window(current.startMillis(), current.count() + 1));
        if (w.count() <= limit) {
            return 0;
        }
        return Math.max(1, (WINDOW_MILLIS - (now - w.startMillis()) + 999) / 1000);
    }
}
