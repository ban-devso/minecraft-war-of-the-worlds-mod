"""Мини-клиент RCON для headless-проверок: python3 tools/server/rcon.py "<команда>" ...

Порт и пароль берутся из run-mc1.20.1/server.properties (enable-rcon=true, rcon.password=...).
"""
import pathlib
import socket
import struct
import sys

PROPS = pathlib.Path(__file__).resolve().parents[2] / "run-mc1.20.1" / "server.properties"
LOGIN, COMMAND = 3, 2


def properties():
    result = {}
    for line in PROPS.read_text().splitlines():
        if "=" in line and not line.startswith("#"):
            key, value = line.split("=", 1)
            result[key] = value
    return result


def packet(request_id, kind, body):
    data = struct.pack("<ii", request_id, kind) + body.encode() + b"\0\0"
    return struct.pack("<i", len(data)) + data


def receive(sock):
    size = struct.unpack("<i", sock.recv(4))[0]
    buf = b""
    while len(buf) < size:
        buf += sock.recv(size - len(buf))
    return buf[8:-2].decode(errors="replace")


def main(commands):
    props = properties()
    with socket.create_connection(("127.0.0.1", int(props["rcon.port"])), timeout=10) as sock:
        sock.sendall(packet(1, LOGIN, props["rcon.password"]))
        receive(sock)
        for command in commands:
            sock.sendall(packet(2, COMMAND, command))
            print(f"> {command}\n{receive(sock)}")


if __name__ == "__main__":
    try:
        main(sys.argv[1:])
    except OSError as error:
        print(f"rcon: сервер недоступен ({error})", file=sys.stderr)
        sys.exit(1)
