package org.timetracker.export;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.timetracker.analysis.AnalysisService;
import org.timetracker.analysis.QueryDefinition;
import org.timetracker.analysis.QueryResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class ExportService {

    private static final Logger log = LoggerFactory.getLogger(ExportService.class);

    private final AnalysisService analysisService;
    private final Map<ExportFormat, Exporter> exporters = new EnumMap<>(ExportFormat.class);
    private final Clock clock;

    public ExportService(AnalysisService analysisService, List<Exporter> exporterList, Clock clock) {
        this.analysisService = analysisService;
        this.clock = clock;
        for (Exporter e : exporterList) {
            exporters.put(e.format(), e);
        }
    }

    public ExportFile export(QueryDefinition def, ExportFormat format, String title, String username) {
        QueryResult result = analysisService.runForExport(def);
        LocalDateTime now = LocalDateTime.now(clock);
        String t = title == null || title.isBlank() ? "Time report" : title.trim();
        ExportContext ctx = new ExportContext(t, username, now, def.normalized());
        ByteArrayOutputStream buf = new ByteArrayOutputStream(64 * 1024);
        try {
            exporter(format).write(result, ctx, buf);
        } catch (IOException e) {
            throw new UncheckedIOException("Export failed", e);
        }
        log.info("User {} exported '{}' as {} ({} rows, {} bytes)", username, t, format, result.rows().size(), buf.size());
        return new ExportFile(buf.toByteArray(), fileName(t, now, format), format.contentType());
    }

    Exporter exporter(ExportFormat format) {
        Exporter e = exporters.get(format);
        if (e == null) {
            throw new IllegalStateException("No exporter for " + format);
        }
        return e;
    }

    static String fileName(String title, LocalDateTime now, ExportFormat format) {
        String base = title.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
        if (base.isEmpty()) {
            base = "export";
        }
        if (base.length() > 60) {
            base = base.substring(0, 60);
        }
        return base + "_" + now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + "." + format.extension();
    }

    public record ExportFile(byte[] content, String fileName, String contentType) {
    }
}
