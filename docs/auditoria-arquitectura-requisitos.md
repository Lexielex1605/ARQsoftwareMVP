# Documentación Técnica de Arquitectura y Diseño — Clásica & Apuntado 101

**Sistema:** Clásica & Apuntado 101 — Juego de Cartas Multijugador en Tiempo Real  
**Stack:** Java 21 · Javalin 6.3 (HTTP REST + WebSockets) · Jackson 2.17 · SQLite 3.46 · HTML5 / CSS3 / Vanilla JS  
**Alcance documentado:** 67 clases Java (`src/main/java`), 15 clases de prueba / 89 ejecuciones (`tests/`), cobertura JaCoCo (`88.3%`) y los 6 diagramas del Modelo C4 en `README.md`.

---

## 1. Programación Orientada a Objetos (Todos los Pilares)

El sistema implementa los cuatro pilares de la Programación Orientada a Objetos bajo un diseño moderno en Java 21 (interfaces de puerto, clases `final`, registros inmutables `record`, enumeraciones polimórficas y composición sobre herencia).

| Pilar POO | Concepto | Implementación en el sistema | Dónde se refleja exactamente |
| :--- | :--- | :--- | :--- |
| **Abstracción** | Ocultar la complejidad interna exponiendo únicamente contratos y operaciones esenciales. | **9 interfaces de contrato** que desacoplan módulos y capas, **1 clase abstracta**, **1 enum con operación abstracta** y **14 `record` inmutables** de dominio y vistas. | `IGameController`, `IDeckService`, `IRuleEngine`, `IGameRulesStrategy`, `IClassicCloseEvaluator`, `AbstractPatternCloseEvaluator`, `IScoreService`, `IScoreRepository`, `IPlayerService`, `IPlayerRepository`, `CyclePolicy` (`#fitsSequence`), `Card`, `HandPartition`, `CloseEvaluation`, `PlayerGameView`. |
| **Encapsulamiento** | Proteger el estado interno de los objetos restringiendo su acceso y validando invariantes. | Atributos `private final`, validación estricta en constructores, copias defensivas (`List.copyOf`, `Map.copyOf`, `unmodifiableMap`), clase mutable *package-private* sincronizada y vistas filtradas por destinatario. | `Card.java:19-34` (invariante Joker y `deckNumber >= 1`), `GameConfig.java:190-240` (`2–16` jugadores, `1–4` barajas, `apuntadoCloseLimit`), `RoomRuntime.java:21` (*package-private* bajo `synchronized`), `RuleEngine.java:41`, `ScoreManager.java:64`, `PlayerGameView` vs `OpponentView`. |
| **Herencia** | Reutilizar y especializar comportamiento común desde una clase base hacia sus subclases. | Herencia de clase base abstracta (`extends`) para compartir la validación fija por tamaños en cierres Clásicos; herencia de `RuntimeException`; sobrescritura por constante en `enum CyclePolicy`. | `AbstractPatternCloseEvaluator.java:19` ← `FullStraightEvaluator.java:8`, `SevenThreeEvaluator.java:8`, `FourSixEvaluator.java:8` y `FourThreeThreeEvaluator.java:8`; `ScorePersistenceException.java:7` (`extends RuntimeException`); `CyclePolicy.java:18,28,39`. |
| **Polimorfismo** | Elegir dinámicamente qué implementación ejecutar sobre una misma interfaz o tipo base (o resolver firmas sobrecargadas). | **Dinámico (subtipo):** despacho sin `if/switch` sobre interfaces (`IGameRulesStrategy`, `IClassicCloseEvaluator`, `IRuleEngine`, `IDeckService`, `IScoreService`, `IPlayerService`, repositorios) y constantes `CyclePolicy`. **Estático:** sobrecarga de métodos. | `RuleEngine.java:54,64` (`resolveStrategy(mode).evaluateClose(...)`), `ClassicRulesStrategy.java:58-63` (`List<IClassicCloseEvaluator>`), `CyclePolicy.java:105` (`fitsSequence`); sobrecargas en `IGameController.declareClose`, `IRuleEngine.evaluateClose`, `IDeckService.initialize` y `CardValuePolicy.valueOf`. |

