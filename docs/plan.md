# agent-office — plan de desarrollo v1

Dec 15, 2026 · @Pere

## Resumen y decisiones cerradas

agent-office es un panel web que muestra en directo lo que hace Claude Code, como una oficina isométrica en pixel-art: el orquestador en su despacho, los subagentes trabajando en la sala común y los que están libres en la cafetería. Es un proyecto de portfolio open source, desplegado en el homelab.

| Tema | Decisión |
| --- | --- |
| Repo | `agent-office`, monorepo público (`backend/`, `frontend/`), licencia MIT |
| Idioma | Interfaz, código, commits y README en inglés |
| Backend | Java 25, Spring Boot 4.2, arquitectura hexagonal, Postgres propio + Flyway |
| Tiempo real | SSE (Server-Sent Events) del servidor al navegador |
| Front | Svelte + Vite (sin SvelteKit), compilado y servido como estático por Spring |
| Estilo | Oficina isométrica tipo Habbo, sprites propios en código, 2 direcciones, asientos fijos, pasillos fijos |
| Vistas | Una oficina por sesión con selector, que solo muestra las sesiones activas; aviso amarillo si otra sesión pide permiso. Pestaña de métricas aparte |
| Origen de datos | Hooks globales de Claude Code (`~/.claude/settings.json`), asíncronos, con lista de proyectos excluidos |
| Privacidad | Resumen recortado: ruta y comando truncados a \~200 caracteres; nunca contenido de archivos ni prompts completos |
| Proyecto | Nombre del repo git (remote origin); si no hay git, nombre de la carpeta |
| Retención | Eventos en bruto 30 días; métricas agregadas para siempre |
| Métricas | Tokens y coste estimado, tiempo esperándote, fallos de herramientas, uso de subagentes, pico de contexto y compactaciones |
| Seguridad | Login con GitHub OAuth2 + lista de usuarios permitidos; API key por usuario para los hooks (guardada como hash, revocable); datos separados por usuario desde el primer día |
| Acceso | LAN/WireGuard en `office.perecollet.dev`; abrir a público más adelante solo añadiendo Cloudflare Tunnel |
| CI/CD | `main` protegida: solo por PR y con la CI en verde. GitHub Actions construye y publica en GHCR; Watchtower actualiza solo este contenedor |
| Observabilidad | Actuator + `/actuator/prometheus` en red interna para Prometheus/Grafana |
| Tests en PR | Unitarios de dominio (JUnit/Mockito), integración con Testcontainers, ArchUnit |

Fuera de la v1: aprobar permisos desde el panel, alojar a otros usuarios en el homelab, tests de front.

## Arquitectura y modelo de dominio

Un único servicio Spring Boot hexagonal recibe los eventos de los hooks, los guarda, calcula el estado de cada oficina y lo emite por SSE. El front solo dibuja: toda la lógica de quién está en qué sala vive en el dominio, donde se puede testear.

Recorrido de un evento:

1. El hook global (`agent-office-hook.sh`, asíncrono) recorta el evento, le añade un id único, la hora (`occurred_at`) y el proyecto, y lo envía con la API key del usuario. Los envíos pueden llegar desordenados: el orden lo da `occurred_at`.
2. `POST /api/ingest` valida la key, la resuelve a un usuario y rechaza lo que no tenga el formato esperado.
3. El caso de uso `RecordEvent` normaliza el evento, lo guarda (idempotente por id) y actualiza la sesión.
4. `OfficeState` (dominio) decide el estado del orquestador, la sala de cada agente y los bocadillos.
5. El puerto `LiveUpdates` emite `office-updated` por SSE solo a los navegadores de ese usuario y esa sesión. Al reconectar, `Last-Event-ID` recupera lo perdido.
6. Un job nocturno agrega las métricas del día y borra los eventos de más de 30 días.

Estructura del repo:

```
backend/src/main/java/dev/perecollet/agentoffice/
  domain/            solo JDK: sin Spring, JPA ni Lombok
    model/           modelo y reglas
    port/            puertos de salida (interfaces)
  application/       casos de uso: GetAppVersion, RecordEvent, ListSessions, GetOfficeSnapshot, StreamOffice, ComputeMetrics, y uno por acción sobre las API keys
  infrastructure/
    in/web/          ingest, snapshot, SSE, API de métricas y de API keys
    in/security/     OAuth2 con GitHub, filtro de API key
    out/build/       versión de la app (build-info de Maven)
    out/persistence/ JPA + Flyway
    out/sse/         registro de conexiones SSE
    scheduling/      retención y agregación de métricas
    config/          configuración de Spring
frontend/            Svelte + Vite; el build va a backend/.../static
hooks/               script del hook y snippet de settings.json
docs/adr/            decisiones de arquitectura
```

