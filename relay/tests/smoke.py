"""The relay as the README starts it: through Caddy, on https://localhost. Standard library only."""

import socket
import ssl
import time

REQUEST = (
    "GET /v1/{} HTTP/1.1\r\nHost: localhost\r\nConnection: Upgrade\r\nUpgrade: edgepad-relay\r\n"
    "Edgepad-Id: a" + "1" * 31 + "\r\nEdgepad-Token: b" + "2" * 63 + "\r\nEdgepad-Kind: main\r\n\r\n"
)

# localhost gets a certificate from Caddy's own authority, which nothing here has been told to trust.
context = ssl.create_default_context()
context.check_hostname = False
context.verify_mode = ssl.CERT_NONE


def connect(request):
    tls = context.wrap_socket(socket.create_connection(("127.0.0.1", 443), timeout=20), server_hostname="localhost")
    tls.sendall(request.encode())
    return tls


def exactly(tls, count):
    data = b""
    while len(data) < count:
        chunk = tls.recv(count - len(data))
        assert chunk, f"closed after {data!r}"
        data += chunk
    return data


def head(tls):
    data = b""
    while not data.endswith(b"\r\n\r\n"):
        data += exactly(tls, 1)
    return data.decode()


def ready():
    for _ in range(60):
        try:
            if head(connect("GET /healthz HTTP/1.1\r\nHost: localhost\r\n\r\n")).startswith("HTTP/1.1 200"):
                return
        except (OSError, AssertionError):
            pass
        time.sleep(1)
    raise SystemExit("healthz never answered 200")


ready()
waiting = connect(REQUEST.format("wait"))
# Longer than Caddy's own timeouts, which must not cut a waiting connection.
time.sleep(35)
joining = connect(REQUEST.format("join"))
for side in (waiting, joining):
    answer = head(side)
    assert answer.startswith("HTTP/1.1 101"), answer
    assert exactly(side, 1) == b"\x01"
waiting.sendall(b"there")
assert exactly(joining, 5) == b"there"
joining.sendall(b"back")
assert exactly(waiting, 4) == b"back"
waiting.close()
assert joining.recv(1) == b"", "one side leaving did not end the other"
print("relay: joined through Caddy")
