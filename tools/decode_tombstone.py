#!/usr/bin/env python3
"""Reads an Android tombstone in its protobuf form (what ApplicationExitInfo.getTraceInputStream returns for a native crash:
the exit_trace_CRASH_NATIVE_*.pb of the debug zip) and prints it as text: process, signal and fault address, the abort
message, the causes, each thread's registers and backtrace (module, offset, symbol, build id), and the mappings around the
fault. No dependencies: a small protobuf wire reader and the field numbers of AOSP's tombstone.proto.

usage: python3 -I tools/decode_tombstone.py exit_trace_CRASH_NATIVE_<time>.pb [--maps] [--logs] [--raw]
"""
import struct
import sys

# message -> {field number: (name, kind)}; kind: a scalar ('u','s','str','bytes','bool','dbl'), or ('msg', 'Name'), or ('map', 'Name')
SCHEMA = {
    "Tombstone": {1: ("arch", "u"), 2: ("build_fingerprint", "str"), 3: ("revision", "str"), 4: ("timestamp", "str"), 5: ("pid", "u"),
                  6: ("tid", "u"), 7: ("uid", "u"), 8: ("selinux_label", "str"), 9: ("command_line", "str"),
                  10: ("signal_info", ("msg", "Signal")), 14: ("abort_message", "str"), 15: ("causes", ("msg", "Cause")),
                  16: ("threads", ("map", "Thread")), 17: ("memory_mappings", ("msg", "Mapping")),
                  18: ("log_buffers", ("msg", "LogBuffer")), 19: ("open_fds", ("msg", "FD")), 20: ("process_uptime", "u"),
                  22: ("page_size", "u")},
    "Signal": {1: ("number", "s"), 2: ("name", "str"), 3: ("code", "s"), 4: ("code_name", "str"), 5: ("has_sender", "bool"),
               6: ("sender_uid", "s"), 7: ("sender_pid", "s"), 8: ("has_fault_address", "bool"), 9: ("fault_address", "u")},
    "Cause": {1: ("human_readable", "str")},
    "Thread": {1: ("id", "s"), 2: ("name", "str"), 3: ("registers", ("msg", "Register")), 4: ("current_backtrace", ("msg", "Frame")),
               7: ("backtrace_note", "str")},
    "Register": {1: ("name", "str"), 2: ("u64", "u")},
    "Frame": {1: ("rel_pc", "u"), 2: ("pc", "u"), 3: ("sp", "u"), 4: ("function_name", "str"), 5: ("function_offset", "u"),
              6: ("file_name", "str"), 7: ("file_map_offset", "u"), 8: ("build_id", "str")},
    "Mapping": {1: ("begin", "u"), 2: ("end", "u"), 3: ("offset", "u"), 4: ("read", "bool"), 5: ("write", "bool"), 6: ("execute", "bool"),
                7: ("name", "str"), 8: ("build_id", "str"), 9: ("load_bias", "u")},
    "LogBuffer": {1: ("name", "str"), 2: ("logs", ("msg", "LogMessage"))},
    "LogMessage": {1: ("timestamp", "str"), 2: ("pid", "u"), 3: ("tid", "u"), 4: ("priority", "u"), 5: ("tag", "str"), 6: ("message", "str")},
    "FD": {1: ("fd", "s"), 2: ("path", "str"), 3: ("owner", "str"), 4: ("tag", "u")},
}


def varint(buf, i):
    shift = value = 0
    while True:
        b = buf[i]
        i += 1
        value |= (b & 0x7F) << shift
        if not b & 0x80:
            return value, i
        shift += 7


def fields(buf):
    """(number, wire type, value) of each field in a message."""
    i = 0
    while i < len(buf):
        key, i = varint(buf, i)
        num, wire = key >> 3, key & 7
        if wire == 0:
            value, i = varint(buf, i)
        elif wire == 1:
            value, i = struct.unpack_from("<Q", buf, i)[0], i + 8
        elif wire == 2:
            n, i = varint(buf, i)
            value, i = bytes(buf[i:i + n]), i + n
        elif wire == 5:
            value, i = struct.unpack_from("<I", buf, i)[0], i + 4
        else:
            raise ValueError("unsupported wire type %d" % wire)
        yield num, wire, value


def signed(v):
    return v - (1 << 64) if v >= 1 << 63 else v


