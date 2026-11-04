package com.groupproject.hardwareapi.dto;

import java.math.BigDecimal;

/**
 * A build's RAM or storage against one app's requirement.
 *
 * @param verdict  the same verdicts as {@link AppPartCheck}
 * @param haveGb   the build's total (all RAM kits, or all drives); null when the build has none
 * @param minGb    the app's minimum, if it states one
 * @param recGb    the app's recommended amount, if it states one
 */
public record AmountCheck(String verdict, BigDecimal haveGb, BigDecimal minGb, BigDecimal recGb) {
}
