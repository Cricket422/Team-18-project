package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dto.AppOnComputer;
import com.groupproject.hardwareapi.dto.CompatibilityResult;
import com.groupproject.hardwareapi.dto.ComputerSummary;
import com.groupproject.hardwareapi.exception.NotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ComputerServiceImpl implements ComputerService {

    private final CatalogueDao catalogueDao;

    public ComputerServiceImpl(CatalogueDao catalogueDao) {
        this.catalogueDao = catalogueDao;
    }

    @Override
    public ComputerSummary computer(String computerId) {
        return catalogueDao.findComputer(computerId)
                .orElseThrow(() -> new NotFoundException("No computer with id '" + computerId + "'"));
    }

    @Override
    public List<AppOnComputer> appsRunningOn(String computerId, boolean includeLinux, int limit) {
        // An empty list would be ambiguous (unknown computer, or it runs nothing), so check first.
        requireComputer(computerId);
        return catalogueDao.findAppsRunningOn(computerId, includeLinux, limit);
    }

    @Override
    public CompatibilityResult compatibility(String computerId, String appName) {
        requireComputer(computerId);
        return catalogueDao.findCompatibility(computerId, appName.trim())
                .orElseThrow(() -> new NotFoundException("No app called '" + appName.trim()
                        + "'. Use the exact names from GET /api/applications."));
    }

    private void requireComputer(String computerId) {
        if (!catalogueDao.computerExists(computerId)) {
            throw new NotFoundException("No computer with id '" + computerId + "'");
        }
    }
}
