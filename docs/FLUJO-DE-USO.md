# Flujo de uso de la API de la biblioteca

Guía de qué se registra primero, qué depende de qué, y qué errores aparecen cuando se hace en el orden equivocado.

Todos los endpoints (salvo `auth/login`, `auth/refresh-token` y `auth/logout`) requieren JWT. Los errores siguen esta convención:

| Código | Cuándo ocurre |
|--------|---------------|
| 400 | Datos inválidos o regla de entrada incumplida (por ejemplo, plazo mayor al permitido). |
| 401 | Sin token, token vencido o credenciales inválidas. |
| 403 | El rol no tiene permiso, o el usuario debe cambiar su contraseña (`PASSWORD_CHANGE_REQUIRED`). |
| 404 | Un id referenciado no existe. |
| 409 | La operación no es válida en el estado actual (por ejemplo, ejemplar no disponible). |
| 423 | Cuenta bloqueada por intentos fallidos de login. |

---

## 1. Qué depende de qué

```mermaid
flowchart TD
    FAC[Facultad] --> CAR[Carrera]
    CAR -.opcional.-> USR[Usuario]
    CAT[Categoría] --> LIB[Libro]
    AUT[Autor] --> LIB
    PUB[Editorial] -.opcional.-> LIB
    LIB --> COP[Ejemplar]
    LOC[Ubicación] -.opcional.-> COP
    POL[Política de préstamo<br/>por rol] -.reglas.-> PRE
    USR --> PRE[Préstamo]
    COP --> PRE
    LIB --> RES[Reserva]
    USR --> RES
    PRE --> MUL[Multa]
```

Línea continua: obligatorio. Línea punteada: opcional.
`Examen` es independiente: no se relaciona con ningún otro módulo.

---

## 2. Orden correcto para dejar el sistema listo (una sola vez)

| Paso | Qué hacer | Endpoint | Notas |
|------|-----------|----------|-------|
| 1 | Iniciar sesión como ADMIN | `POST /auth/login` | Usuarios de prueba: `admin@library.com / admin123`. |
| 2 | Revisar las políticas de préstamo | `GET /loan-policies`, `PUT /loan-policies/{id}` | Ya hay una por rol (STUDENT, TEACHER, STAFF). Ajusta días, cupo, renovaciones y multa por día. |
| 3 | Crear facultades | `POST /faculties` | Código y nombre únicos. |
| 4 | Crear carreras | `POST /careers` | Requiere `facultyId`. |
| 5 | Crear categorías | `POST /categories` | Obligatoria para un libro. |
| 6 | Crear autores | `POST /authors` | Obligatorio para un libro. |
| 7 | Crear editoriales (opcional) | `POST /publishers` | Se asigna con `publisherId`. |
| 8 | Crear ubicaciones (opcional) | `POST /locations` | Por ejemplo "Estante A1". Se asigna con `locationId`. |
| 9 | Crear libros | `POST /books` | Requiere `authorId` y `categoryId`. `coAuthorIds` y `publisherId` son opcionales. |
| 10 | Crear ejemplares | `POST /book-copies` | Requiere `bookId`. El `code` es único. Sin ejemplares el libro no se puede prestar. |
| 11 | Crear usuarios | `POST /users` | `careerId` es opcional. El usuario deberá cambiar su contraseña en el primer ingreso. |

### Incorrecto en esta etapa

| Qué se intenta | Qué pasa |
|----------------|----------|
| Crear un libro antes de tener autor o categoría | 404, el id no existe. |
| Crear una carrera con una facultad inexistente | 404. |
| Crear un ejemplar con un `code` repetido | 409. |
| Eliminar una facultad que tiene carreras | 409. Primero elimina o mueve las carreras. |
| Eliminar una carrera que tiene usuarios | 409. |
| Eliminar un ejemplar que está prestado | 409. |
| Crear usuarios, facultades o políticas con un rol que no es ADMIN | 403. |

---

## 3. Flujo de un préstamo

### Estados del préstamo

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: el usuario solicita (loans/request o catalog/{id}/request)
    [*] --> PENDING: el bibliotecario presta en mostrador (POST /loans)
    REQUESTED --> PENDING: bibliotecario aprueba
    REQUESTED --> CANCELLED: el usuario o el bibliotecario cancela,<br/>o pasan 48 horas sin aprobar
    PENDING --> OVERDUE: pasa la fecha de vencimiento (cada hora)
    OVERDUE --> PENDING: se renueva
    PENDING --> RETURNED: devolución
    OVERDUE --> RETURNED: devolución (genera multa por atraso)
    PENDING --> LOST: reportar pérdida (genera multa)
    OVERDUE --> LOST: reportar pérdida (genera multa)
    RETURNED --> [*]
    CANCELLED --> [*]
    LOST --> [*]
