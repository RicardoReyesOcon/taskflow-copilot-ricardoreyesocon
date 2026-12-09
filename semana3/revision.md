# Copilot CLI Session

> [!NOTE]
> - **Session ID:** `cba5cc9d-04bc-41a5-a3b9-90126ae58d45`  
> - **Started:** 9/12/2026, 4:40:50 p.m.  
> - **Duration:** 1m 25s  
> - **Exported:** 9/12/2026, 4:42:15 p.m.  

---

<sub>9s</sub>

### Warning

MCP servers: 2 still pending (playwright, taskflow). Open /mcp for details.

---

<sub>11s</sub>

### User

Revisa semana3/proyecto-final.diff contra la especificación specs/assignee.md.

---

<sub>15s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\semana3\\proyecto-final.diff.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\semana3\proyecto-final.diff`

<details>
<summary>249 lines</summary>

```diff
diff --git a/src/main/java/com/taskflow/controller/TaskController.java b/src/main/java/com/taskflow/controller/TaskController.java
index 6ae72d7..63157d7 100644
--- a/src/main/java/com/taskflow/controller/TaskController.java
+++ b/src/main/java/com/taskflow/controller/TaskController.java
@@ -1,5 +1,6 @@
 package com.taskflow.controller;
 
+import com.taskflow.dto.TaskAssigneeUpdateRequest;
 import com.taskflow.dto.TaskRequest;
 import com.taskflow.dto.TaskResponse;
 import com.taskflow.dto.TaskStatusUpdateRequest;
@@ -151,4 +152,16 @@ public class TaskController {
         Task actualizada = taskService.cambiarStatus(id, request.status());
         return TaskMapper.aResponse(actualizada);
     }
+
+    /** PATCH /tasks/{id}/assignee — cambia solo el responsable; 404 si la tarea no existe. */
+    @Operation(summary = "Cambia el responsable de una tarea",
+            description = "Actualiza solo el responsable. Una tarea terminada no se puede reasignar.")
+    @PatchMapping("/tasks/{id}/assignee")
+    public TaskResponse patchAssignee(@PathVariable("id") Long id,
+                                      @Valid @RequestBody TaskAssigneeUpdateRequest request) {
+        Task tarea = taskService.buscarPorId(id)
+                .orElseThrow(() -> new TaskNotFoundException(id));
+        Task actualizada = taskService.reasignar(tarea, request.assigneeId());
+        return TaskMapper.aResponse(actualizada);
+    }
 }
diff --git a/src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java b/src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java
new file mode 100644
index 0000000..df35eae
--- /dev/null
+++ b/src/main/java/com/taskflow/dto/TaskAssigneeUpdateRequest.java
@@ -0,0 +1,16 @@
+package com.taskflow.dto;
+
+import jakarta.validation.constraints.NotNull;
+import jakarta.validation.constraints.Positive;
+
+/**
+ * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.
+ * El responsable es obligatorio y debe ser un identificador positivo.
+ */
+public record TaskAssigneeUpdateRequest(
+
+        @NotNull(message = "El responsable es obligatorio.")
+        @Positive(message = "El responsable debe ser mayor que cero.")
+        Long assigneeId
+) {
+}
diff --git a/src/main/java/com/taskflow/service/TaskService.java b/src/main/java/com/taskflow/service/TaskService.java
index 771d8ce..ae361c0 100644
--- a/src/main/java/com/taskflow/service/TaskService.java
+++ b/src/main/java/com/taskflow/service/TaskService.java
@@ -86,6 +86,18 @@ public class TaskService {
         return repository.save(task);
     }
 
