package com.epam.gym.workload.service;

import com.epam.gym.workload.dto.ActionType;
import com.epam.gym.workload.dto.MonthlyHoursResponse;
import com.epam.gym.workload.dto.WorkloadRequest;
import com.epam.gym.workload.exception.NotFoundException;
import com.epam.gym.workload.model.MonthSummary;
import com.epam.gym.workload.model.TrainerWorkload;
import com.epam.gym.workload.model.YearSummary;
import com.epam.gym.workload.repository.TrainerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.Month;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkloadServiceTest {

    @Mock
    private TrainerRepository repository;

    private WorkloadService service;

    @BeforeEach
    void setUp() {
        service = new WorkloadService(repository);
    }

    @Test
    void processAddCreatesWorkloadAndRecordsTrainerDetails() {
        when(repository.findByTrainerUsername("trainer")).thenReturn(null);

        service.process(request(LocalDate.of(2025, 1, 15), 90, ActionType.ADD));

        ArgumentCaptor<TrainerWorkload> captor = ArgumentCaptor.forClass(TrainerWorkload.class);
        verify(repository).save(captor.capture());
        TrainerWorkload saved = captor.getValue();
        assertEquals("trainer", saved.getTrainerUsername());
        assertEquals("Taylor", saved.getTrainerFirstName());
        assertEquals("Morgan", saved.getTrainerLastName());
        assertTrue(saved.isTrainerStatus());
        assertEquals(2025, saved.getYears().get(0).getYear());
        assertEquals(Month.JANUARY, saved.getYears().get(0).getMonths().get(0).getMonth());
        assertEquals(90, saved.getYears().get(0).getMonths().get(0).getTrainingSummaryDuration());
    }

    @Test
    void processAddAccumulatesHoursForExistingMonth() {
        TrainerWorkload workload = workloadWithMonth(2025, Month.JANUARY, 60);
        when(repository.findByTrainerUsername("trainer")).thenReturn(workload);

        service.process(request(LocalDate.of(2025, 1, 20), 30, ActionType.ADD));

        assertEquals(90, workload.getYears().get(0).getMonths().get(0).getTrainingSummaryDuration());
        verify(repository).save(workload);
    }

    @Test
    void processAddCreatesSeparateMonthAndYearSummaries() {
        TrainerWorkload workload = workloadWithMonth(2025, Month.DECEMBER, 60);
        when(repository.findByTrainerUsername("trainer")).thenReturn(workload);

        service.process(request(LocalDate.of(2026, 1, 5), 30, ActionType.ADD));

        assertEquals(2, workload.getYears().size());
        assertEquals(2026, workload.getYears().get(1).getYear());
        assertEquals(Month.JANUARY, workload.getYears().get(1).getMonths().get(0).getMonth());
        assertEquals(30, workload.getYears().get(1).getMonths().get(0).getTrainingSummaryDuration());
    }

    @Test
    void processDeleteSubtractsHoursAndRemovesEmptyMonthAndYear() {
        TrainerWorkload workload = workloadWithMonth(2025, Month.JANUARY, 90);
        when(repository.findByTrainerUsername("trainer")).thenReturn(workload);

        service.process(request(LocalDate.of(2025, 1, 20), 90, ActionType.DELETE));

        assertTrue(workload.getYears().isEmpty());
        verify(repository).save(workload);
    }

    @Test
    void processDeleteKeepsMonthWhenHoursRemain() {
        TrainerWorkload workload = workloadWithMonth(2025, Month.JANUARY, 90);
        when(repository.findByTrainerUsername("trainer")).thenReturn(workload);

        service.process(request(LocalDate.of(2025, 1, 20), 30, ActionType.DELETE));

        assertEquals(60, workload.getYears().get(0).getMonths().get(0).getTrainingSummaryDuration());
    }

    @Test
    void processDeleteDoesNotCreateOrSaveWorkloadWhenTrainerIsMissing() {
        when(repository.findByTrainerUsername("trainer")).thenReturn(null);

        service.process(request(LocalDate.of(2025, 1, 20), 30, ActionType.DELETE));

        verify(repository, never()).save(any(TrainerWorkload.class));
    }

    @Test
    void getMonthlyHoursReturnsOnlyTheRequestedMonthAndYear() {
        TrainerWorkload workload = workloadWithMonth(2025, Month.JANUARY, 60);
        workload.getYears().get(0).getMonths().add(new MonthSummary(Month.FEBRUARY, 40));
        YearSummary nextYear = new YearSummary(2026);
        nextYear.getMonths().add(new MonthSummary(Month.JANUARY, 100));
        workload.getYears().add(nextYear);
        when(repository.findByTrainerUsername("trainer")).thenReturn(workload);

        MonthlyHoursResponse response = service.getMonthlyHours("trainer", 2025, 1);

        assertEquals(new MonthlyHoursResponse("trainer", 2025, 1, 60), response);
    }

    @Test
    void getMonthlyHoursReturnsZeroWhenRequestedMonthHasNoEntries() {
        when(repository.findByTrainerUsername("trainer")).thenReturn(workloadWithMonth(2025, Month.JANUARY, 60));

        MonthlyHoursResponse response = service.getMonthlyHours("trainer", 2025, 3);

        assertEquals(new MonthlyHoursResponse("trainer", 2025, 3, 0), response);
    }

    @Test
    void getWorkloadThrowsNotFoundWhenTrainerDoesNotExist() {
        when(repository.findByTrainerUsername("trainer")).thenReturn(null);

        NotFoundException exception = assertThrows(NotFoundException.class, () -> service.getWorkload("trainer"));

        assertEquals("No workload found for trainer trainer", exception.getMessage());
    }

    @Test
    void getWorkloadReturnsRepositoryEntity() {
        TrainerWorkload workload = workloadWithMonth(2025, Month.JANUARY, 60);
        when(repository.findByTrainerUsername("trainer")).thenReturn(workload);

        assertSame(workload, service.getWorkload("trainer"));
    }

    private static WorkloadRequest request(LocalDate date, int duration, ActionType action) {
        return new WorkloadRequest("trainer", "Taylor", "Morgan", true, date, duration, action);
    }

    private static TrainerWorkload workloadWithMonth(int year, Month month, long duration) {
        TrainerWorkload workload = new TrainerWorkload("trainer");
        YearSummary yearSummary = new YearSummary(year);
        yearSummary.getMonths().add(new MonthSummary(month, duration));
        workload.getYears().add(yearSummary);
        return workload;
    }
}
