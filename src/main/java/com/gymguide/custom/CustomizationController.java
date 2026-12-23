package com.gymguide.custom;

import com.gymguide.common.ApiException;
import com.gymguide.custom.CustomDtos.CustomRequest;
import com.gymguide.custom.CustomDtos.CustomView;
import com.gymguide.security.AuthUser;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** The caller's own exercise edits and photos. User ids never come from the client. */
@RestController
@RequestMapping("/api/custom")
public class CustomizationController {

    private final CustomizationService service;

    public CustomizationController(CustomizationService service) {
        this.service = service;
    }

    @GetMapping
    public List<CustomView> list(@AuthenticationPrincipal AuthUser user) {
        return service.list(user.id());
    }

    @PutMapping("/{exerciseId}")
    public CustomView save(@AuthenticationPrincipal AuthUser user, @PathVariable String exerciseId,
                           @Valid @RequestBody CustomRequest req) {
        return service.save(user.id(), exerciseId, req);
    }

    @DeleteMapping("/{exerciseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@AuthenticationPrincipal AuthUser user, @PathVariable String exerciseId) {
        service.reset(user.id(), exerciseId);
    }

    @PostMapping(path = "/{exerciseId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CustomView addPhoto(@AuthenticationPrincipal AuthUser user, @PathVariable String exerciseId,
                               @RequestParam("file") MultipartFile file) {
        try {
            return service.addPhoto(user.id(), exerciseId, file.getBytes());
        } catch (IOException e) {
            throw ApiException.badRequest("upload_failed", "The upload didn't finish. Please try again.");
        }
    }

    @GetMapping("/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal AuthUser user, @PathVariable UUID photoId) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                .body(service.photo(user.id(), photoId));
    }

    @DeleteMapping("/photos/{photoId}")
    public CustomView deletePhoto(@AuthenticationPrincipal AuthUser user, @PathVariable UUID photoId) {
        return service.deletePhoto(user.id(), photoId);
    }
}
