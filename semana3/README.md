# Proyecto final · Semana 3 · GitHub Copilot

**Alumno:** `José Ricardo Reyes Ocon` · **Usuario de GitHub:** `ricardoreyesocon`

## 1. Qué construí

| [X] | `PATCH /tasks/{id}/assignee` — cambiar el responsable | [`specs/assignee.md`](../specs/assignee.md) |


## 2. El pull request

- **URL del PR (mergeado):** `https://github.com/RicardoReyesOcon/taskflow-copilot-ricardoreyesocon/pull/5`
- **Commit del merge en `main`:** `2926b69 (HEAD -> main, origin/main) Merge pull request #5 from RicardoReyesOcon/feature/assignee`
- **Comentarios de Copilot code review:** `1`

## 3. Cómo lo hice

| Rama y spec | `git switch -c feature/assignee` y copié la spec a `specs/assignee` | `git log --oneline main..feature/assignee` (antes del merge) |
| Implementación | `copilot -p "/crear-endpoint-taskflow Implementa la especificación specs/assignee.md. Síguela al pie de la letra: archivos, nombres, reglas y tests. Al terminar corre mvn -q test." --allow-tool=write --allow-tool='shell(mvn:*)' --max-ai-credits 30 --share semana3\sesion-implementacion.md --disable-mcp-server taskflow --disable-mcp-server playwright"` con `gpt-6-luna` | `semana3/sesion-implementacion.md` (tiene la línea `Skill "crear-endpoint-taskflow" loaded successfully`) |
| Revisión | agente `revisor` sobre `semana3/proyecto-final.diff` | `semana3/revision.md` (termina con `Veredicto:CAMBIOS PEDIDOS`) |
| Tests | `mvn test` en verde | `Tests run: 84, Failures: 0, Errors: 0, Skipped: 0` |
| Comprobación REST | `verificar.ps1` con `casos-assignee.ps1` | sección 5 de este documento |
| Code review | Copilot en el PR | la pestaña *Files changed* del PR |

## 4. Qué hizo el agente y qué corregí yo

| 1 | `| En `src/main/java/com/taskflow/service/TaskService.java` (`reasignar`), leía la entidad completa desde el controller y llamaba a `repository.save(tarea)` sin `@Version` y con `open-in-view: false`, permitiendo sobrescribir el estado `DONE` si otro PATCH completaba la tarea concurrentemente | Copilot code review (PR en PF-6) | Se reemplazó por una actualización atómica condicionada a que el estado sea distinto de `DONE` (`assignee_id`), devolviendo HTTP 422 si ya terminó y manteniendo HTTP 404 si el ID no existe (aplicado con `copilot -p` en PF-6) |` |

| 2 | En `src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java` (líneas 33 y 91), faltaban cobertura de `{"assigneeId":0}` (esperando 400) y prueba de 401 sin token dentro del slice (aunque ambos fueron marcados solo como `Sugerencia`, sin hallazgos `Bloquea` ni `Corregir`) | Agente local `revisor` (`semana3/revision.md` en PF-3) | No se aplicaron cambios en PF-4 por tratarse únicamente de dos filas `Sugerencia` opcionales (0 hallazgos `Bloquea` o `Corregir`); el caso de 401 sin token quedó cubierto en las pruebas REST de `verificar.ps1` (PF-5) |

**Lo que el agente hizo bien a la primera** (una o dos líneas): 
| Endpoint HTTP `PATCH /tasks/{id}/assignee` en `src/main/java/com/taskflow/controller/TaskController.java` 
| Modelo y estado de dominio de `Task` (`src/main/java/com/taskflow/model/Task.java`) y DTOs de petición/respuesta de reasignación 
| Pruebas unitarias y slice de la feature (`src/test/java/com/taskflow/slice/ReasignarTareaControllerTest.java` y pruebas de servicio agregadas en la rama) 
| Integración de casos REST en `.github/skills/verificar-taskflow/verificar.ps1` mediante `casos-assignee.ps1` 

## 5. Comprobaciones REST

URL de la app: http://127.0.0.1:8080
Empaquetando con Maven (mvn -q package -DskipTests), tarda unos segundos...
App arrancando (PID 7060). Esperando a que /info responda...
App lista en 41 s.
[OK]    GET /tasks/overdue devuelve solo la tarea 7
[OK]    GET /tasks/unassigned devuelve las tareas 4 y 6
[OK]    GET /projects/1/summary
[OK]    GET /projects/2/summary
[OK]    GET /projects/3/summary
[OK]    GET /projects/99/summary responde 404
[OK]    GET /projects/1/summary sin token responde 401
[OK]    PATCH /tasks/4/assignee asigna a luis
[OK]    GET /tasks/4 conserva el responsable nuevo
[OK]    PATCH /tasks/4/status a DONE ahora responde 200
[OK]    PATCH /tasks/2/assignee (DONE) responde 422
[OK]    PATCH /tasks/99/assignee responde 404
[OK]    PATCH /tasks/6/assignee con {} responde 400 y nombra assigneeId
[OK]    PATCH /tasks/6/assignee con 0 responde 400
[OK]    PATCH /tasks/6/assignee sin token responde 401
App detenida (PID 7060).
[OK]    App apagada: el puerto 8080 ya no responde
RESULTADO: 16/16 OK

## 6. Créditos de la semana

| Usados en diciembre según github.com (incluye semanas anteriores si usaste Copilot antes) | `293.61 credits` |
| Implementación con la skill (`AI Credits` del PF-2) | `1.05` |
| Revisión del `revisor` (`AI Credits` del PF-3) | `0.39` |
| Correcciones del PF-4 y del PF-6, si hubo (`AI Credits`) | `1.46` |
