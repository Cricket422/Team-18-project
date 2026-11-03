package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dao.ComponentDao;
import com.groupproject.hardwareapi.dto.AppPartCheck;
import com.groupproject.hardwareapi.dto.ComponentCheck;
import com.groupproject.hardwareapi.dto.ComponentSummary;
import com.groupproject.hardwareapi.exception.NotFoundException;
import com.groupproject.hardwareapi.exception.UnknownApplicationsException;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ComponentServiceImpl implements ComponentService {

    private final ComponentDao componentDao;
    private final CatalogueDao catalogueDao;

    public ComponentServiceImpl(ComponentDao componentDao, CatalogueDao catalogueDao) {
        this.componentDao = componentDao;
        this.catalogueDao = catalogueDao;
    }

    @Override
    public List<ComponentSummary> search(String query, String type, int limit) {
        // "RTX  3060" -> ["rtx", "3060"]: every word must appear somewhere in the part's name or aliases
        List<String> words = Arrays.stream(query.toLowerCase().trim().split("\\s+"))
                .filter(w -> !w.isEmpty()).distinct().toList();
        String partType = (type == null || type.isBlank()) ? null : type.toLowerCase();
        return componentDao.searchComponents(partType, words, limit);
    }

    @Override
    public List<ComponentSummary> listAll(String type) {
        return componentDao.listComponents((type == null || type.isBlank()) ? null : type.toLowerCase());
    }

    @Override
    public ComponentSummary get(String componentId) {
        return componentDao.findComponent(componentId)
                .orElseThrow(() -> new NotFoundException("No CPU or GPU with id '" + componentId + "'"));
    }

    @Override
    public ComponentCheck checkSoftware(String componentId, String os, List<String> appNames) {
        ComponentSummary part = get(componentId);
        List<String> apps = cleanAppNames(appNames);
        List<AppPartCheck> results = componentDao.findPartRequirements(os, apps).stream()
                .map(r -> PartChecks.check(part, r))
                .toList();
        return new ComponentCheck(part, os, summarise(results), results);
    }

    /** Trims and de-duplicates names, and rejects any that aren't in the catalogue (same rule as recommendations). */
    private List<String> cleanAppNames(List<String> appNames) {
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

    private static Map<String, Integer> summarise(List<AppPartCheck> results) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String verdict : PartChecks.VERDICT_ORDER) {
            int n = (int) results.stream().filter(r -> r.verdict().equals(verdict)).count();
            if (n > 0) counts.put(verdict, n);
        }
        return counts;
    }
}
