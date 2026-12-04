package com.epam.gym.workload.logging;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TransactionLoggingFilterTest {

    private final TransactionLoggingFilter filter = new TransactionLoggingFilter();

    @AfterEach
    void clearMdc() {
        MDC.remove(TransactionLoggingFilter.MDC_KEY);
    }

    @Test
    void usesIncomingTransactionIdInResponseAndRestoresPreviousMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/trainers");
        request.addHeader(TransactionLoggingFilter.TRANSACTION_HEADER, "request-id");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {
            assertEquals("request-id", MDC.get(TransactionLoggingFilter.MDC_KEY));
            servletResponse.getWriter().write("ok");
        };
        MDC.put(TransactionLoggingFilter.MDC_KEY, "outer-id");

        filter.doFilter(request, response, chain);

        assertEquals("request-id", response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
        assertEquals("ok", response.getContentAsString());
        assertEquals("outer-id", MDC.get(TransactionLoggingFilter.MDC_KEY));
    }

    @Test
    void createsTransactionIdWhenHeaderIsBlankAndRestoresMdcAfterFailure() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/trainers");
        request.addHeader(TransactionLoggingFilter.TRANSACTION_HEADER, " ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        org.mockito.Mockito.doAnswer(invocation -> {
            assertNotNull(MDC.get(TransactionLoggingFilter.MDC_KEY));
            throw new jakarta.servlet.ServletException("failed");
        }).when(chain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());

        assertThrows(jakarta.servlet.ServletException.class, () -> filter.doFilter(request, response, chain));

        assertNotNull(response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
        assertNull(MDC.get(TransactionLoggingFilter.MDC_KEY));
    }
}
