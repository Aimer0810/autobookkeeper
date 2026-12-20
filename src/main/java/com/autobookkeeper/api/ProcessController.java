package com.autobookkeeper.api;

import com.autobookkeeper.api.dto.ProcessImageRequest;
import com.autobookkeeper.api.dto.ProcessImageResponse;
import com.autobookkeeper.domain.ProcessingStatus;
import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.security.AuthenticatedUser;
import com.autobookkeeper.service.ProcessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Base64;

@RestController
@RequestMapping("/api")
public class ProcessController {

    private final ProcessService processService;

    public ProcessController(ProcessService processService) {
        this.processService = processService;
    }

    @PostMapping("/process")
    public ProcessImageResponse process(@Valid @RequestBody ProcessImageRequest request, HttpServletRequest httpRequest) {
        byte[] imageData;
        try {
            imageData = Base64.getDecoder().decode(normalizeBase64(request.imageBase64()));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "imageBase64 must be valid Base64");
        }
        String ownerKey = AuthenticatedUser.fromRequest(httpRequest).ownerKey();
        Transaction transaction = processService.process(imageData, ownerKey, request.source());
        boolean needsReview = transaction.getStatus() == ProcessingStatus.NEEDS_REVIEW;
        return new ProcessImageResponse(
                transaction.getId(),
                transaction.getTransactionDate(),
                transaction.getStatus(),
                transaction.getMerchant(),
                transaction.getAmount(),
                transaction.getCategory(),
                transaction.getConfidence(),
                needsReview,
                needsReview ? transaction.getRawText() : ""
        );
    }

    private String normalizeBase64(String imageBase64) {
        String value = imageBase64;
        int commaIndex = value.indexOf(',');
        if (value.startsWith("data:") && commaIndex >= 0) {
            value = value.substring(commaIndex + 1);
        }
        return value.replaceAll("\\s", "");
    }
}
