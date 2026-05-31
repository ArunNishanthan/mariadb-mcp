# MariaDB MCP Server

Local Model Context Protocol (MCP) server for inspecting and querying a MariaDB database from MCP-capable clients such as Codex and Claude.

The server is built with Spring Boot, Spring AI MCP Server WebMVC, JDBC, and the MariaDB Java client.

## Requirements

- Java 21
- A running MariaDB database
- An MCP client that supports HTTP/SSE MCP servers, or a stdio bridge such as `mcp-remote`

## Configure the Database

The default configuration points at a local database named `my_local_db` with `root` / `root` credentials.

Set these environment variables before starting the server:

| Variable | Default | Description |
| --- | --- | --- |
| `MARIADB_MCP_DATASOURCE_URL` | `jdbc:mariadb://localhost:3306/my_local_db` | JDBC URL for the database. |
| `MARIADB_MCP_DATASOURCE_USERNAME` | `root` | Database user. |
| `MARIADB_MCP_DATASOURCE_PASSWORD` | `root` | Database password. |
| `MARIADB_MCP_MAX_RESULT_ROWS` | `100` | Maximum rows returned by capped tools. |
| `MARIADB_MCP_QUERY_TIMEOUT_SECONDS` | `10` | JDBC query timeout in seconds. |
| `MARIADB_MCP_ENABLE_WRITE_TOOLS` | `true` | Enables insert, update, delete, and SQL write tools. |
| `MARIADB_MCP_ENABLE_DESTRUCTIVE_TOOLS` | `false` | Enables destructive tools such as table truncation. |

PowerShell example:

```powershell
$env:MARIADB_MCP_DATASOURCE_URL = "jdbc:mariadb://localhost:3306/my_local_db"
$env:MARIADB_MCP_DATASOURCE_USERNAME = "root"
$env:MARIADB_MCP_DATASOURCE_PASSWORD = "root"
$env:MARIADB_MCP_ENABLE_WRITE_TOOLS = "false"
```

Bash example:

```bash
export MARIADB_MCP_DATASOURCE_URL="jdbc:mariadb://localhost:3306/my_local_db"
export MARIADB_MCP_DATASOURCE_USERNAME="root"
export MARIADB_MCP_DATASOURCE_PASSWORD="root"
export MARIADB_MCP_ENABLE_WRITE_TOOLS="false"
```

## Run the Server

Start the MCP server from the repository root:

```powershell
.\mvnw.cmd spring-boot:run
```

On macOS or Linux:

```bash
./mvnw spring-boot:run
```

By default, Spring Boot listens on port `8080`. The MCP SSE endpoint is:

```text
http://localhost:8080/sse
```

If port `8080` is already in use, start the server on another port:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"
```

Then use `http://localhost:8081/sse` in your MCP client.

## Use the Tools

Once connected, the client can call tools including:

- `listTables`
- `describeTable`
- `showCreateTable`
- `getIndexes`
- `getForeignKeys`
- `runSelect`
- `runSql`
- `explainSql`
- `findRows`
- `countRows`
- `recordExists`
- `getRecentRows`
- `insertRow`
- `updateRows`
- `deleteRows`
- `checkDuplicates`
- `checkNulls`
- `findOrphans`
- `truncateTable`

`runSelect` only allows `SELECT`, `SHOW`, `DESCRIBE`, and `EXPLAIN`. Write tools require `MARIADB_MCP_ENABLE_WRITE_TOOLS=true`. `truncateTable` also requires `MARIADB_MCP_ENABLE_DESTRUCTIVE_TOOLS=true`.

## Configure Codex

Start this server first, then add it to your Codex MCP configuration.

Using the Codex CLI:

```bash
codex mcp add mariadb-local --url http://localhost:8080/sse
```

Or edit `~/.codex/config.toml`:

```toml
[mcp_servers.mariadb-local]
url = "http://localhost:8080/sse"
```

Restart Codex after changing the configuration. In Codex, ask for database context or call the MCP tools directly, for example:

```text
Use the mariadb-local MCP server to list the tables.
```

## Configure Claude

### Claude Code

Start this server first, then register it with Claude Code:

```bash
claude mcp add --transport sse mariadb-local http://localhost:8080/sse
```

Confirm the server is available:

```bash
claude mcp list
```

### Claude Desktop

If your Claude Desktop version supports URL-based MCP servers, add an entry like this to `claude_desktop_config.json`:

```json
{
  "mcpServers": {
    "mariadb-local": {
      "type": "sse",
      "url": "http://localhost:8080/sse"
    }
  }
}
```

If your Claude Desktop version only supports stdio MCP servers, use `mcp-remote` as a local bridge:

```json
{
  "mcpServers": {
    "mariadb-local": {
      "command": "npx",
      "args": ["mcp-remote", "http://localhost:8080/sse"]
    }
  }
}
```

Restart Claude Desktop after changing the configuration.

## Safety Notes

This server is intended for local development against a local database. Keep destructive tools disabled unless you explicitly need them:

```powershell
$env:MARIADB_MCP_ENABLE_DESTRUCTIVE_TOOLS = "false"
```

Use a database account with only the permissions needed for the work you want the MCP client to perform.
