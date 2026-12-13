# QueueSense – Adaptive Virtual Queue Management (Java web edition)

The whole backend is **Java 17**: domain model, DAO layer (JDBC + SQLite), services, the Strategy/Factory/DAO
patterns, `AppContext` dependency injection, and the HTTP server itself (the JDK's built-in `com.sun.net.httpserver`,
no Spring or other framework). The only library is `sqlite-jdbc`, as in the project report. The browser page
(HTML/CSS/JS, light theme) lives in `src/main/resources/static` and is served by the Java server from inside the jar.

## Run locally (JDK 17+ and Maven 3.8+)
```
mvn clean package            # builds target/queuesense.jar
java -jar target/queuesense.jar
# or:  mvn compile exec:java      (as in the report)   |   Windows: double-click RUN.bat
```
#Open http://localhost:8080 – `admin / admin123` (all tabs) or `staff / staff123` (no Counters / Settings tabs).
Webapp_url = https://queuesense-asui.onrender.com

## Tests (plain Java, no framework)
```
./test/run-tests.sh        # 57 checks; add the jar first (mvn package) to include the SQLite checks
```

## Deploy
**Docker (works on Render, Railway, Fly.io, Google Cloud Run, any VPS):**
```
docker build -t queuesense .
docker run -p 8080:8080 -v qsdata:/data -e QS_ADMIN_PASSWORD=... -e QS_STAFF_PASSWORD=... queuesense
```
**Render (free):** push this folder to GitHub → New → Web Service → choose the repo → Runtime *Docker* → add the
env vars below → Create. Health check path: `/healthz`.

### Environment variables
| Variable | Meaning | Default |
|---|---|---|
| `PORT` | HTTP port (hosts set this) | 8080 |
| `QS_DB` | SQLite file path – put it on a persistent disk | `database/queuesense.db` |
| `QS_ADMIN_PASSWORD`, `QS_STAFF_PASSWORD` | Passwords used when the DB is first created | admin123 / staff123 |
| `QS_TZ` | Time zone that defines "today" for daily token numbers | Asia/Kolkata |
| `COOKIE_SECURE` | `1` when served over HTTPS (set automatically in the Dockerfile) | 0 |
| `QS_STORAGE` | `memory` = no database at all (data lost on restart) | sqlite |

Change the demo passwords before real use. Free hosts wipe the disk on restart, so queue data resets there.

## Code map (`src/main/java/com/queuesense`)
```
model/      User (abstract) -> AdminUser, StaffUser; UserFactory; Customer; Token (Comparable); Counter; Settings; enums
dao/        UserDao, TokenDao, CounterDao, SettingsDao (interfaces); Sqlite*Dao + Database (JDBC); memory/ fakes
service/    AuthService, QueueService, CounterService, SettingsService, AdaptiveService,
            AllocationStrategy -> ThresholdAllocationStrategy, Recommendation, AnalyticsService, SimulationService, AppContext
web/        WebServer (routes, sessions, JSON), StaticFiles
util/       PasswordHasher (SHA-256), Json (tiny writer/parser)
exception/  QueueException (business rule), DataAccessException (technical)
```
