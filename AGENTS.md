# AGENTS.md

Guidance for coding agents working in this repository.

## Project Overview

This is a local MariaDB Model Context Protocol (MCP) server built with:

- Java 21
- Spring Boot
- Spring AI MCP Server WebMVC
- Spring JDBC
- MariaDB Java client

The application entry point and all MCP tool implementations currently live in:

```text
src/main/java/com/arun/maria_mcp/MariaDbMcpApplication.java
```

Runtime configuration lives in:

```text
src/main/resources/application.yaml
```

User-facing setup and client configuration instructions live in:

```text
README.md
```

## Common Commands

Use the Maven wrapper from the repository root.

Windows:

```powershell
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

macOS/Linux:

```bash
./mvnw test
./mvnw spring-boot:run
```

Run on a non-default port:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"
```

## Runtime Configuration

The server reads these environment variables:

- `MARIADB_MCP_DATASOURCE_URL`
- `MARIADB_MCP_DATASOURCE_USERNAME`
- `MARIADB_MCP_DATASOURCE_PASSWORD`
- `MARIADB_MCP_MAX_RESULT_ROWS`
- `MARIADB_MCP_QUERY_TIMEOUT_SECONDS`
- `MARIADB_MCP_ENABLE_WRITE_TOOLS`
- `MARIADB_MCP_ENABLE_DESTRUCTIVE_TOOLS`

Defaults are defined in `src/main/resources/application.yaml`. Keep the README in sync whenever changing configuration names, defaults, ports, or MCP endpoints.

## MCP Endpoint

The default HTTP/SSE MCP endpoint is:

```text
http://localhost:8080/sse
```

If the server port changes, update README examples for Codex and Claude.

## Safety Rules

This project is intended for local database work.

- Keep destructive tools disabled by default.
- Do not enable destructive behavior in code defaults unless explicitly requested.
- Preserve single-statement SQL protections.
- Keep identifier validation for table and column names.
- Keep result limiting for open-ended reads.
- Prefer parameterized JDBC calls for values.
- Do not log database passwords or connection strings containing credentials.

Write tools are controlled by `MARIADB_MCP_ENABLE_WRITE_TOOLS`.
Destructive tools are controlled by `MARIADB_MCP_ENABLE_DESTRUCTIVE_TOOLS`.

## Code Style

- Follow the existing Spring Boot style.
- Keep MCP tools small and explicit.
- Validate user-provided identifiers before interpolating them into SQL.
- Use `JdbcTemplate` consistently unless a broader data access change is requested.
- Add tests when changing SQL validation, safety checks, or tool behavior.
- Avoid unrelated refactors.

## Documentation Expectations

When adding or changing MCP tools, update:

- `README.md` tool list
- Configuration examples if the endpoint, transport, or required environment changes
- This file if agent workflow or safety guidance changes

## Git Hygiene

The worktree may contain user changes. Do not revert unrelated files. Before editing, check status and only touch files required for the task.