+    /**
+     * Cambia el responsable (PATCH): las tareas terminadas conservan a quien las terminó.
+     * La tarea ya fue encontrada por el controller; si está DONE, la operación no se guarda.
+     */
+    public Task reasignar(Task tarea, Long assigneeId) {
+        if (tarea.getStatus() == TaskStatus.DONE) {
+            throw new TaskStateException("No se puede reasignar una tarea terminada.");
+        }
+        tarea.setAssigneeId(assigneeId);
+        return repository.save(tarea);
+    }
+
     /**
      * Completa una tarea (la pasa a DONE). DELEGA en cambiarStatus(id, DONE): un
      * solo camino para "cambiar de estado", que además hereda la traducción a 422.
diff --git a/src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java b/src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java
new file mode 100644
index 0000000..8bdef12
--- /dev/null
+++ b/src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java
@@ -0,0 +1,109 @@
+package com.taskflow.slice;
+
+import com.taskflow.controller.TaskController;
+import com.taskflow.exception.TaskStateException;
+import com.taskflow.exception.TaskValidationException;
+import com.taskflow.model.Priority;
+import com.taskflow.model.Task;
+import com.taskflow.model.TaskStatus;
+import com.taskflow.security.JwtAuthenticationFilter;
+import com.taskflow.service.ProjectService;
+import com.taskflow.service.TaskService;
+import org.junit.jupiter.api.Test;
+import org.springframework.beans.factory.annotation.Autowired;
+import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
+import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
+import org.springframework.http.MediaType;
+import org.springframework.test.context.bean.override.mockito.MockitoBean;
+import org.springframework.test.web.servlet.MockMvc;
+
+import java.util.Optional;
+
+import static org.mockito.ArgumentMatchers.any;
+import static org.mockito.ArgumentMatchers.eq;
+import static org.mockito.Mockito.never;
+import static org.mockito.Mockito.verify;
+import static org.mockito.Mockito.when;
+import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
+
+/** Slice web de PATCH /tasks/{id}/assignee: contrato HTTP de la reasignación. */
+@WebMvcTest(TaskController.class)
+@AutoConfigureMockMvc(addFilters = false)
+class ReasignarTareaControllerTest {
+
+    @Autowired
+    private MockMvc mockMvc;
+
+    @MockitoBean
+    private TaskService taskService;
+
+    @MockitoBean
+    private ProjectService projectService;
+
+    @MockitoBean
+    private JwtAuthenticationFilter jwtAuthenticationFilter;
+
+    @Test
+    void patchAssignee_valido_devuelve200ConResponsable() throws Exception {
+        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L)));
+        when(taskService.reasignar(any(Task.class), eq(2L)))
+                .thenAnswer(invocation -> {
+                    Task tarea = invocation.getArgument(0);
+                    tarea.setAssigneeId(2L);
+                    return tarea;
+                });
+
+        mockMvc.perform(patch("/tasks/4/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{\"assigneeId\":2}"))
+                .andExpect(status().isOk())
+                .andExpect(jsonPath("$.assigneeId").value(2));
+    }
+
+    @Test
+    void patchAssignee_tareaTerminada_devuelve422() throws Exception {
+        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L)));
+        when(taskService.reasignar(any(Task.class), eq(2L)))
+                .thenThrow(new TaskStateException("No se puede reasignar una tarea terminada."));
+
+        mockMvc.perform(patch("/tasks/4/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{\"assigneeId\":2}"))
+                .andExpect(status().isUnprocessableEntity())
+                .andExpect(jsonPath("$.status").value(422))
+                .andExpect(jsonPath("$.message").value("No se puede reasignar una tarea terminada."));
+    }
+
+    @Test
+    void patchAssignee_tareaInexistente_devuelve404() throws Exception {
+        when(taskService.buscarPorId(99L)).thenReturn(Optional.empty());
+
+        mockMvc.perform(patch("/tasks/99/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{\"assigneeId\":2}"))
+                .andExpect(status().isNotFound())
+                .andExpect(jsonPath("$.status").value(404));
+    }
+
+    @Test
+    void patchAssignee_sinAssignee_devuelve400YNoReasigna() throws Exception {
+        mockMvc.perform(patch("/tasks/6/assignee")
+                        .contentType(MediaType.APPLICATION_JSON)
+                        .content("{}"))
+                .andExpect(status().isBadRequest())
+                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("assigneeId")));
+
+        verify(taskService, never()).reasignar(any(Task.class), any());
+    }
+
+    private Task tarea(Long id) {
+        try {
+            return new Task(id, "Revisar el informe", "desc", TaskStatus.TODO,
+                    Priority.MED, 1L, null, null);
+        } catch (TaskValidationException e) {
+            throw new IllegalStateException("dato de prueba inválido", e);
+        }
+    }
+}
diff --git a/src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java b/src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java
new file mode 100644
index 0000000..76305cd
--- /dev/null
+++ b/src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java
@@ -0,0 +1,56 @@
+package com.taskflow.unit;
+
+import com.taskflow.exception.TaskStateException;
+import com.taskflow.exception.TaskValidationException;
+import com.taskflow.model.Priority;
+import com.taskflow.model.Task;
+import com.taskflow.model.TaskStatus;
+import com.taskflow.repository.TaskRepository;
+import com.taskflow.service.TaskService;
+import org.junit.jupiter.api.Test;
+import org.junit.jupiter.api.extension.ExtendWith;
+import org.mockito.ArgumentCaptor;
+import org.mockito.InjectMocks;
+import org.mockito.Mock;
+import org.mockito.junit.jupiter.MockitoExtension;
+
+import static org.junit.jupiter.api.Assertions.assertEquals;
+import static org.junit.jupiter.api.Assertions.assertThrows;
+import static org.mockito.ArgumentMatchers.any;
+import static org.mockito.Mockito.never;
+import static org.mockito.Mockito.verify;
+
+/** Unit de TaskService.reasignar: comprueba la mutación persistida y el rechazo de tareas terminadas. */
+@ExtendWith(MockitoExtension.class)
+class ReasignarTareaServiceTest {
+
+    @Mock
+    private TaskRepository repository;
+
+    @InjectMocks
+    private TaskService service;
+
+    @Test
+    void reasignar_tareaTODO_guardaConElResponsablePedido() throws TaskValidationException {
+        Task tarea = new Task(1L, "Revisar el informe", "desc", TaskStatus.TODO,
+                Priority.MED, 1L, null, null);
+
+        service.reasignar(tarea, 2L);
+
+        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
+        verify(repository).save(captor.capture());
+        assertEquals(2L, captor.getValue().getAssigneeId());
+    }
+
+    @Test
+    void reasignar_tareaDONE_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
+        Task tarea = new Task(1L, "Revisar el informe", "desc", TaskStatus.DONE,
+                Priority.MED, 1L, 1L, null);
+
+        TaskStateException exception = assertThrows(TaskStateException.class,
+                () -> service.reasignar(tarea, 2L));
+
+        assertEquals("No se puede reasignar una tarea terminada.", exception.getMessage());
+        verify(repository, never()).save(any(Task.class));
+    }
+}


