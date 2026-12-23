package org.timetracker.export;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;
import org.timetracker.analysis.QueryResult;
import org.timetracker.analysis.ResultColumn;

import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * Printable report. Landscape for wide tables. PDF is meant for reading, not for
 * huge data sets - those are capped at {@link #MAX_ROWS} rows (use XLSX/CSV instead).
 */
@Component
public class PdfExporter implements Exporter {

    static final int MAX_ROWS = 5000;

    @Override
    public ExportFormat format() {
        return ExportFormat.PDF;
    }

    @Override
    public void write(QueryResult result, ExportContext ctx, OutputStream out) throws IOException {
        List<ResultColumn> cols = result.columns();
        Rectangle size = cols.size() > 5 ? PageSize.A4.rotate() : PageSize.A4;
        Document doc = new Document(size, 30, 30, 30, 36);
        try {
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            writer.setPageEvent(new Footer(ctx));
            doc.addTitle(ctx.title());
            doc.addCreator("TimeTracker");
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, cols.size() > 10 ? 6.5f : 8);
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, cols.size() > 10 ? 6.5f : 8);

            doc.add(new Paragraph(ctx.title(), titleFont));
            Paragraph meta = new Paragraph();
            meta.setFont(small);
            meta.add("Generated " + ctx.generatedAt().withNano(0) + " by " + ctx.generatedBy() + "\n");
            for (String line : result.description()) {
                meta.add(line + "\n");
            }
            meta.setSpacingAfter(8);
            doc.add(meta);

            if (cols.isEmpty()) {
                doc.add(new Paragraph("No columns.", small));
                doc.close();
                return;
            }

            PdfPTable table = new PdfPTable(cols.size());
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            for (ResultColumn c : cols) {
                PdfPCell cell = new PdfPCell(new Phrase(c.label(), headFont));
                cell.setBackgroundColor(new Color(225, 225, 225));
                cell.setHorizontalAlignment(c.type().numeric() ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                table.addCell(cell);
            }
            int count = 0;
            for (List<Object> row : result.rows()) {
                if (count++ >= MAX_ROWS) {
                    break;
                }
                addRow(table, cols, row, cellFont, false);
            }
            if (result.totals() != null) {
                addRow(table, cols, result.totals(), headFont, true);
            }
            if (result.rows().isEmpty()) {
                PdfPCell empty = new PdfPCell(new Phrase("No data for this selection.", cellFont));
                empty.setColspan(cols.size());
                table.addCell(empty);
            }
            doc.add(table);

            if (result.rows().size() > MAX_ROWS || result.truncated()) {
                doc.add(new Paragraph("Note: the result was cut off. Use the Excel or CSV export for the full data.", small));
            }
            doc.close();
        } catch (DocumentException e) {
            throw new IOException("PDF generation failed", e);
        }
    }

    private void addRow(PdfPTable table, List<ResultColumn> cols, List<Object> row, Font font, boolean total) {
        for (int i = 0; i < cols.size(); i++) {
            Object v = row.get(i);
            String text = v == null ? "" : v instanceof Double d ? String.format("%.2f", d) : v.toString();
            PdfPCell cell = new PdfPCell(new Phrase(text, font));
            cell.setHorizontalAlignment(cols.get(i).type().numeric() && !(v instanceof String) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            if (total) {
                cell.setBackgroundColor(new Color(240, 240, 240));
            }
            table.addCell(cell);
        }
    }

    private static class Footer extends PdfPageEventHelper {
        private final ExportContext ctx;
        private final Font font = FontFactory.getFont(FontFactory.HELVETICA, 7, Color.GRAY);

        Footer(ExportContext ctx) {
            this.ctx = ctx;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            com.lowagie.text.pdf.ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase(ctx.title() + " – page " + writer.getPageNumber(), font),
                    document.right(), document.bottom() - 15, 0);
        }
    }
}
