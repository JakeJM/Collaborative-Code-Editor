# AC <-> AI and AC <-> BDA Boundary Contract

## Ownership

| Concern | Owner | Contract |
|---|---|---|
| `/api/ai/debug` (browser-facing) | AC | `contracts/schemas/ai-debug-request.schema.json` |
| `POST /v1/repair/analyze` (AC -> AI) | AI | `contracts/schemas/ai-repair-request.schema.json` |
| AI response `generated_text` | AI | `contracts/schemas/ai-repair-response.schema.json` |
| `GET /api/v1/bda/error-patterns` | BDA | `contracts/schemas/bda-error-patterns.schema.json` |
| Telemetry envelope and topics | AC event, BDA consumer | `contracts/schemas/telemetry-event.schema.json` |
| Kafka, Spark, HDFS, Hive, Superset | BDA | BDA-owned |
| Repair Orchestrator service | AC | AC-owned |
| Model weights, AWQ, vLLM, prompts | AI | AI-owned |

Hard rules:

1. The frontend never calls the AI endpoint directly. It calls `/api/ai/debug` through the gateway.
2. The frontend never knows whether AC uses HF-style or OpenAI-style AI wire format.
3. AC never imports Kafka client classes into controllers. It publishes through `TelemetryPublisher`.
4. AI never generates a patch and returns it directly to the frontend. AC orchestrator returns the final response.
5. BDA never calls AC write paths. BDA only exposes `GET /api/v1/bda/error-patterns` for AC.

## AC -> AI wire format

Endpoint: `POST {AC_AI_BASE_URL}/v1/repair/analyze`

Request:

```json
{
  "inputs": "Language: python\nMax iterations: 3\nStack trace: ...\nHistorical error patterns: ...\nFiles:\n--- main.py ---\nprint(1)\nReturn JSON with rootCause, unifiedDiff, explanation.",
  "parameters": {
    "max_new_tokens": 1024,
    "temperature": 0.2,
    "return_full_text": false
  }
}
