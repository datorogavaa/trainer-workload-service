package com.epam.gym.workload.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.epam.gym.workload.controller.WorkloadRestController;
import com.epam.gym.workload.dto.MonthlyHoursResponse;
import com.epam.gym.workload.exception.GlobalExceptionHandler;
import com.epam.gym.workload.service.WorkloadService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TransactionLoggingFilterTest {

    private final TransactionLoggingFilter filter = new TransactionLoggingFilter();

    @AfterEach
    void clearMdc() {
        org.slf4j.MDC.clear();
    }

    @Test
    void generatesTransactionIdAndCopiesResponseBody() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/trainers/workloads");
        request.setContent("{\"trainerUsername\":\"john.doe\"}".getBytes(StandardCharsets.UTF_8));
        var response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> {
            res.getWriter().write("accepted");
            ((jakarta.servlet.http.HttpServletResponse) res).setStatus(200);
        };

        filter.doFilter(request, response, chain);

        assertNull(response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
        assertEquals("accepted", response.getContentAsString());
        assertNull(org.slf4j.MDC.get(TransactionLoggingFilter.MDC_KEY));
    }

    @Test
    void preservesIncomingTransactionIdAndCleansMdcWhenChainFails() {
        var request = new MockHttpServletRequest("GET", "/api/trainers/john.doe/workloads");
        request.addHeader(TransactionLoggingFilter.TRANSACTION_HEADER, "tx-42");
        var response = new MockHttpServletResponse();
        var exception = new IllegalStateException("failure");
        FilterChain chain = (req, res) -> {
            throw exception;
        };

        var thrown = assertThrows(IllegalStateException.class,
                () -> filter.doFilter(request, response, chain));

        assertSame(exception, thrown);
        assertNull(response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
        assertNull(org.slf4j.MDC.get(TransactionLoggingFilter.MDC_KEY));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void missingOrBlankIdGeneratesUuidVisibleDuringRequest(String incomingId) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/trainers/john.doe/workloads");
        if (incomingId != null) {
            request.addHeader(TransactionLoggingFilter.TRANSACTION_HEADER, incomingId);
        }
        var response = new MockHttpServletResponse();
        MDC.put("unrelated", "preserved");

        filter.doFilter(request, response, (req, res) -> {
            String id = MDC.get(TransactionLoggingFilter.MDC_KEY);
            assertEquals(id, UUID.fromString(id).toString());
            assertNull(response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
        });

        assertNull(MDC.get(TransactionLoggingFilter.MDC_KEY));
        assertEquals("preserved", MDC.get("unrelated"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void restoresPreviousIdOnSuccessAndFailure(boolean fail) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/trainers/john.doe/workloads");
        request.addHeader(TransactionLoggingFilter.TRANSACTION_HEADER, "incoming-id");
        var response = new MockHttpServletResponse();
        MDC.put(TransactionLoggingFilter.MDC_KEY, "outer-id");
        MDC.put("unrelated", "preserved");
        var failure = new IllegalStateException("failure");
        FilterChain chain = (req, res) -> {
            assertEquals("incoming-id", MDC.get(TransactionLoggingFilter.MDC_KEY));
            if (fail) {
                throw failure;
            }
        };

        if (fail) {
            assertSame(failure, assertThrows(IllegalStateException.class,
                    () -> filter.doFilter(request, response, chain)));
        } else {
            filter.doFilter(request, response, chain);
        }

        assertNull(response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
        assertEquals("outer-id", MDC.get(TransactionLoggingFilter.MDC_KEY));
        assertEquals("preserved", MDC.get("unrelated"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"outer-id"})
    void restoresMdcEvenWhenResponseCopyFails(String previousId) throws Exception {
        if (previousId != null) {
            MDC.put(TransactionLoggingFilter.MDC_KEY, previousId);
        }
        var response = mock(MockHttpServletResponse.class);
        var output = mock(ServletOutputStream.class);
        var failure = new IOException("response closed");
        when(response.getOutputStream()).thenReturn(output);
        doThrow(failure).when(output).write(any(byte[].class), anyInt(), anyInt());

        assertSame(failure, assertThrows(IOException.class, () -> filter.doFilter(
                new MockHttpServletRequest("GET", "/"), response,
                (req, res) -> res.getOutputStream().write("body".getBytes(StandardCharsets.UTF_8)))));

        assertEquals(previousId, MDC.get(TransactionLoggingFilter.MDC_KEY));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void propagatesIdToServiceButNotHttpResponsesIncludingErrors(boolean fail) throws Exception {
        var service = mock(WorkloadService.class);
        when(service.getMonthlyHours("john.doe", 2026, 1)).thenAnswer(invocation -> {
            assertEquals("main-service-id", MDC.get(TransactionLoggingFilter.MDC_KEY));
            if (fail) {
                throw new IllegalStateException("processing failed");
            }
            return new MonthlyHoursResponse("john.doe", 2026, 1, 60);
        });
        var mvc = MockMvcBuilders.standaloneSetup(new WorkloadRestController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(filter)
                .build();

        var result = mvc.perform(get("/api/trainers/workloads/john.doe/months")
                        .param("year", "2026").param("month", "1")
                        .header(TransactionLoggingFilter.TRANSACTION_HEADER, "main-service-id"))
                .andExpect(status().is(fail ? 500 : 200))
                .andExpect(header().doesNotExist(TransactionLoggingFilter.TRANSACTION_HEADER))
                .andExpect(jsonPath("$.transactionId").doesNotExist());
        if (fail) {
            result.andExpect(jsonPath("$.message").value("Internal server error"));
        } else {
            result.andExpect(jsonPath("$.trainingSummaryDuration").value(60));
        }
        verify(service).getMonthlyHours("john.doe", 2026, 1);
        assertNull(MDC.get(TransactionLoggingFilter.MDC_KEY));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"main-service-id"})
    void includesSuppliedOrGeneratedIdInLogsOnly(String incomingId) throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(TransactionLoggingFilter.class);
        var appender = new ListAppender<ILoggingEvent>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();
                super.append(event);
            }
        };
        appender.start();
        logger.addAppender(appender);
        try {
            var request = new MockHttpServletRequest("GET", "/");
            if (incomingId != null) {
                request.addHeader(TransactionLoggingFilter.TRANSACTION_HEADER, incomingId);
            }
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> res.getWriter().write("ok"));

            assertEquals(2, appender.list.size());
            String id = appender.list.getFirst().getMDCPropertyMap().get(TransactionLoggingFilter.MDC_KEY);
            if (incomingId == null || incomingId.isBlank()) {
                assertEquals(id, UUID.fromString(id).toString());
            } else {
                assertEquals(incomingId, id);
            }
            assertTrue(appender.list.stream().allMatch(event ->
                    id.equals(event.getMDCPropertyMap().get(TransactionLoggingFilter.MDC_KEY))));
            assertNull(response.getHeader(TransactionLoggingFilter.TRANSACTION_HEADER));
            assertEquals("ok", response.getContentAsString());
            assertNull(MDC.get(TransactionLoggingFilter.MDC_KEY));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