---

## 2. Patrones de Diseño

El sistema integra **7 patrones de diseño principales** (más un patrón complementario de despacho en WebSockets). **Strategy (RG-02)** y **Mediator (RG-03)** se verifican automáticamente en cada compilación mediante ArchUnit.

| Patrón (Categoría) | Concepto | Integración y ubicación exacta en el código |
| :--- | :--- | :--- |
| **1. Strategy** *(Comportamiento)* | Intercambiar algoritmos o reglas en tiempo de ejecución detrás de una misma interfaz. | `IGameRulesStrategy` (`app/rules/engine/`) implementada independientemente por `ClassicRulesStrategy` (`app/rules/classic/`) y `ApuntadoRulesStrategy` (`app/rules/apuntado/`), despachadas por `RuleEngine.java:53-55` (incluyendo modo `MIXED`). Complementado por `CyclePolicy` y `CardValuePolicy`. Protegido por ArchUnit (**RG-02**). |
| **2. Mediator** *(Comportamiento)* | Centralizar la comunicación entre módulos para eliminar dependencias punto a punto entre ellos. | `GameOrchestrator` (`app/gameplay/orchestrator/GameOrchestrator.java:34-52`) coordina de manera síncrona a `IDeckService`, `IRuleEngine`, `IScoreService` e `IPlayerService` sin que los módulos colaterales se conozcan entre sí. Protegido por ArchUnit (**RG-03**). |
| **3. Template Method** *(Comportamiento)* | Fijar el esqueleto invariable de un algoritmo en una clase base delegando pasos concretos a subclases. | `AbstractPatternCloseEvaluator.java:52-70` define `public final evaluate(...)` (validar tamaño 10 → `findExactPartition` → construir resultado) y delega `#targetPattern()` a `FullStraightEvaluator` (`[10]`), `SevenThreeEvaluator` (`[7,3]`), `FourSixEvaluator` (`[6,4]`) y `FourThreeThreeEvaluator` (`[4,3,3]`). También aplicado en `CyclePolicy.java:93-108` (`isValidSequence` → `#fitsSequence`). |
| **4. Chain of Responsibility** *(Comportamiento)* | Recorrer una cadena ordenada de evaluadores hasta que el primero aplicable resuelva la solicitud. | `ClassicRulesStrategy.defaultEvaluators()` (`ClassicRulesStrategy.java:34-65`) ordena 5 evaluadores de mayor a menor bonificación (`FourJokers -25` → `FullStraight -25` → `SevenThree -20` → `FourSix -15` → `FourThreeThree -10`) y retorna el primer cierre válido encontrado. |
| **5. Repository** *(Persistencia / DDD)* | Abstraer el acceso a datos detrás de un contrato para aislar el dominio del motor SQL. | Puertos `IPlayerRepository` (`app/player/service/`) e `IScoreRepository` (`app/scoring/service/`) implementados en SQLite por `SqlitePlayerRepository` y `SqliteScoreRepository`, desacoplando reglas de negocio del almacenamiento relacional. |
| **6. Adapter y Facade** *(Estructural)* | Traducir protocolos externos hacia el dominio (**Adapter**) y ofrecer un punto de entrada unificado (**Facade**). | **Adapter:** `LobbyHttpHandler` y `GameWebSocketHandler` (`app/infrastructure/web/`) adaptan HTTP REST y JSON WebSocket hacia `IGameController`. **Facade:** `IGameController` expone una API unificada del juego e `IRuleEngine` oculta `HandPartitioner`, `MeldValidator` y estrategias. |
| **7. Factory (`Supplier`) + Composition Root** *(Creacional / DI)* | Delegar la creación de instancias y ensamblar todas las dependencias en un único punto raíz. | `Main.buildServer(...)` (`Main.java:56-76`) instancia y cablea el monolito; `GameOrchestrator` recibe `Supplier<IDeckService>` (`DeckManager::new`) y `Supplier<IScoreService>` (`() -> new ScoreManager(scoreRepository)`) para crear instancias aisladas por cada sala (`RoomRuntime`). |
| **+ Command / Dispatch Table** *(Comportamiento)* | Mapear eventos a manejadores ejecutables para despacharlos sin cadenas condicionales extensas. | `GameWebSocketHandler.buildEventHandlers()` (`GameWebSocketHandler.java:57-69`) registra un `Map<String, BiConsumer>` para los 9 comandos WS (`JOIN`, `RECONNECT`, `START_GAME`, `DRAW_DECK`, `DRAW_DISCARD`, `DISCARD`, `DECLARE_CLOSE`, `LEAVE_ROOM`, `SYNC_STATE`), manteniendo `CC <= 10`. |

