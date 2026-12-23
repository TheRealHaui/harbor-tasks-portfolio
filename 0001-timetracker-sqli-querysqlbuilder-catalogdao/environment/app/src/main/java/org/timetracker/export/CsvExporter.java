package org.timetracker.export;

import org.springframework.stereotype.Component;
import org.timetracker.analysis.QueryResult;
import org.timetracker.analysis.ResultColumn;
import org.timetracker.config.AppProperties;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * RFC 4180 style CSV, UTF-8 with BOM (otherwise Excel mangles umlauts).
 * Only header + data (+ totals); meta information would break machine readers.
 */
@Component
public class CsvExporter implements Exporter {

    private final char delimiter;

    public CsvExporter(AppProperties props) {
        String d = props.getExport().getCsvDelimiter();
        this.delimiter = d == null || d.isEmpty() ? ',' : (d.equals("\\t") ? '\t' : d.charAt(0));
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.CSV;
    }

    @Override
    public void write(QueryResult result, ExportContext ctx, OutputStream out) throws IOException {
        Writer w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        w.write('﻿');
        writeLine(w, result.columns().stream().map(ResultColumn::label).map(s -> (Object) s).toList());
        for (List<Object> row : result.rows()) {
            writeLine(w, row);
        }
        if (result.totals() != null) {
            writeLine(w, result.totals());
        }
        w.flush();
    }

    private void writeLine(Writer w, List<Object> values) throws IOException {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                w.write(delimiter);
            }
            w.write(escape(values.get(i)));
        }
        w.write("\r\n");
    }

    String escape(Object value) {
        if (value == null) {
            return "";
        }
        String s = value instanceof Double d ? formatDouble(d) : value.toString();
        // =, +, -, @ at the start would be executed as formula by Excel (CSV injection)
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !(value instanceof Number)) {
            s = "'" + s;
        }
        if (s.indexOf(delimiter) >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    static String formatDouble(Double d) {
        if (d == Math.rint(d) && !Double.isInfinite(d)) {
            return String.valueOf(d.longValue());
        }
        return java.math.BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }
}
