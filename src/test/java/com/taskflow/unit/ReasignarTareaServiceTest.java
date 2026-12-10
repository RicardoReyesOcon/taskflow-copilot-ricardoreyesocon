package com.taskflow.unit;

import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import com.taskflow.service.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit de TaskService.reasignar: comprueba la mutación persistida y el rechazo de tareas terminadas. */
@ExtendWith(MockitoExtension.class)
class ReasignarTareaServiceTest {

    @Mock
    private TaskRepository repository;

    @InjectMocks
    private TaskService service;

    @Test
    void reasignar_tareaTODO_guardaConElResponsablePedido() throws TaskValidationException {
        Task tarea = new Task(1L, "Revisar el informe", "desc", TaskStatus.TODO,
                Priority.MED, 1L, 2L, null);
        when(repository.actualizarAssigneeSiNoTerminada(1L, 2L, TaskStatus.DONE)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(tarea));

        Task actualizada = service.reasignar(1L, 2L);

        assertEquals(2L, actualizada.getAssigneeId());
        verify(repository).actualizarAssigneeSiNoTerminada(1L, 2L, TaskStatus.DONE);
    }

    @Test
    void reasignar_tareaDONE_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
        Task tarea = new Task(1L, "Revisar el informe", "desc", TaskStatus.DONE,
                Priority.MED, 1L, 1L, null);
        when(repository.actualizarAssigneeSiNoTerminada(1L, 2L, TaskStatus.DONE)).thenReturn(0);
        when(repository.findById(1L)).thenReturn(Optional.of(tarea));

        TaskStateException exception = assertThrows(TaskStateException.class,
                () -> service.reasignar(1L, 2L));

        assertEquals("No se puede reasignar una tarea terminada.", exception.getMessage());
    }

    @Test
    void reasignar_idInexistente_lanzaTaskNotFoundException() {
        when(repository.actualizarAssigneeSiNoTerminada(99L, 2L, TaskStatus.DONE)).thenReturn(0);
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(TaskNotFoundException.class, () -> service.reasignar(99L, 2L));
    }
}
