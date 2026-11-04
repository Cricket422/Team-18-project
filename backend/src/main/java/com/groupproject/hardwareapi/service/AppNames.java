package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.exception.UnknownApplicationsException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** App names sent by the website, checked the same way everywhere (recommendations, part and build checks). */
final class AppNames {

    private AppNames() {
    }

    /**
     * Trims and de-duplicates names, and throws UnknownApplicationsException (400, listing them) for any that aren't
     * active apps in the catalogue. Null or empty gives an empty list, meaning "every app".
     */
    static List<String> clean(CatalogueDao catalogueDao, List<String> appNames) {
        if (appNames == null || appNames.isEmpty()) {
            return List.of();
        }
        Set<String> distinct = new LinkedHashSet<>();
        for (String name : appNames) {
            if (name != null && !name.isBlank()) distinct.add(name.trim());
        }
        List<String> names = List.copyOf(distinct);
        Set<String> known = catalogueDao.findActiveAppNames(names);
        List<String> unknown = names.stream().filter(n -> !known.contains(n)).toList();
        if (!unknown.isEmpty()) {
            throw new UnknownApplicationsException(unknown);
        }
        return names;
    }
}
