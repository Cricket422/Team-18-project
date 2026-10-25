package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dto.ComputerRecommendation;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.dto.HardwareSearchRequest;
import com.groupproject.hardwareapi.dto.SoftwareRecommendationRequest;
import com.groupproject.hardwareapi.exception.UnknownApplicationsException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class RecommendationServiceImpl implements RecommendationService {

    private final CatalogueDao catalogueDao;

    public RecommendationServiceImpl(CatalogueDao catalogueDao) {
        this.catalogueDao = catalogueDao;
    }

    @Override
    public List<ComputerRecommendation> recommendBySoftware(SoftwareRecommendationRequest request) {
        // Q1 compares "rows found" with "apps asked for", so a repeated name would make it return nothing.
        // Trim and de-duplicate first (keeping the user's order for the error message).
        Set<String> distinct = new LinkedHashSet<>();
        for (String name : request.apps()) {
            distinct.add(name.trim());
        }
        List<String> appNames = List.copyOf(distinct);

        // An unknown name would also silently give no results, so say which names were wrong instead.
        Set<String> known = catalogueDao.findActiveAppNames(appNames);
        List<String> unknown = appNames.stream().filter(name -> !known.contains(name)).toList();
        if (!unknown.isEmpty()) {
            throw new UnknownApplicationsException(unknown);
        }

        return catalogueDao.findComputersRunningAll(appNames, request.limitOrDefault());
    }

    @Override
    public List<ComputerSummary> recommendByHardware(HardwareSearchRequest request) {
        return catalogueDao.searchComputers(request, request.limitOrDefault());
    }
}
