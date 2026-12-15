# Clásica & Apuntado 101 — Juego de Cartas Multijugador

Aplicación web multijugador en tiempo real para un juego de cartas modular construido como **Monolito Modular** en Java 21 con servidor embebido **Javalin** (HTTP REST + WebSockets), persistencia local ACID en **SQLite** y cliente web *responsive* (PC y móvil) en HTML5, CSS3 y Vanilla JavaScript.

---

## 1. Descripción del proyecto

El sistema permite crear y unirse a salas privadas mediante códigos alfanuméricos de **6 dígitos** para jugar partidas de **2 a 16 jugadores**, escalando dinámicamente entre **1 y 4 barajas** (máximo 4 jugadores por baraja, con reverso rojo en barajas impares y azul en barajas pares) y soporte opcional de **Jokers** (2 por baraja).

### Modalidades soportadas (`app.core.GameMode`)

1. **Clásica (`CLASSIC` — Regular):** el cierre se valida contra una cadena ordenada de evaluadores en `app.rules.classic` que otorgan bonificaciones negativas al ganador de la ronda (se restan de su puntaje acumulado):

   | Evaluador | Código de cierre | Combinación requerida (10 cartas) | Bonificación |
   | :--- | :--- | :--- | :---: |
   | `FourJokersEvaluator` | `FOUR_JOKERS` | 4 Jokers en mano | **-25 pts** |
   | `FullStraightEvaluator` | `FULL_STRAIGHT` | Escalera completa de 10 cartas | **-25 pts** |
   | `SevenThreeEvaluator` | `SEVEN_THREE` | Escalera de 7 cartas + terna de 3 cartas | **-20 pts** |
   | `FourSixEvaluator` | `FOUR_SIX` | Escalera de 6 cartas + cuarta de 4 cartas | **-15 pts** |
   | `FourThreeThreeEvaluator` | `FOUR_THREE_THREE` | Cuarta de 4 cartas + dos ternas de 3 cartas | **-10 pts** |

2. **Apuntado (`APUNTADO`):** valida exclusivamente un cierre `3-3-3` (tres ternas de 3 cartas) + **1 carta sobrante** cuyo valor sea estrictamente menor al límite configurable `apuntadoCloseLimit` (rango `2` a `26`, por defecto `5`, es decir sobrante de 1 a 4 puntos). El valor de esa carta sobrante se suma al puntaje de quien declara el cierre.
3. **Mixta (`MIXED`):** combina ambas modalidades en la misma sala; al declarar cierre, el jugador elige si desea validar la ronda bajo reglas de **Regular (`CLASSIC`)** o **Apuntado (`APUNTADO`)**.

### Reglas y políticas configurables (`app.core.GameConfig`)

- **Límites de eliminación (`EliminationLimit`):** `51`, `101` (por defecto), `151`, `201` o `251` puntos acumulados.
- **Políticas de valor de cartas (`CardValuePolicy`):**
  - `STANDARD`: A=1, 2–10 nominal, J/Q/K=10, Joker=25 *(por defecto)*.
  - `ACE_TEN`: A=10, 2–10 nominal, J/Q/K=10, Joker=25.
  - `ACE_ELEVEN`: A=11, 2–10 nominal, J/Q/K=10, Joker=25.
  - `FACE_SEQUENTIAL`: A=1, 2–10 nominal, J=11, Q=12, K=13, Joker=25.
- **Políticas de escaleras (`CyclePolicy`):**
  - `CYCLIC`: permite vuelta completa a través del As (`Q-K-A`, `K-A-2`, `Q-K-A-2`) *(por defecto)*.
  - `LINEAR`: permite As bajo (`A-2-3`) o alto (`Q-K-A`), sin vuelta (`K-A-2` inválido).
  - `LINEAR_ACE_LOW`: estrictamente lineal (`A-2-...-K`).
- **Barajas y jugadores:** entre `2` y `16` jugadores y entre `1` y `4` barajas, validando mínimo `⌈jugadores / 4⌉` barajas. Reciclado automático del pozo de descarte al agotarse el mazo, conservando visible la última carta descartada.

---

## 2. Arquitectura

El proyecto implementa un **Monolito Modular** con composición raíz en `app.Main` y cuatro reglas de gobernanza arquitectónica verificadas de forma automatizada en cada compilación.

### Principios y patrones clave

- **Composition Root (`app.Main`):** instancia `SqliteDatabaseManager` (inicializando el esquema), `SqlitePlayerRepository`, `PlayerSessionManager`, `SqliteScoreRepository`, `RuleEngine` (con `ClassicRulesStrategy` y `ApuntadoRulesStrategy`), `GameOrchestrator` y `GameServer`.
- **Topología Mediador (RG-03):** `app.gameplay.orchestrator.GameOrchestrator` (implementando `IGameController`) coordina los módulos colaterales `app.deck`, `app.rules`, `app.scoring` y `app.player`. Ningún módulo colateral depende de otro módulo colateral; las entidades compartidas (`Card`, `Suit`, `Rank`, `CardBack`, `GameConfig`, `GameMode`, políticas y `SqliteDatabaseManager`) residen en `app.core`.
- **Patrón Estrategia desacoplado (RG-02):** `app.rules.classic` (`ClassicRulesStrategy`) y `app.rules.apuntado` (`ApuntadoRulesStrategy`) implementan `IGameRulesStrategy` y son completamente independientes entre sí. `RuleEngine` despacha a la estrategia correspondiente (incluyendo la resolución de cierre en modo `MIXED`). Tampoco existen dependencias circulares entre los paquetes de primer nivel.
- **Aislamiento de capas (RG-01):** la capa de transporte `app.infrastructure.web` (y la regla preventiva sobre `app.ui`/`app.gameplay.controller` en `ArchitectureFitnessTest`) interactúa únicamente con `IGameController` y tipos de `app.core`, sin acceder directamente a repositorios ni a servicios de módulos colaterales. Asimismo, `GameOrchestrator` no depende de adaptadores concretos de `..infrastructure..`.
- **Gobernanza automatizada y Complejidad Ciclomática `<= 10` (RG-04):**
  - `tests/architecture/ArchitectureFitnessTest.java` valida **RG-01**, **RG-02** y **RG-03** con **ArchUnit**, y **RG-04** (`CC <= 10` en `app.rules..` y `app.scoring.calculator..`) con **JavaParser**.
  - `tests/unit/architecture/TransportIsolationTest.java` refuerza el aislamiento de `app.infrastructure` y `app.gameplay.orchestrator`, además de verificar `CC <= 10` en `app/gameplay/orchestrator` y `app/infrastructure/web`.
  - **Checkstyle** (`checkstyle.xml`) exige `CyclomaticComplexity <= 10` en `app/rules/**/*.java` y `app/scoring/calculator/**/*.java` durante la fase `verify` de Maven (`failOnViolation=true`).

### Estructura real del repositorio

