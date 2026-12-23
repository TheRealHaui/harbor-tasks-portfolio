package org.timetracker.export;

import com.fasterxml.jackson.core.JsonEncoding;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.timetracker.analysis.QueryResult;
import org.timetracker.analysis.ResultColumn;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * JSON export: meta block, column list and rows as objects keyed by column key.
 * Streams rows so large exports don't build a second copy in memory.
 */
@Component
public class JsonExporter implements Exporter {

    private final ObjectMapper mapper;

    public JsonExporter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.JSON;
    }

    @Override
    public void write(QueryResult result, ExportContext ctx, OutputStream out) throws IOException {
        JsonGenerator g = mapper.getFactory().createGenerator(out, JsonEncoding.UTF8);
        g.useDefaultPrettyPrinter();
        g.writeStartObject();

        g.writeObjectFieldStart("meta");
        g.writeStringField("title", ctx.title());
        g.writeStringField("generatedBy", ctx.generatedBy());
        g.writeStringField("generatedAt", ctx.generatedAt().toString());
        g.writeBooleanField("truncated", result.truncated());
        g.writeArrayFieldStart("description");
        for (String line : result.description()) {
            g.writeString(line);
        }
        g.writeEndArray();
        g.writeFieldName("query");
        mapper.writeValue(g, ctx.definition());
        g.writeEndObject();

        g.writeArrayFieldStart("columns");
        for (ResultColumn c : result.columns()) {
            g.writeStartObject();
            g.writeStringField("key", c.key());
            g.writeStringField("label", c.label());
            g.writeStringField("type", c.type().name());
            g.writeEndObject();
        }
        g.writeEndArray();

        g.writeArrayFieldStart("rows");
        for (List<Object> row : result.rows()) {
            writeRow(g, result.columns(), row);
        }
        g.writeEndArray();

        if (result.totals() != null) {
            g.writeFieldName("totals");
            writeRow(g, result.columns(), result.totals());
        }
        g.writeEndObject();
        g.flush();
    }

    private void writeRow(JsonGenerator g, List<ResultColumn> columns, List<Object> row) throws IOException {
        g.writeStartObject();
        for (int i = 0; i < columns.size(); i++) {
            g.writeFieldName(columns.get(i).key());
            mapper.writeValue(g, row.get(i));
        }
        g.writeEndObject();
    }
}