---

## 3. Manejo de Excepciones

El tratamiento de errores protege el dominio, las transacciones de base de datos y las interfaces de red mediante mecanismos diferenciados por capa.

| Mecanismo | Concepto | Ubicación exacta | Descripción del funcionamiento |
| :--- | :--- | :--- | :--- |
| **Excepción personalizada** | Error propio del dominio que envuelve fallos técnicos sin exponer detalles internos a capas superiores. | `ScorePersistenceException.java:7-15` | Extiende `RuntimeException` preservando mensaje y causa (`SQLException`), aislando el dominio de excepciones JDBC. |
| **Transacciones ACID + `ROLLBACK`** | Garantizar que un bloque de escrituras en BD se confirme completo o se revierta ante fallo. | `SqliteScoreRepository.java:50-71` y `SqliteDatabaseManager.java:43-65,250-257` | `try-with-resources`, `setAutoCommit(false)`, `commit()`, `rollbackQuietly(conn)` ante `SQLException` y restauración en `finally`. En `ScoreManager`, un fallo en BD evita mutar los puntajes en memoria. |
| **Validación defensiva** | Rechazar entradas o estados inválidos en el origen antes de corromper los datos del sistema. | `Card`, `GameConfig`, `GameMode`, `CyclePolicy`, `DeckManager`, `GameOrchestrator`, `PlayerSessionManager`, `ScoreManager` | `Objects.requireNonNull(...)`, `IllegalArgumentException` para invariantes y parámetros inválidos, e `IllegalStateException` para violaciones de estado/turno (cierre en `MUST_DISCARD`, turno ajeno, sala iniciada, jugador que abandonó). |
| **Manejadores globales REST** | Interceptar excepciones en un punto central para responder códigos HTTP y JSON uniformes. | `GameServer.java:67-78` | Mapea en Javalin `IllegalArgumentException` → HTTP `400`, `IllegalStateException` → HTTP `409` y `Exception` → HTTP `500` devolviendo siempre `{"error": "..."}`. |
| **Aislamiento WebSocket** | Capturar errores por trama recibida avisando al cliente sin cerrar la conexión en vivo. | `GameWebSocketHandler.java:76-88` | Captura `JsonProcessingException`, `IllegalArgumentException \| IllegalStateException` y `RuntimeException` respondiendo `WsOutboundMessage.error(...)` manteniendo activa la sesión. |
| **Tolerancia a fallos LAN** | Contener excepciones no críticas de red para evitar que detengan el arranque del servicio. | `Main.java:106-108` | Captura `SocketException` al enumerar interfaces IPv4 locales del sistema operativo con registro en log sin abortar el servidor. |

---

## 4. TDD y Pruebas Automatizadas

**Concepto de TDD:** disciplina de ingeniería basada en ciclos cortos *Rojo → Verde → Refactorizar* apoyada en pruebas automatizadas repetibles que validan reglas de negocio, integraciones, arquitectura y cobertura de código. El sistema ejecuta **89 pruebas en 15 suites JUnit 5** (`0` fallos) con **88.3% de cobertura de líneas** (JaCoCo) integradas en `.github/workflows/ci.yml`.

### 4.1 Inventario de suites de pruebas (`target/surefire-reports/`)

