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
