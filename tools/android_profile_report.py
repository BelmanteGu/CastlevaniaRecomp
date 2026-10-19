#!/usr/bin/env python3
"""Report of a profile.txt sampled on Android (runtime/src/kernel_watch.cpp: touch <data root>/profile): samples per
thread, and for the busiest thread (or --tid) the libraries its samples are in and the hottest functions of our code
(first frame in libwonder.so of each sample), symbolized with the NDK's llvm-symbolizer against the unstripped
library (private/wonder/ba/libwonder.so).

usage: android_profile_report.py <profile.txt> [--tid N] [--top 40] [--lib libX.so] [--names names.tsv]

--names: mapa gerado por tools/il2cpp_names.py (main_<deslocamento> -> Classe.Metodo [assembly]); com ele cada funcao
quente ganha o nome do metodo C# e o relatorio agrega por assembly e por classe.
"""
import argparse
import bisect
import collections
import glob
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LIB = os.path.join(ROOT, 'private/wonder/ba/libwonder.so')


def symbolizer():
    found = glob.glob(os.path.expanduser('~/Library/Android/sdk/ndk/*/toolchains/llvm/prebuilt/*/bin/llvm-symbolizer'))
    return sorted(found)[-1] if found else 'llvm-symbolizer'


def symtab_names(pcs, lib):
    """Resolve pelo simbolo mais proximo antes do pc (nm -n -C): serve para executavel sem DWARF, onde o
    llvm-symbolizer (principalmente o do NDK r19) devolve so '??'."""
    out = subprocess.run(['nm', '-n', '-C', '--defined-only', lib], capture_output=True, text=True).stdout
    syms = []
    for line in out.splitlines():
        parts = line.split(None, 2)
        if len(parts) == 3 and parts[1] in 'tTwW':
            syms.append((int(parts[0], 16), parts[2]))
    addrs = [a for a, _ in syms]
    names = {}
    for pc in pcs:
        i = bisect.bisect_right(addrs, int(pc, 16)) - 1
        names[pc] = syms[i][1] + '  ' if i >= 0 else ''
    return names


def symbolize(pcs, lib=LIB):
    if not pcs:
        return {}
    stdin = '\n'.join('0x' + p for p in pcs)
    for inl in ('--no-inlines', '-inlining=false'):  # NDK novo / NDK antigo (r19 nao tem --no-inlines)
        r = subprocess.run([symbolizer(), '--obj=' + lib, '--functions=short', inl], input=stdin,
                           capture_output=True, text=True)
        if r.returncode == 0 and r.stdout.strip():
            break
    out = r.stdout
    blocks = [b.split('\n') for b in out.strip().split('\n\n')]
    names = {}
    for pc, b in zip(pcs, blocks):
        loc = b[1].replace(ROOT + '/', '') if len(b) > 1 else ''
        names[pc] = f'{b[0]}  {loc}'
    if all(n.startswith('??') for n in names.values()):
        return symtab_names(pcs, lib)  # sem DWARF
    return names


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('profile')
    ap.add_argument('--tid')
    ap.add_argument('--top', type=int, default=40)
    ap.add_argument('--lib')
    ap.add_argument('--names')
    a = ap.parse_args()
    rows = [l.split() for l in open(a.profile) if l[:1].isdigit()]
    per_tid = collections.Counter(r[0] for r in rows)
    print('samples per thread:', ', '.join(f'{t}={n}' for t, n in per_tid.most_common(8)))
    tid = a.tid or per_tid.most_common(1)[0][0]
    mine = [r for r in rows if r[0] == tid]
    print(f'\nthread {tid}: {len(mine)} samples')
    libs = collections.Counter(r[2].split(':')[0] for r in mine if len(r) > 2)
    print('top frame by library:', ', '.join(f'{l}={n} ({100 * n / len(mine):.0f}%)' for l, n in libs.most_common(8)))
    first_self = collections.Counter()
    for r in mine:
        for f in r[2:]:
            if f.startswith('self:'):
                first_self[f[5:]] += 1
                break
    lib = os.path.join(ROOT, a.lib) if a.lib else LIB
    managed = None
    if a.names:
        import il2cpp_names
        managed = il2cpp_names.read_names(a.names)
    # com --names simbolizamos todos os PCs distintos (para agregar por assembly/classe), senao so o topo
    pcs = [pc for pc, _ in first_self.most_common(None if managed else a.top)]
    names = symbolize(pcs, lib)
    print(f'\nhottest places in our code (first libwonder frame of each sample, {sum(first_self.values())} samples):')
    def fn_of(pc):
        parts = (names.get(pc) or '').split()
        return parts[0] if parts else ''

    def managed_label(pc):
        fn = fn_of(pc)
        m = re.match(r'main_([0-9a-fA-F]{8})', fn)
        return il2cpp_names.label(managed, int(m.group(1), 16)) if managed and m else None

    for pc, n in first_self.most_common(a.top):
        extra = managed_label(pc)
        print(f'{n:5d} {100 * n / len(mine):5.1f}%  {names.get(pc, pc)}' + (f'   => {extra}' if extra else ''))
    if managed:
        by_asm, by_cls, unnamed = collections.Counter(), collections.Counter(), 0
        for pc, n in first_self.items():
            fn = fn_of(pc)
            mm = re.match(r'main_([0-9a-fA-F]{8})', fn)
            m = managed.get(int(mm.group(1), 16)) if mm else None
            if m:
                by_asm[m[0]] += n
                by_cls[f'{m[1]} [{m[0].replace(".dll", "")}]'] += n
            else:
                unnamed += n
        tot = sum(first_self.values())
        print(f'\nsem nome gerenciado (motor/libil2cpp/nativo): {unnamed} ({100 * unnamed / tot:.0f}%)')
        print('por assembly:', ', '.join(f'{k}={v} ({100 * v / tot:.0f}%)' for k, v in by_asm.most_common(8)))
        print('\nclasses C# mais quentes:')
        for k, v in by_cls.most_common(a.top):
            print(f'{v:5d} {100 * v / tot:5.1f}%  {k}')


if __name__ == '__main__':
    main()
