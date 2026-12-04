package com.epam.gym.workload.controller;

import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.MonthlyHoursResponse;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.model.TrainerWorkload;
import com.epam.gym.workload.service.WorkloadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkloadRestControllerTest {

    @Mock
    private WorkloadService service;

    private WorkloadRestController controller;

    @BeforeEach
    void setUp() {
        controller = new WorkloadRestController(service);
    }

    @Test
    void updateWorkloadProcessesRequestAndReturnsOk() {
        WorkloadRequest request = new WorkloadRequest(
                "trainer", "Taylor", "Morgan", true, LocalDate.of(2025, 1, 15), 60, ActionType.ADD);

        assertEquals(200, controller.updateWorkload(request).getStatusCode().value());
        verify(service).process(request);
    }

    @Test
    void monthlyHoursEndpointsDelegateRequestedTrainerYearAndMonth() {
        MonthlyHoursResponse expected = new MonthlyHoursResponse("trainer", 2025, 1, 60);
        when(service.getMonthlyHours("trainer", 2025, 1)).thenReturn(expected);

        assertSame(expected, controller.getMonthlyHours("trainer", 2025, 1));
        assertSame(expected, controller.getMonthlyHoursByPath("trainer", 2025, 1));
        verify(service, org.mockito.Mockito.times(2)).getMonthlyHours("trainer", 2025, 1);
    }

    @Test
    void workloadEndpointsDelegateToService() {
        TrainerWorkload expected = new TrainerWorkload("trainer");
        when(service.getWorkload("trainer")).thenReturn(expected);

        assertSame(expected, controller.getWorkload("trainer"));
        verify(service).getWorkload("trainer");
    }
}