```

### Camino correcto: el usuario pide un libro

1. El usuario (STUDENT, TEACHER o STAFF) busca en `GET /catalog`.
2. Ve el detalle con `GET /catalog/{id}` y elige un ejemplar disponible.
3. Solicita: `POST /catalog/{bookId}/request` o `POST /loans/request`. El préstamo queda en **REQUESTED**.
4. El bibliotecario ve `GET /loans/requests` y aprueba con `PATCH /loans/{id}/approve`. Pasa a **PENDING** y el ejemplar queda **LOANED**.
5. Al devolver, el bibliotecario usa `PATCH /loans/{id}/return`. El préstamo pasa a **RETURNED** y el ejemplar vuelve a **AVAILABLE**.
6. Si el libro se devolvió tarde, se genera automáticamente una multa por atraso.

Variantes:
- **Préstamo en mostrador:** `POST /loans` (solo staff). Nace directamente en **PENDING**.
- **Renovar:** `PATCH /loans/{id}/renew?days=7`. Respeta el máximo de renovaciones y los días por renovación del rol.
- **Pérdida:** `PATCH /loans/{id}/lost`. Marca el ejemplar como perdido y crea una multa (usa el precio del ejemplar si no envías `amount`).
- **Devolución con daño:** `PATCH /loans/{id}/return-damaged`. Marca el ejemplar como dañado y crea una multa si envías `amount`.

### Qué bloquea un préstamo nuevo

Se valida al solicitar, al aprobar y al prestar en mostrador.

| Regla | Respuesta |
|-------|-----------|
| El ejemplar no está `AVAILABLE` (prestado, perdido, dañado o apartado para otro usuario) | 409 |
| El usuario ya tiene una solicitud o préstamo activo del mismo libro | 409 |
| Otro usuario ya solicitó ese ejemplar y espera aprobación (cada ejemplar admite una sola solicitud pendiente) | 409 |
| El usuario tiene multas pendientes por encima de `maxPendingFine` de su política | 409 |
| El usuario tiene préstamos vencidos | 409 |
| El usuario llegó al máximo de préstamos activos de su política (al solicitar, cuentan también las solicitudes pendientes) | 409 |
| El estado académico del usuario no es `ACTIVE` (licencia, egresado o retirado) | 409 |
| La fecha de vencimiento pedida supera los días de préstamo de su política | 400 |
| El usuario está desactivado | 403 al iniciar sesión |

Al aprobar, si la fecha pedida supera el plazo de la política, el sistema la ajusta al máximo permitido.

### Incorrecto en el flujo de préstamos

| Qué se intenta | Qué pasa |
|----------------|----------|
| Un estudiante llama a `POST /loans` o aprueba préstamos | 403, son endpoints de staff. |
| Aprobar un préstamo que no está en `REQUESTED` | 409 |
| Devolver un préstamo ya devuelto o cancelado | 409 |
| Renovar un préstamo `RETURNED`, `CANCELLED` o `LOST` | 409 |
| Renovar por más días que `renewalDays` de la política | 400 |
| Renovar más veces que `maxRenewals` | 409 |
| Reportar pérdida de un préstamo que no está activo | 409 |
| Reportar pérdida sin `amount` cuando el ejemplar no tiene precio | 400 |
| Un estudiante cancela una solicitud que ya fue aprobada | 409, solo puede cancelar en `REQUESTED`. |
| Un estudiante cancela la solicitud de otro usuario | 409 |

---

## 4. Flujo de reservas

Una reserva sirve cuando **no hay ningún ejemplar disponible**.

También se puede reservar un libro **sin ejemplares registrados todavía**: el alumno entra a la cola y, cuando el bibliotecario registre el primer ejemplar, se aparta automáticamente para el primero de la fila. Solo se bloquea la reserva si el libro tiene ejemplares pero todos están perdidos o dañados.

```mermaid
stateDiagram-v2
    [*] --> WAITING: reservar libro sin ejemplares disponibles
    WAITING --> READY: se libera un ejemplar y es el primero de la cola
    WAITING --> CANCELLED: el usuario o el staff cancela
    READY --> FULFILLED: el usuario solicita ese ejemplar a tiempo
    READY --> EXPIRED: pasan 48 horas sin solicitarlo
    READY --> CANCELLED: el usuario o el staff cancela
    FULFILLED --> [*]
    EXPIRED --> [*]
    CANCELLED --> [*]