[cost: 0% used · $0.30 left]
```

</details>


---

<sub>15s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\specs\\assignee.md.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\specs\assignee.md`

<details>
<summary>74 lines</summary>

````
# Especificación — `PATCH /tasks/{id}/assignee`

## Qué

Un endpoint que cambia **solo** el responsable de una tarea. Hoy la única forma es `PUT /tasks/{id}`,
que obliga a mandar la tarea completa (título, prioridad, fecha…) para tocar un campo. Es el mismo
razonamiento de `PATCH /tasks/{id}/status`: un DTO chico por operación.

```
PATCH /tasks/4/assignee
Authorization: Bearer <token>
Content-Type: application/json

{ "assigneeId": 2 }
```

## Reglas

1. La tarea no existe → **`404`** con el `ErrorResponse` uniforme (`TaskNotFoundException`), resuelto
   **como en la ruta vecina** `GET /tasks/{id}`:
   `taskService.buscarPorId(id).orElseThrow(() -> new TaskNotFoundException(id))`.
2. La tarea está `DONE` → **`422`** con el `ErrorResponse` uniforme y el mensaje
   `No se puede reasignar una tarea terminada.`. Se lanza `TaskStateException`, la misma que usa
   `cambiarStatus` para su 422. Una tarea terminada conserva a quien la terminó.
3. El cuerpo no trae `assigneeId`, lo trae en `null` o trae un número menor que 1 → **`400`** por
   Bean Validation (`@NotNull` y `@Positive` en el DTO, `@Valid` en el controller). El
   `GlobalExceptionHandler` ya responde ese 400 con el detalle por campo en `errors`.
4. En cualquier otro caso: se asigna el responsable con `Task.setAssigneeId`, se guarda con el
   repositorio y responde **`200`** con el `TaskResponse` actualizado (vía `TaskMapper.aResponse`).
5. Seguridad: igual que el resto de `/tasks` (sin token → `401`). No cambies `SecurityConfig`.

**Fuera de alcance** (no lo implementes aunque parezca buena idea):

- Comprobar que el usuario `assigneeId` existe. Exigiría inyectar `UserRepository` en `TaskService`,
  y los tests existentes de `TaskService` no lo conocen.
- Quitar el responsable (`assigneeId: null`). Hoy es un 400 a propósito.

## Dónde

- DTO de entrada nuevo en `com.taskflow.dto`:
  `public record TaskAssigneeUpdateRequest(@NotNull @Positive Long assigneeId)`, con su Javadoc, en la
  misma forma que `TaskStatusUpdateRequest`.
- **Sin mapper nuevo**: la respuesta es el `TaskResponse` de siempre.
- Método nuevo en `TaskService`: `public Task reasignar(Task tarea, Long assigneeId)`. Recibe la
  tarea **ya encontrada** (el 404 lo resuelve el controller) y lanza `TaskStateException` si está
  `DONE`.
- Endpoint nuevo en `TaskController`: `@PatchMapping("/tasks/{id}/assignee")`, con
  `@PathVariable("id") Long id` y `@Valid @RequestBody TaskAssigneeUpdateRequest request`.

## Tests que deben existir al terminar

Los dos en **clases nuevas** (las que ya existen no se tocan):

