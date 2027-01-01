package com.ac.backend.bda;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bda")
@ConditionalOnProperty(name = "ac.bda.stub-controller", havingValue = "true", matchIfMissing = true)
public class BdaStubController {

    @GetMapping("/error-patterns")
    public BdaErrorPatternsResponse errorPatterns(
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String signature) {
        return new BdaErrorPatternsResponse(List.of());
    }
}
