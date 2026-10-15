#!/bin/bash
# Compares an on-device-importer output folder with the reference extraction (hactool + sparse_section.py):
# module images, npdm, the RomFS file list with sizes, and every RomFS file byte for byte (cmp).
# usage: tools/compare_import.sh <import out> [reference root, default private/castlevania-full]
set -u
out=${1:?usage: compare_import.sh <out> [ref]}
ref=${2:-$(dirname "$0")/../private/castlevania-full}
fail=0
for m in main sdk subsdk0; do
    if cmp -s "$out/analysis/$m.bin" "$ref/analysis/$m.bin"; then
        echo "same  analysis/$m.bin $(md5sum < "$out/analysis/$m.bin" | cut -c1-32)"
    else
        echo "DIFF  analysis/$m.bin"; fail=1
    fi
done
if cmp -s "$out/analysis/main.npdm" "$ref/exefs/main.npdm"; then echo "same  main.npdm"; else echo "DIFF  main.npdm"; fail=1; fi
list() { (cd "$1" && find . -type f -printf '%s %p\n' | LC_ALL=C sort -k2); }
list "$out/extract/romfs" > /tmp/cmp_import_out.$$
list "$ref/extract/romfs" > /tmp/cmp_import_ref.$$
if cmp -s /tmp/cmp_import_out.$$ /tmp/cmp_import_ref.$$; then
    echo "same  RomFS file list and sizes: $(wc -l < /tmp/cmp_import_ref.$$) files, $(awk '{s+=$1} END {print s}' /tmp/cmp_import_ref.$$) bytes"
else
    echo "DIFF  RomFS file list/sizes:"; diff /tmp/cmp_import_out.$$ /tmp/cmp_import_ref.$$ | head -20; fail=1
fi
n=0; bad=0
while read -r size path; do
    n=$((n + 1))
    if ! cmp -s "$out/extract/romfs/$path" "$ref/extract/romfs/$path"; then
        bad=$((bad + 1)); echo "DIFF  romfs/$path"
    fi
done < /tmp/cmp_import_ref.$$
echo "RomFS byte compare: $n files, $bad differ"
[ $bad -eq 0 ] || fail=1
rm -f /tmp/cmp_import_out.$$ /tmp/cmp_import_ref.$$
[ $fail -eq 0 ] && echo "RESULT: identical to the reference" || echo "RESULT: differences found"
exit $fail
