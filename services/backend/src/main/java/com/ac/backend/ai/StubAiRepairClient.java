package com.ac.backend.ai;

import com.ac.backend.bda.ErrorPattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "ac.ai.stub", havingValue = "true", matchIfMissing = true)
public class StubAiRepairClient implements AiRepairClient {

    @Override
    public AiRepairResult analyze(AiDebugRequest request, List<ErrorPattern> bdaContext) {
        String diff = "--- a/main.py\n" +
                "+++ b/main.py\n" +
                "@@ -1,2 +1,3 @@\n" +
                " # Write Python here\n" +
                "-print('hello from owner@test.local')\n" +
                "+print('hello from owner@test.local')\n" +
                "+print('repaired by AC stub')\n";
        return new AiRepairResult(
                "Stub root cause: example repair from AC orchestrator",
                "This is a canned response from the AC stub AI client.",
                diff,
                1,
                true,
                true,
                0,
                "",
                ""
        );
    }
}
