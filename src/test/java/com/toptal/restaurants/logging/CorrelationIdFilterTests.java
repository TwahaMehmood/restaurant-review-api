package com.toptal.restaurants.logging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTests {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void clearCorrelationIdFromMdc() {
        MDC.remove(CorrelationIdFilter.MDC_KEY);
    }

    @Test
    void returnsValidRequestCorrelationIdAndRestoresMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        String correlationId = "request-123";
        request.addHeader(CorrelationIdFilter.HEADER_NAME, correlationId);
        MDC.put(CorrelationIdFilter.MDC_KEY, "previous-request");
        AtomicReference<String> observedCorrelationId = new AtomicReference<>();

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                observedCorrelationId.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        assertEquals(correlationId, observedCorrelationId.get());
        assertEquals(correlationId, response.getHeader(CorrelationIdFilter.HEADER_NAME));
        assertEquals("previous-request", MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void replacesInvalidRequestCorrelationIdAndCleansMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "invalid/id");
        AtomicReference<String> observedCorrelationId = new AtomicReference<>();

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                observedCorrelationId.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        String correlationId = response.getHeader(CorrelationIdFilter.HEADER_NAME);
        assertNotNull(correlationId);
        assertNotEquals("invalid/id", correlationId);
        assertDoesNotThrow(() -> UUID.fromString(correlationId));
        assertEquals(correlationId, observedCorrelationId.get());
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}
