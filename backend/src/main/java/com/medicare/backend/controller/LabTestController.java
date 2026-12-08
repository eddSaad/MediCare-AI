package com.medicare.backend.controller;

import com.medicare.backend.dto.labtest.LabTestRequest;
import com.medicare.backend.dto.labtest.LabTestResponse;
import com.medicare.backend.service.LabTestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/lab-tests")
@RequiredArgsConstructor
public class LabTestController {

    private final LabTestService labTestService;

    @GetMapping
    public List<LabTestResponse> getLabTests() {
        return labTestService.getMyLabTests();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LabTestResponse create(@Valid @RequestBody LabTestRequest request) {
        return labTestService.create(request);
    }

    @PutMapping("/{id}")
    public LabTestResponse update(@PathVariable Long id, @Valid @RequestBody LabTestRequest request) {
        return labTestService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        labTestService.delete(id);
    }
}
