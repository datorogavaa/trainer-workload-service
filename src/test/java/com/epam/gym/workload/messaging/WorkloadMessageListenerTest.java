package com.epam.gym.workload.messaging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.config.JmsConfig;
import com.epam.gym.workload.service.WorkloadService;
import com.epam.gym.workload.repository.TrainerRepository;
import org.apache.activemq.command.ActiveMQTextMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.slf4j.LoggerFactory;
import org.springframework.jms.listener.adapter.MessagingMessageListenerAdapter;
import org.springframework.messaging.handler.annotation.support.DefaultMessageHandlerMethodFactory;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class WorkloadMessageListenerTest {

    private static final String TRANSACTION_ID_KEY = "transactionId";

    private final WorkloadService service = mock(WorkloadService.class);
    private final WorkloadMessageListener listener = new WorkloadMessageListener(service);

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void receiveDelegatesValidRequestToServiceAndSetsMdcTransactionId() {
        WorkloadRequest valid = validRequest();
        String txId = "tx-12345";
        AtomicReference<String> mdcDuringProcess = new AtomicReference<>();

        doAnswer(invocation -> {
            mdcDuringProcess.set(MDC.get(TRANSACTION_ID_KEY));
            return null;
        }).when(service).process(valid);

        listener.receive(valid, txId);

        verify(service).process(valid);
        assertEquals(txId, mdcDuringProcess.get());
        assertNull(MDC.get(TRANSACTION_ID_KEY));
    }

    @Test
    void logsOneInfoEntryPerSuccessfulUpdateWithTransactionIdOnlyInMdc() {
        var repository = mock(TrainerRepository.class);
        var realListener = new WorkloadMessageListener(new WorkloadService(repository));
        var listenerLogger = (Logger) LoggerFactory.getLogger(WorkloadMessageListener.class);
        var serviceLogger = (Logger) LoggerFactory.getLogger(WorkloadService.class);
        Level previousListenerLevel = listenerLogger.getLevel();
        Level previousServiceLevel = serviceLogger.getLevel();
        var appender = new ListAppender<ILoggingEvent>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();
                super.append(event);
            }
        };
        appender.start();
        listenerLogger.addAppender(appender);
        serviceLogger.addAppender(appender);
        listenerLogger.setLevel(Level.INFO);
        serviceLogger.setLevel(Level.INFO);
        try {
            realListener.receive(validRequest(), "main-service-id");

            assertEquals(1, appender.list.size());
            var event = appender.list.getFirst();
            assertEquals(Level.INFO, event.getLevel());
            assertEquals("main-service-id", event.getMDCPropertyMap().get(TRANSACTION_ID_KEY));
            assertEquals("[operation] updateWorkload completed trainer=john.doe action=ADD date=2026-01-15 duration=60",
                    event.getFormattedMessage());
            assertFalse(event.getFormattedMessage().contains("main-service-id"));
            assertNull(MDC.get(TRANSACTION_ID_KEY));
        } finally {
            listenerLogger.detachAppender(appender);
            serviceLogger.detachAppender(appender);
            listenerLogger.setLevel(previousListenerLevel);
            serviceLogger.setLevel(previousServiceLevel);
            appender.stop();
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void receiveGeneratesFallbackTransactionIdWhenPropertyMissingOrBlankAndClearsMdc(String txId) {
        WorkloadRequest valid = validRequest();
        AtomicReference<String> mdcDuringProcess = new AtomicReference<>();

        doAnswer(invocation -> {
            mdcDuringProcess.set(MDC.get(TRANSACTION_ID_KEY));
            return null;
        }).when(service).process(valid);

        listener.receive(valid, txId);

        verify(service).process(valid);
        assertEquals(mdcDuringProcess.get(), UUID.fromString(mdcDuringProcess.get()).toString());
        assertNull(MDC.get(TRANSACTION_ID_KEY));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void restoresPreviousMdcOnSuccessAndProcessingFailure(boolean fail) {
        WorkloadRequest valid = validRequest();
        MDC.put(TRANSACTION_ID_KEY, "outer-id");
        MDC.put("unrelated", "preserved");
        var failure = new IllegalStateException("processing failed");
        doAnswer(invocation -> {
            assertEquals("incoming-id", MDC.get(TRANSACTION_ID_KEY));
            if (fail) {
                throw failure;
            }
            return null;
        }).when(service).process(valid);

        if (fail) {
            assertSame(failure, assertThrows(IllegalStateException.class,
                    () -> listener.receive(valid, "incoming-id")));
        } else {
            listener.receive(valid, "incoming-id");
        }

        assertEquals("outer-id", MDC.get(TRANSACTION_ID_KEY));
        assertEquals("preserved", MDC.get("unrelated"));
    }

    @Test
    void clearsMdcWhenProcessingFailsWithGeneratedId() {
        WorkloadRequest valid = validRequest();
        var failure = new IllegalStateException("processing failed");
        doAnswer(invocation -> {
            String id = MDC.get(TRANSACTION_ID_KEY);
            assertEquals(id, UUID.fromString(id).toString());
            throw failure;
        }).when(service).process(valid);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> listener.receive(valid, null)));

        assertNull(MDC.get(TRANSACTION_ID_KEY));
    }

    @Test
    void restoresPreviousMdcWhenValidationFails() {
        MDC.put(TRANSACTION_ID_KEY, "outer-id");

        assertThrows(IllegalArgumentException.class, () -> listener.receive(null, "incoming-id"));

        assertEquals("outer-id", MDC.get(TRANSACTION_ID_KEY));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "main-service-id"})
    void mapsJmsTransactionPropertyAndPropagatesItToService(String txId) throws Exception {
        var factory = new DefaultMessageHandlerMethodFactory();
        factory.afterPropertiesSet();
        var adapter = new MessagingMessageListenerAdapter();
        adapter.setMessageConverter(new JmsConfig().jacksonJmsMessageConverter());
        adapter.setHandlerMethod(factory.createInvocableHandlerMethod(
                listener, WorkloadMessageListener.class.getMethod("receive", WorkloadRequest.class, String.class)));
        var message = new ActiveMQTextMessage();
        message.setStringProperty("_type", "workloadRequest");
        if (txId != null) {
            message.setStringProperty(TRANSACTION_ID_KEY, txId);
        }
        message.setText("""
                {"trainerUsername":"john.doe","trainerFirstName":"John","trainerLastName":"Doe",
                 "isActive":true,"trainingDate":"2026-01-15","trainingDuration":60,"actionType":"ADD"}
                """);
        doAnswer(invocation -> {
            String actual = MDC.get(TRANSACTION_ID_KEY);
            if (txId == null || txId.isBlank()) {
                assertEquals(actual, UUID.fromString(actual).toString());
            } else {
                assertEquals(txId, actual);
            }
            return null;
        }).when(service).process(validRequest());

        adapter.onMessage(message, null);

        verify(service).process(validRequest());
        assertNull(MDC.get(TRANSACTION_ID_KEY));
    }

    @Test
    void receiveRejectsNullRequestAndClearsMdc() {
        IllegalArgumentException ex =
                assertThrows(IllegalArgumentException.class, () -> listener.receive(null, "tx-null"));

        assertEquals("Invalid workload message: required fields are missing", ex.getMessage());
        verifyNoInteractions(service);
        assertNull(MDC.get(TRANSACTION_ID_KEY));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void receiveRejectsInvalidRequestAndClearsMdc(WorkloadRequest invalid) {
        assertThrows(IllegalArgumentException.class, () -> listener.receive(invalid, "tx-invalid"));

        verifyNoInteractions(service);
        assertNull(MDC.get(TRANSACTION_ID_KEY));
    }

    static Stream<WorkloadRequest> invalidRequests() {
        LocalDate date = LocalDate.of(2026, 1, 15);
        return Stream.of(
                request(null, "John", "Doe", true, date, 60, ActionType.ADD),
                request("", "John", "Doe", true, date, 60, ActionType.ADD),
                request("   ", "John", "Doe", true, date, 60, ActionType.ADD),
                request("john.doe", null, "Doe", true, date, 60, ActionType.ADD),
                request("john.doe", " ", "Doe", true, date, 60, ActionType.ADD),
                request("john.doe", "John", null, true, date, 60, ActionType.ADD),
                request("john.doe", "John", " ", true, date, 60, ActionType.ADD),
                request("john.doe", "John", "Doe", null, date, 60, ActionType.ADD),
                request("john.doe", "John", "Doe", true, null, 60, ActionType.ADD),
                request("john.doe", "John", "Doe", true, date, null, ActionType.ADD),
                request("john.doe", "John", "Doe", true, date, 0, ActionType.ADD),
                request("john.doe", "John", "Doe", true, date, -5, ActionType.ADD),
                request("john.doe", "John", "Doe", true, date, 60, null)
        );
    }

    private static WorkloadRequest validRequest() {
        return request("john.doe", "John", "Doe", true, LocalDate.of(2026, 1, 15), 60, ActionType.ADD);
    }

    // Single place to adjust if the WorkloadRequest constructor differs
    private static WorkloadRequest request(String username, String firstName, String lastName,
                                           Boolean active, LocalDate date, Integer duration,
                                           ActionType action) {
        return new WorkloadRequest(username, firstName, lastName, active, date, duration, action);
    }
}