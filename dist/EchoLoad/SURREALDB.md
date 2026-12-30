# SurrealDB test history

EchoLoad stores completed runs and request details in SurrealDB 3.3.0. The application releases the completed collector, live log window, graph queues and report after the database acknowledges the writes and the saved counts are verified. It then reads the selected report and at most 500 request records from the database. History lists are paginated in groups of 100.

## Local setup

Run once on Windows x64:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\install-surrealdb.ps1
```

The installer downloads the official, pinned release and checks its SHA-256. The executable is placed in `%USERPROFILE%\.echoload\tools\surreal.exe`. EchoLoad starts it when history is first used, binding only to `127.0.0.1:18765` with unauthenticated local access. It uses the persistent SurrealKV store at `%USERPROFILE%\.echoload\surrealdb`, namespace `echoload`, database `history`. The server log is `%USERPROFILE%\.echoload\surrealdb.log`. The process that starts the local server stops it on exit; the database files remain for the next launch.

The SurrealDB process has its own RAM/cache usage. Releasing completed test objects reduces application heap retention; it does not impose a fixed combined RAM limit on Java and the database.

## Save and failure behavior

During a test, every request is appended to a temporary JSONL spool, while the live UI and collector retain only the latest 500 requests. After JMeter terminates, EchoLoad imports the spool in batches of up to 100 records (or about 512 KiB), verifies the stored count, and publishes the aggregate run. Deterministic request IDs make retries safe without duplicate rows. The spool is deleted only after the database save is verified.

If the database is unavailable, request counts differ, or a write fails, the report and spool are retained. Use **Retry Save** in **Test History** after fixing the connection. A partially uploaded run is not listed as completed. Request details include request/response headers and text bodies; binary downloads retain metadata rather than their payload.

The tables are `echoload_run` (history list columns and aggregate report/graphs) and `echoload_request` (run ID, sequence and request details). The request index uses `(runId, sequence)` for ordered page reads. Values are sent as bound JSON variables via HTTP RPC, rather than interpolated into SQL.

## Existing server

Copy `surrealdb.properties.example` to `%USERPROFILE%\.echoload\surrealdb.properties`. Set `endpoint`, `namespace`, `database`, `autoStart=false`, and `autoProvision=false`. Create the namespace/database on the server first; the account must be able to define the history tables/indexes and read/write their data. The integration uses SurrealDB 3.x's `type::record` function and is verified on 3.3.0.

Credentials can be supplied through `ECHOLOAD_SURREAL_USER`, `ECHOLOAD_SURREAL_PASSWORD`, or `ECHOLOAD_SURREAL_TOKEN`. Other settings also accept `ECHOLOAD_SURREAL_ENDPOINT`, `ECHOLOAD_SURREAL_NAMESPACE`, `ECHOLOAD_SURREAL_DATABASE`, `ECHOLOAD_SURREAL_AUTO_START`, `ECHOLOAD_SURREAL_AUTO_PROVISION`, `ECHOLOAD_SURREAL_BINARY`, `ECHOLOAD_SURREAL_DATA_DIR`, and `ECHOLOAD_SURREAL_TIMEOUT_SECONDS`. JVM properties `echoload.surreal.<setting>` take precedence over environment variables and the properties file. Restart EchoLoad after changing configuration.

## Older history files

Select **Legacy Files** in **Test History** to view the original JSON/JSONL archives. Select a run and click **Import Selected to SurrealDB** to copy it into the database. Importing the same archive again updates the same database records; original files are preserved. Archives without request logs can supply aggregate reports only.

## Verification

The integration tests use a separate temporary persistent SurrealKV database and local HTTP server, without touching project settings or user history:

```powershell
$env:ECHOLOAD_SURREAL_INTEGRATION='true'
.\mvnw.bat -Dtest=TestRunStorageSurrealIntegrationTest test
```

They cover save/clear/reload of 1,007 requests across three pages, persistence after a database restart, failure and retry, repeated legacy import, and a real completed JMeter HTTP run.

References: [SurrealDB HTTP RPC](https://surrealdb.com/docs/reference/rest-api/http-protocol), [file-backed storage](https://surrealdb.com/docs/running/file-backed).
