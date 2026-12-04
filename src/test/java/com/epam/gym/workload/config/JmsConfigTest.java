package com.epam.gym.workload.config;

import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.WorkloadRequest;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JmsConfigTest {

    @Test
    void converterSerializesAndDeserializesWorkloadRequestWithDateAndType() throws Exception {
        MappingJackson2MessageConverter converter =
                (MappingJackson2MessageConverter) new JmsConfig().jacksonJmsMessageConverter();
        WorkloadRequest expected = new WorkloadRequest(
                "trainer", "Taylor", "Morgan", true, LocalDate.of(2025, 1, 15), 60, ActionType.ADD);
        Session session = mock(Session.class);
        TextMessage message = mock(TextMessage.class);
        when(session.createTextMessage(anyString())).thenReturn(message);

        converter.toMessage(expected, session);

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(session).createTextMessage(body.capture());
        verify(message).setStringProperty("_type", "workloadRequest");
        when(message.getText()).thenReturn(body.getValue());
        when(message.getStringProperty("_type")).thenReturn("workloadRequest");
        assertEquals("workloadRequest", message.getStringProperty("_type"));
        assertEquals(expected, converter.fromMessage(message));
    }
}
