# Arquitectura de TaskFlow

Esta guía presenta la estructura de la API y sigue una petición real para mostrar cómo colaboran
sus capas. La aplicación arranca desde `src/main/java/com/taskflow/TaskflowApiApplication.java`;
el código de producción está bajo `src/main/java/com/taskflow/` y las pruebas bajo
`src/test/java/com/taskflow/`.

## Capas y paquetes

La dirección habitual de una petición es **controller → service → repository → base de datos**.
El modelo de dominio contiene las reglas que deben mantenerse aunque cambie la forma de acceder a
la aplicación; los DTOs y mappers forman la frontera entre HTTP y ese modelo.

| Paquete | Responsabilidad |
|---|---|
| `com.taskflow.controller` | Endpoints HTTP, validación de entrada, códigos de respuesta y delegación. Por ejemplo, `TaskController` y `ProjectController`. |
| `com.taskflow.dto` | Contratos de entrada y salida; las solicitudes aplican validaciones de forma. La API devuelve DTOs, no entidades. |
| `com.taskflow.mapper` | Conversión explícita entre DTOs y dominio. `TaskMapper` también dirige la creación por la factory de `Task`. |
| `com.taskflow.service` | Casos de uso y coordinación de repositorios y dominio. Por ejemplo, `TaskService` y `ProjectService`. |
| `com.taskflow.model` | Entidades y comportamiento del dominio: `Task`, `Project`, `User` y enums como `TaskStatus`, `Priority` y `Role`. |
| `com.taskflow.repository` | Interfaces de Spring Data JPA, como `TaskRepository`, que proporcionan operaciones de persistencia y consultas derivadas. |
| `com.taskflow.security` y `com.taskflow.config` | Validación de JWT y configuración de la cadena de filtros, permisos, CORS y servicios de autenticación. |
| `com.taskflow.exception` y `com.taskflow.advice` | Excepciones de la aplicación y su conversión centralizada a respuestas HTTP mediante `GlobalExceptionHandler`. |

## Recorrido de `POST /projects/{projectId}/tasks`

La petición lleva un `TaskRequest` JSON y el identificador del proyecto en la ruta. El cliente no
elige el estado inicial ni el proyecto en el cuerpo: la tarea nace en `TODO` y el `projectId` se
toma del path.

1. **Seguridad antes del controlador.** La petición atraviesa la cadena configurada en
   `src/main/java/com/taskflow/config/SecurityConfig.java`. Esta ruta no es pública, así que requiere
   `Authorization: Bearer <token>`. `JwtAuthenticationFilter` extrae y valida el token mediante
   `JwtService`, carga al usuario y establece su autenticación en el contexto de Spring Security.
   Si no hay una autenticación válida, la cadena responde `401`; el método del controlador no se
   ejecuta.
2. **Controlador y validación de forma.** `TaskController.createTask` en
   `src/main/java/com/taskflow/controller/TaskController.java` recibe `projectId` y el cuerpo con
   `@Valid`. Spring valida `TaskRequest` de
   `src/main/java/com/taskflow/dto/TaskRequest.java` (por ejemplo, título y prioridad obligatorios).
   Si la validación falla, `GlobalExceptionHandler` convierte el error en `400`.
3. **Comprobación del proyecto.** El controlador llama a `ProjectService.buscarPorId` para asegurar
   que el proyecto existe. Si no existe, lanza `ProjectNotFoundException`; el advice la traduce a
   `404`. Esta comprobación también evita asociar una tarea a un proyecto inexistente.
4. **Creación del dominio.** El controlador delega en `TaskService.crear`, pasando el DTO y el
   `projectId` de la ruta. `TaskMapper.aEntidadNueva` convierte la solicitud llamando a
   `Task.crear`. La factory aplica las reglas de creación y establece el estado inicial `TODO`.
5. **Persistencia.** `TaskService` llama a `TaskRepository.save`. `TaskRepository`, definido en
   `src/main/java/com/taskflow/repository/TaskRepository.java`, extiende `JpaRepository`; Spring Data
   implementa el contrato y JPA/Hibernate persiste la entidad `Task` en la tabla `tasks`. El
   identificador se genera en la base de datos (`IDENTITY`) y `projectId` se guarda en
   `project_id`.
