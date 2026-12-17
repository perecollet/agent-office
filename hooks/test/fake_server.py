"""Fake ingest endpoint: stores each request as <dir>/<n>.json. Requests to /hang never get an answer."""
import http.server
import json
import pathlib
import sys
import time

out = pathlib.Path(sys.argv[1])


class Handler(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path == "/hang":
            time.sleep(60)
            return
        body = self.rfile.read(int(self.headers["Content-Length"])).decode()
        headers = {name.lower(): value for name, value in self.headers.items()}
        request = {"path": self.path, "headers": headers, "raw": body, "body": json.loads(body)}
        (out / f"{len(list(out.glob('*.json')))}.json").write_text(json.dumps(request))
        self.send_response(202)
        self.end_headers()

    def log_message(self, *args):
        pass


server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
server.daemon_threads = True
(out / "port").write_text(str(server.server_port))
server.serve_forever()
