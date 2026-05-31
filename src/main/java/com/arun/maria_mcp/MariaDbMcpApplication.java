package com.arun.maria_mcp;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;

@SpringBootApplication
public class MariaDbMcpApplication {

	private static final Pattern IDENTIFIER_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
	private static final Pattern LEADING_SQL_WORD = Pattern.compile("^\\s*([A-Za-z]+).*", Pattern.DOTALL);

	private final JdbcTemplate jdbcTemplate;
	private final int maxResultRows;
	private final boolean writeToolsEnabled;
	private final boolean destructiveToolsEnabled;

	public MariaDbMcpApplication(
			JdbcTemplate jdbcTemplate,
			@Value("${app.max-result-rows:100}") int maxResultRows,
			@Value("${app.query-timeout-seconds:10}") int queryTimeoutSeconds,
			@Value("${app.enable-write-tools:false}") boolean writeToolsEnabled,
			@Value("${app.enable-destructive-tools:false}") boolean destructiveToolsEnabled) {
		this.jdbcTemplate = jdbcTemplate;
		this.maxResultRows = Math.max(1, maxResultRows);
		this.writeToolsEnabled = writeToolsEnabled;
		this.destructiveToolsEnabled = destructiveToolsEnabled;
		this.jdbcTemplate.setQueryTimeout(Math.max(1, queryTimeoutSeconds));
	}

	public static void main(String[] args) {
		SpringApplication.run(MariaDbMcpApplication.class, args);
	}

	@McpTool(description = "List all tables in the configured MariaDB database.")
	public List<String> listTables() {
		return jdbcTemplate.queryForList("SHOW TABLES", String.class);
	}

	@McpTool(description = "Return column metadata for a table.")
	public List<Map<String, Object>> describeTable(
			@McpToolParam(description = "Table name", required = true) String table) {
		return jdbcTemplate.queryForList("DESCRIBE " + quoteIdentifier(table));
	}

	@McpTool(description = "Return the CREATE TABLE DDL for a table.")
	public Map<String, Object> showCreateTable(
			@McpToolParam(description = "Table name", required = true) String table) {
		List<Map<String, Object>> rows = jdbcTemplate.queryForList("SHOW CREATE TABLE " + quoteIdentifier(table));
		return rows.isEmpty() ? Map.of() : rows.get(0);
	}

	@McpTool(description = "Return index metadata for a table.")
	public List<Map<String, Object>> getIndexes(
			@McpToolParam(description = "Table name", required = true) String table) {
		return jdbcTemplate.queryForList("SHOW INDEX FROM " + quoteIdentifier(table));
	}

	@McpTool(description = "Return foreign key relationships for a table.")
	public List<Map<String, Object>> getForeignKeys(
			@McpToolParam(description = "Table name", required = true) String table) {
		validateIdentifier(table);
		return jdbcTemplate.queryForList("""
				SELECT COLUMN_NAME AS child_column,
				       REFERENCED_TABLE_NAME AS parent_table,
				       REFERENCED_COLUMN_NAME AS parent_column
				FROM information_schema.KEY_COLUMN_USAGE
				WHERE TABLE_SCHEMA = DATABASE()
				  AND TABLE_NAME = ?
				  AND REFERENCED_TABLE_NAME IS NOT NULL
				ORDER BY CONSTRAINT_NAME, ORDINAL_POSITION
				""", table);
	}

	@McpTool(description = "Run a read-only SQL query.")
	public List<Map<String, Object>> runSelect(
			@McpToolParam(description = "SELECT, SHOW, DESCRIBE, or EXPLAIN SQL", required = true) String sql) {
		String normalizedSql = normalizeSql(sql);
		String verb = leadingSqlWord(normalizedSql);
		if (!List.of("SELECT", "SHOW", "DESCRIBE", "EXPLAIN").contains(verb)) {
			throw new IllegalArgumentException("runSelect only allows SELECT, SHOW, DESCRIBE, or EXPLAIN SQL.");
		}
		return jdbcTemplate.queryForList(applyLimitIfNeeded(normalizedSql));
	}