- **Unit** `src/test/java/com/taskflow/unit/ReasignarTareaServiceTest.java`, con
  `@Mock TaskRepository` e `@InjectMocks TaskService`:
  - tarea `TODO` sin responsable → se llama a `save` con la tarea ya con el `assigneeId` pedido
    (compruébalo con `ArgumentCaptor`, no con lo que devuelve el mock de `save`);
  - tarea `DONE` → `TaskStateException` y `save` **nunca** se llama.
- **Slice** `src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java`, con
  `@WebMvcTest(TaskController.class)`, `@AutoConfigureMockMvc(addFilters = false)` y `@MockitoBean`
  de `TaskService`, `ProjectService` y `JwtAuthenticationFilter`:
  - `200` y `$.assigneeId` = el pedido;
  - `422` cuando `reasignar` lanza `TaskStateException`;
  - `404` cuando `buscarPorId` devuelve `Optional.empty()`;
  - `400` con el cuerpo `{}`, y `reasignar` **nunca** se llama (`verify(taskService, never())`).

## Resultado esperado con la semilla

Con la app recién arrancada con el perfil `h2` y el token de `ana`, **en este orden** (el paso 3
depende del 1):

| # | Petición | Resultado |
|---|---|---|
| 1 | `PATCH /tasks/4/assignee` con `{"assigneeId": 2}` | `200`, `assigneeId` = 2 (la tarea 4 no tenía responsable) |
| 2 | `GET /tasks/4` | `assigneeId` = 2: se guardó, no solo se respondió |
| 3 | `PATCH /tasks/4/status` con `{"status": "DONE"}` | `200`. Antes del paso 1 respondía `422` («sin responsable»): la regla de `Task.setStatus` ahora deja pasar |
| 4 | `PATCH /tasks/2/assignee` con `{"assigneeId": 3}` | `422` con `message` = `No se puede reasignar una tarea terminada.` (la 2 es `DONE`) |
| 5 | `PATCH /tasks/99/assignee` con `{"assigneeId": 2}` | `404` |
| 6 | `PATCH /tasks/6/assignee` con `{}` | `400`, y en `errors` aparece `assigneeId` |
| 7 | `PATCH /tasks/6/assignee` con `{"assigneeId": 0}` | `400` |
| 8 | el paso 1 sin token | `401` |

## Restricciones para el agente

- No modifiques, borres ni desactives ningún test existente.
- No toques archivos fuera de `TaskAssigneeUpdateRequest.java` (nuevo), `TaskService.java`,
  `TaskController.java` y las dos clases de test nuevas.
- Al terminar, `mvn -q test` tiene que pasar completo.

El pull request del proyecto final lleva además `semana3/`, `.github/skills/verificar-taskflow/casos-assignee.ps1`
y una línea nueva en `verificar.ps1`. Esos archivos los agregas tú en el proceso (PF-2 a PF-7 de la guía),
no el agente: no cuentan contra esta restricción.


[cost: 0% used · $0.30 left]
````

</details>


---

<sub>18s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\controller\\TaskController.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java`

<details>
<summary>154 lines</summary>

```
package com.taskflow.controller;

import com.taskflow.dto.TaskAssigneeUpdateRequest;
import com.taskflow.dto.TaskRequest;
import com.taskflow.dto.TaskResponse;
import com.taskflow.dto.TaskStatusUpdateRequest;
import com.taskflow.exception.ProjectNotFoundException;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.service.ProjectService;
import com.taskflow.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * TaskController — la PUERTA HTTP de las tareas: CRUD completo, y la entidad Task NO sale por la
 * puerta: toda firma habla en DTOs (TaskRequest / TaskResponse).
 *
 * Contrato de responsabilidades: el controller traduce HTTP <-> dominio y delega. Además de
 * TaskService, inyecta ProjectService para el cableo Task↔Project (validar que el
 * proyecto exista al crear una tarea bajo su path).
 *
 * La checked TaskValidationException se declara con throws y SUBE al GlobalExceptionHandler (que la
 * mapea a 400). No se atrapa aquí porque tiene un handler global esperándola: una excepción se
 * maneja en la capa que PUEDE hacer algo con ella, y ésa es el advice.
 */
@RestController
@Tag(name = "Tasks", description = "CRUD de tareas: crear bajo un proyecto, leer, reemplazar, cambiar estado y borrar.")
public class TaskController {

    private final TaskService taskService;
    private final ProjectService projectService;

    public TaskController(TaskService taskService, ProjectService projectService) {
        this.taskService = taskService;
        this.projectService = projectService;
    }

