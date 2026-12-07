package com.qidian.attendance.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DateTimeNormalizer {

    private static final Pattern DATE_YMD = Pattern.compile("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$");
    private static final Pattern DATE_COMPACT = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})$");
    private static final Pattern TIME_COLON = Pattern.compile("^(\\d{1,2}):(\\d{1,2})(?::\\d{1,2})?$");
    private static final Pattern TIME_COMPACT = Pattern.compile("^(\\d{2})(\\d{2})$");
    private static final Pattern HALF_DAY_SUFFIX = Pattern.compile("^(.*?)\\s*(上午|下午|AM|PM)$", Pattern.CASE_INSENSITIVE);

    private DateTimeNormalizer() {
    }

    public static String normalizeDate(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return "";
        }
        s = s.replace('\u00A0', ' ')
                .replace('/', '-')
                .replace('.', '-')
                .replace('年', '-')
                .replace('月', '-')
                .replace("日", "");
        s = s.split("[ T]")[0];

        Matcher m = DATE_YMD.matcher(s);
        if (m.matches()) {
            return String.format("%s-%02d-%02d", m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        }
        m = DATE_COMPACT.matcher(s.replace("-", ""));
        if (m.matches()) {
            return String.format("%s-%s-%s", m.group(1), m.group(2), m.group(3));
        }
        return raw.trim();
    }

    public static String normalizeDateTime(String raw) {
        if (raw == null) {
            return "";
        }
        String original = raw.trim().replace('\u00A0', ' ');
        if (original.isEmpty()) {
            return "";
        }
        String unified = original.replace('T', ' ')
                .replace('/', '-')
                .replace('.', '-')
                .replace('年', '-')
                .replace('月', '-')
                .replace("日", "")
                .replaceAll("\\s+", " ")
                .trim();
        String[] parts = unified.split(" ");
        String date = normalizeDate(parts[0]);
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return original;
        }
        if (parts.length == 1) {
            return date + " 00:00";
        }
        String time = normalizeSingleTime(parts[1]);
        if (!time.matches("\\d{2}:\\d{2}")) {
            return original;
        }
        return date + " " + time;
    }

    /**
     * 请假开始/结束时间统一归一化：完整日期时间保留到分钟；纯日期配合上午/下午（AM/PM）时
     * 输出“yyyy-MM-dd 上午/下午”，与导出的中文展示保持一致。
     */
    public static String normalizeLeaveTime(String time, String halfDay) {
        if (time == null) {
            return "";
        }
        String original = time.trim().replace('\u00A0', ' ');
        if (original.isEmpty()) {
            return "";
        }
        String marker = null;
        Matcher m = HALF_DAY_SUFFIX.matcher(original);
        if (m.matches() && !m.group(1).trim().isEmpty()) {
            marker = normalizeHalfDay(m.group(2));
            original = m.group(1).trim();
        }
        if (marker == null) {
            marker = normalizeHalfDay(halfDay);
        }
        String unified = original.replace('T', ' ')
                .replace('/', '-')
                .replace('.', '-')
                .replace('年', '-')
                .replace('月', '-')
                .replace("日", "")
                .replaceAll("\\s+", " ")
                .trim();
        int space = unified.indexOf(' ');
        String datePart = space < 0 ? unified : unified.substring(0, space);
        String timePart = space < 0 ? "" : unified.substring(space + 1).trim();
        String date = normalizeDate(datePart);
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return time.trim();
        }
        if (!timePart.isEmpty()) {
            String normalized = normalizeSingleTime(timePart);
            return normalized.matches("\\d{2}:\\d{2}") ? date + " " + normalized : time.trim();
        }
        return marker.isEmpty() ? date : date + " " + marker;
    }

    private static String normalizeHalfDay(String halfDay) {
        if (halfDay == null) {
            return "";
        }
        String h = halfDay.trim();
        if ("AM".equalsIgnoreCase(h) || "上午".equals(h)) {
            return "上午";
        }
        if ("PM".equalsIgnoreCase(h) || "下午".equals(h)) {
            return "下午";
        }
        return "";
    }

    public static String normalizeTime(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (String part : s.split("[,，、;；]+")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                parts.add(normalizeSingleTime(trimmed));
            }
        }
        return String.join(",", parts);
    }

    public static String normalizeTimeList(List<String> rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (String raw : rawList) {
            String normalized = normalizeTime(raw);
            if (!normalized.isEmpty()) {
                parts.add(normalized);
            }
        }
        return String.join(",", parts);
    }

    private static String normalizeSingleTime(String s) {
        Matcher m = TIME_COLON.matcher(s);
        if (m.matches()) {
            return String.format("%02d:%02d", Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        }
        m = TIME_COMPACT.matcher(s);
        if (m.matches()) {
            return m.group(1) + ":" + m.group(2);
        }
        return s;
    }
}