	@McpTool(description = "Run local SQL commands when write tools are enabled.")
	public Object runSql(
			@McpToolParam(description = "Local SQL command", required = true) String sql) {
		requireWriteToolsEnabled();
		String normalizedSql = normalizeSql(sql);
		String verb = leadingSqlWord(normalizedSql);
		if (!List.of("SELECT", "SHOW", "DESCRIBE", "EXPLAIN", "INSERT", "UPDATE", "DELETE", "CREATE", "ALTER", "DROP")
				.contains(verb)) {
			throw new IllegalArgumentException("Unsupported SQL command: " + verb);
		}
		if (List.of("SELECT", "SHOW", "DESCRIBE", "EXPLAIN").contains(verb)) {
			return jdbcTemplate.queryForList(applyLimitIfNeeded(normalizedSql));
		}
		return Map.of("affectedRows", jdbcTemplate.update(normalizedSql));
	}

	@McpTool(description = "Run EXPLAIN for a SQL query.")
	public List<Map<String, Object>> explainSql(
			@McpToolParam(description = "SQL query to explain", required = true) String sql) {
		String normalizedSql = normalizeSql(sql);
		if ("EXPLAIN".equals(leadingSqlWord(normalizedSql))) {
			return jdbcTemplate.queryForList(normalizedSql);
		}
		return jdbcTemplate.queryForList("EXPLAIN " + normalizedSql);
	}

