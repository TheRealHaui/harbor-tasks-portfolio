package org.timetracker.export;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.timetracker.analysis.ColumnType;
import org.timetracker.analysis.Measure;
import org.timetracker.analysis.QueryDefinition;
import org.timetracker.analysis.QueryResult;
import org.timetracker.analysis.ResultColumn;
import org.timetracker.config.AppProperties;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExportersTest {

    private static final ObjectMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

    private static final QueryResult RESULT = new QueryResult(
            List.of(new ResultColumn("DATE", "Date", ColumnType.DATE),
                    new ResultColumn("CLIENT", "Client", ColumnType.TEXT),
                    new ResultColumn("HOURS", "Hours", ColumnType.DECIMAL),
                    new ResultColumn("ENTRY_COUNT", "Entries", ColumnType.INTEGER)),
            List.of(Arrays.asList("2026-12-01", "Müller, \"Söhne\" & Co", 7.5, 3L),
                    Arrays.asList("2026-12-02", "=HYPERLINK(\"evil\")", 0.25, 1L),
                    Arrays.asList("2026-12-03", null, 2.0, 1L)),
            Arrays.asList("Total", null, 9.75, 5L),
            false,
            List.of("Period: Last month", "Grouped by: Date, Client"));

    private static final ExportContext CTX = new ExportContext("Test report", "erik", LocalDateTime.of(2026, 12, 15, 10, 0),
            new QueryDefinition(QueryDefinition.Mode.AGGREGATE, null, List.of(Measure.HOURS), null, null, null, null, null));

    private static byte[] write(Exporter e, QueryResult r) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        e.write(r, CTX, out);
        return out.toByteArray();
    }

    private static CsvExporter csv(String delimiter) {
        AppProperties p = new AppProperties();
        p.getExport().setCsvDelimiter(delimiter);
        return new CsvExporter(p);
    }

    @Test
    void csvQuotingBomAndFormulaInjection() throws IOException {
        String s = new String(write(csv(","), RESULT), StandardCharsets.UTF_8);
        assertThat(s).startsWith("﻿");
        List<String> lines = s.substring(1).lines().toList();
        assertThat(lines).containsExactly(
                "Date,Client,Hours,Entries",
                "2026-12-01,\"Müller, \"\"Söhne\"\" & Co\",7.5,3",
                "2026-12-02,\"'=HYPERLINK(\"\"evil\"\")\",0.25,1",
                "2026-12-03,,2,1",
                "Total,,9.75,5");
    }

    @Test
    void csvWithSemicolon() throws IOException {
        String s = new String(write(csv(";"), RESULT), StandardCharsets.UTF_8);
        assertThat(s.substring(1).lines().toList()).startsWith(
                "Date;Client;Hours;Entries",
                "2026-12-01;\"Müller, \"\"Söhne\"\" & Co\";7.5;3");
    }

    @Test
    void xlsxHasTypedCellsAndQuerySheet() throws IOException {
        byte[] bytes = write(new XlsxExporter(), RESULT);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet data = wb.getSheet("Data");
            assertThat(data.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Client");
            Row first = data.getRow(1);
            assertThat(DateUtil.isCellDateFormatted(first.getCell(0))).isTrue();
            assertThat(first.getCell(0).getLocalDateTimeCellValue().toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 1));
            assertThat(first.getCell(1).getStringCellValue()).isEqualTo("Müller, \"Söhne\" & Co");
            assertThat(first.getCell(2).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(first.getCell(2).getNumericCellValue()).isEqualTo(7.5);
            // formula-looking text stays text in xlsx
            assertThat(data.getRow(2).getCell(1).getCellType()).isEqualTo(CellType.STRING);
            Row total = data.getRow(4);
            assertThat(total.getCell(0).getStringCellValue()).isEqualTo("Total");
            assertThat(total.getCell(2).getNumericCellValue()).isEqualTo(9.75);

            Sheet info = wb.getSheet("Query");
            assertThat(info.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Test report");
            assertThat(info.getRow(3).getCell(0).getStringCellValue()).isEqualTo("Period: Last month");
        }
    }

    @Test
    void jsonStructure() throws IOException {
        JsonNode root = MAPPER.readTree(write(new JsonExporter(MAPPER), RESULT));
        assertThat(root.at("/meta/title").asText()).isEqualTo("Test report");
        assertThat(root.at("/meta/query/measures/0").asText()).isEqualTo("HOURS");
        assertThat(root.at("/columns/2/type").asText()).isEqualTo("DECIMAL");
        assertThat(root.at("/rows").size()).isEqualTo(3);
        assertThat(root.at("/rows/0/CLIENT").asText()).isEqualTo("Müller, \"Söhne\" & Co");
        assertThat(root.at("/rows/0/HOURS").asDouble()).isEqualTo(7.5);
        assertThat(root.at("/rows/2/CLIENT").isNull()).isTrue();
        assertThat(root.at("/totals/ENTRY_COUNT").asLong()).isEqualTo(5);
    }

    @Test
    void pdfIsGeneratedAlsoForWideAndEmptyResults() throws IOException {
        byte[] pdf = write(new PdfExporter(), RESULT);
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        List<ResultColumn> many = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            many.add(new ResultColumn("C" + i, "Column " + i, ColumnType.TEXT));
        }
        QueryResult empty = new QueryResult(many, List.of(), null, false, List.of());
        assertThat(new String(write(new PdfExporter(), empty), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void fileNamesAreSafe() {
        assertThat(ExportService.fileName("Stunden / Jänner: ACME & Co", LocalDateTime.of(2026, 1, 2, 3, 4), ExportFormat.XLSX))
                .isEqualTo("Stunden_J_nner_ACME_Co_20260102-0304.xlsx");
        assertThat(ExportService.fileName("äöü", LocalDateTime.of(2026, 1, 2, 3, 4), ExportFormat.CSV))
                .isEqualTo("export_20260102-0304.csv");
    }
}