```text
codigo-1/
├── .github/
│   └── workflows/
│       └── ci.yml                                 # Pipeline CI/CD en GitHub Actions (pruebas, fitness functions, Checkstyle y JAR)
├── pom.xml                                        # Configuración Maven, dependencias, Surefire y Checkstyle
├── checkstyle.xml                                 # Regla Checkstyle: CyclomaticComplexity <= 10
├── gemini.md                                      # Plan de desarrollo y gobernanza arquitectónica
├── docs/
│   └── screenshots/                               # Capturas de la interfaz web (PC y móvil)
├── src/
│   └── main/
│       ├── java/app/
│       │   ├── Main.java                          # Composition Root y arranque del servidor Javalin
│       │   ├── core/                              # Entidades compartidas, enums y políticas (Card, GameConfig, GameMode, ...)
│       │   │   └── infrastructure/
│       │   │       └── SqliteDatabaseManager.java # Conexiones SQLite, schema.sql y migraciones automáticas
│       │   ├── deck/service/                      # IDeckService, DeckManager (1-4 barajas, Jokers, reciclado)
│       │   ├── rules/
│       │   │   ├── engine/                        # IRuleEngine, RuleEngine, IGameRulesStrategy, HandPartitioner, MeldValidator
│       │   │   ├── classic/                       # ClassicRulesStrategy, AbstractPatternCloseEvaluator (Template Method) y 5 evaluadores (RG-02, RG-04)
│       │   │   └── apuntado/                      # ApuntadoRulesStrategy (3-3-3 + sobrante < límite)
│       │   ├── scoring/
│       │   │   ├── calculator/                    # PenaltyCalculator (CC <= 10)
│       │   │   ├── service/                       # IScoreService, IScoreRepository, ScoreManager, modelos de ronda
│       │   │   └── infrastructure/                # SqliteScoreRepository (transacciones ACID)
│       │   ├── player/
│       │   │   ├── service/                       # IPlayerService, IPlayerRepository, PlayerSessionManager
│       │   │   └── infrastructure/                # SqlitePlayerRepository
│       │   ├── gameplay/
│       │   │   └── orchestrator/                  # IGameController, GameOrchestrator (Mediador), RoomRuntime y vistas filtradas
│       │   └── infrastructure/web/                # GameServer, LobbyHttpHandler, GameWebSocketHandler y DTOs
│       └── resources/
│           ├── schema.sql                         # DDL SQLite (Jugador, Partida, ParticipantePartida, Ronda, PuntajeRonda)
│           └── static/
│               ├── index.html                     # Lobby, sala de espera, mesa de juego y modales
│               ├── css/styles.css                 # Layout responsive (Grid/Flexbox) y 10 casillas apilables
│               ├── js/
│               │   ├── app.js                     # Cliente HTTP/WS, reconexión vía localStorage y renderizado
│               │   └── board.js                   # Tablero local de 10 casillas (clic/toque y drag & drop)
│               └── assets/cards/                  # Imágenes de cartas (cardback, clubs, diamonds, hearts, jokers, spades)
└── tests/
    ├── architecture/
    │   └── ArchitectureFitnessTest.java           # Fitness functions RG-01 a RG-04 (ArchUnit + JavaParser)
    └── unit/
        ├── architecture/                          # TransportIsolationTest
        ├── core/                                  # GameConfigAndPoliciesTest
        ├── deck/                                  # DeckManagerTest
        ├── rules/                                 # HandPartitionerTest, ClassicRulesStrategyTest, ApuntadoRulesStrategyTest, MixedModeRulesTest
        ├── scoring/                               # ScoreManagerAndPenaltyTest, SqliteScoreTransactionTest
        ├── player/                                # PlayerSessionManagerSqliteTest
        ├── gameplay/                              # GameOrchestratorIntegrationTest, MultiplayerMatchEndToEndTest
        └── infrastructure/                        # WebServerAndWebSocketTest, WebSocketGameplayEndToEndTest
```

### Diagramas de arquitectura — Modelo C4 con Mermaid

A continuación se documenta el sistema completo aplicando los **cuatro niveles de zoom del modelo C4** (Contexto, Contenedores, Componentes y Código) junto con los **dos diagramas complementarios** (Dinámico y Despliegue).

#### 1. Nivel 1 — Diagrama de Contexto (`C4Context`)

Muestra el sistema **Clásica & Apuntado 101** en el centro como una sola caja, rodeado por los perfiles de jugador y los servicios externos del entorno.

```mermaid
C4Context
  title Clásica y Apuntado 101 - Contexto

  Person(anfitrion, "Jugador Anfitrión", "Crea sala y define reglas")
  System(juegoSys, "Clásica y Apuntado 101", "Partidas multijugador de 2 a 16 jugadores")
  Person(invitado, "Jugador Invitado", "Se une con código de 6 dígitos")

  System_Ext(portapapeles, "Portapapeles", "Copia código para compartir")
  System_Ext(redLan, "Red Local LAN", "Descubre IPs Wi-Fi y Ethernet")

  Rel(anfitrion, juegoSys, "Crea sala y juega")
  Rel(invitado, juegoSys, "Se une y juega")
  Rel(juegoSys, portapapeles, "Copia código")
  Rel(juegoSys, redLan, "Consulta IP LAN")

  UpdateRelStyle(anfitrion, juegoSys, $offsetX="-45", $offsetY="-25")
  UpdateRelStyle(invitado, juegoSys, $offsetX="-35", $offsetY="-25")
  UpdateRelStyle(juegoSys, portapapeles, $offsetX="-65", $offsetY="-5")
  UpdateRelStyle(juegoSys, redLan, $offsetX="15", $offsetY="-5")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

#### 2. Nivel 2 — Diagrama de Contenedores (`C4Container`)

Abre la caja del sistema alineando en cuatro columnas a los actores/sistemas externos con sus contenedores vecinos, especificando tecnología y protocolo sin cruces de líneas.

```mermaid
C4Container
  title Clásica y Apuntado 101 - Contenedores

  System_Ext(portapapeles, "Portapapeles", "Copia código de sala")
  Person(anfitrion, "Jugador Anfitrión", "Crea y configura sala")
  Person(invitado, "Jugador Invitado", "Se une con código")
  System_Ext(redLan, "Red Local LAN", "Interfaces IPv4 del SO")

  System_Boundary(b, "Clásica y Apuntado 101") {
    ContainerDb(localStore, "Sesión Local", "localStorage", "Guarda token de reconexión")
    Container(webSpa, "Cliente Web SPA", "HTML5, CSS3, JS", "Lobby, mesa y 10 casillas")
    Container(gameServer, "Servidor de Juego", "Java 21, Javalin 6.3", "REST, WebSockets y reglas")
    ContainerDb(sqliteDb, "Base de Datos", "SQLite 3.46", "Partidas y puntajes ACID")
  }

  Rel(anfitrion, webSpa, "Usa mesa", "HTTP / WS")
  Rel(invitado, webSpa, "Usa mesa", "HTTP / WS")
  Rel(webSpa, portapapeles, "Copia código", "Clipboard API")
  Rel(webSpa, localStore, "Guarda sesión", "Web Storage")
  Rel(webSpa, gameServer, "Sincroniza", "REST / JSON WS")
  Rel(gameServer, redLan, "Descubre IP", "Network API")
  Rel(gameServer, sqliteDb, "Lee y escribe", "JDBC")

  UpdateRelStyle(anfitrion, webSpa, $offsetX="-55", $offsetY="-10")
  UpdateRelStyle(invitado, webSpa, $offsetX="10", $offsetY="-10")
  UpdateRelStyle(webSpa, portapapeles, $offsetX="-75", $offsetY="-15")
  UpdateRelStyle(webSpa, localStore, $offsetX="-35", $offsetY="-30")
  UpdateRelStyle(webSpa, gameServer, $offsetX="-35", $offsetY="-30")
  UpdateRelStyle(gameServer, redLan, $offsetX="15", $offsetY="-15")
  UpdateRelStyle(gameServer, sqliteDb, $offsetX="-35", $offsetY="-30")
  UpdateLayoutConfig($c4ShapeInRow="4", $c4BoundaryInRow="1")
