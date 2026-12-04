package com.esprit.demopfe.cra;

import com.esprit.demopfe.catalog.ActivityType;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class CraPdfService {
    private static final Color INK = new Color(35, 31, 42);
    private static final Color ACCENT = new Color(174, 22, 50);
    private static final Color LIGHT = new Color(245, 240, 242);
    private static final Color MUTED = new Color(95, 86, 99);
    private static final float MARGIN = 40;
    private static final float BOTTOM = 58;
    private static final float LINE_HEIGHT = 13;
    private static final float TABLE_FONT = 9;
    private static final PDRectangle PAPER = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float WIDTH = PAPER.getWidth() - 2 * MARGIN;
    private static final float[] COLUMNS = {72, 125, 125, 65, 55, WIDTH - 442};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter PERIOD = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.FRANCE);
    private static final DateTimeFormatter VALIDATED_AT = DateTimeFormatter
            .ofPattern("dd/MM/uuuu à HH:mm z", Locale.FRANCE).withZone(ZoneId.of("Europe/Paris"));

    byte[] render(CraPdfData data) throws IOException {
        try (var document = new PDDocument();
             var fontFile = new ClassPathResource("pdf/NotoSans-Regular.ttf").getInputStream();
             var output = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Compte rendu d’activité");
            PDType0Font font = PDType0Font.load(document, fontFile);
            try (var layout = new Layout(document, font, data)) {
                layout.writeReport();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static String days(BigDecimal fraction) {
        return fraction.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static final class Layout implements AutoCloseable {
        private final PDDocument document;
        private final PDType0Font font;
        private final CraPdfData data;
        private PDPageContentStream page;
        private int pageNumber;
        private float y;

        private Layout(PDDocument document, PDType0Font font, CraPdfData data) {
            this.document = document;
            this.font = font;
            this.data = data;
        }

        private void writeReport() throws IOException {
            newPage(false);
            paragraph(data.ownerName(), 17);
            y -= 15;
            tableHeader();

            BigDecimal work = BigDecimal.ZERO;
            BigDecimal absence = BigDecimal.ZERO;
            for (CraPdfData.Line line : data.lines()) {
                writeRow(line);
                if (line.type() == ActivityType.TRAVAIL) {
                    work = work.add(line.fraction());
                } else {
                    absence = absence.add(line.fraction());
                }
            }
            if (data.lines().isEmpty()) {
                paragraph("Aucune déclaration.", 10);
            }

            ensureSpace(68, false);
            y -= 20;
            fill(MARGIN, y - 37, WIDTH, 37, LIGHT);
            text("Travail  " + days(work) + " j", MARGIN + 14, y - 23, 11, INK);
            text("Absences  " + days(absence) + " j", MARGIN + WIDTH / 3, y - 23, 11, INK);
            text("Total déclaré  " + days(work.add(absence)) + " j", MARGIN + 2 * WIDTH / 3, y - 23, 11, ACCENT);
            y -= 60;
            if (data.rejectionReason() != null) {
                ensureSpace(36, false);
                paragraph("Motif de rejet", 12);
                paragraph(data.rejectionReason(), 10);
                y -= 10;
            }
            if (data.validatorName() != null || data.validatedAt() != null) {
                ensureSpace(54, false);
                paragraph("Validation", 12);
                if (data.validatorName() != null) {
                    paragraph("Validé par " + data.validatorName(), 10);
                }
                if (data.validatedAt() != null) {
                    paragraph("Date de validation  " + VALIDATED_AT.format(data.validatedAt()), 10);
                }
            }
        }

        private void newPage(boolean withTableHeader) throws IOException {
            close();
            PDPage next = new PDPage(PAPER);
            document.addPage(next);
            page = new PDPageContentStream(document, next);
            pageNumber++;
            float top = PAPER.getHeight();
            fill(MARGIN, top - 37, WIDTH, 3, ACCENT);
            text("Devoteam", MARGIN, top - 64, 20, ACCENT);
            text("Compte rendu d’activité", MARGIN, top - 90, 17, INK);
            text(PERIOD.format(YearMonth.of(data.year(), data.month())), MARGIN, top - 111, 12, MUTED);
            String status = data.status() == CraStatus.BROUILLON ? "BROUILLON — NON VALIDÉ" : data.status().name();
            text(status, MARGIN + WIDTH - width(status, 12), top - 90, 12, ACCENT);
            fill(MARGIN, 44, WIDTH, 0.6f, LIGHT);
            text("CRA mensuel", MARGIN, 30, 9, MUTED);
            String number = "Page " + pageNumber;
            text(number, MARGIN + WIDTH - width(number, 9), 30, 9, MUTED);
            y = top - 132;
            if (withTableHeader) {
                tableHeader();
            }
        }

        private void tableHeader() throws IOException {
            fill(MARGIN, y - 23, WIDTH, 23, INK);
            String[] labels = {"Date", "Projet", "Activité", "Type", "Fraction", "Commentaire"};
            float x = MARGIN;
            for (int column = 0; column < labels.length; column++) {
                text(labels[column], x + 5, y - 15, TABLE_FONT, Color.WHITE);
                x += COLUMNS[column];
            }
            y -= 23;
        }

        private void writeRow(CraPdfData.Line line) throws IOException {
            String[] values = {DATE.format(line.date()), line.project() == null ? "—" : line.project(),
                    line.activity(), line.type().name(), days(line.fraction()) + " j", line.comment()};
            List<List<String>> cells = new ArrayList<>();
            int height = 0;
            for (int column = 0; column < values.length; column++) {
                List<String> wrapped = wrap(values[column], TABLE_FONT, COLUMNS[column] - 10);
                cells.add(wrapped);
                height = Math.max(height, wrapped.size());
            }
            ensureSpace(Math.min(height, 3) * LINE_HEIGHT + 8, true);
            y -= 4;
            for (int row = 0; row < height; row++) {
                ensureSpace(LINE_HEIGHT + 4, true);
                float x = MARGIN;
                for (int column = 0; column < cells.size(); column++) {
                    List<String> cell = cells.get(column);
                    if (row < cell.size()) {
                        text(cell.get(row), x + 5, y - 9, TABLE_FONT, INK);
                    }
                    x += COLUMNS[column];
                }
                y -= LINE_HEIGHT;
            }
            y -= 4;
            fill(MARGIN, y, WIDTH, 0.6f, LIGHT);
        }

        private void paragraph(String value, float size) throws IOException {
            for (String line : wrap(value, size, WIDTH)) {
                ensureSpace(size + 5, false);
                text(line, MARGIN, y - size, size, INK);
                y -= size + 5;
            }
        }

        private List<String> wrap(String value, float size, float limit) throws IOException {
            List<String> lines = new ArrayList<>();
            if (value == null) {
                return lines;
            }
            for (String paragraph : value.split("\\R", -1)) {
                StringBuilder line = new StringBuilder();
                float used = 0;
                for (String word : paragraph.strip().split("\\s+")) {
                    String displayWord = supportedText(word);
                    float wordWidth = width(displayWord, size);
                    float space = line.isEmpty() ? 0 : width(" ", size);
                    if (!line.isEmpty() && used + space + wordWidth > limit) {
                        lines.add(line.toString());
                        line.setLength(0);
                        used = 0;
                    }
                    if (!line.isEmpty()) {
                        line.append(' ');
                        used += space;
                    }
                    for (int index = 0; index < displayWord.length();) {
                        int codePoint = displayWord.codePointAt(index);
                        String character = Character.toString(codePoint);
                        float characterWidth = width(character, size);
                        if (!line.isEmpty() && used + characterWidth > limit) {
                            lines.add(line.toString());
                            line.setLength(0);
                            used = 0;
                        }
                        line.append(character);
                        used += characterWidth;
                        index += Character.charCount(codePoint);
                    }
                }
                lines.add(line.toString());
            }
            return lines;
        }

        private String supportedText(String value) throws IOException {
            StringBuilder result = new StringBuilder();
            for (int index = 0; index < value.length();) {
                int codePoint = value.codePointAt(index);
                String character = Character.toString(codePoint);
                try {
                    font.encode(character);
                    result.append(character);
                } catch (IllegalArgumentException e) {
                    result.append('?');
                }
                index += Character.charCount(codePoint);
            }
            return result.toString();
        }

        private void ensureSpace(float space, boolean inTable) throws IOException {
            if (y - space < BOTTOM) {
                newPage(inTable);
            }
        }

        private float width(String value, float size) throws IOException {
            return font.getStringWidth(value) * size / 1000;
        }

        private void text(String value, float x, float baseline, float size, Color color) throws IOException {
            page.beginText();
            page.setFont(font, size);
            page.setNonStrokingColor(color);
            page.newLineAtOffset(x, baseline);
            page.showText(value);
            page.endText();
        }

        private void fill(float x, float bottom, float width, float height, Color color) throws IOException {
            page.setNonStrokingColor(color);
            page.addRect(x, bottom, width, height);
            page.fill();
        }

        @Override
        public void close() throws IOException {
            if (page != null) {
                PDPageContentStream previous = page;
                page = null;
                previous.close();
            }
        }
    }
}
