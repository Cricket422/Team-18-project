package com.groupproject.hardwareapi.dto;

import java.util.List;

/**
 * How a wishlist part would fit one of the user's saved builds, checked as if it took its slot in that build (the
 * same rule as the PC parts search): a graphics card replaces the build's card, and a RAM kit or drive is checked as
 * the build's only one.
 *
 * @param action    "add" when the build has nothing in that slot, "in build" when the build already has this very
 *                  part, otherwise "replace"
 * @param replaces  names of the build's parts in that slot for "replace" (empty otherwise)
 * @param verdict   "works", "check the notes" or "won't work"; null when nothing in the build can be compared with it
 * @param checks    the checks this part takes part in
 */
public record WishlistFit(long buildId, String buildName, String action, List<String> replaces, String verdict,
                          List<BuildCheck> checks) {
}
