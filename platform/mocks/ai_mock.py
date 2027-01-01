from http.server import BaseHTTPRequestHandler, HTTPServer
import json

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        raw = self.rfile.read(length) if length else b"{}"
        body = json.loads(raw or b"{}")
        inputs = body.get("inputs", "")
        print("AI mock received inputs (first 200 chars):")
        print(inputs[:200])
        generated = json.dumps({
            "rootCause": "Mock: example missing newline",
            "unifiedDiff": "--- a/main.py\n+++ b/main.py\n@@ -1,2 +1,3 @@\n # Write Python here\n print('hello')\n+print('mock repair')\n",
            "explanation": "Mock AI response from local endpoint",
            "compileOk": True,
            "testOk": True,
            "exitCode": 0,
            "stderr": "",
            "stdout": "mock ok\n"
        })
        out = json.dumps([{"generated_text": generated}]).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(out)))
        self.end_headers()
        self.wfile.write(out)

HTTPServer(("0.0.0.0", 8000), Handler).serve_forever()