def parse(buf, name):
    """A message as {field name: value or list of values}; nested messages parsed, maps as {key: message}."""
    out = {}
    schema = SCHEMA.get(name, {})
    for num, wire, value in fields(buf):
        if num not in schema:
            out.setdefault("_%d" % num, []).append(value)
            continue
        field, kind = schema[num]
        if isinstance(kind, tuple):
            if kind[0] == "map":  # an entry: key = 1, value = 2
                entry = {n: v for n, _, v in fields(value)}
                parsed = parse(entry.get(2, b""), kind[1])
                out.setdefault(field, {})[entry.get(1, 0)] = parsed
                continue
            value = parse(value, kind[1])
        elif kind == "str":
            value = value.decode("utf-8", "replace")
        elif kind == "s":
            value = signed(value)
        elif kind == "bool":
            value = bool(value)
        out.setdefault(field, []).append(value) if field in ("command_line", "causes", "memory_mappings", "log_buffers", "open_fds",
                                                          "registers", "current_backtrace", "logs", "backtrace_note") else out.__setitem__(field, value)
    return out


def hex_or_none(v):
    return "0x%x" % v if v is not None else "?"


def show_thread(t, label):
    print("\n--- %s: tid %s \"%s\"" % (label, t.get("id"), t.get("name", "")))
    regs = t.get("registers", [])
    if regs:
        line = ""
        for k, r in enumerate(regs):
            line += "%-4s %016x  " % (r.get("name", "?"), r.get("u64", 0))
            if k % 4 == 3:
                print("  " + line)
                line = ""
        if line:
            print("  " + line)
    for k, f in enumerate(t.get("current_backtrace", [])):
        sym = f.get("function_name")
        where = "%s+0x%x" % (f.get("file_name", "?").rsplit("/", 1)[-1], f.get("rel_pc", 0))
        extra = " (%s+%d)" % (sym, f.get("function_offset", 0)) if sym else ""
        bid = f.get("build_id")
        print("  #%02d pc %016x  %s%s%s" % (k, f.get("pc", 0), where, extra, "  [BuildId: %s]" % bid if bid else ""))
    for n in t.get("backtrace_note", []):
        print("  note:", n)


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    flags = {a for a in sys.argv[1:] if a.startswith("--")}
    if not args:
        print(__doc__)
        return 2
    data = open(args[0], "rb").read()
    t = parse(data, "Tombstone")
    sig = t.get("signal_info", {})
    print("build:    %s" % t.get("build_fingerprint"))
    print("time:     %s   uptime %ss" % (t.get("timestamp"), t.get("process_uptime")))
    print("process:  pid %s tid %s uid %s   %s" % (t.get("pid"), t.get("tid"), t.get("uid"), " ".join(t.get("command_line", []))))
    print("selinux:  %s" % t.get("selinux_label"))
    if sig:
        fault = " fault addr %s" % hex_or_none(sig.get("fault_address")) if sig.get("has_fault_address") else ""
        print("signal:   %s (%s), code %s (%s)%s" % (sig.get("number"), sig.get("name"), sig.get("code"), sig.get("code_name"), fault))
    if t.get("abort_message"):
        print("abort:    %s" % t["abort_message"])
    for c in t.get("causes", []):
        print("cause:    %s" % c.get("human_readable"))
    threads = t.get("threads", {})
    crashed = threads.get(t.get("tid"))
    if crashed:
        show_thread(crashed, "CRASHED THREAD")
    others = [v for k, v in sorted(threads.items()) if k != t.get("tid")]
    print("\n%d other threads: %s" % (len(others), ", ".join('"%s"' % o.get("name", "") for o in others)))
    if "--threads" in flags:
        for o in others:
            show_thread(o, "thread")
    if "--maps" in flags:
        print("\n--- memory mappings")
        for m in t.get("memory_mappings", []):
            print("  %016x-%016x %s%s%s %s %s" % (m.get("begin", 0), m.get("end", 0), "r" if m.get("read") else "-",
                  "w" if m.get("write") else "-", "x" if m.get("execute") else "-", m.get("name", ""), m.get("build_id", "")))
    if "--logs" in flags:
        for b in t.get("log_buffers", []):
            print("\n--- log buffer %s" % b.get("name"))
            for m in b.get("logs", []):
                print("  %s %s/%s %s: %s" % (m.get("timestamp"), m.get("pid"), m.get("tid"), m.get("tag"), m.get("message")))
    if "--raw" in flags:
        print({k: v for k, v in t.items() if k.startswith("_")})
    return 0


if __name__ == "__main__":
    sys.exit(main())
