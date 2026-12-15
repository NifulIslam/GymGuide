package com.gymguide.catalog;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    public record CatalogResponse(List<Catalog.EquipmentDef> equipment, List<ExerciseDef> exercises) {
    }

    private final Catalog catalog;

    public CatalogController(Catalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public ResponseEntity<CatalogResponse> all() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(new CatalogResponse(catalog.equipment(), catalog.exercises()));
    }
}
