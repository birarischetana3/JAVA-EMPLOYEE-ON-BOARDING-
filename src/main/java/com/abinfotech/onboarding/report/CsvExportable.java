package com.abinfotech.onboarding.report;

import java.util.List;

/** Anything that can be written as one CSV row. Each report row type implements this its own way. */
public interface CsvExportable {

    List<String> toCsvRow();
}