| Entidad | Qué representa | Datos clave |
| --- | --- | --- |
| User | Dueño de los datos, viene de GitHub | githubId, login |
| ApiKey | Credencial de los hooks | prefijo, hash, revokedAt |
| Project | Repo git | userId, nombre |
| Session | Una sesión de Claude Code = una oficina | sessionId, projectId, modelo, estado, inicio/fin |
| AgentRun | Una ejecución de subagente | agentId, tipo, estado, inicio/fin, tokens |
| ToolCall | Un uso de herramienta | toolUseId, herramienta, resumen, ok, duración |
| Event | Evento bruto, 30 días | tipo, payload recortado, timestamp |
| DailyMetric | Agregado por día, proyecto y agente | tokens, coste, espera, fallos, pico de contexto, compactaciones |

| Evento del hook | Efecto en la oficina |
| --- | --- |
| SessionStart | Se crea la oficina; los agentes configurados aparecen en la cafetería |
| UserPromptSubmit | El orquestador pasa a "pensando" |
| PreToolUse de `Agent` | El subagente camina de la cafetería a su mesa |
| PreToolUse de otra herramienta | Bocadillo con herramienta y resumen sobre quien la usa |
| Notification de permiso | Alerta amarilla en el despacho; empieza a contar el tiempo esperándote |
| PostToolUseFailure | Bocadillo en rojo; suma un fallo |
| SubagentStop | El agente pasa por el despacho y vuelve a la cafetería. Con `agent_type` vacío se ignora: es un agente interno de Claude Code, sin SubagentStart |
| PreCompact | Suma una compactación |
| Stop | El orquestador queda esperando tu siguiente mensaje |
| SessionEnd | La oficina se cierra y sale del selector; si se está viendo, sigue en pantalla hasta elegir otra. Sus eventos se guardan para las métricas |

## Flujo de trabajo con Claude Code

Se trabaja por hitos verticales: cada hito acaba con algo funcionando de punta a punta y desplegado. La autonomía de los agentes sube por etapas, a medida que el repo y el flujo de `/feature` demuestran que funcionan.

| Etapa | Hitos | Cómo se trabaja |
| --- | --- | --- |
| Base | Hito 0 | Diriges tú, en una sesión interactiva. Se fijan los patrones que todo lo demás copiará |
| Supervisada | Hitos 1–2 | `/feature <n>` en una sesión nueva por issue, mirando. Las issues sencillas las implementa el implementer; las delicadas, la sesión principal. Se pulen el comando y `CLAUDE.md` con lo que falle |
| Autónoma | Hito 3 en adelante | El orquestador coge issues listas y lanza un implementer por issue, con `/loop` mientras trabajas |

Cadena del modo autónomo (la dirige el orquestador, para que quien revisa no dependa de quien implementa):

1. El orquestador coge la siguiente issue con etiqueta `ready` del hito activo.
2. Lanza un **implementer** con contexto nuevo. Sigue los pasos de `/feature` hasta dejar la rama verificada y con commit, sin abrir el PR. Si la issue es `tests-only`, para con los tests en rojo y la implementas tú.
3. Si el implementer tiene una duda, no decide: comenta en la issue, la marca `blocked` y vuelve.
4. El orquestador lanza **reviewer** sobre el diff de la rama. Si hay correcciones, se las devuelve al mismo implementer; máximo dos vueltas, después `blocked`.
5. Abre el PR enlazado a la issue y tú lo revisas.
6. Si la CI falla, se lo devuelve al mismo implementer con el error.

| Agente | Cuándo actúa | Modelo |
| --- | --- | --- |
| Orquestador (sesión principal) | Planifica y encadena el flujo | Opus |
| ticket-generator | Redacta las issues de cada hito a partir de este plan; tú las revisas y les pones `ready` | Sonnet |
| implementer | Implementa en contexto nuevo una issue con el plan aprobado. En las sesiones supervisadas, solo las sencillas | Sonnet |
| reviewer | Revisa cada PR, y el hito completo al cerrarlo; ArchUnit vigila la hexagonal en cada PR | Sonnet; Opus al cerrar hito |
| test-runner | En las sesiones supervisadas; en modo autónomo el implementer ejecuta `mvn verify` él mismo | Haiku |

El comando `/feature` y los agentes son globales (`~/.claude/`) y genéricos: definen cómo se trabaja. Las reglas, la tecnología y el flujo de issues de este proyecto están en `CLAUDE.md`, que leen al empezar.

Los 7 pasos de `/feature <n>`:

1. **Comprobar**: la issue tiene `ready`, no está `blocked`, sus dependencias están cerradas y los criterios son claros.
2. **Empezar**: rama desde `main` actualizada y tarjeta a "In progress".
3. **Planificar**: qué test cubre cada criterio, qué archivos se tocan y quién implementa: el implementer, o la sesión principal si hay concurrencia, seguridad o migraciones delicadas. Espera tu ok.
4. **Tests en rojo**: fallan por el motivo esperado. Si la issue es `tests-only`, para aquí y la implementas tú.
5. **Implementar**: lo mínimo para ponerlos en verde.
6. **Verificar**: todos los tests y checks, los criterios uno a uno y el tamaño del diff.
7. **Entregar**: commit, reviewer (máximo dos vueltas) y PR con `Closes #n`, sin preguntar antes: lo revisas en el PR. El merge siempre es tuyo.

Convenciones del repo:

- **Plantilla de issue**: contexto, criterios de aceptación, tests esperados, archivos afectados, dependencias, fuera de alcance.
- **Etiquetas**: `ready`, `blocked`, `tests-only`, `backend`, `frontend`, `infra`, `hooks`, `docs`. El hito va en el milestone, no en una etiqueta.
- **Ramas y PR**: `feat/<n>-slug`, commits convencionales en inglés, un PR por issue de menos de \~400 líneas, `Closes #n`.
- **Seguimiento**: GitHub Milestones por hito y un tablero de GitHub Projects (Todo / In progress / Review / Done).

## Hitos e issues

Siete hitos, del 0 al 6. Cada uno termina con una demo concreta y se cierra con un PR revisado por ti. Los títulos de las issues van en inglés, como el repo; ticket-generator las desarrolla con la plantilla. En la columna Modo, `tests-only` marca las que te propongo implementar a ti: son de lógica de dominio pura y tienen más valor de aprendizaje. Puedes cambiarlas.

### Hito 0 — Base (diriges tú)

Demo: `./mvnw spring-boot:run` arranca la app y levanta Postgres solo (el contenedor de la app llega en el 1.6), la CI está en verde y hay un caso de uso de ejemplo que recorre todas las capas.

| # | Issue | Capa |
| --- | --- | --- |
| 0.1 | Monorepo skeleton: Maven, Java 25, Spring Boot 4.2, Svelte + Vite | infra |
| 0.2 | Hexagonal package layout + ArchUnit rules | backend |
| 0.3 | Postgres via Docker Compose, Flyway baseline, Testcontainers base test | backend |
| 0.4 | Reference use case through all layers (`GET /api/version`) | backend |
| 0.5 | GitHub Actions CI: `mvn verify` + frontend type check and build; protect `main` | infra |
| 0.6 | `CLAUDE.md`, first ADRs, issue template, labels, Project board | docs |
| 0.7 | Generic global `/feature` command and agents; issue workflow in `CLAUDE.md` | docs |

### Hito 1 — Esqueleto vertical (supervisado)

Demo: usas Claude Code en el portátil y ves la lista de eventos en vivo en `office.perecollet.dev`.

| # | Issue | Capa | Modo |
| --- | --- | --- | --- |
| 1.1 | Hook script + `settings.json` snippet; capture real payloads as test fixtures | hooks | normal |
| 1.2 | `POST /api/ingest` with a static API key from config, truncation and validation | backend | normal |
| 1.3 | Persist events, projects and sessions | backend | normal |
| 1.4 | SSE stream per session + snapshot endpoint, `Last-Event-ID` resume | backend | normal |
| 1.5 | Minimal Svelte page: live event list | frontend | normal |
| 1.6 | Dockerfile, publish to GHCR, deploy on the NucBox behind Caddy (LAN) | infra | normal |
| 1.7 | Global `implementer` agent for simple issues in `/feature` | docs | normal |

### Hito 2 — Seguridad y multiusuario (supervisado)

Demo: entras con GitHub, generas tu API key y los hooks envían con ella. Un usuario no permitido se queda fuera.

| # | Issue | Capa | Modo |
| --- | --- | --- | --- |
| 2.1 | GitHub OAuth2 login + user allowlist | backend | normal |
| 2.2 | Per-user API keys: create, list, revoke, stored hashed | backend | tests-only |
| 2.3 | Tenant isolation in queries and SSE, with tests that try to cross users | backend | normal |
| 2.4 | Secure cookies, CSRF, security headers | backend | normal |
| 2.5 | Login page and API key screen | frontend | normal |
| 2.6 | Fix the browser cache keeping an old version of the page | backend | normal |
| 2.7 | Hide sessions that only have a `SessionEnd` event | backend | normal |
| 2.8 | Show only the active sessions in the session selector | backend, frontend | normal |