```

#### 3. Nivel 3 — Diagrama de Componentes (`C4Component`)

Hace zoom dentro del **Servidor de Juego** ubicando a `GameOrchestrator` en el centro de una cuadrícula `3x3`: hacia arriba conecta con transporte y módulos persistentes (**RG-01**), a los lados con reglas y mazo (**RG-03**), y hacia abajo despacha las estrategias independientes (**RG-02**).

```mermaid
C4Component
  title Servidor de Juego - Componentes

  Container(webSpa, "Cliente Web SPA", "HTML5, Vanilla JS", "Lobby y mesa interactiva")
  ContainerDb(sqliteDb, "Base de Datos", "SQLite 3.46", "Tablas de partidas y rondas")

  Container_Boundary(api, "Servidor de Juego Modular") {
    Component(transport, "Adaptadores Web", "Javalin REST / WS", "LobbyHttp y GameWebSocket (RG-01)")
    Component(playerComp, "Módulo Jugadores", "app.player", "Salas, sesiones y repo SQLite")
    Component(scoringComp, "Módulo Puntajes", "app.scoring", "Penalizaciones y repo ACID")

    Component(rulesComp, "Motor de Reglas", "app.rules.engine", "RuleEngine y HandPartitioner")
    Component(orchestrator, "GameOrchestrator", "Mediador", "Coordina turnos y módulos (RG-03)")
    Component(deckComp, "Módulo de Mazo", "app.deck", "1-4 barajas, Jokers y reciclado")

    Component(classicComp, "Reglas Clásica", "app.rules.classic", "5 evaluadores Regular (RG-02)")
    Component(apuntadoComp, "Reglas Apuntado", "app.rules.apuntado", "3-3-3 + sobrante bajo (RG-02)")
  }

  Rel(webSpa, transport, "Solicita y juega", "REST / WS")
  Rel(transport, orchestrator, "Delega comandos", "IGameController")
  Rel(orchestrator, playerComp, "Sesiones", "IPlayerService")
  Rel(orchestrator, scoringComp, "Liquida ronda", "IScoreService")
  Rel(orchestrator, deckComp, "Reparte y roba", "IDeckService")
  Rel(orchestrator, rulesComp, "Valida mano", "IRuleEngine")
  Rel(rulesComp, classicComp, "Evalúa Regular", "Strategy")
  Rel(rulesComp, apuntadoComp, "Evalúa Apuntado", "Strategy")
  Rel(playerComp, sqliteDb, "Guarda salas", "JDBC")
  Rel(scoringComp, sqliteDb, "Commit ACID", "JDBC")

  UpdateRelStyle(webSpa, transport, $offsetX="-80", $offsetY="-5")
  UpdateRelStyle(transport, orchestrator, $offsetX="-75", $offsetY="15")
  UpdateRelStyle(orchestrator, playerComp, $offsetX="-55", $offsetY="0")
  UpdateRelStyle(orchestrator, scoringComp, $offsetX="15", $offsetY="15")
  UpdateRelStyle(orchestrator, deckComp, $offsetX="-35", $offsetY="-28")
  UpdateRelStyle(orchestrator, rulesComp, $offsetX="-35", $offsetY="-28")
  UpdateRelStyle(rulesComp, classicComp, $offsetX="-80", $offsetY="0")
  UpdateRelStyle(rulesComp, apuntadoComp, $offsetX="12", $offsetY="-5")
  UpdateRelStyle(playerComp, sqliteDb, $offsetX="-70", $offsetY="-5")
  UpdateRelStyle(scoringComp, sqliteDb, $offsetX="15", $offsetY="-10")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

#### 4. Nivel 4 — Diagrama de Código / Clases (`classDiagram`)

Incluye la totalidad de las **67 clases, interfaces, clases abstractas, records, enums y excepciones** del sistema organizadas de izquierda a derecha (`direction LR`) en ramas jerárquicas sin cruces, destacando el patrón **Template Method** en `app.rules.classic` (`AbstractPatternCloseEvaluator` y sus subclases evaluadoras con `CC <= 10`, **RG-04**).

