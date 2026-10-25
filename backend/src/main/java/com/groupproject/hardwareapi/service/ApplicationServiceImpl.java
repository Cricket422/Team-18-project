package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dao.CatalogueDao;
import com.groupproject.hardwareapi.dto.ApplicationSummary;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ApplicationServiceImpl implements ApplicationService {

    private final CatalogueDao catalogueDao;

    public ApplicationServiceImpl(CatalogueDao catalogueDao) {
        this.catalogueDao = catalogueDao;
    }

    @Override
    public List<ApplicationSummary> listApplications(String category) {
        String filter = (category == null || category.isBlank()) ? null : category.trim();
        return catalogueDao.findActiveApplications(filter);
    }
}
