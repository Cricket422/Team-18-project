package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.AppCheck;
import com.groupproject.hardwareapi.dto.CompatibilityIssue;
import com.groupproject.hardwareapi.dto.CompatibilityResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Takes a user's own RAM and storage upgrades into account. The catalogue's verdicts are for each computer as
 * shipped; if a user has recorded, say, 16 GB of RAM in a computer that shipped with 8 GB, a "needs 16 GB" failure
 * no longer applies.
 *
 * <p>Deliberately cautious:
 * <ul>
 *   <li>Only failures with a size in GB ("16 GB", "150 GB free space") can be fixed. "SSD" can't, because the drive
 *       type isn't recorded.</li>
 *   <li>Storage compares the drive size with the space required, the same as the catalogue does.</li>
 *   <li>If every failure is fixed, the verdict becomes "Meets minimum", never "Meets recommended": the catalogue
 *       doesn't record the recommended amounts, so that can't be claimed.</li>
 *   <li>Any other verdict is left alone.</li>
 * </ul>
 */
final class UpgradeAdjustments {

    static final String FAILS_MINIMUM = "Fails minimum";
    static final String MEETS_MINIMUM = "Meets minimum";

    private static final Pattern GB = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*GB\\b");

    private UpgradeAdjustments() {
    }

    static AppCheck apply(CompatibilityResult stock, BigDecimal ramGb, BigDecimal storageGb) {
        if (!FAILS_MINIMUM.equals(stock.verdict()) || (ramGb == null && storageGb == null)) {
            return unchanged(stock);
        }
        List<CompatibilityIssue> remaining = new ArrayList<>();
        List<CompatibilityIssue> fixed = new ArrayList<>();
        for (CompatibilityIssue issue : stock.issues()) {
            (fixedBy(issue, ramGb, storageGb) ? fixed : remaining).add(issue);
        }
        if (fixed.isEmpty()) {
            return unchanged(stock);
        }
        if (remaining.isEmpty()) {
            return new AppCheck(stock.appName(), MEETS_MINIMUM, stock.verdict(),
                    "Meets the minimum specification with your upgrades", null, List.of(), fixed);
        }
        return new AppCheck(stock.appName(), stock.verdict(), stock.verdict(), stock.detail(), stock.upgradePath(),
                remaining, fixed);
    }

    /** True if this is a RAM or storage failure that the user's recorded amount covers. */
    static boolean fixedBy(CompatibilityIssue issue, BigDecimal ramGb, BigDecimal storageGb) {
        if (!"fail".equals(issue.issueType())) {
            return false;
        }
        BigDecimal have = switch (issue.component()) {
            case "ram" -> ramGb;
            case "storage" -> storageGb;
            default -> null;
        };
        BigDecimal needed = gigabytes(issue.required());
        return have != null && needed != null && have.compareTo(needed) >= 0;
    }

    /** "16 GB" -> 16, "150 GB free space" -> 150, anything else (e.g. "SSD") -> null. */
    static BigDecimal gigabytes(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = GB.matcher(text.trim());
        return m.find() ? new BigDecimal(m.group(1)) : null;
    }

    private static AppCheck unchanged(CompatibilityResult stock) {
        return new AppCheck(stock.appName(), stock.verdict(), stock.verdict(), stock.detail(), stock.upgradePath(),
                stock.issues(), List.of());
    }
}
