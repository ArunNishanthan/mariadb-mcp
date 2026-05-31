# PRD Update: Local MariaDB MCP Server Constraints

## Updated Implementation Constraints

The product scope is simplified with the following constraints:

1. **All code must reside in the main Java class**
2. **No test cases are required**
3. **Only one MariaDB datasource must be supported**
4. **The MCP server is for local testing only**
5. **No production, staging, or multi-environment support is required**

---

# Revised Product Requirements Document: Local MariaDB MCP Server

## 1. Overview

### Product Name

Local MariaDB MCP Server

### Purpose

Build a lightweight Spring AI MCP server that allows a coding agent to inspect, query, modify, and validate a single local MariaDB database during local microservice debugging.

The server will expose database tools through MCP so the coding agent can help with:

* Debugging local microservice database state
* Inserting local test data
* Verifying record status
* Inspecting schemas and indexes
* Checking basic data integrity issues

---

## 2. Target Environment

This tool is intended for:

```text
Local development only
Single local MariaDB datasource
Single Spring Boot application
Single main Java class
No test cases
```

It must not be designed for production use.

---

## 3. Problem Statement

When debugging local microservices, developers often need to inspect and modify MariaDB records manually.

Common tasks include:

* Checking whether an API call inserted the expected record
* Verifying status fields after service execution
* Inserting local test data
* Updating records to reproduce edge cases
* Checking table structure
* Checking indexes
* Finding duplicate or orphaned data

A coding agent can help automate these tasks if it has MCP-based access to the local MariaDB database.

---

## 4. Goals

### Primary Goals

* Build a simple Spring Boot MCP server using Spring AI.
* Connect to one local MariaDB datasource.
* Expose database inspection and execution tools to a coding agent.
* Keep all implementation code inside the main Java application class.
* Support local debugging workflows.
* Avoid unnecessary architecture, modules, services, and tests.

### Secondary Goals

* Make it easy to run locally.
* Make it easy to configure via `application.yml`.
* Provide enough tools for useful database debugging.
* Keep guardrails minimal but sensible for local use.

---

## 5. Non-Goals

This version will not support:

* Multiple datasources
* Multiple microservice database routing
* Test cases
* Separate service classes
* Separate tool classes
* Separate configuration classes
* Production safety hardening
* Staging or production database access
* Advanced authentication
* Advanced audit logging
* Docker Compose auto-discovery
* Complex data masking
* Migration management

---

## 6. Functional Requirements

## 6.1 Application Structure

The implementation must use a single Spring Boot main class.

### Requirement

All code must reside inside:

```text
MariaDbMcpApplication.java
```

This class should contain:

* `main` method
* Tool methods
* JDBC access
* SQL validation helpers
* Basic utility methods

### Acceptance Criteria

* The project can run with one Java source file.
* No additional Java classes are required.
* The coding agent can access MCP tools exposed from this class.

---

## 6.2 Datasource Support

The application must support only one MariaDB datasource.

### Example Configuration

```yaml
spring:
  application:
    name: mariadb-local-mcp

  datasource:
    url: jdbc:mariadb://localhost:3306/my_local_db
    username: local_user
    password: local_password
    driver-class-name: org.mariadb.jdbc.Driver

app:
  local-only: true
  max-result-rows: 100
  query-timeout-seconds: 10
  enable-write-tools: true
  enable-destructive-tools: false
```

### Acceptance Criteria

* The application connects to one configured MariaDB database.
* No service name parameter is required in MCP tools.
* All tools operate against the configured datasource.
* The datasource must be configured through Spring Boot datasource properties.

---

## 6.3 Required MCP Tools

The MCP server must expose the following tools.

### Schema Tools

```text
listTables()
describeTable(table)
showCreateTable(table)
getIndexes(table)
getForeignKeys(table)
```

### Query Tools

```text
runSelect(sql)
runSql(sql)
explainSql(sql)
```

### Record Debugging Tools

```text
findRows(table, whereClause, limit)
countRows(table, whereClause)
recordExists(table, whereClause)
getRecentRows(table, orderByColumn, limit)
```

### Test Data Tools

```text
insertRow(table, values)
updateRows(table, values, whereClause)
deleteRows(table, whereClause)
```

### Integrity Tools

```text
checkDuplicates(table, columns)
checkNulls(table, columns)
findOrphans(childTable, childColumn, parentTable, parentColumn)
```

### Optional Destructive Tool

```text
truncateTable(table)
```

This should be disabled by default.

---

## 7. Tool Requirements

## 7.1 `listTables`

### Purpose

List all tables in the configured MariaDB database.

### Output

Returns a list of table names.

---

## 7.2 `describeTable`

### Purpose

Return column metadata for a given table.

### Output

Returns:

* Column name
* Data type
* Nullability
* Key type
* Default value
* Extra metadata

---

## 7.3 `showCreateTable`

### Purpose

Return the full `CREATE TABLE` DDL for a table.

### Output

Returns MariaDB `SHOW CREATE TABLE` result.

---

## 7.4 `getIndexes`

### Purpose

Return index metadata for a table.

### Output

Returns `SHOW INDEX FROM table` result.

---

## 7.5 `getForeignKeys`

### Purpose

Return foreign key relationships for a table.

### Output

Returns child column, parent table, and parent column details.

---

## 7.6 `runSelect`

### Purpose

Run a read-only SQL query.

### Requirements

* Must allow only `SELECT`, `SHOW`, `DESCRIBE`, or `EXPLAIN`.
* Must block multi-statement SQL.
* Should apply a default limit for `SELECT` queries if no limit exists.
* Should return result rows.

---

## 7.7 `runSql`

### Purpose

Run local SQL commands for test data and debugging.

