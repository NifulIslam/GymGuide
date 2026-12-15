package com.gymguide.security;

import com.gymguide.common.TooManyRequestsException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/** Coarse per-IP ceiling on all API traffic, before authentication even runs. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalRateLimitFilter extends OncePerRequestFilter {

    static final int LIMIT_PER_MINUTE = 240;

    private final RateLimiter limiter;

    public GlobalRateLimitFilter(RateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        try {
            limiter.hit("api:" + req.getRemoteAddr(), LIMIT_PER_MINUTE, Duration.ofMinutes(1));
        } catch (TooManyRequestsException e) {
            res.setStatus(429);
            res.setHeader("Retry-After", String.valueOf(e.retryAfterSeconds()));
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":\"rate_limited\",\"message\":\"Too many requests. Slow down a little.\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