```mermaid
classDiagram
  direction LR

  class Main {
    +main(args) void
    +buildServer(jdbcUrl) GameServer
  }

  class GameServer {
    -Javalin javalin
    +start(port) GameServer
    +stop() void
  }

  class LobbyHttpHandler {
    -IGameController gameController
    +registerRoutes(app) void
  }

  class CreateRoomRequest {
    +String hostName
    +String gameMode
    +Integer maxPlayers
  }

  class JoinRoomRequest {
    +String playerName
  }

  class ReconnectRequest {
    +String sessionToken
    +String playerId
  }

  class UpdateConfigRequest {
    +String requesterPlayerId
    +String gameMode
  }

  class GameWebSocketHandler {
    -IGameController gameController
    +registerRoutes(app) void
  }

  class WsInboundMessage {
    +String type
    +String playerId
    +String cardId
    +String closeMode
  }

  class WsOutboundMessage {
    +String type
    +Object payload
    +String error
  }

  class IGameController {
    <<interface>>
    +createRoomSession(host, cfg) SessionTicket
    +startGame(code, playerId) PlayerGameView
    +drawFromDeck(code, playerId) PlayerGameView
    +discard(code, playerId, cardId) PlayerGameView
    +declareClose(code, playerId, cardId, mode) RoundSummary
  }

  class GameOrchestrator {
    -IRuleEngine ruleEngine
    -IPlayerService playerService
    -Map~String, RoomRuntime~ activeRooms
    +startGame(code, playerId) PlayerGameView
    +declareClose(code, playerId, cardId, mode) RoundSummary
  }

  class RoomRuntime {
    -IDeckService deckService
    -IScoreService scoreService
    -TurnPhase turnPhase
    -RoundSummary lastRoundSummary
  }

  class TurnPhase {
    <<enumeration>>
    WAITING_START
    MUST_DRAW
    MUST_DISCARD
    ROUND_ENDED
  }

  class RoundSummary {
    <<record>>
    +int roundNumber
    +String winnerPlayerId
    +String closeType
    +boolean matchFinished
  }

  class PlayerGameView {
    <<record>>
    +String roomCode
    +TurnPhase turnPhase
    +List~Card~ viewerHand
    +List~OpponentView~ players
  }

  class OpponentView {
    <<record>>
    +String playerId
    +int accumulatedScore
    +int cardCount
  }

  class RoomOverview {
    <<record>>
    +String roomCode
    +String status
    +boolean canStart
  }

  class SessionTicket {
    <<record>>
    +String matchId
    +String roomCode
    +String playerId
    +String sessionToken
  }

  class LeaveResult {
    <<record>>
    +String roomCode
    +String leavingPlayerId
    +boolean matchEndedByForfeit
  }

  class GameConfig {
    -GameMode gameMode
    -int maxPlayers
    -int deckCount
    -boolean includeJokers
    -int apuntadoCloseLimit
    +isDeckCountSufficientFor(count) boolean
  }

  class GameMode {
    <<enumeration>>
    CLASSIC
    APUNTADO
    MIXED
  }

  class CardValuePolicy {
    <<enumeration>>
    STANDARD
    ACE_TEN
    ACE_ELEVEN
    FACE_SEQUENTIAL
  }

  class CyclePolicy {
    <<enumeration>>
    CYCLIC
    LINEAR
    LINEAR_ACE_LOW
  }

  class EliminationLimit {
    <<enumeration>>
    LIMIT_51
    LIMIT_101
    LIMIT_151
    LIMIT_201
    LIMIT_251
  }

  class IDeckService {
    <<interface>>
    +initialize(cfg) void
    +dealHand(count) List~Card~
    +drawFromDeck() Card
    +recycleDiscardPile() boolean
  }

  class DeckManager {
    -Deque~Card~ drawPile
    -Deque~Card~ discardPile
    +drawFromDeck() Card
    +recycleDiscardPile() boolean
  }

  class Card {
    <<record>>
    +String id
    +Suit suit
    +Rank rank
    +CardBack back
    +getImagePath() String
  }

  class Suit {
    <<enumeration>>
    SPADES
    HEARTS
    DIAMONDS
    CLUBS
    JOKER
  }

  class Rank {
    <<enumeration>>
    ACE
    TWO
    THREE
    FOUR
    FIVE
    SIX
    SEVEN
    EIGHT
    NINE
    TEN
    JACK
    QUEEN
    KING
    JOKER
  }

  class CardBack {
    <<enumeration>>
    RED
    BLUE
  }

  class IRuleEngine {
    <<interface>>
    +evaluateClose(hand, cfg, mode) CloseEvaluation
    +evaluateHand(hand, cfg) HandPartition
  }

  class RuleEngine {
    -Map~GameMode, IGameRulesStrategy~ strategies
    -MeldValidator meldValidator
    -HandPartitioner handPartitioner
    +evaluateClose(hand, cfg, mode) CloseEvaluation
  }

  class HandPartitioner {
    -MeldValidator meldValidator
    +findBestPartition(hand, cfg) HandPartition
    +findExactPartition(hand, pattern, policy) Optional~HandPartition~
  }

  class MeldValidator {
    +classify(cards, policy) Optional~MeldType~
    +isValidMeld(cards, policy) boolean
  }

  class HandPartition {
    <<record>>
    +List~Meld~ melds
    +List~Card~ deadwood
    +int deadwoodPoints
  }

  class Meld {
    <<record>>
    +MeldType type
    +List~Card~ cards
  }

  class MeldType {
    <<enumeration>>
    STRAIGHT
    SET
    MIRROR
  }

  class CloseEvaluation {
    <<record>>
    +boolean canClose
    +String closeType
    +int closeBonus
  }

  class IGameRulesStrategy {
    <<interface>>
    +getMode() GameMode
    +evaluateClose(hand, cfg) CloseEvaluation
    +evaluateHand(hand, cfg) HandPartition
  }

  class ApuntadoRulesStrategy {
    -HandPartitioner partitioner
    +evaluateClose(hand, cfg) CloseEvaluation
  }

  class ClassicRulesStrategy {
    -HandPartitioner partitioner
    -List~IClassicCloseEvaluator~ evaluators
    +evaluateClose(hand, cfg) CloseEvaluation
  }

  class IClassicCloseEvaluator {
    <<interface>>
    +getCloseType() String
    +getBonusPoints() int
    +evaluate(hand, cfg, part) Optional~CloseEvaluation~
  }

  class FourJokersEvaluator {
    +evaluate(hand, cfg, part) Optional~CloseEvaluation~
  }

  class AbstractPatternCloseEvaluator {
    <<abstract>>
    -String closeType
    -int bonusPoints
    +evaluate(hand, cfg, part) Optional~CloseEvaluation~
    #targetPattern() List~Integer~
  }

  class FullStraightEvaluator {
    #targetPattern() List~Integer~
  }

  class SevenThreeEvaluator {
    #targetPattern() List~Integer~
  }

  class FourSixEvaluator {
    #targetPattern() List~Integer~
  }

  class FourThreeThreeEvaluator {
    #targetPattern() List~Integer~
  }

  class IScoreService {
    <<interface>>
    +calculatePenalty(cards, policy) int
    +settleAndPersistRound(matchId, round, bonus) Map
  }

  class ScoreManager {
    -PenaltyCalculator penaltyCalculator
    -IScoreRepository scoreRepository
    +settleAndPersistRound(matchId, round, bonus) Map
  }

  class PenaltyCalculator {
    +calculateDeadwoodPenalty(cards, policy) int
  }

  class RoundScoreResult {
    <<record>>
    +String playerId
    +int roundDelta
    +int accumulatedScore
    +boolean eliminated
  }

  class RoundHistoryEntry {
    <<record>>
    +int roundNumber
    +String winnerPlayerId
    +String closeType
  }

  class IScoreRepository {
    <<interface>>
    +persistRoundSettlement(matchId, round, results) void
    +findRoundHistory(matchId) List~RoundHistoryEntry~
  }

  class SqliteScoreRepository {
    -SqliteDatabaseManager database
    +persistRoundSettlement(matchId, round, results) void
  }

  class ScorePersistenceException {
    +String message
  }

  class IPlayerService {
    <<interface>>
    +createRoom(host, cfg) JoinResult
    +joinRoom(code, name) JoinResult
    +reconnect(code, token) Player
  }

  class PlayerSessionManager {
    -IPlayerRepository repository
    +createRoom(host, cfg) JoinResult
    +reconnect(code, token) Player
  }

  class JoinResult {
    <<record>>
    +RoomSession room
    +Player player
  }

  class RoomSession {
    <<record>>
    +String matchId
    +String roomCode
    +MatchStatus status
    +List~Player~ players
  }

  class Player {
    -String playerId
    -String name
    -ParticipantStatus status
    +isActive() boolean
  }

  class ParticipantStatus {
    <<enumeration>>
    ACTIVO
    ELIMINADO
    ABANDONADO
  }

  class MatchStatus {
    <<enumeration>>
    ESPERANDO
    EN_CURSO
    FINALIZADA
  }

  class IPlayerRepository {
    <<interface>>
    +createMatchWithHost(matchId, code, cfg, host) void
    +findRoomByCode(code) Optional~RoomSession~
  }

  class SqlitePlayerRepository {
    -SqliteDatabaseManager database
    +findRoomByCode(code) Optional~RoomSession~
  }

  class SqliteDatabaseManager {
    -String jdbcUrl
    +openConnection() Connection
    +initializeSchema() void
  }

  Main --> GameServer
  Main --> IGameController

  GameServer *-- LobbyHttpHandler
  LobbyHttpHandler --> CreateRoomRequest
  LobbyHttpHandler --> JoinRoomRequest
  LobbyHttpHandler --> ReconnectRequest
  LobbyHttpHandler --> UpdateConfigRequest

  GameServer *-- GameWebSocketHandler
  GameWebSocketHandler --> WsInboundMessage
  GameWebSocketHandler --> WsOutboundMessage

  IGameController <|.. GameOrchestrator

  GameOrchestrator *-- RoomRuntime
  RoomRuntime --> TurnPhase
  RoomRuntime --> RoundSummary
  GameOrchestrator --> PlayerGameView
  PlayerGameView *-- OpponentView
  GameOrchestrator --> RoomOverview
  GameOrchestrator --> SessionTicket
  GameOrchestrator --> LeaveResult

  GameOrchestrator --> GameConfig
  GameConfig --> GameMode
  GameConfig --> CardValuePolicy
  GameConfig --> CyclePolicy
  GameConfig --> EliminationLimit

  GameOrchestrator --> IDeckService
  IDeckService <|.. DeckManager
  DeckManager *-- Card
  Card --> Suit
  Card --> Rank
  Card --> CardBack

  GameOrchestrator --> IRuleEngine
  IRuleEngine <|.. RuleEngine
  RuleEngine *-- HandPartitioner
  HandPartitioner *-- MeldValidator
  HandPartitioner --> HandPartition
  HandPartition *-- Meld
  Meld --> MeldType
  RuleEngine --> CloseEvaluation

  RuleEngine --> IGameRulesStrategy
  IGameRulesStrategy <|.. ApuntadoRulesStrategy
  IGameRulesStrategy <|.. ClassicRulesStrategy
  ClassicRulesStrategy "1" *-- "5" IClassicCloseEvaluator
  IClassicCloseEvaluator <|.. FourJokersEvaluator
  IClassicCloseEvaluator <|.. AbstractPatternCloseEvaluator
  AbstractPatternCloseEvaluator <|-- FullStraightEvaluator
  AbstractPatternCloseEvaluator <|-- SevenThreeEvaluator
  AbstractPatternCloseEvaluator <|-- FourSixEvaluator
  AbstractPatternCloseEvaluator <|-- FourThreeThreeEvaluator

  GameOrchestrator --> IScoreService
  IScoreService <|.. ScoreManager
  ScoreManager *-- PenaltyCalculator
  ScoreManager --> RoundScoreResult
  ScoreManager --> RoundHistoryEntry
  ScoreManager --> IScoreRepository
  IScoreRepository <|.. SqliteScoreRepository
  SqliteScoreRepository --> ScorePersistenceException

  GameOrchestrator --> IPlayerService
  IPlayerService <|.. PlayerSessionManager
  PlayerSessionManager --> JoinResult
  JoinResult *-- RoomSession
  RoomSession --> MatchStatus
  RoomSession *-- Player
  Player --> ParticipantStatus
  PlayerSessionManager --> IPlayerRepository
  IPlayerRepository <|.. SqlitePlayerRepository

  SqliteScoreRepository --> SqliteDatabaseManager
  SqlitePlayerRepository --> SqliteDatabaseManager
```

