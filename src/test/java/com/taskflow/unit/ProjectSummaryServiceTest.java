package com.taskflow.unit;

import com.taskflow.dto.ProjectSummaryResponse;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.ProjectRepository;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import com.taskflow.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectSummaryServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ProjectService service;

    private final Project proyecto = new Project(2L, "App Móvil", "d", 1L, null);

    @Test
    void resumen_cuentaEstadosYTareasVencidas() throws TaskValidationException {
        when(taskRepository.findByProjectId(2L)).thenReturn(List.of(
                tarea(1L, TaskStatus.TODO, LocalDate.now().minusDays(1)),
                tarea(2L, TaskStatus.IN_PROGRESS, null),
                tarea(3L, TaskStatus.DONE, LocalDate.now().minusDays(1)),
                tarea(4L, TaskStatus.TODO, null)));

        Map<TaskStatus, Long> porEstado = new EnumMap<>(TaskStatus.class);
        porEstado.put(TaskStatus.TODO, 2L);
        porEstado.put(TaskStatus.IN_PROGRESS, 1L);
        porEstado.put(TaskStatus.DONE, 1L);
        assertEquals(new ProjectSummaryResponse(2L, "App Móvil", 4, porEstado, 1),
                service.resumen(proyecto));
    }

    @Test
    void resumen_sinTareas_devuelveTodosLosEstadosEnCero() {
        when(taskRepository.findByProjectId(2L)).thenReturn(List.of());

        Map<TaskStatus, Long> porEstado = new EnumMap<>(TaskStatus.class);
        porEstado.put(TaskStatus.TODO, 0L);
        porEstado.put(TaskStatus.IN_PROGRESS, 0L);
        porEstado.put(TaskStatus.DONE, 0L);
        assertEquals(new ProjectSummaryResponse(2L, "App Móvil", 0, porEstado, 0),
                service.resumen(proyecto));
    }

    private Task tarea(Long id, TaskStatus estado, LocalDate fechaLimite)
            throws TaskValidationException {
        return new Task(id, "Tarea " + id, "d", estado, Priority.MED, 2L, 1L, fechaLimite);
    }
}
