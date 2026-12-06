package com.example.m1dwa.controller;

import com.example.m1dwa.dto.DeployStructureRequest;
import com.example.m1dwa.dto.StructureDTO;
import com.example.m1dwa.service.StructureService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rplace/structures")
@RequiredArgsConstructor
public class StructureController {

    private final StructureService structureService;

    @GetMapping
    public ResponseEntity<List<StructureDTO>> getAllStructures() {
        return ResponseEntity.ok(structureService.getAllStructures());
    }

    @PostMapping("/deploy")
    public ResponseEntity<StructureDTO> deployStructure(
            @RequestBody DeployStructureRequest request,
            Authentication authentication) {
        if (request == null || request.slotIndex() == null || request.x() == null || request.y() == null) {
            throw new IllegalArgumentException("slotIndex, x et y sont requis");
        }
        return ResponseEntity.ok(
                structureService.deployStructure(authentication.getName(), request.slotIndex(), request.x(), request.y())
        );
    }
}
