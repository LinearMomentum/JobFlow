package com.jobflow.common.web;

import java.util.UUID;

public final class RequestIdContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private RequestIdContext() {
    }

    public static void set(String requestId) {
        CURRENT.set(requestId);
    }

    public static String current() {
        String requestId = CURRENT.get();
        return requestId != null ? requestId : UUID.randomUUID().toString();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