| Nivel / Tipo | Concepto del nivel | Clase de prueba (`tests/`) | Tests | Qué valida |
| :--- | :--- | :--- | :-: | :--- |
| **Arquitectura (Fitness)** | Verifica automáticamente reglas estructurales y complejidad sobre bytecode/AST. | `architecture/ArchitectureFitnessTest.java` | 5 | RG-01..RG-03 (ArchUnit) y RG-04 `CC <= 10` (JavaParser). |
| **Arquitectura (Fitness)** | Verifica aislamiento entre transporte, mediador e infraestructura. | `unit/architecture/TransportIsolationTest.java` | 3 | Aislamiento `app.infrastructure` / orquestador y `CC <= 10`. |
| **Unitaria** | Prueba una clase o política aislada sin dependencias externas. | `unit/core/GameConfigAndPoliciesTest.java` | 13 | Límites `2–16` jugadores, `1–4` barajas, `CardValuePolicy`, `CyclePolicy`, `GameMode`. |
| **Unitaria** | Prueba generación, robo y reciclado de cartas en memoria. | `unit/deck/DeckManagerTest.java` | 15 | 1–4 barajas, Jokers, reversos rojo/azul y reciclado de descarte. |
| **Unitaria** | Prueba el algoritmo de agrupación óptima de manos. | `unit/rules/HandPartitionerTest.java` | 4 | DP/bitmasks con escaleras, ternas, espejos y Jokers. |
| **Unitaria** | Prueba la estrategia Clásica y sus evaluadores Template Method. | `unit/rules/ClassicRulesStrategyTest.java` | 9 | Los 5 evaluadores Regular (`-25` a `-10` pts) y prioridades. |
| **Unitaria** | Prueba la estrategia Apuntado de cierre `3-3-3`. | `unit/rules/ApuntadoRulesStrategyTest.java` | 6 | Cierre `3-3-3` + sobrante menor a `apuntadoCloseLimit`. |
| **Unitaria** | Prueba el despacho dinámico de modalidad Mixta. | `unit/rules/MixedModeRulesTest.java` | 2 | Elección Regular (`CLASSIC`) vs Apuntado (`APUNTADO`). |
| **Unitaria** | Prueba cálculo de penalizaciones, bonos y eliminaciones. | `unit/scoring/ScoreManagerAndPenaltyTest.java` | 8 | Sobrantes por política, bonos negativos y límite de eliminación. |
| **Integración BD** | Valida colaboración real entre repositorios y SQLite ACID. | `unit/scoring/SqliteScoreTransactionTest.java` | 2 | `COMMIT` y `ROLLBACK` atómico ante fallo inyectado. |
| **Integración BD** | Valida persistencia de salas, tokens y reconexión en SQLite. | `unit/player/PlayerSessionManagerSqliteTest.java` | 5 | Salas de 6 dígitos, reconexión y abandono. |
| **Integración** | Valida colaboración de todos los módulos a través del mediador. | `unit/gameplay/GameOrchestratorIntegrationTest.java` | 9 | Turnos, robo, descarte prohibido, cierre `MUST_DRAW` y vistas. |
| **End-to-End (E2E)** | Simula una partida completa de principio a fin entre varios jugadores. | `unit/gameplay/MultiplayerMatchEndToEndTest.java` | 2 | Partidas multi-ronda completas hasta ganador final. |
| **Integración Web** | Levanta el servidor Javalin real y prueba HTTP y WebSocket. | `unit/infrastructure/WebServerAndWebSocketTest.java` | 5 | Endpoints REST, errores (`400`/`409`) y handshake WS. |
| **End-to-End (E2E WS)** | Simula jugadores reales comunicándose por WebSockets sobre Javalin. | `unit/infrastructure/WebSocketGameplayEndToEndTest.java` | 1 | Partida en vivo completa cliente-servidor en tiempo real. |
| **TOTAL** | **Suite completa automatizada en CI/CD** | **15 clases JUnit 5** | **89** | **100% en verde (`0` fallos, `0` errores, `0` omitidas)** |

### 4.2 Cobertura medida por JaCoCo (`target/site/jacoco/jacoco.xml`)

