package dev.activemaces.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.text.DecimalFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class Text {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DecimalFormat DECIMAL = new DecimalFormat("0.##");

    private Text() {
    }

    public static MiniMessage mini() {
        return MINI;
    }

    public static Component parse(String input) {
        return MINI.deserialize(input == null ? "" : input);
    }

    public static String legacy(String input) {
        return LEGACY.serialize(parse(input));
    }

    public static String legacy(Component component) {
        return LEGACY.serialize(component);
    }

    public static String plain(String input) {
        return PLAIN.serialize(parse(input));
    }

    public static String plain(Component component) {
        return PLAIN.serialize(component);
    }

    /** Escapes MiniMessage tags in untrusted placeholder values before they are substituted into a template. */
    public static String safe(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("<", "\\<");
    }

    public static String apply(String template, Map<String, String> placeholders) {
        if (template == null) return "";
        String result = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            String value = entry.getValue() == null ? "" : entry.getValue();
            result = result.replace("{" + entry.getKey() + "}", value);
        }
        return result;
    }

    public static String applySafe(String template, Map<String, String> placeholders) {
        if (template == null) return "";
        String result = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", safe(entry.getValue()));
        }
        return result;
    }

    public static String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.00001) {
            return Long.toString(Math.round(value));
        }
        return DECIMAL.format(value);
    }

    public static String duration(long millis) {
        if (millis <= 0) return "0s";
        long days = TimeUnit.MILLISECONDS.toDays(millis);
        long hours = TimeUnit.MILLISECONDS.toHours(millis) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60;
        StringBuilder builder = new StringBuilder();
        if (days > 0) builder.append(days).append("d ");
        if (hours > 0) builder.append(hours).append("h ");
        if (minutes > 0) builder.append(minutes).append("m ");
        if (seconds > 0 && days == 0) builder.append(seconds).append("s");
        String out = builder.toString().trim();
        return out.isEmpty() ? "0s" : out;
    }

    public static String dateTime(long epochMillis) {
        return DATE_TIME.format(Instant.ofEpochMilli(epochMillis));
    }

    public static String escape(String raw) {
        return raw == null ? "" : raw.replace("<", "\\<");
    }
}
