package com.abinfotech.onboarding.onboarding;

/** The six onboarding stages from the assignment, in order. */
public enum OnboardingStage {
    REGISTRATION(1, "Employee Registration", "HR creates the employee record."),
    DOCUMENT_SUBMISSION(2, "Document Submission", "Employee submits required documents."),
    DOCUMENT_VERIFICATION(3, "Document Verification", "HR verifies submitted information."),
    DEPARTMENT_ALLOCATION(4, "Department Allocation", "Employee is assigned to a department."),
    MANAGER_ASSIGNMENT(5, "Manager Assignment", "Reporting manager is assigned."),
    ONBOARDING_COMPLETED(6, "Onboarding Completed", "Employee onboarding status is updated.");

    private final int order;
    private final String label;
    private final String description;

    OnboardingStage(int order, String label, String description) {
        this.order = order;
        this.label = label;
        this.description = description;
    }

    public int getOrder() { return order; }
    public String getLabel() { return label; }
    public String getDescription() { return description; }
}