| Paquete | Líneas cubiertas | % Líneas | Ramas cubiertas | % Ramas |
| :--- | :---: | :---: | :---: | :---: |
| `app.scoring.calculator` | 11 / 11 | **100.0%** | 2 / 2 | 100.0% |
| `app.deck.service` | 64 / 65 | **98.5%** | 29 / 30 | 96.7% |
| `app.core` | 261 / 267 | **97.8%** | 109 / 122 | 89.3% |
| `app.rules.apuntado` | 37 / 39 | **94.9%** | 18 / 20 | 90.0% |
| `app.rules.classic` | 67 / 71 | **94.4%** | 19 / 20 | 95.0% |
| `app.gameplay.orchestrator` | 391 / 419 | **93.3%** | 81 / 106 | 76.4% |
| `app.rules.engine` | 217 / 234 | **92.7%** | 108 / 128 | 84.4% |
| `app.scoring.infrastructure` + `service` | 174 / 192 | **90.6%** | 28 / 36 | 77.8% |
| `app.infrastructure.web` + `dto` | 262 / 303 | 86.5% | 52 / 78 | 66.7% |
| `app.core.infrastructure` | 94 / 114 | 82.5% | 26 / 36 | 72.2% |
| `app.player` + `service` + `infrastructure` | 305 / 379 | 80.5% | 47 / 82 | 57.3% |
| `app` (`Main.java`) | 10 / 51 | 19.6% | 0 / 30 | 0.0% |
| **GLOBAL (Métodos: 91.8% · Clases: 98.4%)** | **1,893 / 2,145** | **88.3%** | **519 / 690** | **75.2%** |

---

## 5. Principios SOLID

| Principio SOLID | Concepto | Cómo se refleja en la arquitectura y el código del sistema |
| :--- | :--- | :--- |
| **S — Single Responsibility (SRP)** | Cada clase o módulo debe tener una única responsabilidad y una sola razón para cambiar. | `PenaltyCalculator` calcula únicamente penalizaciones; `MeldValidator` clasifica jugadas; `HandPartitioner` busca la partición óptima; cada uno de los 5 evaluadores de `app.rules.classic` valida una regla de cierre; el dominio (`PlayerSessionManager`, `ScoreManager`) está separado de SQL (`SqlitePlayerRepository`, `SqliteScoreRepository`, `SqliteDatabaseManager`); y HTTP (`LobbyHttpHandler`) está separado de WebSockets (`GameWebSocketHandler`). `GameOrchestrator` concentra la coordinación general propia del Mediador. |
| **O — Open / Closed (OCP)** | El software debe estar abierto a extensión mediante nuevas clases y cerrado a modificación del código existente. | Añadir una modalidad implica implementar `IGameRulesStrategy` y registrarla en `Main.buildServer(...)` sin alterar `RuleEngine`; añadir un cierre Clásico implica extender `AbstractPatternCloseEvaluator` (o implementar `IClassicCloseEvaluator`) y añadirlo a `ClassicRulesStrategy`; las reglas de valor y escaleras se extienden en `CardValuePolicy`/`CyclePolicy`; y WebSocket despacha eventos desde `Map<String, BiConsumer>`. |
| **L — Liskov Substitution (LSP)** | Toda subclase o implementación debe sustituir a su tipo base sin alterar el comportamiento esperado ni romper contratos. | `ClassicRulesStrategy` y `ApuntadoRulesStrategy` son totalmente intercambiables bajo `IGameRulesStrategy`. Los 5 evaluadores sustituyen sin fricción a `IClassicCloseEvaluator` (y las 4 subclases patrón a `AbstractPatternCloseEvaluator`) sin lanzar `UnsupportedOperationException`. Las 3 constantes de `CyclePolicy` sustituyen de manera transparente `#fitsSequence(...)`. |
| **I — Interface Segregation (ISP)** | Preferir interfaces pequeñas y específicas para que cada cliente dependa solo de los métodos que necesita. | Los módulos colaterales exponen contratos compactos y enfocados: `IGameRulesStrategy` (3 métodos), `IClassicCloseEvaluator` (3), `IScoreRepository` (3) e `IRuleEngine` (4). En la frontera de entrada, `IGameController` agrupa las operaciones de lobby, reconexión y jugabilidad consumidas por `LobbyHttpHandler` y `GameWebSocketHandler` para hacer cumplir el punto único de entrada **RG-01**. |
| **D — Dependency Inversion (DIP)** | Los módulos de alto nivel deben depender de abstracciones (interfaces) y no de implementaciones concretas. | `app.Main` inyecta todas las implementaciones concretas desde la raíz. `GameServer`, `LobbyHttpHandler` y `GameWebSocketHandler` dependen exclusivamente de `IGameController`. `GameOrchestrator` depende únicamente de `IDeckService`, `IRuleEngine`, `IScoreService` e `IPlayerService` (ArchUnit prohíbe dependencias a `..infrastructure..`). `ScoreManager` y `PlayerSessionManager` dependen de `IScoreRepository` e `IPlayerRepository`, y `RuleEngine` de `IGameRulesStrategy`. |

