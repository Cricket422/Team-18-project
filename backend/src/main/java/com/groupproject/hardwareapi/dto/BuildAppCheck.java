package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * How a whole PC build does with one app.
 *
 * @param verdict     the worst of the four parts' verdicts (e.g. a fast CPU with too little RAM is "Below minimum")
 * @param cpu         the build's CPU against the app's CPU requirement
 * @param gpu         the graphics card, or the CPU's built-in graphics when there's no card
 * @param ram         all RAM kits together
 * @param storage     all drives together
 * @param reasons     why it's below minimum or can't be told, each starting with the part ("RAM: ...")
 * @param caveats     notes that don't change the verdict
 * @param notChecked  requirements the data can't check (e.g. DirectX level, clock speed)
 */
public record BuildAppCheck(String appName, String category, String verdict, AppPartCheck cpu, AppPartCheck gpu,
                            AmountCheck ram, AmountCheck storage, List<String> reasons, List<String> caveats,
                            List<String> notChecked) {
}
