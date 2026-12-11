package com.abinfotech.onboarding;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static com.abinfotech.onboarding.TestLog.step;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests through the real security filter chain, controllers, services and H2 database:
 * authentication, role checks, validation, file upload, onboarding workflow, dashboard and reports.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    String hrToken;

    @BeforeEach
    void loginHr() throws Exception {
        hrToken = login("hr@test.local", "Admin@12345");
    }

    // ------------------------------------------------------------ helpers

    String login(String email, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        return JsonPath.read(r.getResponse().getContentAsString(), "$.token");
    }

    static String bearer(String token) {
        return "Bearer " + token;
    }

    /** Registers an employee; returns [id, email, tempPassword]. */
    String[] register(Integer departmentId) throws Exception {
        String email = "e" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String body = """
                {"fullName":"Test Person","email":"%s","contactNumber":"+919876543210","dateOfBirth":"1998-05-05",
                 "gender":"FEMALE","address":"Pune","educationalQualification":"BE","departmentId":%s,
                 "designation":"Engineer","dateOfJoining":"2026-12-01","employmentType":"FULL_TIME"}
                """.formatted(email, departmentId);
        MvcResult r = mvc.perform(post("/api/employees").header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        String json = r.getResponse().getContentAsString();
        Integer id = JsonPath.read(json, "$.employee.id");
        step("registered id=%s code=%s", id, JsonPath.read(json, "$.employee.employeeCode"));
        return new String[]{String.valueOf(id), email, JsonPath.read(json, "$.temporaryPassword")};
    }

    // ------------------------------------------------------------ authentication

    @Test
    void loginFailsWithWrongPasswordAndUnknownUser() throws Exception {
        step("wrong password -> 401");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"hr@test.local\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        step("unknown user -> same 401 message (no user enumeration)");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ghost@test.local\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void apiRequiresValidToken() throws Exception {
        step("no token -> 401");
        mvc.perform(get("/api/employees")).andExpect(status().isUnauthorized());
        step("tampered token -> 401");
        mvc.perform(get("/api/employees").header("Authorization", bearer(hrToken + "x"))).andExpect(status().isUnauthorized());
        step("valid token -> 200");
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("HR"));
    }

    // ------------------------------------------------------------ validation & errors

    @Test
    void registrationValidationReturnsFieldErrors() throws Exception {
        step("missing fields + bad email + bad phone");
        mvc.perform(post("/api/employees").header("Authorization", bearer(hrToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"A\",\"email\":\"not-an-email\",\"contactNumber\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.contactNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.dateOfBirth").exists());
        step("malformed JSON -> 400");
        mvc.perform(post("/api/employees").header("Authorization", bearer(hrToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{oops")).andExpect(status().isBadRequest());
        step("unknown employee -> 404");
        mvc.perform(get("/api/employees/999999").header("Authorization", bearer(hrToken)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message", containsString("999999")));
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        String[] e = register(null);
        String body = """
                {"fullName":"Dup","email":"%s","contactNumber":"+919876543210","dateOfBirth":"1998-05-05","gender":"MALE",
                 "address":"Pune","educationalQualification":"BE","designation":"X","dateOfJoining":"2026-12-01","employmentType":"INTERN"}
                """.formatted(e[1].toUpperCase());
        step("register same email in upper case -> 409");
        mvc.perform(post("/api/employees").header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    // ------------------------------------------------------------ roles

    @Test
    void employeeCanOnlySeeThemselves() throws Exception {
        String[] a = register(1);
        String[] b = register(1);
        String tokenA = login(a[1], a[2]);
        step("employee A reads own profile -> 200");
        mvc.perform(get("/api/employees/" + a[0]).header("Authorization", bearer(tokenA))).andExpect(status().isOk());
        step("employee A reads employee B -> 403");
        mvc.perform(get("/api/employees/" + b[0]).header("Authorization", bearer(tokenA))).andExpect(status().isForbidden());
        step("employee A lists employees -> 403");
        mvc.perform(get("/api/employees").header("Authorization", bearer(tokenA))).andExpect(status().isForbidden());
        step("employee A opens dashboard -> 403");
        mvc.perform(get("/api/dashboard/summary").header("Authorization", bearer(tokenA))).andExpect(status().isForbidden());
    }

    @Test
    void deactivatedUserTokenStopsWorking() throws Exception {
        String[] a = register(null);
        String token = login(a[1], a[2]);
        mvc.perform(get("/api/employees/me").header("Authorization", bearer(token))).andExpect(status().isOk());
        step("HR deactivates employee");
        mvc.perform(delete("/api/employees/" + a[0]).header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INACTIVE"));
        step("old token is rejected immediately");
        mvc.perform(get("/api/employees/me").header("Authorization", bearer(token))).andExpect(status().isUnauthorized());
    }

    @Test
    void passwordChangeFlow() throws Exception {
        String[] a = register(null);
        String token = login(a[1], a[2]);
        step("weak new password -> 400");
        mvc.perform(post("/api/auth/change-password").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + a[2] + "\",\"newPassword\":\"short\"}")).andExpect(status().isBadRequest());
        step("valid change -> 204, then login with new password");
        mvc.perform(post("/api/auth/change-password").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + a[2] + "\",\"newPassword\":\"NewPass123\"}")).andExpect(status().isNoContent());
        login(a[1], "NewPass123");
    }

    // ------------------------------------------------------------ documents + onboarding workflow

    @Test
    void fullOnboardingWorkflowWithUploads() throws Exception {
        String[] a = register(2);
        String token = login(a[1], a[2]);
        byte[] pdf = "%PDF-1.4\n%test".getBytes();
        byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1};

        step("fake PDF upload -> 400");
        mvc.perform(multipart("/api/employees/" + a[0] + "/documents").file(new MockMultipartFile("file", "x.pdf", "application/pdf", "<html>".getBytes()))
                .param("type", "RESUME").header("Authorization", bearer(token))).andExpect(status().isBadRequest());

        for (String type : new String[]{"RESUME", "EDUCATIONAL_CERTIFICATE", "IDENTITY_PROOF", "ADDRESS_PROOF"}) {
            mvc.perform(multipart("/api/employees/" + a[0] + "/documents").file(new MockMultipartFile("file", "d.pdf", "application/pdf", pdf))
                    .param("type", type).header("Authorization", bearer(token))).andExpect(status().isCreated());
        }
        mvc.perform(multipart("/api/employees/" + a[0] + "/documents").file(new MockMultipartFile("file", "p.png", "image/png", png))
                .param("type", "PHOTOGRAPH").header("Authorization", bearer(token))).andExpect(status().isCreated());
        step("5 required documents uploaded -> stage 2 done (3 of 6 stages = 50%%)");
        mvc.perform(get("/api/onboarding/" + a[0]).header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.percentComplete").value(50))
                .andExpect(jsonPath("$.tasks[1].completed").value(true));

        step("employee cannot verify their own documents");
        MvcResult docs = mvc.perform(get("/api/employees/" + a[0] + "/documents").header("Authorization", bearer(hrToken))).andReturn();
        java.util.List<Integer> ids = JsonPath.read(docs.getResponse().getContentAsString(), "$[*].id");
        mvc.perform(patch("/api/documents/" + ids.get(0) + "/verification").header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}")).andExpect(status().isForbidden());

        step("rejection without reason -> 422");
        mvc.perform(patch("/api/documents/" + ids.get(0) + "/verification").header("Authorization", bearer(hrToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\"}")).andExpect(status().isUnprocessableContent());

        for (Integer id : ids) {
            mvc.perform(patch("/api/documents/" + id + "/verification").header("Authorization", bearer(hrToken))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}")).andExpect(status().isOk());
        }
        step("all verified -> stage 3 done (67%%)");
        mvc.perform(get("/api/onboarding/" + a[0]).header("Authorization", bearer(hrToken)))
                .andExpect(jsonPath("$.percentComplete").value(67));

        step("download returns attachment with server-chosen content type");
        mvc.perform(get("/api/documents/" + ids.get(0) + "/download").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        step("finishing early is blocked (manager stage open)");
        mvc.perform(patch("/api/onboarding/" + a[0] + "/status").header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"ONBOARDING_COMPLETED\",\"completed\":true}"))
                .andExpect(status().isUnprocessableContent());

        step("HR completes manager stage then final stage -> 100%%");
        mvc.perform(patch("/api/onboarding/" + a[0] + "/status").header("Authorization", bearer(hrToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"MANAGER_ASSIGNMENT\",\"completed\":true}")).andExpect(status().isOk());
        mvc.perform(patch("/api/onboarding/" + a[0] + "/status").header("Authorization", bearer(hrToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"ONBOARDING_COMPLETED\",\"completed\":true,\"remarks\":\"Welcome\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.percentComplete").value(100))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    // ------------------------------------------------------------ dashboard, reports, departments

    @Test
    void dashboardReportsAndDepartments() throws Exception {
        register(3);
        step("dashboard summary from DB");
        mvc.perform(get("/api/dashboard/summary").header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEmployees", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.departmentCounts.length()", greaterThanOrEqualTo(7)));

        step("CSV export");
        mvc.perform(get("/api/reports/employees").param("format", "csv").header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("Employee ID,Full Name")));

        step("department report (parallel JDBC)");
        mvc.perform(get("/api/reports/departments").header("Authorization", bearer(hrToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()", greaterThanOrEqualTo(7)));

        step("create department, then duplicate name -> 409");
        String name = "QA " + UUID.randomUUID().toString().substring(0, 5);
        mvc.perform(post("/api/departments").header("Authorization", bearer(hrToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/departments").header("Authorization", bearer(hrToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name.toLowerCase() + "\"}")).andExpect(status().isConflict());

        step("pagination + sorting");
        MvcResult r = mvc.perform(get("/api/employees").param("size", "1").param("sort", "fullName").param("dir", "asc")
                .header("Authorization", bearer(hrToken))).andExpect(status().isOk()).andReturn();
        Integer size = JsonPath.read(r.getResponse().getContentAsString(), "$.size");
        assertThat(size).isEqualTo(1);
    }

    @Test
    void managerVerificationOfEmployeeInformation() throws Exception {
        String[] m = register(6);
        String[] report = register(6);
        String[] outsider = register(7);
        mvc.perform(post("/api/departments/6/manager").header("Authorization", bearer(hrToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"employeeId\":" + m[0] + "}")).andExpect(status().isOk());
        String mt = login(m[1], m[2]);
        String reportToken = login(report[1], report[2]);
        String body = "{\"verified\":true,\"note\":\"Checked with employee\"}";

        step("new employee starts unverified");
        mvc.perform(get("/api/employees/" + report[0]).header("Authorization", bearer(hrToken)))
                .andExpect(jsonPath("$.managerVerified").value(false));

        step("manager verifies own department employee -> 200");
        mvc.perform(patch("/api/employees/" + report[0] + "/manager-verification").header("Authorization", bearer(mt))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerVerified").value(true))
                .andExpect(jsonPath("$.managerVerifiedBy").value(m[1]))
                .andExpect(jsonPath("$.managerVerificationNote").value("Checked with employee"));

        step("manager on another department's employee -> 403");
        mvc.perform(patch("/api/employees/" + outsider[0] + "/manager-verification").header("Authorization", bearer(mt))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        step("manager on own record -> 403");
        mvc.perform(patch("/api/employees/" + m[0] + "/manager-verification").header("Authorization", bearer(mt))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        step("HR and employee cannot set it -> 403");
        mvc.perform(patch("/api/employees/" + report[0] + "/manager-verification").header("Authorization", bearer(hrToken))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/employees/" + report[0] + "/manager-verification").header("Authorization", bearer(reportToken))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        step("missing 'verified' field -> 400");
        mvc.perform(patch("/api/employees/" + report[0] + "/manager-verification").header("Authorization", bearer(mt))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());

        step("employee edits own details -> verification is withdrawn automatically");
        mvc.perform(patch("/api/employees/me").header("Authorization", bearer(reportToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contactNumber\":\"+919800000001\",\"address\":\"New address\",\"educationalQualification\":\"BE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerVerified").value(false));

        step("change is in the audit trail");
        mvc.perform(get("/api/employees/" + report[0] + "/history").header("Authorization", bearer(hrToken)))
                .andExpect(content().string(containsString("managerVerified")));

        step("manager re-verifies, then withdraws -> false");
        mvc.perform(patch("/api/employees/" + report[0] + "/manager-verification").header("Authorization", bearer(mt))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(jsonPath("$.managerVerified").value(true));
        mvc.perform(patch("/api/employees/" + report[0] + "/manager-verification").header("Authorization", bearer(mt))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"verified\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerVerified").value(false))
                .andExpect(jsonPath("$.managerVerifiedBy").doesNotExist());
    }

    @Test
    void managerSeesOnlyOwnDepartment() throws Exception {
        String[] m = register(4);
        String[] same = register(4);
        String[] other = register(5);
        step("make employee %s manager of department 4", m[0]);
        mvc.perform(post("/api/departments/4/manager").header("Authorization", bearer(hrToken)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"employeeId\":" + m[0] + "}")).andExpect(status().isOk());
        String mt = login(m[1], m[2]);
        mvc.perform(get("/api/employees/" + same[0]).header("Authorization", bearer(mt))).andExpect(status().isOk());
        mvc.perform(get("/api/employees/" + other[0]).header("Authorization", bearer(mt))).andExpect(status().isForbidden());
        step("manager may add remarks but not complete stages");
        mvc.perform(patch("/api/onboarding/" + same[0] + "/status").header("Authorization", bearer(mt)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"DOCUMENT_SUBMISSION\",\"remarks\":\"Please upload ID\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/onboarding/" + same[0] + "/status").header("Authorization", bearer(mt)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"DOCUMENT_SUBMISSION\",\"completed\":true}")).andExpect(status().isForbidden());
    }
}
