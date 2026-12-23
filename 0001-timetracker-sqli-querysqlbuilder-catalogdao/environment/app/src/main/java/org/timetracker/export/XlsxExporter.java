package org.timetracker.export;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;
import org.timetracker.analysis.ColumnType;
import org.timetracker.analysis.QueryResult;
import org.timetracker.analysis.ResultColumn;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Excel export with real number and date cells (so users can calculate with it),
 * autofilter, frozen header and a second sheet describing the query.
 */
@Component
public class XlsxExporter implements Exporter {

    private static final int MAX_AUTOSIZE_ROWS = 2000;

    @Override
    public ExportFormat format() {
        return ExportFormat.XLSX;
    }

    @Override
    public void write(QueryResult result, ExportContext ctx, OutputStream out) throws IOException {
        // streaming workbook keeps only a window of rows in memory
        try (SXSSFWorkbook wb = new SXSSFWorkbook(200)) {
            Styles st = new Styles(wb);
            SXSSFSheet sheet = wb.createSheet("Data");
            List<ResultColumn> cols = result.columns();
            boolean autosize = result.rows().size() <= MAX_AUTOSIZE_ROWS;
            if (autosize) {
                sheet.trackAllColumnsForAutoSizing();
            }

            Row header = sheet.createRow(0);
            for (int i = 0; i < cols.size(); i++) {
                Cell c = header.createCell(i);
                c.setCellValue(cols.get(i).label());
                c.setCellStyle(st.header);
            }
            int r = 1;
            for (List<Object> values : result.rows()) {
                writeRow(sheet.createRow(r++), cols, values, st, false);
            }
            if (result.totals() != null) {
                writeRow(sheet.createRow(r++), cols, result.totals(), st, true);
            }
            if (result.rows().size() > 0 && !cols.isEmpty()) {
                sheet.setAutoFilter(new CellRangeAddress(0, result.rows().size(), 0, cols.size() - 1));
            }
            sheet.createFreezePane(0, 1);
            for (int i = 0; i < cols.size(); i++) {
                if (autosize) {
                    sheet.autoSizeColumn(i);
                    // cap very wide description columns
                    if (sheet.getColumnWidth(i) > 60 * 256) {
                        sheet.setColumnWidth(i, 60 * 256);
                    }
                } else {
                    sheet.setColumnWidth(i, cols.get(i).type() == ColumnType.TEXT ? 25 * 256 : 12 * 256);
                }
            }

            Sheet info = wb.createSheet("Query");
            int ir = 0;
            info.createRow(ir++).createCell(0).setCellValue(ctx.title());
            info.getRow(0).getCell(0).setCellStyle(st.header);
            info.createRow(ir++).createCell(0).setCellValue("Generated " + ctx.generatedAt().withNano(0) + " by " + ctx.generatedBy());
            ir++;
            for (String line : result.description()) {
                info.createRow(ir++).createCell(0).setCellValue(line);
            }
            if (result.truncated()) {
                info.createRow(ir + 1).createCell(0).setCellValue("WARNING: the result was cut off at the row limit.");
            }
            info.setColumnWidth(0, 100 * 256);

            wb.write(out);
            wb.dispose();
        }
    }

    private void writeRow(Row row, List<ResultColumn> cols, List<Object> values, Styles st, boolean total) {
        for (int i = 0; i < cols.size(); i++) {
            Object v = values.get(i);
            if (v == null) {
                if (total) {
                    row.createCell(i).setCellStyle(st.totalText);
                }
                continue;
            }
            Cell cell = row.createCell(i);
            ColumnType type = cols.get(i).type();
            if (v instanceof Number n && type.numeric()) {
                cell.setCellValue(n.doubleValue());
                cell.setCellStyle(type == ColumnType.INTEGER ? (total ? st.totalInt : st.integer) : (total ? st.totalDec : st.decimal));
            } else if (type == ColumnType.DATE && v instanceof String s && !total) {
                try {
                    cell.setCellValue(LocalDate.parse(s));
                    cell.setCellStyle(st.date);
                } catch (DateTimeParseException e) {
                    cell.setCellValue(s);
                }
            } else {
                cell.setCellValue(v.toString());
                if (total) {
                    cell.setCellStyle(st.totalText);
                }
            }
        }
    }

    private static final class Styles {
        final CellStyle header;
        final CellStyle integer;
        final CellStyle decimal;
        final CellStyle date;
        final CellStyle totalText;
        final CellStyle totalInt;
        final CellStyle totalDec;

        Styles(SXSSFWorkbook wb) {
            CreationHelper h = wb.getCreationHelper();
            Font bold = wb.createFont();
            bold.setBold(true);

            header = wb.createCellStyle();
            header.setFont(bold);

            integer = wb.createCellStyle();
            integer.setDataFormat(h.createDataFormat().getFormat("0"));
            decimal = wb.createCellStyle();
            decimal.setDataFormat(h.createDataFormat().getFormat("0.00"));
            date = wb.createCellStyle();
            date.setDataFormat(h.createDataFormat().getFormat("yyyy-mm-dd"));

            totalText = wb.createCellStyle();
            totalText.setFont(bold);
            totalInt = wb.createCellStyle();
            totalInt.cloneStyleFrom(integer);
            totalInt.setFont(bold);
            totalDec = wb.createCellStyle();
            totalDec.cloneStyleFrom(decimal);
            totalDec.setFont(bold);
        }
    }
}
