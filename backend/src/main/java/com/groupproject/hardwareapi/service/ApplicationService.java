package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.dto.ApplicationSummary;

import java.util.List;

/** The apps the website can offer users. */
public interface ApplicationService {

    /** Active apps, sorted by category then name. {@code category} null = all categories. */
    List<ApplicationSummary> listApplications(String category);
}
