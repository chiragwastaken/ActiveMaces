package dev.activemaces.update;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Small semantic-version helper used by the GitHub-release updater. Supports tags such as
 * {@code v1.1.0}, {@code 1.2.0}, {@code 26.4.1} and pre-releases such as {@code 1.2.0-beta.1}.
 */
public final class VersionUtil {
    private VersionUtil() {
    }

    public static String normalize(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        while (value.startsWith("v") || value.startsWith("V")) value = value.substring(1);
        int plus = value.indexOf('+');
        if (plus >= 0) value = value.substring(0, plus);
        return value.trim();
    }

    public static boolean isNewer(String candidate, String current) {
        return compare(candidate, current) > 0;
    }

    /** @return negative when a is older, zero when equivalent, positive when a is newer. */
    public static int compare(String aRaw, String bRaw) {
        String a = normalize(aRaw);
        String b = normalize(bRaw);
        if (a.equalsIgnoreCase(b)) return 0;

        String[] aParts = splitCoreAndPre(a);
        String[] bParts = splitCoreAndPre(b);
        int[] aCore = parseCore(aParts[0]);
        int[] bCore = parseCore(bParts[0]);
        int length = Math.max(aCore.length, bCore.length);
        for (int i = 0; i < length; i++) {
            int av = i < aCore.length ? aCore[i] : 0;
            int bv = i < bCore.length ? bCore[i] : 0;
            if (av != bv) return Integer.compare(av, bv);
        }
        String aPre = aParts[1];
        String bPre = bParts[1];
        boolean aHasPre = aPre != null && !aPre.isBlank();
        boolean bHasPre = bPre != null && !bPre.isBlank();
        if (!aHasPre && !bHasPre) return 0;
        if (!aHasPre) return 1;  // stable is newer than a pre-release of the same core version
        if (!bHasPre) return -1;
        return comparePreRelease(aPre, bPre);
    }

    private static String[] splitCoreAndPre(String value) {
        int dash = value.indexOf('-');
        if (dash < 0) return new String[]{value, ""};
        return new String[]{value.substring(0, dash), value.substring(dash + 1)};
    }

    private static int[] parseCore(String core) {
        String[] parts = core.split("[^0-9A-Za-z]+");
        List<Integer> numbers = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            int end = 0;
            while (end < part.length() && Character.isDigit(part.charAt(end))) end++;
            if (end == 0) continue;
            try {
                numbers.add(Integer.parseInt(part.substring(0, end)));
            } catch (NumberFormatException exception) {
                numbers.add(Integer.MAX_VALUE);
            }
        }
        if (numbers.isEmpty()) numbers.add(0);
        int[] result = new int[numbers.size()];
        for (int i = 0; i < result.length; i++) result[i] = numbers.get(i);
        return result;
    }

    private static int comparePreRelease(String a, String b) {
        String[] as = a.toLowerCase(Locale.ROOT).split("[.-]");
        String[] bs = b.toLowerCase(Locale.ROOT).split("[.-]");
        int length = Math.max(as.length, bs.length);
        for (int i = 0; i < length; i++) {
            if (i >= as.length) return -1;
            if (i >= bs.length) return 1;
            String x = as[i];
            String y = bs[i];
            if (x.equals(y)) continue;
            boolean xn = x.matches("\\d+");
            boolean yn = y.matches("\\d+");
            if (xn && yn) {
                int cmp = Integer.compare(Integer.parseInt(x), Integer.parseInt(y));
                if (cmp != 0) return cmp;
            } else if (xn) {
                return -1; // numeric identifiers have lower precedence than alphanumeric ones
            } else if (yn) {
                return 1;
            } else {
                int cmp = x.compareTo(y);
                if (cmp != 0) return cmp;
            }
        }
        return 0;
    }
}
