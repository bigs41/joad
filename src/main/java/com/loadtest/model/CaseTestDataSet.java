package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CaseTestDataSet {
    public static final String DEFAULT_SCOPE = "__DEFAULT__";
    private static final DateTimeFormatter CREATED_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private String id = UUID.randomUUID().toString();
    private String name = "Unnamed Test Data";
    private String createdAt = LocalDateTime.now().format(CREATED_FMT);
    private List<String> columns = new ArrayList<>();
    private List<Map<String, String>> rows = new ArrayList<>();
    private Map<String, List<Map<String, String>>> envRows = new LinkedHashMap<>();

    public CaseTestDataSet() {
    }

    public CaseTestDataSet(String name) {
        this.name = (name == null || name.isBlank()) ? "Unnamed Test Data" : name.trim();
        this.createdAt = LocalDateTime.now().format(CREATED_FMT);
        this.columns.add("employee_id");
        Map<String, String> sampleRow = new LinkedHashMap<>();
        sampleRow.put("employee_id", "");
        this.rows.add(sampleRow);
    }

    public String getId() {
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name == null || name.isBlank() ? "Unnamed Test Data" : name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCreatedAt() {
        if (createdAt == null || createdAt.isBlank()) {
            createdAt = LocalDateTime.now().format(CREATED_FMT);
        }
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public List<String> getColumns() {
        if (columns == null) columns = new ArrayList<>();
        return columns;
    }

    public void setColumns(List<String> columns) {
        this.columns = columns != null ? columns : new ArrayList<>();
    }

    public List<Map<String, String>> getRows() {
        if (rows == null) rows = new ArrayList<>();
        return rows;
    }

    public void setRows(List<Map<String, String>> rows) {
        this.rows = rows != null ? rows : new ArrayList<>();
    }

    public Map<String, List<Map<String, String>>> getEnvRows() {
        if (envRows == null) envRows = new LinkedHashMap<>();
        return envRows;
    }

    public void setEnvRows(Map<String, List<Map<String, String>>> envRows) {
        this.envRows = envRows != null ? envRows : new LinkedHashMap<>();
    }

    /**
     * Returns editable row list for a given scope (DEFAULT_SCOPE or environment name).
     */
    public void addColumn(String colName) {
        if (colName == null || colName.isBlank()) return;
        String trimmed = colName.trim();
        if (!getColumns().contains(trimmed)) {
            getColumns().add(trimmed);
        }
        for (Map<String, String> row : getRows()) {
            if (row != null) row.putIfAbsent(trimmed, "");
        }
        for (List<Map<String, String>> list : getEnvRows().values()) {
            if (list != null) {
                for (Map<String, String> row : list) {
                    if (row != null) row.putIfAbsent(trimmed, "");
                }
            }
        }
    }

    public void removeColumn(String colName) {
        if (colName == null) return;
        getColumns().remove(colName);
        for (Map<String, String> row : getRows()) {
            if (row != null) row.remove(colName);
        }
        for (List<Map<String, String>> list : getEnvRows().values()) {
            if (list != null) {
                for (Map<String, String> row : list) {
                    if (row != null) row.remove(colName);
                }
            }
        }
    }

    public List<Map<String, String>> getMutableRowsForScope(String scope) {
        if (scope == null || scope.isBlank() || DEFAULT_SCOPE.equals(scope)) {
            return getRows();
        }
        return getEnvRows().computeIfAbsent(scope, k -> new ArrayList<>());
    }

    /**
     * Resolves rows to use at runtime: uses environment-specific rows if present and non-empty,
     * otherwise falls back to Default Environment rows.
     */
    public List<Map<String, String>> resolveRuntimeRows(String envName) {
        if (envName != null && !envName.isBlank() && getEnvRows().containsKey(envName)) {
            List<Map<String, String>> scoped = getEnvRows().get(envName);
            if (scoped != null && !scoped.isEmpty()) {
                boolean hasAnyValue = scoped.stream().anyMatch(r -> r != null && r.values().stream().anyMatch(v -> v != null && !v.isBlank()));
                if (hasAnyValue) return scoped;
            }
        }
        return getRows();
    }

    /**
     * Materializes this dataset into a UTF-8 CSV file for JMeter CSVDataSet execution.
     */
    public File writeRuntimeCsvFile(String envName) throws IOException {
        List<String> cols = getColumns();
        List<Map<String, String>> targetRows = resolveRuntimeRows(envName);
        if (cols.isEmpty() || targetRows.isEmpty()) {
            return null;
        }

        Path dir = Paths.get(System.getProperty("user.home"), ".echoload", "testdata");
        Files.createDirectories(dir);
        Path csvPath = dir.resolve("dataset_" + getId().replaceAll("[^a-zA-Z0-9_-]", "") + ".csv");

        try (BufferedWriter writer = Files.newBufferedWriter(csvPath, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT)) {
            printer.printRecord(cols);
            int written = 0;
            for (Map<String, String> row : targetRows) {
                if (row == null) continue;
                List<String> values = new ArrayList<>(cols.size());
                boolean nonEmpty = false;
                for (String col : cols) {
                    String val = row.getOrDefault(col, "");
                    if (val != null && !val.isEmpty()) nonEmpty = true;
                    values.add(val != null ? val : "");
                }
                if (nonEmpty || targetRows.size() == 1) {
                    printer.printRecord(values);
                    written++;
                }
            }
            if (written == 0) {
                return null;
            }
        }
        return csvPath.toFile();
    }

    public String exportToCsvText(String scope) {
        StringWriter sw = new StringWriter();
        List<String> cols = getColumns();
        List<Map<String, String>> targetRows = getMutableRowsForScope(scope);
        try (CSVPrinter printer = new CSVPrinter(sw, CSVFormat.DEFAULT)) {
            if (!cols.isEmpty()) {
                printer.printRecord(cols);
            }
            for (Map<String, String> row : targetRows) {
                List<String> vals = new ArrayList<>();
                for (String c : cols) {
                    vals.add(row.getOrDefault(c, ""));
                }
                printer.printRecord(vals);
            }
        } catch (IOException ignored) {
        }
        return sw.toString();
    }

    public void importFromCsvText(String csvText, String scope) throws IOException {
        if (csvText == null || csvText.isBlank()) return;
        try (CSVParser parser = CSVParser.parse(csvText, CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(true).setTrim(false).build())) {
            List<CSVRecord> records = parser.getRecords();
            if (records.isEmpty()) return;
            CSVRecord headerRec = records.get(0);
            List<String> newCols = new ArrayList<>();
            for (int i = 0; i < headerRec.size(); i++) {
                String h = headerRec.get(i) != null ? headerRec.get(i).trim() : "";
                if (h.startsWith("\uFEFF")) h = h.substring(1).trim();
                if (h.isEmpty()) h = "col_" + (i + 1);
                if (!newCols.contains(h)) newCols.add(h);
            }
            if (newCols.isEmpty()) return;
            this.columns = newCols;

            List<Map<String, String>> targetRows = getMutableRowsForScope(scope);
            targetRows.clear();
            for (int r = 1; r < records.size(); r++) {
                CSVRecord rec = records.get(r);
                Map<String, String> rowMap = new LinkedHashMap<>();
                for (int c = 0; c < newCols.size(); c++) {
                    rowMap.put(newCols.get(c), c < rec.size() ? rec.get(c) : "");
                }
                targetRows.add(rowMap);
            }
        }
    }

    public void importFromCsvFile(File file, String scope) throws IOException {
        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        importFromCsvText(content, scope);
    }

    @Override
    public String toString() {
        return getName();
    }
}