```

Camino correcto:
1. `POST /reservations` con `{ "bookId": 1 }`. Queda en **WAITING** con su posición en la cola.
2. Cuando alguien devuelve un ejemplar de ese libro (o se agrega uno nuevo), el sistema lo aparta para el primero de la cola. Pasa a **READY**, el ejemplar queda **RESERVED** y el usuario recibe una notificación.
3. El usuario consulta `GET /reservations/my`, ve el `bookCopyId` apartado y lo solicita con el flujo normal de préstamo. La reserva pasa a **FULFILLED**.
4. Si no lo solicita en 48 horas, la reserva vence y el ejemplar pasa al siguiente de la cola.

Incorrecto:

| Qué se intenta | Qué pasa |
|----------------|----------|
| Reservar un libro que sí tiene ejemplares disponibles | 409, hay que solicitar el préstamo directamente. |
| Reservar dos veces el mismo libro | 409 |
| Reservar un libro que ya tienes prestado o solicitado | 409 |
| Tener más de 3 reservas activas | 409 |
| Reservar con multas pendientes sobre el límite | 409 |
| Pedir con tu usuario un ejemplar apartado para otro | 409, el ejemplar no está disponible. |
| Cancelar la reserva de otro usuario | 409 |

---

## 5. Flujo de multas

Se generan solas en estos casos:

| Origen | Tipo | Monto |
|--------|------|-------|
| Devolución después de la fecha de vencimiento | `OVERDUE` | Días de atraso × `finePerDay` de la política del rol |
| `PATCH /loans/{id}/lost` | `LOST` | `amount` enviado, o el precio del ejemplar |
| `PATCH /loans/{id}/return-damaged` con `amount` | `DAMAGED` | `amount` enviado |
| `POST /fines` (manual, por staff) | `OTHER` u otro | El que indique el staff |

Estados: `PENDING` → `PAID` (`PATCH /fines/{id}/pay`, staff) o `WAIVED` (`PATCH /fines/{id}/waive`, solo ADMIN).

Una multa ya pagada o condonada no se puede volver a pagar ni condonar (409).
Mientras la deuda pendiente supere `maxPendingFine`, el usuario no puede pedir, reservar ni renovar. El usuario consulta su deuda con `GET /fines/my/debt`.

---

## 6. Inicio de sesión y contraseñas

| Situación | Comportamiento |
|-----------|----------------|
| Usuario creado por el ADMIN | Debe cambiar su contraseña en el primer ingreso. Mientras no lo haga, todo responde 403 `PASSWORD_CHANGE_REQUIRED`, salvo `auth/change-password`, `auth/me` y `auth/logout`. |
| ADMIN resetea una contraseña | `PATCH /users/{id}/reset-password`. El usuario queda con cambio obligatorio y se le desbloquea la cuenta. |
| 5 intentos fallidos de login | La cuenta se bloquea 15 minutos (423). |
| Cambiar contraseña | `POST /auth/change-password`. La nueva debe tener al menos 8 caracteres y ser distinta de la actual. |

---

## 7. Qué puede hacer cada rol

| Rol | Puede |
|-----|-------|
| `ADMIN` | Todo, incluida la gestión de usuarios, facultades y carreras, condonar multas y ver la auditoría. |
| `LIBRARIAN` | Gestionar catálogo, ejemplares, préstamos, multas (cobrar), reservas y políticas de préstamo. Ver usuarios y reportes. |
| `STUDENT`, `TEACHER`, `STAFF` | Ver el catálogo, solicitar préstamos, reservar, ver sus préstamos, multas, reservas y notificaciones. |

Cualquier usuario autenticado puede ver sus notificaciones (`/notifications/my`) y consultar `GET /auth/me`.

---

## 8. Tareas automáticas

| Tarea | Frecuencia | Qué hace |
|-------|-----------|----------|
| Marcar vencidos | Cada hora | Los préstamos `PENDING` con fecha vencida pasan a `OVERDUE` y se notifica al usuario. |
| Cancelar solicitudes sin aprobar | Cada hora | Las solicitudes `REQUESTED` de más de 48 horas pasan a `CANCELLED`. |
| Recordatorio de vencimiento | Diario, 08:00 | Avisa a quien tiene préstamos que vencen en los próximos 2 días. |
| Vencer reservas no retiradas | Cada 15 minutos | Las reservas `READY` vencidas pasan a `EXPIRED` y el ejemplar sigue al siguiente de la cola. |

---

## 9. Resumen: secuencia típica de un día

1. El estudiante inicia sesión y busca un libro en el catálogo.
2. Si hay ejemplar disponible, lo solicita. Si no, se reserva.
3. El bibliotecario aprueba la solicitud y entrega el libro.
4. El estudiante recibe un aviso cuando se acerca el vencimiento.
5. Al devolver, el bibliotecario registra la devolución. Si hubo atraso, el sistema genera la multa y el bibliotecario la cobra.
6. Si había una cola de reservas, el ejemplar pasa al siguiente usuario.
7. El administrador revisa el panel (`/reports/dashboard`) y exporta los reportes en CSV.

## Libros digitales (PDF)

- ADMIN/LIBRARIAN adjuntan un PDF al libro (POST /api/v1/books/{id}/digital, multipart `file` + `allowDownload`). Se valida que sea PDF real y el tamaño máximo (`MAX_UPLOAD_MB`, 50 por defecto). Se guarda en el servidor (`DIGITAL_STORAGE_PATH`, por defecto `./storage/digital`) con nombre UUID.
- Cualquier usuario autenticado lee en línea: `GET /api/v1/books/{id}/digital/file`. No hay enlaces públicos.
- La descarga (`GET .../digital/download`) solo se permite si el libro tiene `allowDownload=true` o si el usuario es personal. Se cambia con `PATCH .../digital/settings`.
- Un libro digital puede no tener ejemplares físicos. El catálogo se filtra con `digital=true`.
- Reportes: `GET /api/v1/reports/top-digital` y KPIs del dashboard (`digitalBooks`, `digitalReadsLast30Days`).
- El modo solo lectura es una medida de uso, no protección contra copia.
