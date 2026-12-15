package com.gymguide.common;

import org.springframework.http.HttpStatus;

public class TooManyRequestsException extends ApiException {

    private final long retryAfterSeconds;

    public TooManyRequestsException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "rate_limited",
                "Too many attempts. Try again in " + humanize(retryAfterSeconds) + ".");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }

    private static String humanize(long s) {
        if (s < 90) return s + " seconds";
        return Math.round(s / 60.0) + " minutes";
    }
}
