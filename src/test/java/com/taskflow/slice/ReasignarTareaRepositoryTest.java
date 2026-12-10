package com.taskflow.slice;

import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ReasignarTareaRepositoryTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private TaskRepository taskRepository;

    @Test
    void actualizarAssignee_soloActualizaTareaNoTerminada() throws TaskValidationException {
        Project proyecto = em.persistFlushFind(
                new Project(null, "Proyecto", "desc", 1L, LocalDate.now()));
        Task abierta = em.persistFlushFind(new Task(null, "Tarea abierta", "desc",
                TaskStatus.IN_PROGRESS, Priority.MED, proyecto.getId(), 1L, null));
        Task terminada = em.persistFlushFind(new Task(null, "Tarea terminada", "desc",
                TaskStatus.DONE, Priority.MED, proyecto.getId(), 1L, null));

        int filasAbiertas = taskRepository.actualizarAssigneeSiNoTerminada(
                abierta.getId(), 2L, TaskStatus.DONE);
        int filasTerminadas = taskRepository.actualizarAssigneeSiNoTerminada(
                terminada.getId(), 3L, TaskStatus.DONE);

        em.clear();

        Task releidaAbierta = taskRepository.findById(abierta.getId()).orElseThrow();
        Task releidaTerminada = taskRepository.findById(terminada.getId()).orElseThrow();
        assertThat(filasAbiertas).isEqualTo(1);
        assertThat(releidaAbierta.getAssigneeId()).isEqualTo(2L);
        assertThat(releidaAbierta.getStatus()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(filasTerminadas).isZero();
        assertThat(releidaTerminada.getAssigneeId()).isEqualTo(1L);
        assertThat(releidaTerminada.getStatus()).isEqualTo(TaskStatus.DONE);
    }
}
