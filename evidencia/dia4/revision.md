# Copilot CLI Session

> [!NOTE]
> - **Session ID:** `ef217143-f184-4268-b98c-a98d6b503999`  
> - **Started:** 9/12/2026, 11:36:30 a.m.  
> - **Duration:** 1m 7s  
> - **Exported:** 9/12/2026, 11:37:38 a.m.  

---

<sub>6s</sub>

### User

Revisa evidencia/dia4/summary.diff contra la especificación specs/summary.md.

---

<sub>8s</sub>

### `skill`

**verificar-taskflow**

<details>
<summary>Arguments</summary>

```json
{
  "skill": "verificar-taskflow"
}
```

</details>

```
Skill "verificar-taskflow" loaded successfully. Follow the instructions in the skill context.

[cost: 0% used · $0.30 left]
```


---

<sub>10s</sub>

### Copilot

Voy a contrastar el diff completo con la especificación y revisar el contexto actual de cada archivo modificado.

---

<sub>11s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\evidencia\\dia4\\summary.diff.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\evidencia\dia4\summary.diff`

<details>
<summary>268 lines</summary>

```diff
diff --git a/src/main/java/com/taskflow/controller/ProjectController.java b/src/main/java/com/taskflow/controller/ProjectController.java
index bef609e..771a036 100644
--- a/src/main/java/com/taskflow/controller/ProjectController.java
+++ b/src/main/java/com/taskflow/controller/ProjectController.java
@@ -2,6 +2,7 @@ package com.taskflow.controller;
 
 import com.taskflow.dto.ProjectRequest;
 import com.taskflow.dto.ProjectResponse;
+import com.taskflow.dto.ProjectSummaryResponse;
 import com.taskflow.dto.TaskResponse;
 import com.taskflow.exception.ProjectNotFoundException;
 import com.taskflow.mapper.ProjectMapper;
@@ -86,6 +87,16 @@ public class ProjectController {
         return tareas.stream().map(TaskMapper::aResponse).toList();
     }
 
+    /** GET /projects/{id}/summary — resumen de tareas; 404 uniforme si el proyecto no existe. */
+    @Operation(summary = "Obtiene el resumen de un proyecto",
+            description = "Devuelve el total de tareas, el conteo por estado y las vencidas. 404 si el proyecto no existe.")
+    @GetMapping("/projects/{id}/summary")
+    public ProjectSummaryResponse getResumen(@PathVariable("id") Long id) {
+        Project proyecto = projectService.buscarPorId(id)
+                .orElseThrow(() -> new ProjectNotFoundException(id));
+        return projectService.resumen(proyecto);
+    }
+
     /**
      * POST /projects — 201 + Location a /projects/{id}. @Valid dispara Bean Validation (400 si falla).
      * El owner sale del JWT — el Authentication (inyectado por Spring Security) trae el username
diff --git a/src/main/java/com/taskflow/dto/ProjectSummaryResponse.java b/src/main/java/com/taskflow/dto/ProjectSummaryResponse.java
new file mode 100644
index 0000000..38c95ac
--- /dev/null
+++ b/src/main/java/com/taskflow/dto/ProjectSummaryResponse.java
@@ -0,0 +1,14 @@
+package com.taskflow.dto;
+
+import com.taskflow.model.TaskStatus;
+
+import java.util.Map;
+
+public record ProjectSummaryResponse(
+        Long projectId,
+        String projectName,
+        long totalTasks,
+        Map<TaskStatus, Long> byStatus,
+        long overdue
+) {
+}
diff --git a/src/main/java/com/taskflow/mapper/ProjectMapper.java b/src/main/java/com/taskflow/mapper/ProjectMapper.java
index 38f44a0..1ad5b75 100644
--- a/src/main/java/com/taskflow/mapper/ProjectMapper.java
+++ b/src/main/java/com/taskflow/mapper/ProjectMapper.java
@@ -1,7 +1,11 @@
 package com.taskflow.mapper;
 
+import com.taskflow.dto.ProjectSummaryResponse;
 import com.taskflow.dto.ProjectResponse;
 import com.taskflow.model.Project;
+import com.taskflow.model.TaskStatus;
+
+import java.util.Map;
 
 /**
  * ProjectMapper — puente DTO &lt;-&gt; dominio del lado Project. Estático, a mano, sin MapStruct.
@@ -21,4 +25,10 @@ public final class ProjectMapper {
         return new ProjectResponse(p.getId(), p.getName(), p.getDescription(),
                 p.getOwnerId(), p.getCreatedAt());
     }
+
+    /** Conteos calculados por el servicio -> DTO de salida del resumen del proyecto. */
+    public static ProjectSummaryResponse aResumen(Long projectId, String projectName, long totalTasks,
+                                                   Map<TaskStatus, Long> byStatus, long overdue) {
+        return new ProjectSummaryResponse(projectId, projectName, totalTasks, byStatus, overdue);
+    }
 }
diff --git a/src/main/java/com/taskflow/service/ProjectService.java b/src/main/java/com/taskflow/service/ProjectService.java
index b3e9d0f..efac3c2 100644
--- a/src/main/java/com/taskflow/service/ProjectService.java
+++ b/src/main/java/com/taskflow/service/ProjectService.java
@@ -1,9 +1,12 @@
 package com.taskflow.service;
 
 import com.taskflow.dto.ProjectRequest;
+import com.taskflow.dto.ProjectSummaryResponse;
 import com.taskflow.exception.ProjectNotFoundException;
+import com.taskflow.mapper.ProjectMapper;
 import com.taskflow.model.Project;
 import com.taskflow.model.Task;
+import com.taskflow.model.TaskStatus;
 import com.taskflow.model.User;
 import com.taskflow.repository.ProjectRepository;
 import com.taskflow.repository.TaskRepository;
@@ -12,7 +15,9 @@ import org.springframework.security.core.userdetails.UsernameNotFoundException;
 import org.springframework.stereotype.Service;
 
 import java.time.LocalDate;
+import java.util.EnumMap;
 import java.util.List;
