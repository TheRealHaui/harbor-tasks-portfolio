package org.timetracker.export;

import org.timetracker.analysis.QueryResult;

import java.io.IOException;
import java.io.OutputStream;

public interface Exporter {

    ExportFormat format();

    void write(QueryResult result, ExportContext ctx, OutputStream out) throws IOException;
}
