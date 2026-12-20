package com.autobookkeeper.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the Vue single-page app entry point for client-side routes so that
 * reloading /login, /monthly, ... does not return 404, and exposes the PWA
 * manifest with its registered media type.
 */
@Controller
public class SpaController {

    private static final MediaType MANIFEST_MEDIA_TYPE = MediaType.parseMediaType("application/manifest+json");

    @GetMapping({"/login", "/monthly", "/report", "/account"})
    public String forward() {
        return "forward:/index.html";
    }

    @GetMapping("/manifest.webmanifest")
    public ResponseEntity<Resource> manifest() {
        ClassPathResource resource = new ClassPathResource("static/manifest.webmanifest");
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(MANIFEST_MEDIA_TYPE).body(resource);
    }
}
