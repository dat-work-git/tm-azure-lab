package com.service.teammanagementv2.dailyreport.service;

import com.service.teammanagementv2.dailyreport.dto.DailyReportResponse;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class DailyReportExportService {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(VIETNAM);

    public byte[] export(List<DailyReportResponse> reports) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Báo cáo ngày");
            Row header = sheet.createRow(0);
            String[] labels = {"Ngày báo cáo", "Nhân viên", "Username", "Team", "Spam", "Spam comment",
                    "Bài đăng", "Tương tác", "Lịch hẹn", "Chốt", "Gửi lúc", "Cập nhật lúc"};
            for (int column = 0; column < labels.length; column++) header.createCell(column).setCellValue(labels[column]);
            int index = 1;
            for (DailyReportResponse report : reports) {
                Row row = sheet.createRow(index++);
                int column = 0;
                row.createCell(column++).setCellValue(report.getReportDate().toString());
                row.createCell(column++).setCellValue(report.getUserFullName());
                row.createCell(column++).setCellValue(report.getUsername());
                row.createCell(column++).setCellValue(report.getTeamName());
                row.createCell(column++).setCellValue(report.getSpamCount());
                row.createCell(column++).setCellValue(report.getSpamCommentCount());
                row.createCell(column++).setCellValue(report.getPostCount());
                row.createCell(column++).setCellValue(report.getInteractionCount());
                row.createCell(column++).setCellValue(report.getAppointmentCount());
                row.createCell(column++).setCellValue(report.getClosedCount());
                row.createCell(column++).setCellValue(DATE_TIME.format(report.getCreatedAt()));
                row.createCell(column).setCellValue(DATE_TIME.format(report.getUpdatedAt()));
            }
            for (int column = 0; column < labels.length; column++) sheet.setColumnWidth(column, Math.min(36 * 256, Math.max(14 * 256, labels[column].length() * 500)));
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create daily report export", exception);
        }
    }
}
