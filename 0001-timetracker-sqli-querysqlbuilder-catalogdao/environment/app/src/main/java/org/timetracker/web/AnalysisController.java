package org.timetracker.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.timetracker.analysis.QueryDefinition;
import org.timetracker.analysis.SavedQuery;
import org.timetracker.analysis.SavedQueryService;
import org.timetracker.common.ValidationException;
import org.timetracker.export.ExportFormat;
import org.timetracker.export.ExportService;
import org.timetracker.security.AppUserPrincipal;

import java.nio.charset.StandardCharsets;

/**
 * The analysis page itself (a JS app, see static/js/analysis.js) and file downloads.
 * Downloads are plain form posts / links so the browser handles the file.
 */
@Controller
public class AnalysisController {

    private final ExportService exportService;
    private final SavedQueryService savedQueryService;
    private final ObjectMapper mapper;

    public AnalysisController(ExportService exportService, SavedQueryService savedQueryService, ObjectMapper mapper) {
        this.exportService = exportService;
        this.savedQueryService = savedQueryService;
        this.mapper = mapper;
    }

    @GetMapping("/analysis")
    public String page(@RequestParam(required = false) Long saved, Model model) {
        model.addAttribute("savedId", saved);
        return "analysis/index";
    }

    @PostMapping("/analysis/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AppUserPrincipal me,
                                         @RequestParam String definition,
                                         @RequestParam String format,
                                         @RequestParam(required = false) String title) {
        QueryDefinition def;
        try {
            def = mapper.readValue(definition, QueryDefinition.class);
        } catch (JsonProcessingException e) {
            throw new ValidationException("Invalid query definition: " + e.getOriginalMessage());
        }
        return download(exportService.export(def, ExportFormat.parse(format), title, me.getUsername()));
    }

    /** Re-run a saved query and download it. Handy as a bookmark. */
    @GetMapping("/analysis/saved/{id}/export")
    public ResponseEntity<byte[]> exportSaved(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id,
                                              @RequestParam(defaultValue = "xlsx") String format) {
        SavedQuery q = savedQueryService.get(id, me.getId(), me.isAdmin());
        QueryDefinition def = savedQueryService.definition(q);
        ExportService.ExportFile file = exportService.export(def, ExportFormat.parse(format), q.name(), me.getUsername());
        savedQueryService.markRun(id);
        return download(file);
    }

    private static ResponseEntity<byte[]> download(ExportService.ExportFile file) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, file.contentType())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        // file names are ASCII-only (see ExportService.fileName), no RFC 2047 encoding needed
                        ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.content());
    }
}
