from http.server import BaseHTTPRequestHandler, HTTPServer
import json

class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        body = {
            "patterns": [
                {
                    "signature": "abc123",
                    "language": "python",
                    "count": 3,
                    "commonRootCauses": ["missing newline"],
                    "fixExamples": ["add newline at EOF"],
                    "lastSeen": "2026-12-24T10:00:00Z"
                }
            ]
        }
        out = json.dumps(body).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(out)))
        self.end_headers()
        self.wfile.write(out)

HTTPServer(("0.0.0.0", 8090), Handler).serve_forever()