#### 5. Diagrama Complementario — Dinámico (`C4Dynamic`)

Recorrido paso a paso (`1.` a `8.`) del cierre de ronda (`DECLARE_CLOSE`) y su liquidación transaccional ACID, distribuido en cuadrícula `2x3` con desplazamientos de etiquetas para separar ida y vuelta.

```mermaid
C4Dynamic
  title Flujo Dinámico - Cierre y Liquidación de Ronda

  Container(webSpa, "Cliente Web SPA", "HTML5, JS", "Mesa de los jugadores")
  ContainerDb(sqliteDb, "Base de Datos", "SQLite 3.46", "Rondas y puntajes")

  Container_Boundary(api, "Servidor de Juego Modular") {
    Component(wsCtrl, "WebSocketHandler", "Javalin WS", "Canal /ws/{roomCode}")
    Component(orchestrator, "GameOrchestrator", "Mediador", "Coordina cierre")
    Component(scoreRepo, "SqliteScoreRepo", "JDBC ACID", "Persiste liquidación")

    Component(playerMod, "PlayerManager", "IPlayerService", "Actualiza estados")
    Component(ruleEngine, "RuleEngine", "IRuleEngine", "Valida combinación")
    Component(scoreMod, "ScoreManager", "IScoreService", "Calcula puntajes")
  }

  Rel(webSpa, wsCtrl, "1. DECLARE_CLOSE", "WS")
  Rel(wsCtrl, orchestrator, "2. declareClose()", "Java")
  Rel(orchestrator, ruleEngine, "3. Valida mano", "Java")
  Rel(orchestrator, scoreMod, "4. Liquida puntos", "Java")
  Rel(scoreMod, scoreRepo, "5. Guarda ronda", "Java")
  Rel(scoreRepo, sqliteDb, "6. BEGIN y COMMIT", "JDBC")
  Rel(orchestrator, playerMod, "7. Verifica ganador", "Java")
  Rel(wsCtrl, webSpa, "8. ROUND_CLOSED", "WS")

  UpdateRelStyle(webSpa, wsCtrl, $offsetX="-95", $offsetY="-18")
  UpdateRelStyle(wsCtrl, webSpa, $offsetX="14", $offsetY="14")
  UpdateRelStyle(wsCtrl, orchestrator, $offsetX="-38", $offsetY="-28")
  UpdateRelStyle(orchestrator, ruleEngine, $offsetX="-55", $offsetY="0")
  UpdateRelStyle(orchestrator, scoreMod, $offsetX="15", $offsetY="-12")
  UpdateRelStyle(scoreMod, scoreRepo, $offsetX="14", $offsetY="0")
  UpdateRelStyle(scoreRepo, sqliteDb, $offsetX="14", $offsetY="-10")
  UpdateRelStyle(orchestrator, playerMod, $offsetX="-95", $offsetY="-12")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

#### 6. Diagrama Complementario — Despliegue (`C4Deployment`)

Modela exclusivamente los nodos de ejecución en tiempo real (consistentes con los contenedores del Nivel 2): el **Servidor Local** en la columna central flanqueado por los dispositivos **PC** y **Móvil LAN**, con apilado vertical interno (`1` contenedor por fila) para mantener conexiones de red horizontales sin cruces.

```mermaid
C4Deployment
  title Clásica y Apuntado 101 - Despliegue

  Deployment_Node(pcDevice, "Jugador en PC", "Navegador Escritorio") {
    Container(webPc, "Cliente Web PC", "HTML5, CSS3, JS", "Tablero drag and drop")
    ContainerDb(storePc, "Sesión PC", "localStorage", "Token de reconexión")
  }

  Deployment_Node(hostNode, "Servidor Local (Host)", "JVM 21 · Red LAN 0.0.0.0:7070") {
    Container(gameServer, "Servidor de Juego", "Javalin 6.3", "REST, WebSockets y dominio")
    ContainerDb(sqliteDb, "SQLite Embebido", "juego-cartas.db", "Persistencia local ACID")
  }

  Deployment_Node(mobileDevice, "Jugador en Móvil", "Navegador Wi-Fi LAN") {
    Container(webMobile, "Cliente Web Móvil", "HTML5, CSS3, JS", "Tablero táctil apilable")
    ContainerDb(storeMobile, "Sesión Móvil", "localStorage", "Token de reconexión")
  }

  Rel(webPc, gameServer, "Juega en vivo", "HTTP / WS :7070")
  Rel(webMobile, gameServer, "Juega por LAN", "HTTP / WS :7070")
  Rel(webPc, storePc, "Guarda token", "Web Storage")
  Rel(gameServer, sqliteDb, "SQL ACID", "JDBC")
  Rel(webMobile, storeMobile, "Guarda token", "Web Storage")

  UpdateRelStyle(webPc, gameServer, $offsetX="-40", $offsetY="-28")
  UpdateRelStyle(webMobile, gameServer, $offsetX="-40", $offsetY="-28")
  UpdateRelStyle(webPc, storePc, $offsetX="12", $offsetY="-5")
  UpdateRelStyle(gameServer, sqliteDb, $offsetX="12", $offsetY="-5")
  UpdateRelStyle(webMobile, storeMobile, $offsetX="12", $offsetY="-5")
  UpdateLayoutConfig($c4ShapeInRow="1", $c4BoundaryInRow="3")