	@McpTool(description = "Find rows in a table matching an optional WHERE clause.")
	public List<Map<String, Object>> findRows(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "SQL WHERE clause without the WHERE keyword") String whereClause,
			@McpToolParam(description = "Maximum rows to return") Integer limit) {
		String sql = "SELECT * FROM " + quoteIdentifier(table) + whereSql(whereClause) + " LIMIT " + cappedLimit(limit);
		return jdbcTemplate.queryForList(sql);
	}

	@McpTool(description = "Count rows matching an optional condition.")
	public long countRows(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "SQL WHERE clause without the WHERE keyword") String whereClause) {
		String sql = "SELECT COUNT(*) FROM " + quoteIdentifier(table) + whereSql(whereClause);
		Long count = jdbcTemplate.queryForObject(sql, Long.class);
		return count == null ? 0 : count;
	}

	@McpTool(description = "Check whether at least one row matches a condition.")
	public boolean recordExists(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "SQL WHERE clause without the WHERE keyword", required = true) String whereClause) {
		requireText(whereClause, "whereClause is required.");
		String sql = "SELECT EXISTS(SELECT 1 FROM " + quoteIdentifier(table) + whereSql(whereClause) + " LIMIT 1)";
		Integer exists = jdbcTemplate.queryForObject(sql, Integer.class);
		return exists != null && exists == 1;
	}

	@McpTool(description = "Fetch recent rows ordered by a selected column.")
	public List<Map<String, Object>> getRecentRows(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "Column to order by descending", required = true) String orderByColumn,
			@McpToolParam(description = "Maximum rows to return") Integer limit) {
		String sql = "SELECT * FROM " + quoteIdentifier(table) + " ORDER BY " + quoteIdentifier(orderByColumn)
				+ " DESC LIMIT " + cappedLimit(limit);
		return jdbcTemplate.queryForList(sql);
	}

	@McpTool(description = "Insert local test data into a table.")
	public Map<String, Object> insertRow(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "Column/value map", required = true) Map<String, Object> values) {
		requireWriteToolsEnabled();
		requireValues(values);
		String columns = values.keySet().stream().map(this::quoteIdentifier).collect(Collectors.joining(", "));
		String placeholders = values.keySet().stream().map(column -> "?").collect(Collectors.joining(", "));
		String sql = "INSERT INTO " + quoteIdentifier(table) + " (" + columns + ") VALUES (" + placeholders + ")";
		return Map.of("affectedRows", jdbcTemplate.update(sql, values.values().toArray()));
	}

	@McpTool(description = "Update rows matching a condition.")
	public Map<String, Object> updateRows(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "Column/value map", required = true) Map<String, Object> values,
			@McpToolParam(description = "SQL WHERE clause without the WHERE keyword", required = true) String whereClause) {
		requireWriteToolsEnabled();
		requireValues(values);
		requireText(whereClause, "whereClause is required for updates.");
		String assignments = values.keySet().stream().map(column -> quoteIdentifier(column) + " = ?")
				.collect(Collectors.joining(", "));
		String sql = "UPDATE " + quoteIdentifier(table) + " SET " + assignments + whereSql(whereClause);
		return Map.of("affectedRows", jdbcTemplate.update(sql, values.values().toArray()));
	}

	@McpTool(description = "Delete rows matching a condition.")
	public Map<String, Object> deleteRows(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "SQL WHERE clause without the WHERE keyword", required = true) String whereClause) {
		requireWriteToolsEnabled();
		requireText(whereClause, "whereClause is required for deletes.");
		String sql = "DELETE FROM " + quoteIdentifier(table) + whereSql(whereClause);
		return Map.of("affectedRows", jdbcTemplate.update(sql));
	}

	@McpTool(description = "Find duplicate records by selected columns.")
	public List<Map<String, Object>> checkDuplicates(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "Columns to group by", required = true) List<String> columns) {
		validateIdentifiers(columns);
		String columnSql = columns.stream().map(this::quoteIdentifier).collect(Collectors.joining(", "));
		String sql = "SELECT " + columnSql + ", COUNT(*) AS duplicate_count FROM " + quoteIdentifier(table)
				+ " GROUP BY " + columnSql + " HAVING COUNT(*) > 1 LIMIT " + maxResultRows;
		return jdbcTemplate.queryForList(sql);
	}

	@McpTool(description = "Find rows where any selected column is null.")
	public List<Map<String, Object>> checkNulls(
			@McpToolParam(description = "Table name", required = true) String table,
			@McpToolParam(description = "Columns to check", required = true) List<String> columns) {
		validateIdentifiers(columns);
		String predicate = columns.stream().map(column -> quoteIdentifier(column) + " IS NULL")
				.collect(Collectors.joining(" OR "));
		String sql = "SELECT * FROM " + quoteIdentifier(table) + " WHERE " + predicate + " LIMIT " + maxResultRows;
		return jdbcTemplate.queryForList(sql);
	}

	@McpTool(description = "Find child records without a matching parent record.")
	public List<Map<String, Object>> findOrphans(
			@McpToolParam(description = "Child table name", required = true) String childTable,
			@McpToolParam(description = "Child foreign key column", required = true) String childColumn,
			@McpToolParam(description = "Parent table name", required = true) String parentTable,
			@McpToolParam(description = "Parent key column", required = true) String parentColumn) {
		String childAlias = "c";
		String parentAlias = "p";
		String sql = "SELECT " + childAlias + ".* FROM " + quoteIdentifier(childTable) + " " + childAlias
				+ " LEFT JOIN " + quoteIdentifier(parentTable) + " " + parentAlias
				+ " ON " + childAlias + "." + quoteIdentifier(childColumn)
				+ " = " + parentAlias + "." + quoteIdentifier(parentColumn)
				+ " WHERE " + childAlias + "." + quoteIdentifier(childColumn) + " IS NOT NULL"
				+ " AND " + parentAlias + "." + quoteIdentifier(parentColumn) + " IS NULL"
				+ " LIMIT " + maxResultRows;
		return jdbcTemplate.queryForList(sql);
	}

	@McpTool(description = "Truncate a local table when destructive tools are explicitly enabled.")
	public Map<String, Object> truncateTable(
			@McpToolParam(description = "Table name", required = true) String table) {
		requireWriteToolsEnabled();
		requireDestructiveToolsEnabled();
		jdbcTemplate.execute("TRUNCATE TABLE " + quoteIdentifier(table));
		return Map.of("truncated", true, "table", table);
	}

	private String normalizeSql(String sql) {
		requireText(sql, "SQL must not be empty.");
		return rejectMultiStatement(sql).trim();
	}

	private String rejectMultiStatement(String sql) {
		boolean singleQuote = false;
		boolean doubleQuote = false;
		boolean backtick = false;
		int semicolonIndex = -1;
		for (int i = 0; i < sql.length(); i++) {
			char current = sql.charAt(i);
			char previous = i > 0 ? sql.charAt(i - 1) : '\0';
			if (current == '\'' && !doubleQuote && !backtick && previous != '\\') {
				singleQuote = !singleQuote;
			}
			else if (current == '"' && !singleQuote && !backtick && previous != '\\') {
				doubleQuote = !doubleQuote;
			}
			else if (current == '`' && !singleQuote && !doubleQuote) {
				backtick = !backtick;
			}
			else if (current == ';' && !singleQuote && !doubleQuote && !backtick) {
				if (semicolonIndex >= 0) {
					throw new IllegalArgumentException("Multi-statement SQL is not allowed.");
				}
				semicolonIndex = i;
			}
		}
		if (semicolonIndex < 0) {
			return sql;
		}
		if (StringUtils.hasText(sql.substring(semicolonIndex + 1))) {
			throw new IllegalArgumentException("Multi-statement SQL is not allowed.");
		}
		return sql.substring(0, semicolonIndex);
	}

	private String applyLimitIfNeeded(String sql) {
		if (!"SELECT".equals(leadingSqlWord(sql)) || Pattern.compile("\\blimit\\b", Pattern.CASE_INSENSITIVE).matcher(sql).find()) {
			return sql;
		}
		return sql + " LIMIT " + maxResultRows;
	}

	private String whereSql(String whereClause) {
		if (!StringUtils.hasText(whereClause)) {
			return "";
		}
		String normalizedWhere = rejectMultiStatement(whereClause).trim();
		if (normalizedWhere.toLowerCase(Locale.ROOT).startsWith("where ")) {
			throw new IllegalArgumentException("whereClause must not include the WHERE keyword.");
		}
		return " WHERE " + normalizedWhere;
	}

	private String quoteIdentifier(String identifier) {
		validateIdentifier(identifier);
		return "`" + identifier + "`";
	}

	private void validateIdentifier(String identifier) {
		requireText(identifier, "Identifier must not be empty.");
		if (!IDENTIFIER_PATTERN.matcher(identifier).matches()) {
			throw new IllegalArgumentException("Invalid identifier: " + identifier);
		}
	}

	private void validateIdentifiers(List<String> identifiers) {
		if (identifiers == null || identifiers.isEmpty()) {
			throw new IllegalArgumentException("At least one column is required.");
		}
		identifiers.forEach(this::validateIdentifier);
	}

	private int cappedLimit(Integer limit) {
		if (limit == null || limit <= 0) {
			return maxResultRows;
		}
		return Math.min(limit, maxResultRows);
	}

	private void requireWriteToolsEnabled() {
		if (!writeToolsEnabled) {
			throw new IllegalStateException("Write tools are disabled. Set app.enable-write-tools=true for local debugging.");
		}
	}

	private void requireDestructiveToolsEnabled() {
		if (!destructiveToolsEnabled) {
			throw new IllegalStateException(
					"Destructive tools are disabled. Set app.enable-destructive-tools=true for local debugging.");
		}
	}

	private void requireValues(Map<String, Object> values) {
		if (values == null || values.isEmpty()) {
			throw new IllegalArgumentException("At least one value is required.");
		}
		values.keySet().forEach(this::validateIdentifier);
	}

	private void requireText(String value, String message) {
		if (!StringUtils.hasText(value)) {
			throw new IllegalArgumentException(message);
		}
	}

	private String leadingSqlWord(String sql) {
		return LEADING_SQL_WORD.matcher(sql).replaceFirst("$1").toUpperCase(Locale.ROOT);
	}

}