6. **Respuesta.** El controlador mapea la entidad a `TaskResponse` mediante `TaskMapper.aResponse`
   y responde `201 Created`, con `Location` apuntando a `/tasks/{id}`. La entidad no se expone
   directamente como respuesta.

## Dónde viven las reglas de negocio

Las reglas propias de una tarea están principalmente en `Task`, en
`src/main/java/com/taskflow/model/Task.java`. Su factory `Task.crear` valida, entre otras cosas,
que la fecha límite no esté en el pasado al crear y fija `TODO`; el constructor de rehidratación
permite cargar tareas vencidas existentes. `Task.setStatus` impide pasar a `DONE` sin responsable,
y `Task.estaVencida` calcula si una tarea está vencida.

La capa de servicio coordina esas reglas, no debería duplicarlas: `TaskService` utiliza el mapper
y el dominio al crear; para cambios de estado captura `TaskValidationException` y la traduce a
`TaskStateException`. `GlobalExceptionHandler`, en
`src/main/java/com/taskflow/advice/GlobalExceptionHandler.java`, asigna los códigos HTTP: los
errores de validación de creación son `400` y una transición de estado prohibida es `422`.
Las anotaciones de Bean Validation de los DTOs comprueban la forma de la petición en la frontera
HTTP; no reemplazan las invariantes del dominio.

## Seguridad con JWT

`SecurityConfig`, en `src/main/java/com/taskflow/config/SecurityConfig.java`, define las rutas
públicas —entre ellas `/auth/**`— y exige autenticación para las demás. La política es stateless:
el servidor no conserva una sesión entre peticiones. El filtro JWT está antes del filtro de
autenticación de usuario y contraseña.

El inicio de sesión llega a `AuthController` y `AuthService`. `AuthService` delega la comprobación
de credenciales al `AuthenticationManager`; `JpaUserDetailsService` carga el usuario y sus
autoridades desde la base de datos. Si las credenciales son correctas, `JwtService` crea un token
firmado, con el nombre de usuario como subject y una fecha de expiración. El endpoint responde el
token; el cliente lo envía después en la cabecera `Authorization: Bearer <token>`.

En cada petición protegida, `JwtAuthenticationFilter` verifica el token y carga de nuevo al
usuario mediante `JpaUserDetailsService`. Si el token es válido, coloca la autenticación y sus
roles en el contexto de seguridad para que la autorización de la petición pueda usarlos. Un token
ausente o inválido produce `401`; un usuario autenticado sin permiso produce `403`. Por ejemplo,
la regla para borrar proyectos combina `@PreAuthorize` con `ProjectSecurity` y permite al dueño
del proyecto o a un administrador.

## Organización de los tests

Las pruebas se agrupan por nivel dentro de `src/test/java/com/taskflow/`:

| Paquete | Qué comprueba | Ejemplos |
|---|---|---|
| `unit` | Lógica aislada, normalmente con JUnit y Mockito, sin levantar Spring. | `TaskServiceTest` en `src/test/java/com/taskflow/unit/TaskServiceTest.java` y `TaskValidationTest` en `src/test/java/com/taskflow/unit/TaskValidationTest.java`. |
| `slice` | Una parte del contexto de Spring: web con `@WebMvcTest` o persistencia con `@DataJpaTest`. | `TaskControllerTest` en `src/test/java/com/taskflow/slice/TaskControllerTest.java` y `TaskRepositoryTest` en `src/test/java/com/taskflow/slice/TaskRepositoryTest.java`. |
| `integration` | El flujo entre varias capas con `@SpringBootTest`, incluyendo seguridad y persistencia cuando corresponde. | `FlujoCompletoE2ETest` en `src/test/java/com/taskflow/integration/FlujoCompletoE2ETest.java` y `SecurityRulesTest` en `src/test/java/com/taskflow/integration/SecurityRulesTest.java`. |

La ejecución habitual es `mvn -q test`. La prueba `TaskRepositoryPostgresIT`, en
`src/test/java/com/taskflow/integration/TaskRepositoryPostgresIT.java`, es una prueba adicional
contra PostgreSQL mediante Testcontainers: requiere Docker y se activa explícitamente con
`-Ddocker.tests=true`; no forma parte de la suite habitual.
