"""Answers in place of automatio.ai while GitHub Actions opens the real IDE."""

import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

RESULT = """# Three standing desks

| Desk | Height | Price |
| --- | --- | --- |
| Desk A | 62 to 127 cm | 399 |
| Desk B | 70 to 120 cm | 289 |
| Desk C | 60 to 125 cm | 549 |

**Desk B** costs least. **Desk C** goes lowest and suits a small person best.
"""

started = {}


class Handler(BaseHTTPRequestHandler):
    def answer(self, body):
        data = json.dumps(body).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == "/api/v1/me":
            return self.answer({"balance": 1000})
        job = self.path.rsplit("/", 1)[-1]
        is_done = time.time() - started.get(job, 0) > 12
        return self.answer({"jobId": job, "status": "completed" if is_done else "running", "result": RESULT if is_done else None})

    def do_POST(self):
        print(self.path, self.rfile.read(int(self.headers["Content-Length"])).decode(), flush=True)
        job = f"job-{len(started) + 1}"
        started[job] = time.time()
        self.answer({"jobId": job, "status": "running"})


ThreadingHTTPServer(("127.0.0.1", 8765), Handler).serve_forever()