```

---

## 3. Requisitos

- **Java JDK 21** (`<maven.compiler.release>21</maven.compiler.release>` en `pom.xml`).
- **Apache Maven 3.8+** (compatible con los plugins declarados en `pom.xml`).
- **Navegador web moderno** (escritorio o móvil) con soporte para WebSockets y `localStorage`.

---

## 4. Instalación

1. Clona o abre el repositorio y sitúate en la carpeta raíz del proyecto (`codigo-1`):

   ```bash
   cd codigo-1
   ```

2. Verifica que cuentas con Java 21 y Maven instalados correctamente:

   ```bash
   java -version
   mvn -version
   ```

3. Descarga las dependencias y compila el proyecto:

   ```bash
   mvn dependency:resolve
   mvn clean compile
   ```

### Base de datos SQLite embebida

No es necesario instalar ni configurar ningún motor de base de datos externo. Al iniciar `app.Main`, `SqliteDatabaseManager` crea automáticamente el archivo local `juego-cartas.db` (configurable mediante `-Dapp.db=jdbc:sqlite:...` o la variable de entorno `DB_URL`), activa `PRAGMA foreign_keys = ON` y ejecuta de forma transaccional `src/main/resources/schema.sql`, creando las tablas:

- `Jugador`
- `Partida`
- `ParticipantePartida`
- `Ronda`
- `PuntajeRonda`

Además, incluye migraciones automáticas para bases existentes (soporte de modalidad `MIXED`, hasta 16 jugadores, columna `limite_cierre_apuntado` y estado `ABANDONADO`).

---

## 5. Ejecución

### Ejecutar la suite completa de pruebas, arquitectura y Checkstyle

```bash
mvn clean verify
```

Este comando compila el proyecto, ejecuta las **89 pruebas automatizadas** distribuidas en **15 clases** (unitarias, integración, E2E multijugador/WebSockets, transacciones ACID SQLite y pruebas de arquitectura con ArchUnit/JavaParser) y corre la verificación de **Checkstyle** (`CC <= 10`).

### Arrancar el servidor web y WebSocket

```bash
mvn compile exec:java "-Dexec.mainClass=app.Main"
```

> El puerto por defecto es `7070` y puede sobrescribirse con `-Dapp.port=8080` o con la variable de entorno `PORT`.

### Acceso a la aplicación

- **En el mismo equipo:** abre `http://localhost:7070` en tu navegador.
- **Desde otros dispositivos en la misma red local (Wi-Fi / Ethernet):** el servidor escucha en `0.0.0.0` e imprime automáticamente en consola las direcciones LAN detectadas. Abre `http://<IP_LOCAL>:7070` desde un celular u otro PC en la misma red.

---

## 6. Tecnologías

Todas las versiones listadas provienen directamente de `pom.xml`:

| Categoría | Tecnología | Versión | Uso en el proyecto |
| :--- | :--- | :---: | :--- |
| Lenguaje | Java (JDK) | `21` | Núcleo de dominio, reglas, orquestador y servidor |
| Build & Gestión | Apache Maven | `3.8+` | Gestión de dependencias, empaquetado y verificación (`Surefire 3.2.5`, `Checkstyle Plugin 3.3.1`) |
| Servidor Web / WS | Javalin (`io.javalin:javalin`) | `6.3.0` | API HTTP REST, canal WebSocket `/ws/{roomCode}` y servicio de archivos estáticos |
| Serialización | Jackson Databind (`jackson-databind`) | `2.17.2` | Serialización/deserialización JSON en REST y WebSockets |
| Persistencia | SQLite JDBC (`org.xerial:sqlite-jdbc`) | `3.46.1.0` | Base de datos embebida con transacciones ACID (`BEGIN`/`COMMIT`/`ROLLBACK`) |
| Logging | SLF4J Simple (`slf4j-simple`) | `2.0.16` | Registro de eventos del servidor y direcciones LAN |
| Frontend | HTML5, CSS3 (Grid/Flexbox), Vanilla JS | — | Interfaz *responsive* PC/móvil, tablero local de 10 casillas y reconexión vía `localStorage` |
| Pruebas Unitarias / E2E | JUnit Jupiter (`junit-jupiter`) | `5.10.2` | Suite unitaria, integración, E2E multijugador y WebSockets |
| Fitness Functions | ArchUnit (`archunit-junit5`) | `1.3.0` | Verificación de RG-01, RG-02, RG-03 y aislamiento de transporte |
| Análisis AST | JavaParser (`javaparser-core`) | `3.25.10` | Cálculo de complejidad ciclomática (`CC <= 10`) en pruebas de arquitectura |
| Análisis Estático | Checkstyle (`checkstyle`) | `10.12.7` | Validación obligatoria de `CC <= 10` en `app/rules` y `app/scoring/calculator` |

---

## 7. Ejemplos de uso

### Flujo de una partida multijugador en la interfaz web

