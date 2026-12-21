package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.schedule.domain.ShiftDefinition;
import com.service.teammanagementv2.schedule.dto.ScheduleResponse;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.repository.TeamRepository;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ScheduleExportService {
    private static final int MAX_ENTRIES = 10_000;
    private static final DateTimeFormatter REPORT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final ScheduleService scheduleService;
    private final TeamRepository teams;
    private final ShiftDefinitionRepository shifts;

    public ScheduleExportService(ScheduleService scheduleService, TeamRepository teams,
                                 ShiftDefinitionRepository shifts) {
        this.scheduleService = scheduleService;
        this.teams = teams;
        this.shifts = shifts;
    }

    public byte[] export(CurrentUser actor, LocalDate weekStart, Long teamId) {
        if (actor.getRole() == UserRole.USER) throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null) throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            if (teamId != null && !teamId.equals(actor.getTeamId())) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            teamId = actor.getTeamId();
        }
        if (teamId != null && !teams.existsById(teamId)) throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        List<ScheduleResponse> schedules = scheduleService.summary(actor, teamId, weekStart).getSchedules();
        if (schedules.stream().mapToInt(schedule -> schedule.getEntries().size()).sum() > MAX_ENTRIES) {
            throw new BusinessException(ErrorCode.SCHEDULE_EXPORT_LIMIT);
        }

        Map<Long, Team> teamDirectory = new HashMap<>();
        for (Team team : teams.findAll()) teamDirectory.put(team.getId(), team);
        Map<Long, ShiftDefinition> shiftDirectory = new HashMap<>();
        for (ShiftDefinition shift : shifts.findAll()) shiftDirectory.put(shift.getId(), shift);
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ExportStyles styles = createStyles(workbook);
            String scope = teamId == null ? "Tất cả team" : teamName(teamDirectory, teamId);
            writeDetails(workbook, styles, weekStart, scope, teamDirectory, shiftDirectory, schedules);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not create schedule export", exception);
        }
    }

    private void writeDetails(XSSFWorkbook workbook, ExportStyles styles, LocalDate weekStart, String scope,
                              Map<Long, Team> teams, Map<Long, ShiftDefinition> shifts,
                              List<ScheduleResponse> schedules) {
        Sheet sheet = workbook.createSheet("Chi tiết");
        String[] labels = {"Thành viên", "T2", "T3", "T4", "T5", "T6", "T7", "CN", "Ca đăng ký", "Ca OFF", "Ca dự kiến làm"};
        writeHeading(sheet, styles.title(), "CHI TIẾT LỊCH LÀM", weekStart, scope, labels.length);
        Row header = sheet.createRow(4);
        header.setHeightInPoints(28);
        for (int day = 0; day < 7; day++) labels[day + 1] = dayLabel(weekStart, day);
        for (int column = 0; column < labels.length; column++) cell(header, column, labels[column], styles.header());

        Map<Long, List<ScheduleResponse>> grouped = new HashMap<>();
        for (ScheduleResponse schedule : schedules) {
            if (!schedule.getEntries().isEmpty()) {
                grouped.computeIfAbsent(schedule.getTeamId(), ignored -> new ArrayList<>()).add(schedule);
            }
        }
        List<Long> teamIds = new ArrayList<>(grouped.keySet());
        teamIds.sort(Comparator.comparing((Long id) -> teamName(teams, id), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Comparator.nullsFirst(Comparator.naturalOrder())));
        Comparator<ScheduleResponse> memberOrder = Comparator
                .comparing((ScheduleResponse schedule) -> !isTeamLeader(schedule, teams))
                .thenComparing(ScheduleExportService::memberName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ScheduleResponse::getUserId);

        int rowIndex = 5;
        for (int groupIndex = 0; groupIndex < teamIds.size(); groupIndex++) {
            if (groupIndex > 0) sheet.createRow(rowIndex++).setHeightInPoints(12);
            Long teamId = teamIds.get(groupIndex);
            Row teamHeading = sheet.createRow(rowIndex++);
            teamHeading.setHeightInPoints(24);
            for (int column = 0; column < labels.length; column++) {
                cell(teamHeading, column, column == 0 ? teamName(teams, teamId) : "", styles.team());
            }
            sheet.addMergedRegion(new CellRangeAddress(teamHeading.getRowNum(), teamHeading.getRowNum(), 0, labels.length - 1));

            for (ScheduleResponse schedule : grouped.get(teamId).stream().sorted(memberOrder).toList()) {
                boolean leader = isTeamLeader(schedule, teams);
                CellStyle textStyle = leader ? styles.leader() : styles.body();
                CellStyle countStyle = leader ? styles.leaderNumber() : styles.number();
                Row row = sheet.createRow(rowIndex++);
                row.setHeightInPoints(32);
                cell(row, 0, memberName(schedule), textStyle);
                for (int day = 0; day < 7; day++) {
                    LocalDate date = weekStart.plusDays(day);
                    String value = schedule.getEntries().stream().filter(entry -> date.equals(entry.getWorkDate()))
                            .sorted(Comparator.comparing(entry -> {
                                ShiftDefinition shift = shifts.get(entry.getShiftDefinitionId());
                                return shift == null ? Integer.MAX_VALUE : shift.getDisplayOrder();
                            }))
                            .map(entry -> {
                                ShiftDefinition shift = shifts.get(entry.getShiftDefinitionId());
                                String name = shift == null ? "Ca " + entry.getShiftDefinitionId() : shift.getName();
                                return entry.isOff() ? name + " (OFF)" : name;
                            })
                            .reduce((left, right) -> left + ", " + right).orElse("OFF");
                    cell(row, day + 1, value, textStyle);
                }
                number(row, 8, schedule.getEntries().size(), countStyle);
                long offCount = schedule.getEntries().stream().filter(ScheduleResponse.EntryResponse::isOff).count();
                number(row, 9, offCount, countStyle);
                number(row, 10, schedule.getEntries().size() - offCount, countStyle);
            }
        }
        if (grouped.isEmpty()) writeEmptyNotice(sheet, rowIndex, labels.length);
        finishSheet(sheet, labels.length);
    }

    private static String memberName(ScheduleResponse schedule) {
        return schedule.getUserFullName() == null ? "" : schedule.getUserFullName();
    }

    private static boolean isTeamLeader(ScheduleResponse schedule, Map<Long, Team> teams) {
        Team team = teams.get(schedule.getTeamId());
        return team != null && team.getLeader() != null
                && Objects.equals(team.getLeader().getId(), schedule.getUserId());
    }

    private record ExportStyles(CellStyle title, CellStyle header, CellStyle body, CellStyle number,
                                CellStyle team, CellStyle leader, CellStyle leaderNumber) {}

    private static ExportStyles createStyles(XSSFWorkbook workbook) {
        CellStyle body = workbook.createCellStyle();
        body.setWrapText(true);
        body.setVerticalAlignment(VerticalAlignment.CENTER);
        CellStyle number = workbook.createCellStyle();
        number.cloneStyleFrom(body);
        number.setAlignment(HorizontalAlignment.CENTER);

        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        headerFont.setColor(IndexedColors.WHITE.getIndex());
        CellStyle header = workbook.createCellStyle();
        header.cloneStyleFrom(body);
        header.setFont(headerFont);
        header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        Font titleFont = workbook.createFont();
        titleFont.setBold(true);
        titleFont.setFontHeightInPoints((short) 16);
        CellStyle title = workbook.createCellStyle();
        title.setFont(titleFont);

        Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        boldFont.setColor(IndexedColors.DARK_BLUE.getIndex());
        CellStyle team = workbook.createCellStyle();
        team.cloneStyleFrom(body);
        team.setFont(boldFont);
        team.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        team.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        CellStyle leader = workbook.createCellStyle();
        leader.cloneStyleFrom(team);
        leader.setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
        CellStyle leaderNumber = workbook.createCellStyle();
        leaderNumber.cloneStyleFrom(leader);
        leaderNumber.setAlignment(HorizontalAlignment.CENTER);
        return new ExportStyles(title, header, body, number, team, leader, leaderNumber);
    }

    private static void writeHeading(Sheet sheet, CellStyle titleStyle, String title,
                                     LocalDate weekStart, String scope, int columns) {
        sheet.setDisplayGridlines(false);
        Row titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(28);
        cell(titleRow, 0, title, titleStyle);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, columns - 1));
        sheet.createRow(1).createCell(0).setCellValue("Tuần: " + REPORT_DATE.format(weekStart)
                + " đến " + REPORT_DATE.format(weekStart.plusDays(6)));
        sheet.createRow(2).createCell(0).setCellValue("Phạm vi: " + scope);
    }

    private static String dayLabel(LocalDate weekStart, int day) {
        String[] names = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
        LocalDate date = weekStart.plusDays(day);
        return names[day] + " " + String.format("%02d/%02d", date.getDayOfMonth(), date.getMonthValue());
    }

    private static void writeEmptyNotice(Sheet sheet, int rowIndex, int columns) {
        sheet.createRow(rowIndex).createCell(0).setCellValue("Chưa có lịch nào được đăng ký trong tuần này.");
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, columns - 1));
    }

    private static void number(Row row, int index, double value, CellStyle style) {
        var cell = row.createCell(index);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private static String teamName(Map<Long, Team> teams, Long teamId) {
        if (teamId == null) return "Ban quản lý";
        return teams.containsKey(teamId) ? teams.get(teamId).getName() : "Team " + teamId;
    }

    private static void cell(Row row, int index, String text, CellStyle style) {
        var cell = row.createCell(index);
        cell.setCellValue(text);
        cell.setCellStyle(style);
    }

    private static void finishSheet(Sheet sheet, int columns) {
        for (int column = 0; column < columns; column++) {
            sheet.setColumnWidth(column, (column == 0 ? 30 : column < 8 ? 22 : 16) * 256);
        }
    }
}
