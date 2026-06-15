package com.merchant.ai.rag;

import com.merchant.ai.config.MerchantInternalProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

@RestController
@RequestMapping("/internal/rag")
@EnableConfigurationProperties(MerchantInternalProperties.class)
public class RagReloadController {

    private final RagReloadService ragReloadService;
    private final MerchantInternalProperties internalProperties;

    public RagReloadController(
            RagReloadService ragReloadService,
            MerchantInternalProperties internalProperties
    ) {
        this.ragReloadService = ragReloadService;
        this.internalProperties = internalProperties;
    }

    @PostMapping("/reload")
    public RagReloadResponse reload(
            @RequestHeader(value = "X-Internal-Token", required = false) String token
    ) {
        if (!internalProperties.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!internalProperties.isValid(token)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        try {
            return ragReloadService.reload();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "RAG reload failed", ex);
        }
    }
}
