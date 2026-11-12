package ru.medanalytics.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import ru.medanalytics.dto.Api;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


@Service
public class ReportExporter {

    public enum Format {
        PDF, XLSX
    }

    private final String fontPath;

    public ReportExporter(
            @Value("${app.reports.font}") String fontPath
    ) {
        this.fontPath = fontPath;
    }

    public byte[] daily(Api.DailyReport report, Format format) {
        List<List<String>> rows = new ArrayList<>();

        report.entries().forEach(e -> rows.add(List.of(
                e.serviceCode(),
                e.serviceName(),
                String.valueOf(e.quantity()),
                e.unitValue().toPlainString(),
                e.totalUnits().toPlainString()
        )));

        rows.add(List.of(
                "", "Итого",
                String.valueOf(report.totalQuantity()),
                "",
                report.totalUnits().toPlainString()
        ));

        return export(
                "Дневной отчет " + report.date(),
                List.of("Код", "Услуга", "Количество", "У.Е./ед.", "Всего У.Е."),
                rows,
                format
        );
    }

    public byte[] ward(Api.WardReport report, Format format) {
        return export(
                "Статистика " + report.from() + " — " + report.to(),
                List.of("Профиль", "Исследования", "Доля, %"),
                List.of(
                        List.of(
                                "Хирургия",
                                String.valueOf(report.surgeryStudies()),
                                report.surgeryPercent().toPlainString()
                        ),
                        List.of(
                                "Терапия",
                                String.valueOf(report.therapyStudies()),
                                report.therapyPercent().toPlainString()
                        ),
                        List.of(
                                "Всего",
                                String.valueOf(report.totalStudies()),
                                report.totalStudies() == 0 ? "0.00" : "100.00"
                        )
                ),
                format
        );
    }

    private byte[] export(
            String title,
            List<String> headers,
            List<List<String>> rows,
            Format format
    ) {
        try {
            return switch (format) {
                case PDF -> pdf(title, headers, rows);
                case XLSX -> xlsx(title, headers, rows);
            };
        } catch (IOException | DocumentException ex) {
            throw new IllegalStateException(
                    "Не удалось сформировать отчет", ex
            );
        }
    }

    private byte[] pdf(
            String title,
            List<String> headers,
            List<List<String>> rows
    ) throws IOException, DocumentException {
        if (!new File(fontPath).isFile()) {
            throw new IllegalStateException(
                    "PDF font is missing: configure REPORT_FONT"
            );
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate());

        PdfWriter.getInstance(document, output);

        BaseFont baseFont = BaseFont.createFont(
                fontPath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED
        );
        com.lowagie.text.Font font =
                new com.lowagie.text.Font(baseFont, 10);

        document.open();
        try {
            document.add(new Paragraph(title, font));
            document.add(new Paragraph(" ", font));

            PdfPTable table = new PdfPTable(headers.size());
            table.setWidthPercentage(100);

            for (String header : headers) {
                table.addCell(new Phrase(header, font));
            }

            table.setHeaderRows(1);

            for (List<String> row : rows) {
                for (String value : row) {
                    table.addCell(new Phrase(value, font));
                }
            }

            document.add(table);
        } finally {
            document.close();
        }

        return output.toByteArray();
    }

    private byte[] xlsx(
            String title,
            List<String> headers,
            List<List<String>> rows
    ) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Report");
            sheet.createRow(0).createCell(0).setCellValue(title);

            Row headerRow = sheet.createRow(2);
            for (int i = 0; i < headers.size(); i++) {
                headerRow.createCell(i).setCellValue(headers.get(i));
            }

            int rowIndex = 3;
            for (List<String> values : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int i = 0; i < values.size(); i++) {
                    // Строковая ячейка, не формула:
                    // введенные пользователем значения не исполняются Excel.
                    row.createCell(i).setCellValue(values.get(i));
                }
            }

            for (int i = 0; i < headers.size(); i++) {
                sheet.setColumnWidth(i, i == 1 ? 14000 : 6000);
            }

            workbook.write(output);
            return output.toByteArray();
        }
    }
}