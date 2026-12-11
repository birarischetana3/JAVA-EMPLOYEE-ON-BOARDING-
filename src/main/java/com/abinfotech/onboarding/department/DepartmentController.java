package com.abinfotech.onboarding.department;

import com.abinfotech.onboarding.department.DepartmentDtos.AssignManagerRequest;
import com.abinfotech.onboarding.department.DepartmentDtos.DepartmentRequest;
import com.abinfotech.onboarding.department.DepartmentDtos.DepartmentResponse;
import com.abinfotech.onboarding.department.DepartmentDtos.ManagerResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class DepartmentController {

    private final DepartmentService service;

    public DepartmentController(DepartmentService service) {
        this.service = service;
    }

    @PostMapping("/departments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('HR')")
    public DepartmentResponse create(@Valid @RequestBody DepartmentRequest req) {
        return service.create(req);
    }

    @GetMapping("/departments")
    public List<DepartmentResponse> list() {
        return service.list();
    }

    @GetMapping("/departments/{id}")
    public DepartmentResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasRole('HR')")
    public DepartmentResponse update(@PathVariable Long id, @Valid @RequestBody DepartmentRequest req) {
        return service.update(id, req);
    }

    @PostMapping("/departments/{id}/manager")
    @PreAuthorize("hasRole('HR')")
    public ManagerResponse assignManager(@PathVariable Long id, @Valid @RequestBody AssignManagerRequest req) {
        return service.assignManager(id, req);
    }

    @GetMapping("/managers")
    @PreAuthorize("hasRole('HR')")
    public List<ManagerResponse> managers() {
        return service.listManagers();
    }
}
