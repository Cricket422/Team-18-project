package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.PcPartDao;
import com.groupproject.hardwareapi.dao.SavedBuildDao;
import com.groupproject.hardwareapi.dao.WishlistDao;
import com.groupproject.hardwareapi.dto.AddWishlistItemRequest;
import com.groupproject.hardwareapi.dto.BuildRequest;
import com.groupproject.hardwareapi.dto.PcPart;
import com.groupproject.hardwareapi.dto.PcPartMatch;
import com.groupproject.hardwareapi.dto.WishlistFit;
import com.groupproject.hardwareapi.dto.WishlistItem;
import com.groupproject.hardwareapi.exception.InvalidFieldException;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.model.SavedBuildRow;
import com.groupproject.hardwareapi.model.WishlistRow;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class WishlistServiceImpl implements WishlistService {

    private final WishlistDao wishlist;
    private final PcPartDao pcParts;
    private final BuildService buildService;
    private final SavedBuildDao savedBuilds;

    public WishlistServiceImpl(WishlistDao wishlist, PcPartDao pcParts, BuildService buildService,
                               SavedBuildDao savedBuilds) {
        this.wishlist = wishlist;
        this.pcParts = pcParts;
        this.buildService = buildService;
        this.savedBuilds = savedBuilds;
    }

    @Override
    public List<WishlistItem> items(long userId, Long buildId) {
        SavedBuildRow build = buildId == null ? null : savedBuilds.findBuild(userId, buildId)
                .orElseThrow(() -> new NotFoundException("You haven't saved a build with id " + buildId));
        BuildRequest request = build == null ? null : SavedBuildServiceImpl.request(build);
        Map<String, List<PcPart>> inBuild = request == null ? Map.of() : buildService.check(request).parts();

        List<WishlistRow> rows = wishlist.findItems(userId);
        Map<String, PcPart> parts = pcParts.findParts(rows.stream().map(WishlistRow::partId).toList());
        List<WishlistItem> items = new ArrayList<>();
        for (WishlistRow row : rows) {
            PcPart part = parts.get(row.partId().toLowerCase(Locale.ROOT));
            if (part == null) {
                continue;   // can't happen with the database's foreign key; the in-memory data never drops parts
            }
            WishlistFit fit = build == null ? null : fit(build, request, inBuild, part);
            items.add(describe(row, part, fit));
        }
        return List.copyOf(items);
    }

    @Override
    public Added add(long userId, AddWishlistItemRequest request) {
        PcPart part;
        try {
            part = buildService.get(request.partId());
        } catch (NotFoundException e) {
            throw new InvalidFieldException("partId", "no PC part with ID " + request.partId());
        }
        var existing = wishlist.findItemForPart(userId, part.partId());
        if (existing.isPresent()) {
            return new Added(describe(existing.get(), part, null), false);
        }
        if (wishlist.findItems(userId).size() >= MAX_ITEMS) {
            throw new InvalidFieldException("partId", "your wishlist can hold at most " + MAX_ITEMS + " parts");
        }
        return new Added(describe(wishlist.addItem(userId, part.partId(), request.note()), part, null), true);
    }

    @Override
    public WishlistItem updateNote(long userId, long itemId, String note) {
        if (!wishlist.updateNote(userId, itemId, note)) {
            throw notFound(itemId);
        }
        WishlistRow row = wishlist.findItem(userId, itemId).orElseThrow(() -> notFound(itemId));
        return describe(row, buildService.get(row.partId()), null);
    }

    @Override
    public void remove(long userId, long itemId) {
        if (!wishlist.removeItem(userId, itemId)) {
            throw notFound(itemId);
        }
    }

    private static NotFoundException notFound(long itemId) {
        return new NotFoundException("You don't have a wishlist item with id " + itemId);
    }

    private static WishlistItem describe(WishlistRow row, PcPart part, WishlistFit fit) {
        return new WishlistItem(row.itemId(), part, row.note(), row.addedAt(), !part.active(), fit);
    }

    private WishlistFit fit(SavedBuildRow build, BuildRequest request, Map<String, List<PcPart>> inBuild, PcPart part) {
        PcPartMatch match = buildService.fit(part, request);
        List<PcPart> slot = inBuild.getOrDefault(part.partType(), List.of());
        if (slot.stream().anyMatch(p -> p.partId().equals(part.partId()))) {   // e.g. bought since, and added
            return new WishlistFit(build.buildId(), build.name(), "in build", List.of(), match.verdict(),
                    match.checks());
        }
        List<String> replaces = slot.stream().map(PcPart::name).toList();
        return new WishlistFit(build.buildId(), build.name(), replaces.isEmpty() ? "add" : "replace", replaces,
                match.verdict(), match.checks());
    }
}
