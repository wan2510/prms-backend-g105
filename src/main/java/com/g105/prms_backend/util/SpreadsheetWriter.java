package com.g105.prms_backend.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;

import com.g105.prms_backend.exception.AppException;

public final class SpreadsheetWriter {

    private SpreadsheetWriter() {
    }

    /** One sheet of tabular data: header row + string cells. */
    public record SheetData(String name, String[] header, List<String[]> rows) {
    }

    public static byte[] toCsv(String[] header, List<String[]> rows) {
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb, header);
        for (String[] row : rows) {
            appendCsvRow(sb, row);
        }
        // BOM so Excel opens UTF-8 (Vietnamese names) correctly
        byte[] body = sb.toString().getBytes(StandardCharsets.UTF_8);
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    private static void appendCsvRow(StringBuilder sb, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            String cell = cells[i] != null ? cells[i] : "";
            if (cell.contains(",") || cell.contains("\"") || cell.contains("\n")) {
                sb.append('"').append(cell.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(cell);
            }
        }
        sb.append('\n');
    }

    public static byte[] toXlsx(String[] header, List<String[]> rows) {
        return toXlsx(List.of(new SheetData("Sheet1", header, rows)));
    }

    public static byte[] toXlsx(List<SheetData> sheets) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (SheetData s : sheets) {
                Sheet sheet = wb.createSheet(s.name());
                Row h = sheet.createRow(0);
                for (int i = 0; i < s.header().length; i++) {
                    h.createCell(i).setCellValue(s.header()[i]);
                }
                for (int r = 0; r < s.rows().size(); r++) {
                    Row row = sheet.createRow(r + 1);
                    String[] cells = s.rows().get(r);
                    for (int i = 0; i < cells.length; i++) {
                        row.createCell(i).setCellValue(cells[i] != null ? cells[i] : "");
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            // export generation fails — no partial file
            throw new AppException("Export failed, please try again.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
