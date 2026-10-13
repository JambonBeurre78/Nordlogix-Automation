# Minimal RCON client for the dev server (port 25575, password turbodiesel). ASCII only.
import socket, struct, sys


class Rcon:
    def __init__(self, host="127.0.0.1", port=25575, password="turbodiesel"):
        self.s = socket.create_connection((host, port))
        self._send(3, password)

    def _send(self, kind, body):
        data = struct.pack("<ii", 0, kind) + body.encode("utf-8") + b"\x00\x00"
        self.s.sendall(struct.pack("<i", len(data)) + data)
        n = struct.unpack("<i", self._recv(4))[0]
        pkt = self._recv(n)
        return pkt[8:-2].decode("utf-8", "replace")

    def _recv(self, n):
        b = b""
        while len(b) < n:
            c = self.s.recv(n - len(b))
            if not c:
                raise IOError("rcon closed")
            b += c
        return b

    def cmd(self, c):
        return self._send(2, c)


if __name__ == "__main__":
    r = Rcon()
    for c in sys.argv[1:]:
        print(r.cmd(c))