+import java.util.Map;
 import java.util.Optional;
 
 /**
@@ -60,6 +65,19 @@ public class ProjectService {
         return taskRepository.findByProjectId(projectId);
     }
 
+    /** Resume el total de tareas, su distribución por estado y las vencidas del proyecto. */
+    public ProjectSummaryResponse resumen(Project proyecto) {
+        List<Task> tareas = taskRepository.findByProjectId(proyecto.getId());
+        Map<TaskStatus, Long> porEstado = new EnumMap<>(TaskStatus.class);
+        for (TaskStatus estado : TaskStatus.values()) {
+            porEstado.put(estado, 0L);
+        }
+        tareas.forEach(tarea -> porEstado.merge(tarea.getStatus(), 1L, Long::sum));
+        long vencidas = tareas.stream().filter(Task::estaVencida).count();
+        return ProjectMapper.aResumen(proyecto.getId(), proyecto.getName(),
+                tareas.size(), porEstado, vencidas);
+    }
+
     /**
      * Crea un proyecto (POST): el request trae name y description; el ownerId NO es una constante
      * — se resuelve del USERNAME AUTENTICADO (el que puso el JWT en el
diff --git a/src/test/java/com/taskflow/slice/ProjectSummaryControllerTest.java b/src/test/java/com/taskflow/slice/ProjectSummaryControllerTest.java
new file mode 100644
index 0000000..b80b4bc
--- /dev/null
+++ b/src/test/java/com/taskflow/slice/ProjectSummaryControllerTest.java
@@ -0,0 +1,64 @@
+package com.taskflow.slice;
+
+import com.taskflow.controller.ProjectController;
+import com.taskflow.dto.ProjectSummaryResponse;
+import com.taskflow.model.Project;
+import com.taskflow.model.TaskStatus;
+import com.taskflow.security.JwtAuthenticationFilter;
+import com.taskflow.service.ProjectService;
+import org.junit.jupiter.api.Test;
+import org.springframework.beans.factory.annotation.Autowired;
+import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
+import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
+import org.springframework.test.context.bean.override.mockito.MockitoBean;
+import org.springframework.test.web.servlet.MockMvc;
+
+import java.util.Map;
+import java.util.Optional;
+
+import static org.mockito.Mockito.when;
+import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
+import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
+
+@WebMvcTest(ProjectController.class)
+@AutoConfigureMockMvc(addFilters = false)
+class ProjectSummaryControllerTest {
+
+    @Autowired
+    private MockMvc mockMvc;
+
+    @MockitoBean
+    private ProjectService projectService;
+
+    @MockitoBean
+    private JwtAuthenticationFilter jwtAuthenticationFilter;
+
+    @Test
+    void getResumen_proyectoExistente_devuelve200ConCadaCampo() throws Exception {
+        when(projectService.buscarPorId(2L))
+                .thenReturn(Optional.of(new Project(2L, "App Móvil", "d", 1L, null)));
+        when(projectService.resumen(org.mockito.ArgumentMatchers.any(Project.class)))
+                .thenReturn(new ProjectSummaryResponse(2L, "App Móvil", 4,
+                        Map.of(TaskStatus.TODO, 1L, TaskStatus.IN_PROGRESS, 2L, TaskStatus.DONE, 1L), 1));
+
+        mockMvc.perform(get("/projects/2/summary"))
+                .andExpect(status().isOk())
+                .andExpect(jsonPath("$.projectId").value(2))
+                .andExpect(jsonPath("$.projectName").value("App Móvil"))
+                .andExpect(jsonPath("$.totalTasks").value(4))
+                .andExpect(jsonPath("$.byStatus.TODO").value(1))
+                .andExpect(jsonPath("$.byStatus.IN_PROGRESS").value(2))
+                .andExpect(jsonPath("$.byStatus.DONE").value(1))
+                .andExpect(jsonPath("$.overdue").value(1));
+    }
+
+    @Test
+    void getResumen_proyectoInexistente_devuelve404() throws Exception {
+        when(projectService.buscarPorId(99L)).thenReturn(Optional.empty());
+
+        mockMvc.perform(get("/projects/99/summary"))
+                .andExpect(status().isNotFound())
+                .andExpect(jsonPath("$.status").value(404));
+    }
+}
diff --git a/src/test/java/com/taskflow/unit/ProjectSummaryServiceTest.java b/src/test/java/com/taskflow/unit/ProjectSummaryServiceTest.java
new file mode 100644
index 0000000..60ceb0e
--- /dev/null
+++ b/src/test/java/com/taskflow/unit/ProjectSummaryServiceTest.java
@@ -0,0 +1,76 @@
+package com.taskflow.unit;
+
+import com.taskflow.dto.ProjectSummaryResponse;
+import com.taskflow.exception.TaskValidationException;
+import com.taskflow.model.Priority;
+import com.taskflow.model.Project;
+import com.taskflow.model.Task;
+import com.taskflow.model.TaskStatus;
+import com.taskflow.repository.ProjectRepository;
+import com.taskflow.repository.TaskRepository;
+import com.taskflow.repository.UserRepository;
+import com.taskflow.service.ProjectService;
+import org.junit.jupiter.api.Test;
+import org.junit.jupiter.api.extension.ExtendWith;
+import org.mockito.InjectMocks;
+import org.mockito.Mock;
+import org.mockito.junit.jupiter.MockitoExtension;
+
+import java.time.LocalDate;
+import java.util.EnumMap;
+import java.util.List;
+import java.util.Map;
+
+import static org.junit.jupiter.api.Assertions.assertEquals;
+import static org.mockito.Mockito.when;
+
+@ExtendWith(MockitoExtension.class)
+class ProjectSummaryServiceTest {
+
+    @Mock
+    private ProjectRepository projectRepository;
+
+    @Mock
+    private TaskRepository taskRepository;
+
+    @Mock
+    private UserRepository userRepository;
+
+    @InjectMocks
+    private ProjectService service;
+
+    private final Project proyecto = new Project(2L, "App Móvil", "d", 1L, null);
+
+    @Test
+    void resumen_cuentaEstadosYTareasVencidas() throws TaskValidationException {
+        when(taskRepository.findByProjectId(2L)).thenReturn(List.of(
+                tarea(1L, TaskStatus.TODO, LocalDate.now().minusDays(1)),
+                tarea(2L, TaskStatus.IN_PROGRESS, null),
+                tarea(3L, TaskStatus.DONE, LocalDate.now().minusDays(1)),
+                tarea(4L, TaskStatus.TODO, null)));
+
+        Map<TaskStatus, Long> porEstado = new EnumMap<>(TaskStatus.class);
+        porEstado.put(TaskStatus.TODO, 2L);
+        porEstado.put(TaskStatus.IN_PROGRESS, 1L);
+        porEstado.put(TaskStatus.DONE, 1L);
+        assertEquals(new ProjectSummaryResponse(2L, "App Móvil", 4, porEstado, 1),
+                service.resumen(proyecto));
+    }
+
+    @Test
+    void resumen_sinTareas_devuelveTodosLosEstadosEnCero() {
+        when(taskRepository.findByProjectId(2L)).thenReturn(List.of());
+
+        Map<TaskStatus, Long> porEstado = new EnumMap<>(TaskStatus.class);
+        porEstado.put(TaskStatus.TODO, 0L);
+        porEstado.put(TaskStatus.IN_PROGRESS, 0L);
+        porEstado.put(TaskStatus.DONE, 0L);
+        assertEquals(new ProjectSummaryResponse(2L, "App Móvil", 0, porEstado, 0),
+                service.resumen(proyecto));
+    }
+
+    private Task tarea(Long id, TaskStatus estado, LocalDate fechaLimite)
+            throws TaskValidationException {
+        return new Task(id, "Tarea " + id, "d", estado, Priority.MED, 2L, 1L, fechaLimite);
+    }
+}


[cost: 0% used · $0.30 left]
```

</details>


---

<sub>11s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\specs\\summary.md.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\specs\summary.md`

<details>
<summary>53 lines</summary>

````
## Qué se pide

Un endpoint nuevo, `GET /projects/{id}/summary`, que resume un proyecto: **cuántas tareas tiene en
cada estado y cuántas están vencidas**. Sirve para pintar un tablero sin descargar todas las tareas del
proyecto. Pide el token de `POST /auth/login`, como todo lo que no es público.

## Respuesta 200

```json
{
  "projectId": 2,
  "projectName": "App Móvil",
  "totalTasks": 4,
  "byStatus": { "TODO": 1, "IN_PROGRESS": 2, "DONE": 1 },
  "overdue": 1
}
```

| Campo | Tipo | Qué es |
|---|---|---|
| `projectId` | número | el `id` del proyecto pedido |
| `projectName` | texto | el `name` del proyecto |
| `totalTasks` | número | cuántas tareas tiene el proyecto |
| `byStatus` | objeto | una clave por cada valor de `TaskStatus` (`TODO`, `IN_PROGRESS`, `DONE`), **siempre las tres**, aunque valgan 0 |
| `overdue` | número | cuántas tareas del proyecto cumplen `Task.estaVencida()` |

## Reglas

1. **Vencida** es exactamente lo que ya dice `Task.estaVencida()`: tiene fecha límite, la fecha ya pasó y
   el estado no es `DONE`. Se reutiliza ese método; no se reescribe la regla en el servicio.
2. Un proyecto **sin tareas** responde 200 con `totalTasks` 0, las tres claves de `byStatus` en 0 y `overdue` 0.
3. Un proyecto **que no existe** responde **404** con el `ErrorResponse` uniforme de siempre
   (`ProjectNotFoundException`, igual que `GET /projects/{id}`).
4. **Sin token** responde **401**, como todo lo que no es público.
5. Cualquier usuario autenticado puede pedir el resumen de cualquier proyecto (igual que `GET /projects/{id}/tasks`).

## Resultado esperado con la semilla del perfil `h2`

| Petición | `totalTasks` | `byStatus` | `overdue` |
|---|---|---|---|
| `GET /projects/1/summary` | 5 | `TODO` 3 · `IN_PROGRESS` 1 · `DONE` 1 | 0 (la tarea 2 tiene fecha pasada, pero está `DONE`) |
| `GET /projects/2/summary` | 4 | `TODO` 1 · `IN_PROGRESS` 2 · `DONE` 1 | 1 (la tarea 7) |
| `GET /projects/3/summary` | 0 | `TODO` 0 · `IN_PROGRESS` 0 · `DONE` 0 | 0 |
| `GET /projects/99/summary` | — | — | 404 |

Si antes de probar creaste tareas en un proyecto (por la UI o con el servidor MCP), `totalTasks` y
`TODO` de ese proyecto suben en la misma cantidad. Al reiniciar la app con el perfil `h2` vuelven a
ser los de la tabla.

## Cómo se construye (convenciones de TaskFlow)

- DTO de salida: un `record` en `com.taskflow.dto`, `ProjectSummaryResponse`.
- La lógica de conteo va en el servicio (`ProjectService`), no en el controller.
- El controller solo traduce HTTP: busca el proyecto (404 si no existe) y delega.
- Tests:
  - **unit** del servicio con Mockito: un proyecto con tareas en los tres estados y una vencida; un proyecto sin tareas.
  - **slice** `@WebMvcTest` del controller: 200 con el JSON de arriba y 404 con un proyecto inexistente.
- `mvn -q test` en verde al terminar, sin modificar tests existentes.

## Criterios de aceptación

- [ ] `GET /projects/2/summary` con el token de `ana` devuelve el JSON del ejemplo.
- [ ] `GET /projects/3/summary` devuelve ceros en los cinco números.
- [ ] `GET /projects/99/summary` devuelve 404.
- [ ] `mvn -q test` en verde: los tests de antes más los nuevos.


[cost: 0% used · $0.30 left]
````

</details>


---

<sub>17s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\controller\\ProjectController.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\ProjectController.java`

<details>
<summary>134 lines</summary>

```
package com.taskflow.controller;

import com.taskflow.dto.ProjectRequest;
import com.taskflow.dto.ProjectResponse;
import com.taskflow.dto.ProjectSummaryResponse;
import com.taskflow.dto.TaskResponse;
import com.taskflow.exception.ProjectNotFoundException;
import com.taskflow.mapper.ProjectMapper;
import com.taskflow.mapper.TaskMapper;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
 * ProjectController — la puerta HTTP de los proyectos: CRUD completo, en DTOs
 * (ProjectRequest / ProjectResponse); las tareas de un proyecto salen como TaskResponse.
 *
 * Repetición deliberada del patrón de TaskController: mismos gestos (201 + Location, @Valid, 404 vía
 * orElseThrow -> advice). Con el lado Project queda completa la tabla de endpoints de la API (menos /auth/*).
 */