1. **Crear sala (Anfitrión):** en `http://localhost:7070`, completa tu nombre en el panel **Crear Nueva Sala**, selecciona modalidad (`Clásica (Regular)`, `Apuntado a 101` o `Mixto`), límite de eliminación (`51`–`251`), máximo de jugadores (`2`–`16`), barajas (`1`–`4`), límite de cierre en Apuntado (si aplica), política de valor de cartas, política de escaleras y si deseas incluir Jokers. Haz clic en **Crear Sala**.
2. **Compartir el código de 6 dígitos:** copia el código alfanumérico mostrado en la sala de espera (botón superior o texto resaltado) y compártelo con los demás jugadores.
3. **Unir más jugadores:** abre una segunda ventana (o ventana de incógnito, o un celular en la misma red Wi-Fi vía `http://<IP_LOCAL>:7070`), ingresa un nombre y el código de 6 dígitos en **Unirse a una Sala**. Al escribir los 6 caracteres, el cliente consulta automáticamente la vista previa de la sala (`GET /api/rooms/{roomCode}`).
4. **Iniciar partida:** cuando haya al menos 2 jugadores en la sala de espera, el anfitrión pulsa **Iniciar Partida** (`START_GAME`). Cada jugador recibe 10 cartas visibles solo para sí mismo; de los oponentes únicamente se muestran la cantidad de cartas y el color de reverso (rojo/azul).
5. **Organizar la mano localmente:** usa el tablero inferior de **10 casillas apilables** (`board.js`) para agrupar escaleras y ternas sin afectar al servidor:
   - Toca/haz clic en una carta y luego en una casilla destino, o arrastra y suelta (*drag & drop*) cartas entre casillas.
   - Usa los botones rápidos **Ordenar por Palo**, **Ordenar por Valor** o **Distribuir**.
6. **Jugar un turno:**
   - **Fase de robo (`MUST_DRAW`):** roba una carta haciendo clic en el **Mazo** (`DRAW_DECK`) o toma la carta superior visible del **Pozo de Descarte** (`DRAW_DISCARD`).
   - **Fase de descarte (`MUST_DISCARD`):** selecciona una carta y pulsa **Descartar seleccionada** (o arrástrala directamente al pozo) para enviar `DISCARD`. No se permite descartar en el mismo turno la carta recién tomada del pozo.
7. **Declarar cierre:** pulsa **Declarar Cierre** al inicio de tu turno (únicamente en fase `MUST_DRAW` con tus 10 cartas en mano, antes de robar; si ya robaste una carta y estás en `MUST_DISCARD`, debes descartar primero y declarar cierre al inicio de tu próximo turno).
   - Si la sala está en modalidad **Mixta (`MIXED`)**, se abrirá el modal **Declarar Cierre — Modo Mixto** para elegir entre **Cerrar por Regular (Clásica)** (`CLASSIC`) o **Cerrar por Apuntado** (`APUNTADO`).
   - Al validarse el cierre, se muestra el modal **Resumen de Ronda** con puntos de la ronda, acumulados y jugadores eliminados o ganador final.
8. **Reconexión tras caída o recarga (`F5`):** la sesión se guarda automáticamente en `localStorage` bajo la clave `juego_cartas_session_v1` (`roomCode`, `matchId`, `playerId`, `playerName`, `sessionToken` y `host`).
   - Ante una desconexión temporal del WebSocket, el cliente intenta reconectarse automáticamente cada ~2.2 s enviando `RECONNECT`.
   - Si recargas la página (`F5`), en el lobby aparecerá el banner **Sesión activa detectada** con el botón **Reconectar** para volver inmediatamente a tu asiento y recuperar tu mano exacta.

### Referencia rápida de API HTTP REST (`LobbyHttpHandler`)

| Método | Ruta | Descripción |
| :---: | :--- | :--- |
| `GET` | `/api/health` | Verificación de estado (`{"status": "UP"}`) |
| `GET` | `/api/config/options` | Modalidades, políticas, rangos permitidos y configuración por defecto |
| `POST` | `/api/rooms` | Crea una sala y devuelve un `SessionTicket` (`201 Created`) |
| `GET` | `/api/rooms/{roomCode}` | Consulta resumen de una sala (`RoomOverview`) |
| `POST` | `/api/rooms/{roomCode}/join` | Une un jugador a la sala y devuelve su `SessionTicket` |
| `POST` | `/api/rooms/{roomCode}/reconnect` | Valida `sessionToken` o `playerId` y recupera el `SessionTicket` |
| `POST` | `/api/rooms/{roomCode}/leave` | Registra abandono definitivo del jugador en la sala |
| `PUT` | `/api/rooms/{roomCode}/config` | Permite al anfitrión actualizar `GameConfig` antes de iniciar |

Ejemplo de creación de sala (`POST /api/rooms`):

```json
{
  "hostName": "Mateo",
  "gameMode": "MIXED",
  "maxPlayers": 4,
  "deckCount": 2,
  "includeJokers": true,
  "cardValuePolicy": "STANDARD",
  "cyclePolicy": "CYCLIC",
  "eliminationLimit": 101,
  "apuntadoCloseLimit": 5
}
```

### Referencia rápida de WebSocket (`/ws/{roomCode}` en `GameWebSocketHandler`)

- **Eventos entrantes (cliente → servidor):**
  - `JOIN` — vincula o une un jugador a la sala (`playerId` + `sessionToken`, o `playerName`).
  - `RECONNECT` — restablece la sesión activa con `playerId` y `sessionToken`.
  - `START_GAME` — inicia la partida (solo anfitrión, mínimo 2 jugadores).
  - `DRAW_DECK` — roba la carta superior del mazo.
  - `DRAW_DISCARD` — roba la carta superior del pozo de descarte.
  - `DISCARD` — descarta `cardId` al pozo.
  - `DECLARE_CLOSE` — declara cierre al inicio del turno (estrictamente en fase `MUST_DRAW` con 10 cartas en mano; requiere `closeMode` en modo `MIXED`, aceptando `"CLASSIC"` / `"REGULAR"` o `"APUNTADO"`).
  - `LEAVE_ROOM` — abandona definitivamente la sala/partida.
  - `SYNC_STATE` — solicita reenvío puntual de `GAME_STATE`.

- **Eventos salientes (servidor → cliente):** `JOINED`, `RECONNECTED`, `GAME_STATE` (filtrado por destinatario: `viewerHand` solo contiene las cartas propias y `players` expone únicamente `cardCount` y `cardBacks`), `ROUND_CLOSED`, `LEFT_ROOM`, `PLAYER_LEFT` y `ERROR`.

Ejemplo de cierre en modo `MIXED` por WebSocket (en fase `MUST_DRAW`):

```json
{
  "type": "DECLARE_CLOSE",
  "playerId": "a1b2c3d4-...",
  "closeMode": "APUNTADO"
}
```

**Formato del `cardId`** (usado en `DISCARD` y generado en `DeckManager.addSingleDeck`): `D<nº baraja>-<PALO>-<RANGO>`.