### Requirements

* Must be enabled only when `app.enable-write-tools=true`.
* Must block multi-statement SQL.
* May support `INSERT`, `UPDATE`, `DELETE`, `CREATE`, `ALTER`, and `DROP`.
* Must return affected row count for update commands.
* Must return rows for read commands.

---

## 7.8 `explainSql`

### Purpose

Run `EXPLAIN` for a SQL query.

### Requirements

* Must block multi-statement SQL.
* Must return query plan rows.

---

## 7.9 `findRows`

### Purpose

Find rows in a table matching a where clause.

### Example

```text
findRows("orders", "status = 'PENDING'", 20)
```

### Requirements

* Must limit returned rows.
* Must validate table name.
* Must block dangerous table names.

---

## 7.10 `countRows`

### Purpose

Count rows matching a condition.

### Example

```text
countRows("orders", "status = 'FAILED'")
```

---

## 7.11 `recordExists`

### Purpose

Check whether at least one matching row exists.

### Example

```text
recordExists("payments", "payment_id = '123'")
```

---

## 7.12 `getRecentRows`

### Purpose

Fetch recent rows ordered by a selected column.

### Example

```text
getRecentRows("outbox_events", "created_at", 10)
```

---

## 7.13 `insertRow`

### Purpose

Insert local test data into a table.

### Input

```text
table
values
```

Example values:

```json
{
  "name": "Test User",
  "email": "test@example.com",
  "status": "ACTIVE"
}
```

### Requirements

* Must use parameterized values.
* Must return affected row count.
* Must validate table and column names.

---

## 7.14 `updateRows`

### Purpose

Update rows matching a condition.

### Input

```text
table
values
whereClause
```

### Requirements

* Must use parameterized values for updated columns.
* Must require a non-empty `whereClause`.
* Must return affected row count.

---

## 7.15 `deleteRows`

### Purpose

Delete rows matching a condition.

### Requirements

* Must require a non-empty `whereClause`.
* Must return affected row count.

---

## 7.16 `checkDuplicates`

### Purpose

Find duplicate records by selected columns.

### Example

```text
checkDuplicates("users", ["email"])
```

### Output

Returns duplicate column values and duplicate counts.

---

## 7.17 `checkNulls`

### Purpose

Find rows where selected columns are null.

### Example

```text
checkNulls("orders", ["customer_id", "status"])
```

---

## 7.18 `findOrphans`

### Purpose

Find child records that do not have a matching parent record.

### Example

```text
findOrphans("order_items", "order_id", "orders", "id")
```

---

## 7.19 `truncateTable`

### Purpose

Clear all data from a local table.

### Requirement

Disabled by default using:

```yaml
app:
  enable-destructive-tools: false
```

---

## 8. Safety Requirements

Even though this is local-only, the implementation should include minimal safety controls.

### Required

* Block multi-statement SQL by default.
* Block empty SQL.
* Limit default result size.
* Validate table names and column names with a strict pattern.
* Require non-empty `whereClause` for update and delete tools.
* Disable destructive tools by default.
* Write tools must be controlled by `app.enable-write-tools`.
* Application config must clearly indicate local-only usage.

### Not Required

* Production-grade authorization
* Full SQL parser
* Role-based access control
* Audit database
* Complex approval workflow
* Data masking

---

## 9. Technical Requirements

### Language

Java

### Framework

Spring Boot

### AI / MCP

Spring AI MCP Server

### Database Access

Spring JDBC with MariaDB JDBC Driver

### Build Tool

Maven

### Runtime

Local machine

---

## 10. Maven Dependencies

The application should include:

```xml
<dependencies>
    <dependency>
        <groupId>org.springframework.ai</groupId>
        <artifactId>spring-ai-starter-mcp-server-webmvc</artifactId>
    </dependency>

    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-jdbc</artifactId>
    </dependency>

    <dependency>
        <groupId>org.mariadb.jdbc</groupId>
        <artifactId>mariadb-java-client</artifactId>
    </dependency>
</dependencies>
```

---

## 11. Implementation Design

### Single-Class Design

The entire implementation should be contained in one class:

```java
@SpringBootApplication
public class MariaDbMcpApplication {

    public static void main(String[] args) {
        SpringApplication.run MariaDbMcpApplication.class, args);
    }

    // JdbcTemplate injection

    // Config values

    // MCP tool methods

    // SQL helper methods

    // Table and column validation helpers
}
```

### Required Internal Helpers

Inside the same class:

```text
validateIdentifier(name)
validateIdentifiers(names)
rejectMultiStatement(sql)
requireWriteToolsEnabled()
requireDestructiveToolsEnabled()
applyLimitIfNeeded(sql)
quoteIdentifier(identifier)
```

---

## 12. MVP Scope

The MVP must include:

```text
listTables
describeTable
showCreateTable
getIndexes
getForeignKeys
runSelect
runSql
explainSql
findRows
countRows
recordExists
getRecentRows
insertRow
updateRows
deleteRows
checkDuplicates
checkNulls
findOrphans
```

Optional:

```text
truncateTable
```

---

## 13. Acceptance Criteria

The MVP is complete when:

* The Spring Boot app starts locally.
* The app connects to one MariaDB datasource.
* The app exposes MCP tools to a coding agent.
* All code is contained in the main Java class.
* No test cases are included.
* The agent can inspect tables, columns, indexes, and foreign keys.
* The agent can run SELECT queries.
* The agent can run local SQL write commands when enabled.
* The agent can insert, update, and delete local test records.
* The agent can verify record status.
* The agent can check duplicate records.
* The agent can check null values.
* The agent can find orphaned records.
* Destructive table truncation is disabled unless explicitly enabled.