@RestController
@Tag(name = "Projects", description = "CRUD de proyectos y sus tareas. Borrar un proyecto arrastra sus tareas (cascada).")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    /** GET /projects — todos los proyectos como ProjectResponse. */
    @Operation(summary = "Lista todos los proyectos",
            description = "Devuelve todos los proyectos como ProjectResponse (lista vacía si no hay ninguno).")
    @GetMapping("/projects")
    public List<ProjectResponse> getProjects() {
        return projectService.listar().stream()
                .map(ProjectMapper::aResponse)
                .toList();
    }

    /** GET /projects/{id} — 200 con ProjectResponse; 404 uniforme si no existe. */
    @Operation(summary = "Obtiene un proyecto por id",
            description = "200 con el ProjectResponse; 404 uniforme si el id no existe.")
    @GetMapping("/projects/{id}")
    public ProjectResponse getProject(@PathVariable("id") Long id) {
        Project proyecto = projectService.buscarPorId(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        return ProjectMapper.aResponse(proyecto);
    }

    /**
     * GET /projects/{id}/tasks — las tareas de un proyecto como TaskResponse. Distinción clave:
     * proyecto inexistente -> 404 (orElseThrow); proyecto sin tareas -> 200 con []. El filtro
     * ?status= es opcional (mismo enum que /tasks). Delega en ProjectService.tareasDe.
     */
    @Operation(summary = "Lista las tareas de un proyecto",
            description = "Tareas del proyecto como TaskResponse; 404 si el proyecto no existe, 200 con [] si no tiene tareas. Filtro opcional ?status=.")
    @GetMapping("/projects/{id}/tasks")
    public List<TaskResponse> getTareasDeProyecto(
            @PathVariable("id") Long id,
            @RequestParam(name = "status", required = false) TaskStatus status) {   // status: opcional
        projectService.buscarPorId(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        List<Task> tareas = projectService.tareasDe(id);
        if (status != null) {                          // filtro opcional por estado
            tareas = tareas.stream().filter(t -> t.getStatus() == status).toList();
        }
        return tareas.stream().map(TaskMapper::aResponse).toList();
    }

    /** GET /projects/{id}/summary — resumen de tareas; 404 uniforme si el proyecto no existe. */
    @Operation(summary = "Obtiene el resumen de un proyecto",
            description = "Devuelve el total de tareas, el conteo por estado y las vencidas. 404 si el proyecto no existe.")
    @GetMapping("/projects/{id}/summary")
    public ProjectSummaryResponse getResumen(@PathVariable("id") Long id) {
        Project proyecto = projectService.buscarPorId(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        return projectService.resumen(proyecto);
    }

    /**
     * POST /projects — 201 + Location a /projects/{id}. @Valid dispara Bean Validation (400 si falla).
     * El owner sale del JWT — el Authentication (inyectado por Spring Security) trae el username
     * del token; el service lo resuelve a ownerId. El dueño es QUIEN crea, no una constante.
     */
    @Operation(summary = "Crea un proyecto",
            description = "El owner se toma del usuario autenticado (el username del JWT).")
    @PostMapping("/projects")
    public ResponseEntity<ProjectResponse> createProject(@Valid @RequestBody ProjectRequest request,
                                                         Authentication authentication) {
        Project creado = projectService.crear(request, authentication.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/projects/{id}")
                .buildAndExpand(creado.getId())
                .toUri();
        return ResponseEntity.created(location).body(ProjectMapper.aResponse(creado));
    }

    /** PUT /projects/{id} — reemplazo COMPLETO. 200 con ProjectResponse; 404 si no existe. */
    @Operation(summary = "Reemplaza un proyecto",
            description = "Conserva id, owner y createdAt; name y description vienen del cuerpo.")
    @PutMapping("/projects/{id}")
    public ProjectResponse updateProject(@PathVariable("id") Long id,
                                         @Valid @RequestBody ProjectRequest request) {
        Project actualizado = projectService.reemplazar(id, request);
        return ProjectMapper.aResponse(actualizado);
    }

    /**
     * DELETE /projects/{id} — 204 No Content; 404 si no existe. Borra en cascada las tareas del
     * proyecto (regla "no Task sin Project").
     *
     * La regla de negocio, aplicada: @PreAuthorize se evalúa ANTES del método: pasa si el
     * usuario es ADMIN o es el owner del proyecto (bean @projectSecurity, data-driven). Un USER que no
     * es owner -> 403 (la API SÍ sabe quién es, por eso 403 y no 401). Proyecto inexistente ->
     * esOwner devuelve true a propósito para que hable el 404 del servicio.
     */
    @Operation(summary = "Borra un proyecto y sus tareas",
            description = "Solo ADMIN o el owner. Un USER no-owner recibe 403.")
    @PreAuthorize("hasRole('ADMIN') or @projectSecurity.esOwner(#id, authentication.name)")
    @DeleteMapping("/projects/{id}")
    public ResponseEntity<Void> deleteProject(@PathVariable("id") Long id) {
        projectService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>17s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\dto\\ProjectSummaryResponse.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\dto\ProjectSummaryResponse.java`

<details>
<summary>12 lines</summary>

```
package com.taskflow.dto;

import com.taskflow.model.TaskStatus;

import java.util.Map;

public record ProjectSummaryResponse(
        Long projectId,
        String projectName,
        long totalTasks,
        Map<TaskStatus, Long> byStatus,
        long overdue
) {
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>17s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\mapper\\ProjectMapper.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\mapper\ProjectMapper.java`

<details>
<summary>29 lines</summary>

```
package com.taskflow.mapper;

import com.taskflow.dto.ProjectSummaryResponse;
import com.taskflow.dto.ProjectResponse;
import com.taskflow.model.Project;
import com.taskflow.model.TaskStatus;

import java.util.Map;

/**
 * ProjectMapper — puente DTO &lt;-&gt; dominio del lado Project. Estático, a mano, sin MapStruct.
 *
 * Mapeo trivial: la entidad guarda 'ownerId' directo (no un objeto User), así que aResponse no
 * deriva el id desde un objeto — lee p.getOwnerId() tal cual. Cuando el
 * dominio coincide con el contrato de salida (ProjectResponse con ownerId Long), el mapeo es una línea.
 */
public final class ProjectMapper {

    private ProjectMapper() {
        // no instanciable
    }

    /** Entidad -> DTO de salida. ownerId sale directo del campo (sin puente por objeto). */
    public static ProjectResponse aResponse(Project p) {
        return new ProjectResponse(p.getId(), p.getName(), p.getDescription(),
                p.getOwnerId(), p.getCreatedAt());
    }

    /** Conteos calculados por el servicio -> DTO de salida del resumen del proyecto. */
    public static ProjectSummaryResponse aResumen(Long projectId, String projectName, long totalTasks,
                                                   Map<TaskStatus, Long> byStatus, long overdue) {
        return new ProjectSummaryResponse(projectId, projectName, totalTasks, byStatus, overdue);
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>17s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\service\\ProjectService.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\ProjectService.java`

<details>
<summary>109 lines</summary>

```
package com.taskflow.service;

import com.taskflow.dto.ProjectRequest;
import com.taskflow.dto.ProjectSummaryResponse;
import com.taskflow.exception.ProjectNotFoundException;
import com.taskflow.mapper.ProjectMapper;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.model.User;
import com.taskflow.repository.ProjectRepository;
import com.taskflow.repository.TaskRepository;
import com.taskflow.repository.UserRepository;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * ProjectService — la capa de negocio del lado Project. Cero HTTP aquí (el "no existe" se traduce con
 * orElseThrow -> ProjectNotFoundException; el advice le pone el 404).
 *
 * Dos decisiones que se ven aquí:
 *   - Project guarda un ownerId (Long), no un objeto User, así que 'crear' y 'reemplazar' manejan
 *     ese Long. 'crear' construye con id null y la BD asigna el id (IDENTITY).
 *   - 'tareasDe' usa la derived query taskRepository.findByProjectId(id) en vez de filtrar findAll()
 *     con un stream: el filtro lo hace la BD.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;   // para resolver el owner desde el username del JWT

    public ProjectService(ProjectRepository projectRepository, TaskRepository taskRepository,
                          UserRepository userRepository) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    /** Todos los proyectos. */
    public List<Project> listar() {
        return projectRepository.findAll();
    }

    /** Un proyecto por id (el Optional sube tal cual: el controller decide 404 vs 200). */
    public Optional<Project> buscarPorId(Long id) {
        return projectRepository.findById(id);
    }

    /**
     * Las tareas de un proyecto, con la derived query taskRepository.findByProjectId(projectId):
     * el WHERE project_id = ? lo hace
     * la BD (viajan solo las filas del proyecto). "no existe el proyecto" (404) lo decide el
     * controller con buscarPorId; ESTE método, si el proyecto existe pero no tiene tareas, devuelve
     * [] (-> 200 con []). No son lo mismo.
     */
    public List<Task> tareasDe(Long projectId) {
        return taskRepository.findByProjectId(projectId);
    }

    /** Resume el total de tareas, su distribución por estado y las vencidas del proyecto. */
    public ProjectSummaryResponse resumen(Project proyecto) {
        List<Task> tareas = taskRepository.findByProjectId(proyecto.getId());
        Map<TaskStatus, Long> porEstado = new EnumMap<>(TaskStatus.class);
        for (TaskStatus estado : TaskStatus.values()) {
            porEstado.put(estado, 0L);
        }
        tareas.forEach(tarea -> porEstado.merge(tarea.getStatus(), 1L, Long::sum));
        long vencidas = tareas.stream().filter(Task::estaVencida).count();
        return ProjectMapper.aResumen(proyecto.getId(), proyecto.getName(),
                tareas.size(), porEstado, vencidas);
    }

    /**
     * Crea un proyecto (POST): el request trae name y description; el ownerId NO es una constante
     * — se resuelve del USERNAME AUTENTICADO (el que puso el JWT en el
     * Authentication). El dueño no lo decide el cliente ni una semilla: es QUIEN llama. createdAt = hoy;
     * id == null -> la BD lo asigna (IDENTITY).
     */
    public Project crear(ProjectRequest request, String ownerUsername) {
        User owner = userRepository.findByUsername(ownerUsername)
                .orElseThrow(() -> new UsernameNotFoundException(ownerUsername));
        Project nuevo = new Project(null, request.name(), request.description(),
                owner.getId(), LocalDate.now());
        return projectRepository.save(nuevo);
    }

    /**
     * Reemplazo COMPLETO (PUT): existe -> reconstruye con el MISMO id, conservando ownerId y createdAt
     * (el cliente no los toca); name y description vienen del request. save con id presente = update.
     * No existe -> 404.
     */
    public Project reemplazar(Long id, ProjectRequest request) {
        Project actual = projectRepository.findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        Project reemplazo = new Project(actual.getId(), request.name(), request.description(),
                actual.getOwnerId(), actual.getCreatedAt());
        return projectRepository.save(reemplazo);
    }

    /**
     * Elimina un proyecto (DELETE) con CASCADA MANUAL: borra primero sus tareas (regla "no Task sin
     * Project" — y además la FK task.project_id lo EXIGE: borrar el proyecto con tareas colgando daría
     * una violación de integridad) y luego el proyecto. No existe -> 404. La regla owner/ADMIN no
     * vive aquí: la aplica el @PreAuthorize del controller antes de llegar a este método.
     */
    public void eliminar(Long id) {
        projectRepository.findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        tareasDe(id).forEach(t -> taskRepository.deleteById(t.getId()));   // cascada manual (la FK obliga el orden)
        projectRepository.deleteById(id);
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>16s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\test\\java\\com\\taskflow\\slice\\ProjectSummaryControllerTest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java`

<details>
<summary>54 lines</summary>

```
package com.taskflow.slice;

import com.taskflow.controller.ProjectController;
import com.taskflow.dto.ProjectSummaryResponse;
import com.taskflow.model.Project;
import com.taskflow.model.TaskStatus;
import com.taskflow.security.JwtAuthenticationFilter;
import com.taskflow.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectController.class)
@AutoConfigureMockMvc(addFilters = false)
class ProjectSummaryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @MockitoBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Test
    void getResumen_proyectoExistente_devuelve200ConCadaCampo() throws Exception {
        when(projectService.buscarPorId(2L))
                .thenReturn(Optional.of(new Project(2L, "App Móvil", "d", 1L, null)));
        when(projectService.resumen(org.mockito.ArgumentMatchers.any(Project.class)))
                .thenReturn(new ProjectSummaryResponse(2L, "App Móvil", 4,
                        Map.of(TaskStatus.TODO, 1L, TaskStatus.IN_PROGRESS, 2L, TaskStatus.DONE, 1L), 1));

        mockMvc.perform(get("/projects/2/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(2))
                .andExpect(jsonPath("$.projectName").value("App Móvil"))
                .andExpect(jsonPath("$.totalTasks").value(4))
                .andExpect(jsonPath("$.byStatus.TODO").value(1))
                .andExpect(jsonPath("$.byStatus.IN_PROGRESS").value(2))
                .andExpect(jsonPath("$.byStatus.DONE").value(1))
                .andExpect(jsonPath("$.overdue").value(1));
    }

    @Test
    void getResumen_proyectoInexistente_devuelve404() throws Exception {
        when(projectService.buscarPorId(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/projects/99/summary"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>17s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\test\\java\\com\\taskflow\\unit\\ProjectSummaryServiceTest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java`

<details>
<summary>63 lines</summary>

```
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


[cost: 1% used · $0.30 left]
```

</details>


---

<sub>18s</sub>

### `rg`

**estaVencida|SIN\_ASIGNAR|ES\_PENDIENTE|ProjectNotFoundException|/projects/\\{id\\}/tasks**

`"estaVencida|SIN_ASIGNAR|ES_PENDIENTE|ProjectNotFoundException|/projects/\{id\}/tasks" in *.java (src\main\java)`

<details>
<summary>159 matches</summary>

```
[grep content: 55 matches across 9 file(s) under C:/Users/ricar/taskflow-copilot-ricardoreyesocon/src/main/java/com/taskflow; delimited groups]

service/TaskService.java (2 match(es)):
  108-     public List<Task> vencidas() {
  109-         return repository.findAll().stream()
  110:                 .filter(Task::estaVencida)
  111-                 .sorted(TaskOrders.POR_FECHA)
  112-                 .toList();
  116-     public List<Task> sinResponsable() {
  117-         return repository.findAll().stream()
  118:                 .filter(ReportService.SIN_ASIGNAR)
  119-                 .sorted(TaskOrders.POR_FECHA)
  120-                 .toList();

exception/ProjectNotFoundException.java (4 match(es)):
  2- 
  3- /**
  4:  * ProjectNotFoundException — se lanza cuando se busca un proyecto por id y NO existe. El
  5-  * GlobalExceptionHandler la mapea a 404, en el MISMO handler que TaskNotFoundException (un solo
  6-  * @ExceptionHandler con dos tipos).
  8-  * Gemela de TaskNotFoundException: UNCHECKED (extiende RuntimeException), guarda el id que no
  9-  * se encontró y sube sola hasta el advice. La usan ProjectService (GET/PUT/DELETE de un proyecto
  10:  * inexistente) y el cableo Task↔Project (POST /projects/{id}/tasks contra un proyecto que no existe).
  11-  */
  12: public class ProjectNotFoundException extends RuntimeException {
  13- 
  14-     private final Long id;
  15- 
  16:     public ProjectNotFoundException(Long id) {
  17-         super("No existe proyecto con id " + id + ".");
  18-         this.id = id;

service/TaskOrders.java (3 match(es)):
  37-     /**
  38-      * POR_URGENCIA — la estrategia compuesta, encadenando comparing/thenComparing:
  39:      *   1) las VENCIDAS primero (estaVencida() == true antes que false),
  40-      *   2) a igualdad, prioridad de mayor a menor (HIGH -> MED -> LOW),
  41-      *   3) a igualdad, dueDate ascendente con las sin fecha al final.
  42-      *
  43-      * Detalle: el orden natural del enum Priority es LOW, MED, HIGH (LOW el menor); por eso
  44:      * reverseOrder() deja HIGH primero. Y reverseOrder() sobre el boolean de estaVencida() deja
  45-      * el true (vencida) antes que el false.
  46-      */
  47-     public static final Comparator<Task> POR_URGENCIA =
  48:             Comparator.comparing(Task::estaVencida, Comparator.reverseOrder())
  49-                     .thenComparing(Task::getPriority, Comparator.reverseOrder())
  50-                     .thenComparing(Task::getDueDate,

service/ReportService.java (4 match(es)):
  40- 
  41-     /** Una tarea está pendiente mientras NO esté DONE. '!=' entre enums es seguro. */
  42:     public static final Predicate<Task> ES_PENDIENTE = t -> t.getStatus() != TaskStatus.DONE;
  43- 
  44-     /** Está sin asignar si no tiene responsable. */
  45:     public static final Predicate<Task> SIN_ASIGNAR = t -> t.getAssigneeId() == null;
  46- 
  47-     // ==================== Reportes ====================
  102-     public Map<Long, List<Task>> tareasPorAsignado() {
  103-         return repo.findAll().stream()
  104:                 .filter(SIN_ASIGNAR.negate())
  105-                 .collect(Collectors.groupingBy(Task::getAssigneeId));
  106-     }
  109-     public long sinAsignar() {
  110-         return repo.findAll().stream()
  111:                 .filter(SIN_ASIGNAR)
  112-                 .count();
  113-     }

service/ProjectService.java (5 match(es)):
  3- import com.taskflow.dto.ProjectRequest;
  4- import com.taskflow.dto.ProjectSummaryResponse;
  5: import com.taskflow.exception.ProjectNotFoundException;
  6- import com.taskflow.mapper.ProjectMapper;
  7- import com.taskflow.model.Project;
  23- /**
  24-  * ProjectService — la capa de negocio del lado Project. Cero HTTP aquí (el "no existe" se traduce con
  25:  * orElseThrow -> ProjectNotFoundException; el advice le pone el 404).
  26-  *
  27-  * Dos decisiones que se ven aquí:
  74-         }
  75-         tareas.forEach(tarea -> porEstado.merge(tarea.getStatus(), 1L, Long::sum));
  76:         long vencidas = tareas.stream().filter(Task::estaVencida).count();
  77-         return ProjectMapper.aResumen(proyecto.getId(), proyecto.getName(),
  78-                 tareas.size(), porEstado, vencidas);
  100-     public Project reemplazar(Long id, ProjectRequest request) {
  101-         Project actual = projectRepository.findById(id)
  102:                 .orElseThrow(() -> new ProjectNotFoundException(id));
  103-         Project reemplazo = new Project(actual.getId(), request.name(), request.description(),
  104-                 actual.getOwnerId(), actual.getCreatedAt());
  114-     public void eliminar(Long id) {
  115-         projectRepository.findById(id)
  116:                 .orElseThrow(() -> new ProjectNotFoundException(id));
  117-         tareasDe(id).forEach(t -> taskRepository.deleteById(t.getId()));   // cascada manual (la FK obliga el orden)
  118-         projectRepository.deleteById(id);

controller/TaskController.java (3 match(es)):
  4- import com.taskflow.dto.TaskResponse;
  5- import com.taskflow.dto.TaskStatusUpdateRequest;
  6: import com.taskflow.exception.ProjectNotFoundException;
  7- import com.taskflow.exception.TaskNotFoundException;
  8- import com.taskflow.exception.TaskValidationException;
  102-      * POST /projects/{projectId}/tasks — crea una tarea bajo un proyecto. 201 + header Location
  103-      * apuntando a donde el recurso SE LEE (/tasks/{id}), no a la URL de creación. @Valid dispara Bean
  104:      * Validation (400 si falla). Cableo: si el proyecto no existe -> 404 (ProjectNotFoundException).
  105-      */
  106-     @Operation(summary = "Crea una tarea dentro de un proyecto",
  111-             throws TaskValidationException {
  112-         projectService.buscarPorId(projectId)
  113:                 .orElseThrow(() -> new ProjectNotFoundException(projectId));
  114-         Task creada = taskService.crear(request, projectId);
  115-         URI location = ServletUriComponentsBuilder.fromCurrentContextPath()

controller/ProjectController.java (30 match(es)):
  5- import com.taskflow.dto.ProjectSummaryResponse;
  6- import com.taskflow.dto.TaskResponse;
  7: import com.taskflow.exception.ProjectNotFoundException;
  8- import com.taskflow.mapper.ProjectMapper;
  9- import com.taskflow.mapper.TaskMapper;
  64-     public ProjectResponse getProject(@PathVariable("id") Long id) {
  65-         Project proyecto = projectService.buscarPorId(id)
  66:                 .orElseThrow(() -> new ProjectNotFoundException(id));
  67-         return ProjectMapper.aResponse(proyecto);
  68-     }
  69- 
  70-     /**
  71:      * GET /projects/{id}/tasks — las tareas de un proyecto como TaskResponse. Distinción clave:
  72-      * proyecto inexistente -> 404 (orElseThrow); proyecto sin tareas -> 200 con []. El filtro
  73-      * ?status= es opcional (mismo enum que /tasks). Delega en ProjectService.tareasDe.
  75-     @Operation(summary = "Lista las tareas de un proyecto",
  76-             description = "Tareas del proyecto como TaskResponse; 404 si el proyecto no existe, 200 con [] si no tiene tareas. Filtro opcional ?status=.")
  77:     @GetMapping("/projects/{id}/tasks")
  78-     public List<TaskResponse> getTareasDeProyecto(
  79-             @PathVariable("id") Long id,
  80-             @RequestParam(name = "status", required = false) TaskStatus status) {   // status: opcional
  81-         projectService.buscarPorId(id)
  82:                 .orElseThrow(() -> new ProjectNotFoundException(id));
  83-         List<Task> tareas = projectService.tareasDe(id);
  84-         if (status != null) {                          // filtro opcional por estado
  94-     public ProjectSummaryResponse getResumen(@PathVariable("id") Long id) {
  95-         Project proyecto = projectService.buscarPorId(id)
  96:                 .orElseThrow(() -> new ProjectNotFoundException(id));
  97-         return projectService.resumen(proyecto);
  98-     }

model/Task.java (2 match(es)):
  150- 
  151-     /** true si tiene fecha, ya pasó, y la tarea aún no está terminada. */
  152:     public boolean estaVencida() {
  153-         return dueDate != null && dueDate.isBefore(LocalDate.now()) && status != TaskStatus.DONE;
  154-     }
  259-                 + ", assigneeId=" + (assigneeId == null ? "sin asignar" : assigneeId)
  260-                 + ", dueDate=" + (dueDate == null ? "sin fecha" : dueDate)
  261:                 + (estaVencida() ? " *VENCIDA*" : "")
  262-                 + '}';
  263-     }

advice/GlobalExceptionHandler.java (2 match(es)):
  2- 
  3- import com.taskflow.dto.ErrorResponse;
  4: import com.taskflow.exception.ProjectNotFoundException;
  5- import com.taskflow.exception.TaskNotFoundException;
  6- import com.taskflow.exception.TaskStateException;
  43- 
  44-     /** 404 — recurso inexistente. Un solo handler para las dos excepciones de "no encontrado". */
  45:     @ExceptionHandler({TaskNotFoundException.class, ProjectNotFoundException.class})
  46-     public ResponseEntity<ErrorResponse> handleNotFound(RuntimeException ex) {
  47-         return construir(HttpStatus.NOT_FOUND, ex.getMessage(), List.of());

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>26s</sub>

### Copilot

El contrato, el conteo y el uso de `Task.estaVencida()` coinciden; estoy comprobando el alcance de seguridad y qué requisitos quedan sin prueba para cerrar la revisión.

---

<sub>28s</sub>

### `glob`

**src/main/java/com/taskflow/\*\*/\*Security\*.java**

`"src/main/java/com/taskflow/**/*Security*.java"`

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\security\ProjectSecurity.java
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\config\SecurityConfig.java

[cost: 1% used · $0.30 left]
```


---

<sub>28s</sub>

### `rg`

**AutoConfigureMockMvc|unauthenticated|401|authenticated|Bearer**

`"AutoConfigureMockMvc|unauthenticated|401|authenticated|Bearer" in *.java (src\test\java)`

<details>
<summary>44 matches</summary>

```
[grep content: 35 matches across 7 file(s) under C:/Users/ricar/taskflow-copilot-ricardoreyesocon/src/test/java/com/taskflow; delimited groups]

slice/ProjectControllerTest.java (3 match(es)):
  13: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  39:  * La seguridad (owner/ADMIN en el DELETE, 401/403) NO se prueba aquí: vive en integration/SecurityRulesTest
  49: @AutoConfigureMockMvc(addFilters = false)

slice/TaskControllerTest.java (4 match(es)):
  18: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  50:  *   3. @AutoConfigureMockMvc(addFilters = false) -> la seguridad NO se prueba en el slice: se prueba
  51:  *      donde vive, en integration/. Sin esto, el slice aplica la seguridad default de Boot y TODO da 401.
  63: @AutoConfigureMockMvc(addFilters = false)

integration/AuthControllerTest.java (4 match(es)):
  7: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  26: @AutoConfigureMockMvc
  91:     void login_passwordMalo_devuelve401() throws Exception {
  100:                 .andExpect(jsonPath("$.status").value(401));

slice/ProjectSummaryControllerTest.java (2 match(es)):
  11: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  25: @AutoConfigureMockMvc(addFilters = false)

integration/InfoControllerTest.java (4 match(es)):
  5: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  21:  * anyRequest().authenticated() y responde 401 -> el test ROJO obliga a añadir el permitAll (TDD
  27: @AutoConfigureMockMvc
  36:         // SIN header Authorization: /info debe ser público (permitAll). Si falta la regla -> 401 y el test cae.

integration/FlujoCompletoE2ETest.java (4 match(es)):
  6: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  29: @AutoConfigureMockMvc
  63:         String bearer = "Bearer " + token;
  65:         // 3) CREAR PROYECTO (con Bearer) -> extraer su id.

integration/SecurityRulesTest.java (14 match(es)):
  8: import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
  26:  * Cierra la tabla 401 vs 403 con evidencia (sin token 401; con token 200; luis no-owner 403; owner/admin
  30: @AutoConfigureMockMvc
  52:      * Rutas protegidas SIN token -> 401, en un solo parametrizado. Cada ruta
  55:     @ParameterizedTest(name = "GET {0} sin token → 401")
  57:     void rutaProtegida_sinToken_devuelve401(String ruta) throws Exception {
  65:         mockMvc.perform(get("/projects").header("Authorization", "Bearer " + token))
  71:         // luis (USER) no es owner del proyecto 1 (es de ana) ni ADMIN -> 403 (NO 401: la API sabe quién es).
  73:         mockMvc.perform(delete("/projects/1").header("Authorization", "Bearer " + token))
  80:         mockMvc.perform(delete("/projects/1").header("Authorization", "Bearer " + token))
  87:         mockMvc.perform(delete("/projects/1").header("Authorization", "Bearer " + token))
  93:      * JWT; el try/catch del filtro responde 401 (no 500).
  96:     void getProjects_conTokenManipulado_devuelve401() throws Exception {
  102:         mockMvc.perform(get("/projects").header("Authorization", "Bearer " + manipulado))

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>28s</sub>

### `rg`

**GetMapping\\("/projects/\\{id\\}/summary"\\)|ProjectSummaryResponse|resumen\_cuentaEstadosYTareasVencidas|getResumen\_proyecto**

`"GetMapping\("/projects/\{id\}/summary"\)|ProjectSummaryResponse|resumen_cuentaEstadosYTareasVencidas|getResumen_proyecto" in *.java`

<details>
<summary>18 matches</summary>

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:4:import com.taskflow.dto.ProjectSummaryResponse;
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:38:    void getResumen_proyectoExistente_devuelve200ConCadaCampo() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:42:                .thenReturn(new ProjectSummaryResponse(2L, "App Móvil", 4,
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:57:    void getResumen_proyectoInexistente_devuelve404() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java:3:import com.taskflow.dto.ProjectSummaryResponse;
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java:45:    void resumen_cuentaEstadosYTareasVencidas() throws TaskValidationException {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java:56:        assertEquals(new ProjectSummaryResponse(2L, "App Móvil", 4, porEstado, 1),
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java:68:        assertEquals(new ProjectSummaryResponse(2L, "App Móvil", 0, porEstado, 0),
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\ProjectService.java:4:import com.taskflow.dto.ProjectSummaryResponse;
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\ProjectService.java:69:    public ProjectSummaryResponse resumen(Project proyecto) {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\dto\ProjectSummaryResponse.java:7:public record ProjectSummaryResponse(
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\mapper\ProjectMapper.java:3:import com.taskflow.dto.ProjectSummaryResponse;
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\mapper\ProjectMapper.java:30:    public static ProjectSummaryResponse aResumen(Long projectId, String projectName, long totalTasks,
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\mapper\ProjectMapper.java:32:        return new ProjectSummaryResponse(projectId, projectName, totalTasks, byStatus, overdue);
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\ProjectController.java:5:import com.taskflow.dto.ProjectSummaryResponse;
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\ProjectController.java:93:    @GetMapping("/projects/{id}/summary")
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\ProjectController.java:94:    public ProjectSummaryResponse getResumen(@PathVariable("id") Long id) {

[cost: 1% used · $0.30 left]
```

</details>


---

<sub>31s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\main\\java\\com\\taskflow\\config\\SecurityConfig.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\config\SecurityConfig.java`

<details>
<summary>165 lines</summary>

```
package com.taskflow.config;

import com.taskflow.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * SecurityConfig — la configuración de seguridad de la API. Reemplaza CADA default de
 * spring-boot-starter-security:
 *   - la SecurityFilterChain por defecto -> nuestra chain con lambda DSL (moderna: el
 *     WebSecurityConfigurerAdapter MURIÓ en Spring Security 6, los tutoriales viejos no compilan);
 *   - el usuario en memoria -> la tabla users (vía JpaUserDetailsService);
 *   - Basic Auth -> JWT stateless (nuestro JwtAuthenticationFilter).
 *
 * @EnableMethodSecurity habilita @PreAuthorize (la regla de owner en el DELETE de proyectos).
 * Decisión de diseño: reglas por URL para lo GRUESO (aquí) + UN @PreAuthorize para lo DATA-DRIVEN.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /**
     * La SecurityFilterChain. ORDEN de los matchers: de lo específico a lo general, y
     * anyRequest().authenticated() SIEMPRE al final (declararlo antes de un permitAll ->
     * IllegalStateException y la app NI ARRANCA).
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF deshabilitado: protege apps con SESIÓN/cookies (un atacante forja requests que
                // viajan con tu cookie). Con token en header no hay cookie que forjar. En una app
                // server-side con sesión NO se deshabilita.
                .csrf(csrf -> csrf.disable())
                // CORS ANTES que todo lo demas: sin esto, un frontend servido en otro origen
                // (localhost:5173, :3000, :4200...) ni siquiera llega. El navegador manda primero
                // un OPTIONS de preflight, ese OPTIONS no lleva token, cae en
                // anyRequest().authenticated() -> 401, y el navegador cancela la peticion real.
                // El sintoma que ve quien programa el front es un error de CORS que no menciona
                // autenticacion por ningun lado. Con .cors(), Spring Security atiende el preflight
                // ANTES de la cadena de autenticacion.
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        // ERROR primero, y no es un detalle: cuando Spring no encuentra un handler
                        // responde 404 y REENVIA a /error. Ese reenvio vuelve a pasar por esta cadena,
                        // /error no estaba permitido, y el resultado era un 401 "No autenticado" para
                        // CUALQUIER ruta mal escrita. Quien se equivocaba en una letra de la URL se
                        // ponia a arreglar su login, que no era el problema. Permitiendo el dispatch
                        // de ERROR, el codigo real (404) llega intacto al cliente.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // La UI estática (index.html, register.html,
                        // projects.html, project.html, help.html y sus css/js), que vive
                        // en src/main/resources/static/. Sin esta línea, anyRequest()
                        // .authenticated() devuelve 401 hasta para "/" y el navegador no
                        // llega ni a pintar el login: la UI no se puede servir desde aquí.
                        // Solo GET, y solo la raíz o rutas con extensión — el API no usa
                        // extensiones, así que no hay forma de que choquen.
                        .requestMatchers(HttpMethod.GET,
                                "/", "/*.html", "/css/**", "/js/**", "/favicon.ico").permitAll()
                        // Público: login/registro y las herramientas de doc/consola.
                        .requestMatchers("/auth/**").permitAll()
                        // /info: metadatos del servicio (nombre + versión) — PÚBLICO para el smoke
                        // test de un despliegue (curl http://<host>:8080/info). Sin esta línea
                        // heredaría anyRequest().authenticated() -> 401 sin token, y el smoke test
                        // no podría distinguir "no desplegado" de "desplegado y pidiendo login".
                        .requestMatchers("/info").permitAll()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()
                        // Todo lo demás exige autenticación (sin token -> 401).
                        .anyRequest().authenticated())
                // Stateless: el servidor no guarda sesión; cada request se autoexplica con su token.
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Sin este entry point, el anónimo recibiría 403; lo forzamos a 401 JSON (la
                // distinción 401 vs 403 depende de esto).
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint(restAuthenticationEntryPoint())
                        .accessDeniedHandler(restAccessDeniedHandler()))
                // La consola H2 se pinta en un <frame>: permitir same-origin para que no salga en blanco.
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                // Nuestro filtro JWT ANTES del de user/password: si hay Bearer válido, ya deja autenticado.
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * CORS para frontends servidos en otro origen. Origen abierto A PROPOSITO: cada frontend corre en
     * su propio puerto (Vite 5173, CRA 3000, Angular 4200...) y mantener una lista de orígenes
     * sería pelearse con ella a cada cambio.
     *
     * allowCredentials queda en FALSE, y por eso "*" es admisible: el token viaja en la cabecera
     * Authorization, no en una cookie. Si algun dia se pasara a cookies, "*" dejaria de estar
     * permitido por la propia especificacion y habria que enumerar los origenes.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(List.of("*"));
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        cfg.setAllowCredentials(false);
        cfg.setMaxAge(3600L);   // el navegador cachea el preflight una hora
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    /** BCrypt: salt automático + factor de costo. El mismo password da hashes DISTINTOS -> matches(). */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * AuthenticationManager: Spring lo arma a partir de los
     * beans presentes (nuestro UserDetailsService + PasswordEncoder) en un DaoAuthenticationProvider.
     * Lo usa AuthService.login para verificar credenciales.
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    /**
     * Entry point: responde 401 JSON cuando un request SIN autenticación toca un endpoint
     * protegido. "No sé quién eres" -> 401 (autenticación), distinto del 403 (autorización).
     */
    @Bean
    public AuthenticationEntryPoint restAuthenticationEntryPoint() {
        return (request, response, authException) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"status\":401,\"message\":\"No autenticado: falta un token válido.\"}");
        };
    }

    /**
     * Access denied handler: 403 JSON cuando un usuario AUTENTICADO no tiene permiso
     * (la regla @PreAuthorize del owner al borrar un proyecto ajeno). Distinto del 401.
     */
    @Bean
    public AccessDeniedHandler restAccessDeniedHandler() {
        return (request, response, ex) -> {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"status\":403,\"message\":\"Sin permiso para esta operación.\"}");
        };
    }
}


[cost: 2% used · $0.30 left]
```

</details>


---

<sub>31s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\test\\java\\com\\taskflow\\integration\\SecurityRulesTest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\integration\SecurityRulesTest.java`

<details>
<summary>95 lines</summary>

```
package com.taskflow.integration;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SecurityRulesTest — INTEGRACIÓN: la seguridad se prueba DONDE VIVE (decisión de diseño: el
 * slice NO prueba seguridad — la prueba el contexto completo con token real). Patrón: TOKEN
 * REAL en el setup (login vía MockMvc contra los usuarios semilla) con el helper tokenDe. NO se usa
 * @WithMockUser porque brincaría el filtro JWT, justo la pieza que se quiere probar.
 *
 * Cierra la tabla 401 vs 403 con evidencia (sin token 401; con token 200; luis no-owner 403; owner/admin
 * 204), más un parametrizado de rutas protegidas sin token.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    /** Helper: login real contra un usuario semilla; devuelve su JWT. */
    private String tokenDe(String username, String password) throws Exception {
        String body = """
                { "username": "%s", "password": "%s" }
                """.formatted(username, password);
        String json = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.token");
    }

    /**
     * Rutas protegidas SIN token -> 401, en un solo parametrizado. Cada ruta
     * es un test independiente en el reporte; añadir una ruta protegida = añadir un string, no un método.
     */
    @ParameterizedTest(name = "GET {0} sin token → 401")
    @ValueSource(strings = {"/projects", "/tasks", "/projects/1/tasks"})
    void rutaProtegida_sinToken_devuelve401(String ruta) throws Exception {
        mockMvc.perform(get(ruta))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getProjects_conTokenDeAna_devuelve200() throws Exception {
        String token = tokenDe("ana", "ana123");
        mockMvc.perform(get("/projects").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void deleteProject_comoLuisNoOwner_devuelve403() throws Exception {
        // luis (USER) no es owner del proyecto 1 (es de ana) ni ADMIN -> 403 (NO 401: la API sabe quién es).
        String token = tokenDe("luis", "luis123");
        mockMvc.perform(delete("/projects/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteProject_comoAnaOwner_devuelve204() throws Exception {
        String token = tokenDe("ana", "ana123");
        mockMvc.perform(delete("/projects/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteProject_comoAdmin_devuelve204() throws Exception {
        String token = tokenDe("admin", "admin123");
        mockMvc.perform(delete("/projects/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    /**
     * Token MANIPULADO: se altera un carácter de la firma. El parser lanza DENTRO del filtro
     * JWT; el try/catch del filtro responde 401 (no 500).
     */
    @Test
    void getProjects_conTokenManipulado_devuelve401() throws Exception {
        String token = tokenDe("ana", "ana123");
        String[] parts = token.split("\\.");
        char[] firma = parts[2].toCharArray();
        firma[0] = (firma[0] == 'A') ? 'B' : 'A';
        String manipulado = parts[0] + "." + parts[1] + "." + new String(firma);
        mockMvc.perform(get("/projects").header("Authorization", "Bearer " + manipulado))
                .andExpect(status().isUnauthorized());
    }
}


[cost: 2% used · $0.30 left]
```

</details>


---

<sub>31s</sub>

### `view`

**view the file at C:\\Users\\ricar\\taskflow-copilot-ricardoreyesocon\\src\\test\\java\\com\\taskflow\\slice\\ProjectControllerTest.java.**

`C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectControllerTest.java`

<details>
<summary>122 lines</summary>

```
package com.taskflow.slice;

import com.taskflow.controller.ProjectController;
import com.taskflow.exception.TaskValidationException;
import com.taskflow.model.Priority;
import com.taskflow.model.Project;
import com.taskflow.model.Task;
import com.taskflow.model.TaskStatus;
import com.taskflow.security.JwtAuthenticationFilter;
import com.taskflow.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ProjectControllerTest — SLICE web. MISMO tratamiento que TaskControllerTest:
 * @WebMvcTest + @MockitoBean del service + addFilters=false + @MockitoBean del filtro JWT.
 *
 * La seguridad (owner/ADMIN en el DELETE, 401/403) NO se prueba aquí: vive en integration/SecurityRulesTest
 * con token real. En el slice solo se verifica el CONTRATO web (200/201/400/404 + JSON).
 *
 * Nota del principal: createProject lee el username del Authentication; con
 * addFilters=false NO corre el filtro de seguridad que normalmente puebla request.getUserPrincipal(),
 * así que aquí se inyecta el principal directo en el request con .principal(...). (@WithMockUser sería
 * la alternativa cuando se quiere method security en el slice; aquí se elige addFilters=false y la
 * seguridad se deja a integration/.)
 */
@WebMvcTest(ProjectController.class)
@AutoConfigureMockMvc(addFilters = false)
class ProjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @MockitoBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    // ==================== GET ====================

    @Test
    void getProjects_retorna200YLista() throws Exception {
        when(projectService.listar()).thenReturn(List.of(
                new Project(1L, "Plataforma", "d", 1L, null),
                new Project(2L, "App Móvil", "d", 2L, null),
                new Project(3L, "Legacy", "d", 1L, null)));

        mockMvc.perform(get("/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void getProject_inexistente_retorna404() throws Exception {
        when(projectService.buscarPorId(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/projects/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getTareasDeProyecto_conTareas_retorna200() throws Exception {
        when(projectService.buscarPorId(1L)).thenReturn(Optional.of(new Project(1L, "P", "d", 1L, null)));
        when(projectService.tareasDe(1L)).thenReturn(List.of(
                tarea(1L, "T-1"), tarea(2L, "T-2")));

        mockMvc.perform(get("/projects/1/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    // ==================== Escritura ====================

    @Test
    void postProject_valido_devuelve201ConLocation() throws Exception {
        // authentication.getName() = "ana" (lo pone .principal(...)). El service resuelve el ownerId.
        Authentication ana = new UsernamePasswordAuthenticationToken("ana", null, List.of());
        when(projectService.crear(any(), eq("ana")))
                .thenReturn(new Project(5L, "Nuevo proyecto de prueba", "Creado desde el test", 1L, null));

        String body = """
                {
                  "name": "Nuevo proyecto de prueba",
                  "description": "Creado desde el test"
                }
                """;

        mockMvc.perform(post("/projects")
                        .principal(ana)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/projects/\\d+")))
                .andExpect(jsonPath("$.name").value("Nuevo proyecto de prueba"))
                .andExpect(jsonPath("$.ownerId").value(1));
    }

    @Test
    void postProject_nombreEnBlanco_devuelve400ConDetalleDeCampo() throws Exception {
        // @Valid falla ANTES del cuerpo del controller: el detalle por campo del advice menciona "name".
        String body = """
                { "name": "", "description": "sin nombre" }
                """;

        mockMvc.perform(post("/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(containsString("name")));
    }

    private Task tarea(Long id, String title) {
        try {
            return new Task(id, title, "desc", TaskStatus.TODO, Priority.MED, 1L, 1L, null);
        } catch (TaskValidationException e) {
            throw new IllegalStateException("dato de prueba inválido", e);
        }
    }
}


[cost: 2% used · $0.30 left]
```

</details>


---

<sub>33s</sub>

### `rg`

**@GetMapping\\("/projects/\\{id\\}/summary"\\)|public ProjectSummaryResponse getResumen|public ProjectSummaryResponse resumen|addFilters = false|void getResumen\_|void resumen\_**

`"@GetMapping\("/projects/\{id\}/summary"\)|public ProjectSummaryResponse getResumen|public ProjectSummaryResponse resumen|addFilters = false|void getResumen_|void resumen_" in *.java (src)`

<details>
<summary>13 matches</summary>

```
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java:45:    void resumen_cuentaEstadosYTareasVencidas() throws TaskValidationException {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\unit\ProjectSummaryServiceTest.java:61:    void resumen_sinTareas_devuelveTodosLosEstadosEnCero() {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectControllerTest.java:49:@AutoConfigureMockMvc(addFilters = false)
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:25:@AutoConfigureMockMvc(addFilters = false)
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:38:    void getResumen_proyectoExistente_devuelve200ConCadaCampo() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\ProjectSummaryControllerTest.java:57:    void getResumen_proyectoInexistente_devuelve404() throws Exception {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\TaskControllerTest.java:50: *   3. @AutoConfigureMockMvc(addFilters = false) -> la seguridad NO se prueba en el slice: se prueba
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\TaskControllerTest.java:60: * Aquí no hay token: ningún filtro lo exige (addFilters = false).
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\test\java\com\taskflow\slice\TaskControllerTest.java:63:@AutoConfigureMockMvc(addFilters = false)
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\service\ProjectService.java:69:    public ProjectSummaryResponse resumen(Project proyecto) {
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\ProjectController.java:93:    @GetMapping("/projects/{id}/summary")
C:\Users\ricar\taskflow-copilot-ricardoreyesocon\src\main\java\com\taskflow\controller\ProjectController.java:94:    public ProjectSummaryResponse getResumen(@PathVariable("id") Long id) {

[cost: 2% used · $0.30 left]
```

</details>


---

<sub>45s</sub>

### Copilot

| # | Gravedad | Archivo:línea | Punto de la checklist | Qué pasa | Qué harías |
|---|---|---|---|---|---|
| 1 | Sugerencia | `ProjectSummaryControllerTest.java:25` | 7. Tests | El slice desactiva los filtros y `SecurityRulesTest` no incluye esta ruta. El código parece respetar la seguridad global, pero no hay prueba específica de los requisitos de acceso. | Añadir `/projects/1/summary` al test parametrizado sin token y probar con un usuario autenticado que no sea dueño. |

**Casos sin test**
- `GET /projects/{id}/summary` sin token devuelve 401.
- Un usuario autenticado que no es dueño puede consultar el resumen.

Veredicto: APROBADO

---

<sub>Generated by [GitHub Copilot CLI](https://github.com/features/copilot/cli)</sub>
