package com.abinfotech.onboarding.employee;

import com.abinfotech.onboarding.department.Department;
import com.abinfotech.onboarding.department.DepartmentRepository;
import com.abinfotech.onboarding.employee.EmployeeDtos.EmployeeFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Repository tests against the embedded H2 database (MySQL mode). */
@DataJpaTest
class EmployeeRepositoryTest {

    @Autowired
    EmployeeRepository employees;
    @Autowired
    DepartmentRepository departments;

    Department finance;

    @BeforeEach
    void setUp() {
        finance = departments.save(new Department("Finance", null));
        employees.save(emp("Pooja Nair", "pooja@example.com", finance, LocalDate.of(2026, 1, 10)));
        employees.save(emp("Rohan Patil", "rohan@example.com", null, LocalDate.of(2026, 6, 1)));
        employees.save(emp("Ananya 100%_Iyer", "ananya@example.com", finance, LocalDate.of(2026, 11, 1)));
    }

    private static Employee emp(String name, String email, Department d, LocalDate joined) {
        Employee e = new Employee(name, email);
        e.setContactNumber("9876543210");
        e.setDateOfBirth(LocalDate.of(1995, 1, 1));
        e.setGender(Gender.OTHER);
        e.setAddress("Pune");
        e.setEducationalQualification("BE");
        e.setDesignation("Analyst");
        e.setDateOfJoining(joined);
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setDepartment(d);
        return e;
    }

    @Test
    void uniqueEmailIsEnforcedByDatabase() {
        step("insert duplicate email directly");
        assertThatThrownBy(() -> employees.saveAndFlush(emp("Other", "pooja@example.com", null, LocalDate.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void searchByNameIsCaseInsensitive() {
        var page = employees.findAll(EmployeeSpecifications.matching(
                new EmployeeFilter("ROHAN", null, null, null, null, null)), PageRequest.of(0, 10));
        step("q=ROHAN -> %d result(s)", page.getTotalElements());
        assertThat(page.getContent()).extracting(Employee::getFullName).containsExactly("Rohan Patil");
    }

    @Test
    void wildcardCharactersAreTreatedLiterally() {
        var page = employees.findAll(EmployeeSpecifications.matching(
                new EmployeeFilter("%", null, null, null, null, null)), PageRequest.of(0, 10));
        step("q=%% -> %d result(s) (only the name that contains a literal %%)", page.getTotalElements());
        assertThat(page.getContent()).extracting(Employee::getFullName).containsExactly("Ananya 100%_Iyer");
    }

    @Test
    void filterByDepartmentAndJoiningDate() {
        var page = employees.findAll(EmployeeSpecifications.matching(new EmployeeFilter(null, finance.getId(), null, null,
                LocalDate.of(2026, 6, 1), null)), PageRequest.of(0, 10));
        step("finance joined after 2026-06-01 -> %d", page.getTotalElements());
        assertThat(page.getContent()).extracting(Employee::getEmail).containsExactly("ananya@example.com");
    }

    @Test
    void departmentCountsGroupActiveEmployees() {
        var rows = employees.countActiveByDepartment(EmployeeStatus.ACTIVE);
        step("grouped rows: %d", rows.size());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)[0]).isEqualTo("Finance");
        assertThat(rows.get(0)[1]).isEqualTo(2L);
        assertThat(employees.countByStatus(EmployeeStatus.ACTIVE)).isEqualTo(3);
    }
}