Las 2.6 y 2.7 son fallos encontrados en la revisión del hito 1 y no dependen de ninguna otra. La 2.8 tampoco: una sesión es activa si no ha terminado y ha recibido algún evento en las últimas 2 horas, porque algunas nunca reciben su `SessionEnd`. Orden: 2.6 y 2.7, 2.1, 2.8, 2.4, 2.2, 2.3 y 2.5. La 2.4 va antes que la 2.2 porque crear y revocar keys necesita el token CSRF.

### Hito 3 — Estado de la oficina (empieza el modo autónomo)

Demo: el JSON de la oficina cambia en vivo; ves quién está en cada sala y qué hace.

| # | Issue | Capa | Modo |
| --- | --- | --- | --- |
| 3.1 | `OfficeState` domain model and agent state machine | backend | tests-only |
| 3.2 | Per-session projection and `office-updated` SSE events | backend | normal |
| 3.3 | Configured agents read by the hook on `SessionStart` | hooks | normal |
| 3.4 | Sessions list API with "needs permission" flag | backend | normal |

### Hito 4 — La oficina visual

Demo: la oficina del boceto, viva, en el ordenador y en el móvil.

| # | Issue | Capa | Modo |
| --- | --- | --- | --- |
| 4.1 | Isometric SVG engine: projection and depth sorting | frontend | normal |
| 4.2 | Code-drawn sprites: characters in 2 directions, furniture | frontend | normal |
| 4.3 | Rooms, fixed seats and fixed corridors | frontend | normal |
| 4.4 | Movement between rooms, speech bubbles, name tags | frontend | normal |
| 4.5 | Side panel: permission alert, context, team, log | frontend | normal |
| 4.6 | Session selector with permission badge; mobile layout | frontend | normal |

### Hito 5 — Métricas

Demo: la pestaña Metrics muestra tus datos de la última semana por proyecto y por agente.

| # | Issue | Capa | Modo |
| --- | --- | --- | --- |
| 5.1 | Read tokens and context size from the transcript in the hook | hooks | normal |
| 5.2 | Daily aggregation + configurable price table | backend | tests-only |
| 5.3 | Waiting time, tool failures, subagent usage, context peak, compactions | backend | normal |
| 5.4 | 30-day retention job | backend | normal |
| 5.5 | Metrics tab | frontend | normal |

### Hito 6 — Publicación

Demo: repo público listo para portfolio y despliegue automático funcionando.

| # | Issue | Capa | Modo |
| --- | --- | --- | --- |
| 6.1 | Watchtower auto-update for this container only | infra | normal |
| 6.2 | Actuator + Prometheus scrape + Grafana dashboard | infra | normal |
| 6.3 | README with screenshots and GIF, self-hosting guide | docs | normal |
| 6.4 | Final architecture review and hardening | backend | normal |

## Riesgos y puntos a validar

El mayor riesgo es el formato real de los hooks: por eso el hito 1 captura payloads de tu versión de Claude Code como fixtures antes de escribir el modelo.

| Riesgo | Mitigación | Cuándo se valida |
| --- | --- | --- |
| Los campos de los hooks cambian entre versiones de Claude Code | Adaptador de entrada tolerante (ignora campos desconocidos) y tests con fixtures reales | Hito 1 |
| Las herramientas usadas dentro de un subagente podrían no traer `agent_id` | Resuelto: los fixtures confirman que traen `agent_id` y `agent_type` (Claude Code 2.1.351) | Validado en el hito 1 |
| Los tokens no vienen en los hooks | El hook los lee del transcript local; el coste se marca como estimado | Hito 5 |
| Remote Control desde el móvil | Los hooks se disparan en una sesión de Remote Control. Falta confirmarlo desde el móvil y para SessionStart, SessionEnd, Notification y PreCompact | Hito 1 (parcial) |
| Sesiones que nunca reciben su `SessionEnd` se quedan activas para siempre | Una sesión sin eventos en 2 horas deja de contar como activa en el selector | Hito 2 (2.8) |
| `claude -p` puede terminar antes de enviar su último `Stop` | El estado no puede depender solo de `Stop`: SessionEnd también cierra el turno | Hito 3 |
| Portátil fuera de casa sin WireGuard: eventos perdidos | v1 lo asume; v2 puede guardar eventos en local y reenviarlos | Hito 1 (documentar) |
| Consumo del plan Pro | Implementer y reviewer con Sonnet, revisión con Opus solo al cerrar cada hito, `/loop` solo mientras trabajas | Hito 1 (primera prueba con la 1.5) |
| El front isométrico se come el proyecto | Asientos y pasillos fijos, 2 direcciones, sin motor de juego; el estado se calcula en el backend | Hito 4 |
| Datos sensibles en comandos (secretos en un `Bash`) | Recorte a \~200 caracteres y filtro de patrones de secretos en el hook | Hito 1 |

Próximo paso: crear el repo y empezar el hito 0 en una sesión interactiva.
