package org.timetracker.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.timetracker.security.AppUserPrincipal;
import org.timetracker.time.ImportResult;
import org.timetracker.time.JsonImportService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Controller
public class ImportController {

    private final JsonImportService importService;

    public ImportController(JsonImportService importService) {
        this.importService = importService;
    }

    @GetMapping("/time/import")
    public String page(@AuthenticationPrincipal AppUserPrincipal me, Model model) {
        model.addAttribute("batches", importService.batches(me.getId()));
        return "time/import";
    }

    @PostMapping("/time/import")
    public String upload(@AuthenticationPrincipal AppUserPrincipal me,
                         @RequestParam(required = false) MultipartFile file,
                         @RequestParam(required = false) String json,
                         @RequestParam(defaultValue = "false") boolean dryRun,
                         Model model) throws IOException {
        String content;
        String fileName;
        if (file != null && !file.isEmpty()) {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
            fileName = file.getOriginalFilename();
        } else {
            content = json == null ? "" : json;
            fileName = "(pasted)";
            model.addAttribute("json", json);
        }
        if (content.startsWith("﻿")) {
            content = content.substring(1);
        }
        ImportResult result;
        if (content.isBlank()) {
            result = new ImportResult(null, dryRun, 0, 0, java.util.List.of("Choose a file or paste JSON"));
        } else {
            result = importService.importJson(me.getId(), content, fileName, dryRun);
        }
        model.addAttribute("result", result);
        model.addAttribute("batches", importService.batches(me.getId()));
        return "time/import";
    }

    @PostMapping("/time/import/{batchId}/undo")
    public String undo(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long batchId, RedirectAttributes ra) {
        int removed = importService.undo(me.getId(), batchId);
        ra.addFlashAttribute("success", "Import #" + batchId + " undone, " + removed + " entries removed");
        return "redirect:/time/import";
    }

    @GetMapping("/time/import/sample.json")
    public ResponseEntity<byte[]> sample() throws IOException {
        byte[] bytes = new ClassPathResource("static/import-sample.json").getContentAsByteArray();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"import-sample.json\"")
                .body(bytes);
    }
}
