package com.epam.gym.workload.messaging;

import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.service.WorkloadService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class WorkloadMessageListenerTest {

    private static final String TRANSACTION_ID_KEY = "transactionId";
    private final WorkloadService service = mock(WorkloadService.class);
    private final WorkloadMessageListener listener = new WorkloadMessageListener(service);

    @AfterEach
    void clearMdc() {
        MDC.remove(TRANSACTION_ID_KEY);
    }

    @Test
    void processesValidMessageAndRestoresExistingTransactionId() {
        WorkloadRequest request = validRequest();
        MDC.put(TRANSACTION_ID_KEY, "outer-transaction");

        listener.receive(request, "message-transaction");

        verify(service).process(request);
        assertEquals("outer-transaction", MDC.get(TRANSACTION_ID_KEY));
    }

    @Test
    void rejectsInvalidMessageAndDoesNotCallService() {
        WorkloadRequest invalid = new WorkloadRequest(
                "trainer", "Taylor", "Morgan", true, LocalDate.now(), 0, ActionType.ADD);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> listener.receive(invalid, null));

        assertEquals("Invalid workload message: required fields are missing", exception.getMessage());
        assertNull(MDC.get(TRANSACTION_ID_KEY));
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Test
    void restoresMdcWhenServiceThrows() {
        WorkloadRequest request = validRequest();
        org.mockito.Mockito.doThrow(new IllegalStateException("failure"))
                .when(service).process(request);
        MDC.put(TRANSACTION_ID_KEY, "outer-transaction");

        assertThrows(IllegalStateException.class, () -> listener.receive(request, "message-transaction"));

        assertEquals("outer-transaction", MDC.get(TRANSACTION_ID_KEY));
    }

    private static WorkloadRequest validRequest() {
        return new WorkloadRequest(
                "trainer", "Taylor", "Morgan", true, LocalDate.of(2025, 1, 15), 60, ActionType.ADD);
    }
}