    /** GET /tasks — todas o filtradas por ?status= / ?priority=. Devuelve TaskResponse. */
    @Operation(summary = "Lista tareas",
            description = "Todas las tareas, o filtradas por ?status= / ?priority=. Devuelve TaskResponse.")
    @GetMapping("/tasks")
    public List<TaskResponse> getTasks(
            @RequestParam(name = "status", required = false) TaskStatus status,
            @RequestParam(name = "priority", required = false) Priority priority) {
        List<Task> tareas;
        if (status != null) {
            tareas = taskService.porEstado(status);
        } else if (priority != null) {                 // mismo patrón que ?status=
            tareas = taskService.porPrioridad(priority);
        } else {
            tareas = taskService.listar();
        }
        return tareas.stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /tasks/overdue — tareas vencidas de todos los proyectos, ordenadas por fecha. */
    @Operation(summary = "Lista las tareas vencidas",
            description = "Devuelve las tareas vencidas de todos los proyectos, ordenadas por fecha límite.")
    @GetMapping("/tasks/overdue")
    public List<TaskResponse> getOverdueTasks() {
        return taskService.vencidas().stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /tasks/unassigned — tareas sin responsable de todos los proyectos, ordenadas por fecha. */
    @Operation(summary = "Lista las tareas sin responsable",
            description = "Devuelve las tareas sin responsable de todos los proyectos, ordenadas por fecha límite.")
    @GetMapping("/tasks/unassigned")
    public List<TaskResponse> getUnassignedTasks() {
        return taskService.sinResponsable().stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /tasks/{id} — 200 con TaskResponse, o 404 uniforme (orElseThrow -> advice). */
    @Operation(summary = "Obtiene una tarea por id",
            description = "200 con el TaskResponse; 404 uniforme si el id no existe.")
    @GetMapping("/tasks/{id}")
    public TaskResponse getTaskPorId(@PathVariable("id") Long id) {
        Task task = taskService.buscarPorId(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        return TaskMapper.aResponse(task);
    }

    /**
     * POST /projects/{projectId}/tasks — crea una tarea bajo un proyecto. 201 + header Location
     * apuntando a donde el recurso SE LEE (/tasks/{id}), no a la URL de creación. @Valid dispara Bean
     * Validation (400 si falla). Cableo: si el proyecto no existe -> 404 (ProjectNotFoundException).
     */
    @Operation(summary = "Crea una tarea dentro de un proyecto",
            description = "El proyecto debe existir (404 si no). La tarea nace en estado TODO.")
    @PostMapping("/projects/{projectId}/tasks")
    public ResponseEntity<TaskResponse> createTask(@PathVariable("projectId") Long projectId,
                                                   @Valid @RequestBody TaskRequest request)
            throws TaskValidationException {
        projectService.buscarPorId(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        Task creada = taskService.crear(request, projectId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/tasks/{id}")
                .buildAndExpand(creada.getId())
                .toUri();
        return ResponseEntity.created(location).body(TaskMapper.aResponse(creada));
    }

    /** PUT /tasks/{id} — reemplazo COMPLETO. 200 con TaskResponse; 404 si no existe. */
    @Operation(summary = "Reemplaza una tarea por completo",
            description = "Semántica PUT: conserva id, status y projectId; el resto viene del cuerpo.")
    @PutMapping("/tasks/{id}")
    public TaskResponse updateTask(@PathVariable("id") Long id,
                                   @Valid @RequestBody TaskRequest request)
            throws TaskValidationException {
        Task actualizada = taskService.reemplazar(id, request);
        return TaskMapper.aResponse(actualizada);
    }

    /** DELETE /tasks/{id} — 204 No Content; 404 uniforme si no existe (advice). */
    @Operation(summary = "Borra una tarea",
            description = "204 No Content; 404 uniforme si la tarea no existe.")
    @DeleteMapping("/tasks/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable("id") Long id) {
        taskService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * PATCH /tasks/{id}/status — cambia SOLO el estado. 200 con TaskResponse; 404 si no existe; y
     * 422 si la regla de estado lo prohíbe (DONE sin assignee), vía TaskStateException.
     */
    @Operation(summary = "Cambia el estado de una tarea",
            description = "TODO/IN_PROGRESS/DONE. Pasar a DONE sin responsable responde 422.")
    @PatchMapping("/tasks/{id}/status")
    public TaskResponse patchStatus(@PathVariable("id") Long id,
                                    @Valid @RequestBody TaskStatusUpdateRequest request) {
        Task actualizada = taskService.cambiarStatus(id, request.status());
        return TaskMapper.aResponse(actualizada);
    }

    /** PATCH /tasks/{id}/assignee — cambia solo el responsable; 404 si la tarea no existe. */
    @Operation(summary = "Cambia el responsable de una tarea",
            description = "Actualiza solo el responsable. Una tarea terminada no se puede reasignar.")
    @PatchMapping("/tasks/{id}/assignee")
    public TaskResponse patchAssignee(@PathVariable("id") Long id,
                                      @Valid @RequestBody TaskAssigneeUpdateRequest request) {
        Task tarea = taskService.buscarPorId(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        Task actualizada = taskService.reasignar(tarea, request.assigneeId());
        return TaskMapper.aResponse(actualizada);
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>18s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\dto\\TaskAssigneeUpdateRequest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java`

<details>
<summary>14 lines</summary>

```
package com.taskflow.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * TaskAssigneeUpdateRequest — el cuerpo del PATCH /tasks/{id}/assignee.
 * El responsable es obligatorio y debe ser un identificador positivo.
 */
public record TaskAssigneeUpdateRequest(

        @NotNull(message = "El responsable es obligatorio.")
        @Positive(message = "El responsable debe ser mayor que cero.")
        Long assigneeId
) {
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>18s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\service\\TaskService.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\TaskService.java`

<details>
<summary>137 lines</summary>

```
package com.taskflow.service;

import com.taskflow.dto.TaskRequest;
import com.taskflow.exception.TaskNotFoundException;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * TaskService — la capa de negocio de las tareas. Orquesta; las reglas viven en Task (título 3-120,
 * projectId obligatorio, dueDate no en el pasado al crear, no DONE sin assignee).
 *
 * Piezas clave:
 *   - crear(...) recibe el projectId del PATH (no un id fijo) y arma la entidad con el TaskMapper
 *     (que pasa por la factory Task.crear).
 *   - reemplazar (PUT), eliminar (DELETE) y cambiarStatus (PATCH); completar(...) DELEGA en
 *     cambiarStatus.
 *   - cambiarStatus TRADUCE la checked TaskValidationException que lanza setStatus a la unchecked
 *     TaskStateException -> el advice la mapea a 422. Sin tocar el dominio.
 *
 * La existencia del proyecto al crear (404) se valida en el controller (contra ProjectService): este
 * service no depende del repositorio de proyectos, y así el filtrado por proyecto vive solo en
 * ProjectService.tareasDe.
 */
@Service
public class TaskService {

    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
    }

    /**
     * Crea una tarea a partir del DTO de entrada y el projectId del PATH. El TaskMapper pasa por la
     * factory Task.crear (status=TODO, id=null, regla "dueDate no en el pasado"); el repositorio le
     * asigna el id en save. La checked sube al advice si el título o la fecha no cumplen (-> 400).
     */
    public Task crear(TaskRequest request, Long projectId) throws TaskValidationException {
        Task nueva = TaskMapper.aEntidadNueva(request, projectId);
        return repository.save(nueva);
    }

    /**
     * Reemplazo COMPLETO (PUT): busca la tarea (404 si no existe), y arma una tarea rehidratada con el
     * MISMO id, conservando status y projectId actuales; el resto viene del request. save hace upsert.
     */
    public Task reemplazar(Long id, TaskRequest request) throws TaskValidationException {
        Task actual = repository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        Task reemplazo = TaskMapper.aReemplazo(id, actual.getStatus(), actual.getProjectId(), request);
        return repository.save(reemplazo);
    }

    /**
     * Elimina una tarea (DELETE): existe -> borra (204 en el controller); no existe -> TaskNotFound
     * -> el advice responde 404. El findById previo hace explícito el "no existe" (vía Optional).
     */
    public void eliminar(Long id) {
        repository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        repository.deleteById(id);
    }

    /**
     * Cambia el estado (PATCH): busca la tarea (404 si no existe) y aplica setStatus, que puede lanzar
     * la CHECKED TaskValidationException por la regla "no DONE sin assignee". La CAPTURA y la TRADUCE
     * a la unchecked TaskStateException -> el advice la mapea a 422. El dominio (setStatus) no se toca.
     */
    public Task cambiarStatus(Long id, TaskStatus nuevoStatus) {
        Task task = repository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
        try {
            task.setStatus(nuevoStatus);
        } catch (TaskValidationException e) {
            throw new TaskStateException(e.getMessage());
        }
        return repository.save(task);
    }

    /**
     * Cambia el responsable (PATCH): las tareas terminadas conservan a quien las terminó.
     * La tarea ya fue encontrada por el controller; si está DONE, la operación no se guarda.
     */
    public Task reasignar(Task tarea, Long assigneeId) {
        if (tarea.getStatus() == TaskStatus.DONE) {
            throw new TaskStateException("No se puede reasignar una tarea terminada.");
        }
        tarea.setAssigneeId(assigneeId);
        return repository.save(tarea);
    }

    /**
     * Completa una tarea (la pasa a DONE). DELEGA en cambiarStatus(id, DONE): un
     * solo camino para "cambiar de estado", que además hereda la traducción a 422.
     */
    public Task completar(Long id) {
        return cambiarStatus(id, TaskStatus.DONE);
    }

    /**
     * Lista todas las tareas ordenadas con la estrategia POR_URGENCIA (reuso LITERAL de la Strategy de
     * TaskOrders): vencidas primero, luego prioridad HIGH->LOW, luego fecha ascendente (nulls al final).
     */
    public List<Task> listar() {
        return repository.findAll().stream()
                .sorted(TaskOrders.POR_URGENCIA)
                .toList();
    }

    /** Lista solo las tareas vencidas, ordenadas por fecha límite ascendente. */
    public List<Task> vencidas() {
        return repository.findAll().stream()
                .filter(Task::estaVencida)
                .sorted(TaskOrders.POR_FECHA)
                .toList();
    }

    /** Lista las tareas sin responsable, ordenadas por fecha límite ascendente. */
    public List<Task> sinResponsable() {
        return repository.findAll().stream()
                .filter(ReportService.SIN_ASIGNAR)
                .sorted(TaskOrders.POR_FECHA)
                .toList();
    }

    /** Filtra las tareas por estado (?status=). '==' entre enums es seguro. */
    public List<Task> porEstado(TaskStatus status) {
        return repository.findAll().stream()
                .filter(t -> t.getStatus() == status)
                .toList();
    }

    /** Busca una tarea por id: delega en el repositorio y deja subir el Optional TAL CUAL. */
    public Optional<Task> buscarPorId(Long id) {
        return repository.findById(id);
    }

    /** Filtro por prioridad (?priority=): MISMO patrón que porEstado. */
    public List<Task> porPrioridad(Priority priority) {
        return repository.findAll().stream()
                .filter(t -> t.getPriority() == priority)
                .toList();
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>18s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\test\\java\\com\\taskflow\\slice\\ReasignarTareaControllerTest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java`

<details>
<summary>93 lines</summary>

```
package com.taskflow.slice;

import com.taskflow.controller.TaskController;
import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.security.JwtAuthenticationFilter;
import com.taskflow.service.ProjectService;
import com.taskflow.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Slice web de PATCH /tasks/{id}/assignee: contrato HTTP de la reasignación. */
@WebMvcTest(TaskController.class)
@AutoConfigureMockMvc(addFilters = false)
class ReasignarTareaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService taskService;

    @MockitoBean
    private ProjectService projectService;

    @MockitoBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Test
    void patchAssignee_valido_devuelve200ConResponsable() throws Exception {
        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L)));
        when(taskService.reasignar(any(Task.class), eq(2L)))
                .thenAnswer(invocation -> {
                    Task tarea = invocation.getArgument(0);
                    tarea.setAssigneeId(2L);
                    return tarea;
                });

        mockMvc.perform(patch("/tasks/4/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").value(2));
    }

    @Test
    void patchAssignee_tareaTerminada_devuelve422() throws Exception {
        when(taskService.buscarPorId(4L)).thenReturn(Optional.of(tarea(4L)));
        when(taskService.reasignar(any(Task.class), eq(2L)))
                .thenThrow(new TaskStateException("No se puede reasignar una tarea terminada."));

        mockMvc.perform(patch("/tasks/4/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":2}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message").value("No se puede reasignar una tarea terminada."));
    }

    @Test
    void patchAssignee_tareaInexistente_devuelve404() throws Exception {
        when(taskService.buscarPorId(99L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/tasks/99/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assigneeId\":2}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void patchAssignee_sinAssignee_devuelve400YNoReasigna() throws Exception {
        mockMvc.perform(patch("/tasks/6/assignee")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("assigneeId")));

        verify(taskService, never()).reasignar(any(Task.class), any());
    }

    private Task tarea(Long id) {
        try {
            return new Task(id, "Revisar el informe", "desc", TaskStatus.TODO,
                    Priority.MED, 1L, null, null);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>18s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\test\\java\\com\\taskflow\\unit\\ReasignarTareaServiceTest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java`

<details>
<summary>46 lines</summary>

```
package com.taskflow.unit;

import com.taskflow.exception.TaskStateException;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.repository.TaskRepository;
import com.taskflow.service.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
                Priority.MED, 1L, null, null);

        service.reasignar(tarea, 2L);

        ArgumentCaptor<Task> captor = ArgumentCaptor.forClass(Task.class);
        verify(repository).save(captor.capture());
        assertEquals(2L, captor.getValue().getAssigneeId());
    }

    @Test
    void reasignar_tareaDONE_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
        Task tarea = new Task(1L, "Revisar el informe", "desc", TaskStatus.DONE,
                Priority.MED, 1L, 1L, null);

        TaskStateException exception = assertThrows(TaskStateException.class,
                () -> service.reasignar(tarea, 2L));

        assertEquals("No se puede reasignar una tarea terminada.", exception.getMessage());
        verify(repository, never()).save(any(Task.class));
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>58s</sub>

### `rg`

**patchAssignee|@PatchMapping\\("/tasks/\\{id\\}/assignee"\\)|TaskAssigneeUpdateRequest|buscarPorId\\(id\\)**

`"patchAssignee|@PatchMapping\("/tasks/\{id\}/assignee"\)|TaskAssigneeUpdateRequest|buscarPorId\(id\)" (src\main\java\com\taskflow\controller\TaskController.java)`

<details>
<summary>7 matches</summary>

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java:3:import com.taskflow.dto.TaskAssigneeUpdateRequest;
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java:97:        Task task = taskService.buscarPorId(id)
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java:159:    @PatchMapping("/tasks/{id}/assignee")
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java:160:    public TaskResponse patchAssignee(@PathVariable("id") Long id,
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java:161:                                      @Valid @RequestBody TaskAssigneeUpdateRequest request) {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\TaskController.java:162:        Task tarea = taskService.buscarPorId(id)

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>58s</sub>

### `rg`

**public Task reasignar|TaskStatus\\.DONE|setAssigneeId|repository\\.save\\(tarea\\)**

`"public Task reasignar|TaskStatus\.DONE|setAssigneeId|repository\.save\(tarea\)" (src\main\java\com\taskflow\service\TaskService.java)`

<details>
<summary>6 matches</summary>

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\TaskService.java:93:    public Task reasignar(Task tarea, Long assigneeId) {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\TaskService.java:94:        if (tarea.getStatus() == TaskStatus.DONE) {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\TaskService.java:97:        tarea.setAssigneeId(assigneeId);
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\TaskService.java:98:        return repository.save(tarea);
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\TaskService.java:106:        return cambiarStatus(id, TaskStatus.DONE);

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>58s</sub>

### `rg`

**@NotNull|@Positive|assigneeId**

`"@NotNull|@Positive|assigneeId" (src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java)`

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java:12:        @NotNull(message = "El responsable es obligatorio.")
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java:13:        @Positive(message = "El responsable debe ser mayor que cero.")
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\dto\TaskAssigneeUpdateRequest.java:14:        Long assigneeId

[cost: 1% used · $0.30 left]
```


---

<sub>58s</sub>

### `rg`

**void patchAssignee|void reasignar|@WebMvcTest|@AutoConfigureMockMvc|@MockitoBean|@Test**

`"void patchAssignee|void reasignar|@WebMvcTest|@AutoConfigureMockMvc|@MockitoBean|@Test" (src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java, src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java)`

<details>
<summary>18 matches</summary>

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java:33:    @Test
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java:34:    void reasignar_tareaTODO_guardaConElResponsablePedido() throws TaskValidationException {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java:45:    @Test
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ReasignarTareaServiceTest.java:46:    void reasignar_tareaDONE_lanzaTaskStateExceptionYNoGuarda() throws TaskValidationException {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:32:@WebMvcTest(TaskController.class)
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:33:@AutoConfigureMockMvc(addFilters = false)
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:39:    @MockitoBean
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:42:    @MockitoBean
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:45:    @MockitoBean
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:48:    @Test
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:49:    void patchAssignee_valido_devuelve200ConResponsable() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:65:    @Test
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:66:    void patchAssignee_tareaTerminada_devuelve422() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:79:    @Test
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:80:    void patchAssignee_tareaInexistente_devuelve404() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:90:    @Test
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ReasignarTareaControllerTest.java:91:    void patchAssignee_sinAssignee_devuelve400YNoReasigna() throws Exception {

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>1m 4s</sub>

### Copilot

| # | Gravedad | Archivo:línea | Punto de la checklist | Qué pasa | Qué harías |
|---|---|---|---|---|---|
| 1 | Sugerencia | `src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java:91` | 7. Tests | Se prueba `{}` inválido, pero no `{"assigneeId":0}`, caso que la especificación también enumera. | Añadir un caso que espere 400 y verifique que `reasignar` no se invoca. |
| 2 | Sugerencia | `src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java:33` | 7. Tests | La especificación también espera 401 sin token, pero este slice desactiva los filtros y no cubre esa comprobación. | Verificar el caso en la prueba de seguridad o en el smoke test indicado. |

El alcance coincide con la especificación; no se modifican tests existentes. La ruta, validación, respuestas y reutilización del servicio cumplen el contrato revisado.

**Casos sin test:** `assigneeId: 0` → 400; petición sin token → 401.

Veredicto: CAMBIOS PEDIDOS

---

<sub>Generated by [GitHub Copilot CLI](https://github.com/features/copilot/cli)</sub>