---

## 6. Modelos C4 Alineados al Código Implementado

Los **6 diagramas del Modelo C4 en Mermaid** documentados en `README.md` describen el sistema de forma progresiva desde el contexto general hasta el código fuente y su ejecución en red.

| Nivel / Diagrama | Concepto (Qué muestra) | Tipo Mermaid | Correspondencia directa con el código implementado |
| :--- | :--- | :---: | :--- |
| **1. Nivel 1 — Contexto** | Muestra el sistema como una sola caja, los usuarios que lo operan y los sistemas externos con los que conecta. | `C4Context` | Modela a `Jugador Anfitrión` y `Jugador Invitado` operando `Clásica y Apuntado 101`, y a los servicios externos reales: `Portapapeles` (`copyTextSafe` en `app.js:275`) y `Red Local LAN` (`discoverLanIpv4Addresses` en `Main.java:89`). |
| **2. Nivel 2 — Contenedores** | Abre el sistema en sus piezas ejecutables y almacenes de datos, indicando tecnología y protocolo de comunicación. | `C4Container` | Descompone el sistema en sus 4 contenedores reales: `Cliente Web SPA` (`HTML5, CSS3, JS` en `/static`), `Sesión Local` (`localStorage` bajo `juego_cartas_session_v1`), `Servidor de Juego` (`Java 21, Javalin 6.3`) y `Base de Datos` (`SQLite 3.46`, `juego-cartas.db`), manteniendo consistencia 1:1 con el Nivel 1. |
| **3. Nivel 3 — Componentes** | Abre un contenedor para mostrar sus bloques funcionales internos (grupos de clases) y sus dependencias. | `C4Component` | Abre `Servidor de Juego Modular` en una cuadrícula `3x3` centrada en `GameOrchestrator` (Mediador), reflejando **RG-01** (`Adaptadores Web` → `IGameController`), **RG-02** (`Reglas Clásica` y `Reglas Apuntado` independientes) y **RG-03** (sin acoplamiento entre módulos colaterales). |
| **4. Nivel 4 — Código / Clases** | Conecta los componentes con POO mostrando clases, interfaces, atributos, métodos y relaciones UML. | `classDiagram` | Contiene las **67 clases, interfaces, clases abstractas, records, enums y excepciones** de `src/main/java` en `direction LR`, incluyendo las 14 constantes literales de `Rank` y la jerarquía **Template Method** en `app.rules.classic` (`IClassicCloseEvaluator`, `FourJokersEvaluator`, `AbstractPatternCloseEvaluator` y sus 4 subclases). |
| **5. Complementario — Dinámico** | Ilustra paso a paso y de forma numerada cómo colaboran los elementos en un flujo clave en tiempo de ejecución. | `C4Dynamic` | Traza los 8 pasos del cierre de ronda (`DECLARE_CLOSE` en fase `MUST_DRAW`): `GameWebSocketHandler` → `GameOrchestrator.declareClose()` → `RuleEngine` → `ScoreManager` → `SqliteScoreRepository` (`BEGIN`/`COMMIT`) → `PlayerSessionManager` (`finalizeRoundOrMatch`) → difusión `ROUND_CLOSED` y `GAME_STATE`. |
| **6. Complementario — Despliegue** | Muestra en qué dispositivos, nodos o entornos físicos corre cada contenedor durante la operación real. | `C4Deployment` | Representa los 3 nodos runtime consistentes con el Nivel 2: `Jugador en PC` (navegador escritorio + `localStorage`), `Servidor Local (Host)` (`JVM 21`, `Javalin 6.3` en `0.0.0.0:7070` y `juego-cartas.db`) y `Jugador en Móvil` (navegador móvil en Wi-Fi LAN). |
