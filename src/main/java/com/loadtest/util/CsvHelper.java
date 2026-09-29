package com.loadtest.util;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

public class CsvHelper {

    public static class CsvPreviewData {
        private final List<String> headers;
        private final List<List<String>> rows;
        private final int totalRows;

        public CsvPreviewData(List<String> headers, List<List<String>> rows, int totalRows) {
            this.headers = headers;
            this.rows = rows;
            this.totalRows = totalRows;
        }

        public List<String> getHeaders() {
            return headers;
        }

        public List<List<String>> getRows() {
            return rows;
        }

        public int getTotalRows() {
            return totalRows;
        }
    }

    public static CsvPreviewData loadPreview(File file, String delimiter, int maxRows) throws Exception {
        char delimChar = (delimiter != null && !delimiter.isEmpty()) ? delimiter.charAt(0) : ',';
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(delimChar)
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setTrim(true)
                .build();

        try (Reader reader = new FileReader(file);
             CSVParser parser = new CSVParser(reader, format)) {

            List<String> headers = new ArrayList<>(parser.getHeaderNames());
            List<List<String>> rows = new ArrayList<>();
            int count = 0;

            for (CSVRecord record : parser) {
                if (count < maxRows) {
                    List<String> row = new ArrayList<>();
                    for (String val : record) {
                        row.add(val);
                    }
                    rows.add(row);
                }
                count++;
            }

            return new CsvPreviewData(headers, rows, count);
        }
    }

    public static File createSampleCsv(File targetFile) throws Exception {
        try (FileWriter writer = new FileWriter(targetFile)) {
            writer.write("username,password,role,userId\n");
            writer.write("john_doe,SecretPass123,ADMIN,1001\n");
            writer.write("jane_smith,Pass4567!,USER,1002\n");
            writer.write("bob_tester,TestKey999,USER,1003\n");
            writer.write("alice_ops,DevOps2024,OPERATOR,1004\n");
            writer.write("load_bot01,BotSecret#1,BOT,1005\n");
            writer.write("load_bot02,BotSecret#2,BOT,1006\n");
            writer.write("load_bot03,BotSecret#3,BOT,1007\n");
            writer.write("load_bot04,BotSecret#4,BOT,1008\n");
            writer.write("load_bot05,BotSecret#5,BOT,1009\n");
            writer.write("load_bot06,BotSecret#6,BOT,1010\n");
        }
        return targetFile;
    }
}
