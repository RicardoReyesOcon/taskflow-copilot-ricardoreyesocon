- Archivo: `src/main/java/com/taskflow/service/TaskService.java` (método `reasignar`, alrededor de línea 91)

- Comentario: Con open-in-view: false, la tarea encontrada por el controller está separada de la sesión y save fusiona todo su estado, sin @Version. Si un PATCH de estado guarda DONE después de esa lectura y antes de este save, se vuelve a persistir el estado anterior: la reasignación reabre la tarea y sobrescribe la finalización. Actualiza únicamente assignee_id mediante una operación atómica condicionada a que el estado siga siendo distinto de DONE, y devuelve 422 si ya se terminó.