| Parte | Ejemplo | Significado |
|-------|---------|-------------|
| `D<n>` | `D1` | Número de baraja de la que proviene la carta (`1` a `4`). Impar → reverso rojo, par → reverso azul. Permite distinguir cartas idénticas cuando se juega con varias barajas. |
| `<PALO>` | `HEARTS` | Nombre del enum `Suit`: `SPADES`, `HEARTS`, `DIAMONDS`, `CLUBS` (o `JOKER`). |
| `<RANGO>` | `TEN` | Nombre del enum `Rank`: `ACE`, `TWO` … `TEN`, `JACK`, `QUEEN`, `KING`. |

Los Jokers usan `D<n>-JOKER-RED` y `D<n>-JOKER-BLACK` (2 por baraja). Así, `D1-HEARTS-TEN` es el **10 de Corazones de la baraja 1** (reverso rojo), identificador que el cliente envía en el evento `DISCARD` durante la fase `MUST_DISCARD`.

Ejemplo abreviado del evento `GAME_STATE` recibido por cada jugador:

```json
{
  "type": "GAME_STATE",
  "payload": {
    "roomCode": "A7K9P2",
    "matchStatus": "EN_CURSO",
    "roundNumber": 1,
    "currentTurnPlayerId": "a1b2c3d4-...",
    "turnPhase": "MUST_DRAW",
    "remainingDeckSize": 87,
    "topDeckBack": "RED",
    "topDiscardCard": { "id": "D1-SPADES-SEVEN", "suit": "SPADES", "rank": "SEVEN", "back": "RED", "deckNumber": 1 },
    "viewerPlayerId": "a1b2c3d4-...",
    "viewerHand": [
      { "id": "D1-HEARTS-ACE", "suit": "HEARTS", "rank": "ACE", "back": "RED", "deckNumber": 1 }
    ],
    "players": [
      { "playerId": "e5f6g7h8-...", "name": "Sofía", "accumulatedScore": 0, "status": "ACTIVO", "connected": true, "cardCount": 10, "cardBacks": ["RED", "BLUE"] }
    ]
  },
  "error": null
}
```

---

## 8. Capturas

### Versión de escritorio (PC)

#### Lobby — Creación y unión a sala
![Lobby de creación y unión de sala](docs/screenshots/lobby.jpg)
*Pantalla inicial con el formulario de creación de sala (modalidad, límite de eliminación, jugadores, barajas, políticas de valor/escaleras y Jokers) y el panel para unirse mediante código de 6 dígitos.*

#### Mesa de juego — Tablero de 10 casillas apilables
![Mesa de juego con tablero de 10 casillas apilables](docs/screenshots/mesa-juego.jpg)
*Mesa activa en modo Mixto mostrando barra superior con código y estado WebSocket, vista de oponentes con reversos rojo/azul, mazo, pozo de descarte y tablero inferior de 10 casillas.*

#### Modal de cierre — Modalidad Mixta (`MIXED`)
![Modal de elección de cierre en modo Mixto](docs/screenshots/modal-cierre-mixto.jpg)
*Diálogo de elección al declarar cierre en una sala Mixta (**Cerrar por Regular (Clásica)** vs. **Cerrar por Apuntado**), con cartas apiladas localmente en las casillas del tablero.*

#### Marcador y liquidación de ronda
![Resumen de ronda y marcador acumulado](docs/screenshots/resumen-ronda.jpg)
*Modal **Cierre de Ronda** con el tipo de cierre validado, los puntos sumados en la ronda, el puntaje acumulado y el estado resultante de cada jugador.*

### Versión móvil (Diseño Responsive en red local LAN)

| Mesa de juego con cartas apiladas (Móvil) | Liquidación de ronda (Móvil) |
| :---: | :---: |
| <img src="docs/screenshots/movil-mesa-juego.jpg" alt="Mesa de juego responsive en celular con cartas apiladas" width="300" /> | <img src="docs/screenshots/movil-resumen-ronda.jpg" alt="Resumen de cierre de ronda en celular" width="300" /> |
| *Acceso LAN desde celular (`xxx.xxx.x.x:7070`), vista adaptada y apilado táctil de cartas en casillas.* | *Modal de cierre de ronda y cuadrícula móvil de 10 casillas apilables.* |

---

## 9. Integración CI/CD

El proyecto cuenta con un pipeline automatizado de integración y entrega continua en **GitHub Actions** definido en [`.github/workflows/ci.yml`](.github/workflows/ci.yml) (`CI - Fitness Functions y Calidad`).

### Disparadores y entorno

- **Eventos:** se ejecuta automáticamente en cada `push` y `pull_request` dirigido a la rama `main`.
- **Job:** `gobernanza-arquitectonica` sobre `ubuntu-latest`.
- **Runtime:** Java 21 (`temurin`) configurado con `actions/setup-java@v4` y caché de dependencias Maven (`cache: "maven"`).

### Etapas del pipeline (`.github/workflows/ci.yml`)

1. **Checkout del repositorio (`actions/checkout@v4`).**
2. **Configuración de Java 21 (`actions/setup-java@v4`).**
3. **Compilación, pruebas y Checkstyle (`mvn clean verify`):**
   - Compilación estricta con JDK 21 (`maven.compiler.release=21`).
   - Ejecución de las **89 pruebas automatizadas** en 15 clases (JUnit 5 / Surefire):
     - Dominio, políticas y mazo (`GameConfigAndPoliciesTest`, `DeckManagerTest`).
     - Motor de reglas y estrategias (`HandPartitionerTest`, `ClassicRulesStrategyTest`, `ApuntadoRulesStrategyTest`, `MixedModeRulesTest`).
     - Cálculo de puntaje y persistencia SQLite ACID (`ScoreManagerAndPenaltyTest`, `SqliteScoreTransactionTest`, `PlayerSessionManagerSqliteTest`).
     - Orquestación y flujos E2E multijugador y WebSockets (`GameOrchestratorIntegrationTest`, `MultiplayerMatchEndToEndTest`, `WebServerAndWebSocketTest`, `WebSocketGameplayEndToEndTest`).
   - Control de complejidad ciclomática con **Checkstyle** (`checkstyle:check` en fase `verify`): falla el build ante cualquier método con `CC > 10` en `app/rules/**/*.java` o `app/scoring/calculator/**/*.java`.
4. **Ejecución explícita de Fitness Functions de arquitectura (`mvn test -Dtest=ArchitectureFitnessTest,TransportIsolationTest`):**
   - `ArchitectureFitnessTest` (5 pruebas): ArchUnit para **RG-01**, **RG-02**, **RG-03** y JavaParser para **RG-04** (`CC <= 10`).
   - `TransportIsolationTest` (3 pruebas): aislamiento de `app.infrastructure` y `app.gameplay.orchestrator`, más control de `CC <= 10`.
5. **Empaquetado del artefacto CD (`mvn package -DskipTests`):** genera el JAR `target/juego-cartas-monolito-modular-1.0.0.jar`.
6. **Publicación del artefacto (`actions/upload-artifact@v4`):** sube `target/*.jar` bajo el nombre `juego-cartas-jar` (`if-no-files-found: error`).

### Validación local equivalente

Para reproducir localmente la verificación completa del pipeline antes de hacer *push*:

```bash
mvn clean verify
```
