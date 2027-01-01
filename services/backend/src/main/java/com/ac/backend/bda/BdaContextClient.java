package com.ac.backend.bda;

import java.util.List;

public interface BdaContextClient {
    List<ErrorPattern> fetchErrorPatterns(String language, String errorSignature);
}
