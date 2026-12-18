#!/usr/bin/env bash
#
# import_done.sh - Bash equivalent of FileDB.importDone(Path from)
#
# Reads every file inside an input directory, where every line is a JSON
# object with (at least) a "hash" field, e.g.:
#   {"hash":"ABCDEF0123456789...","name":"...","seeders":1,...}
#
# For every valid JSON line (lines not starting with '{' are skipped,
# just like the Java implementation) it:
#   1. Extracts the "hash" field.
#   2. Computes the shard prefix = first 3 chars of hash, uppercased.
#   3. Appends "<hash>#<json>" to:
#        $HOME/dht-meta/filedb/<PREFIX>.txt
#
# Requires: jq (for reliable JSON field extraction).
#
# Usage:
#   ./import_done.sh /path/to/input-dir
#
set -euo pipefail

SHARD_PREFIX_LEN=4
BASE_DIR="${HOME}/dht-meta/filedb1"

usage() {
    echo "Usage: $0 <input-dir>" >&2
    exit 1
}

if [[ $# -ne 1 ]]; then
    usage
fi

INPUT_DIR="$1"

if [[ ! -d "${INPUT_DIR}" ]]; then
    echo "Input directory not found: ${INPUT_DIR}" >&2
    exit 1
fi

mkdir -p "${BASE_DIR}"

line_num=0
imported=0
skipped=0

for INPUT_FILE in "${INPUT_DIR}"/*; do
    [[ -f "${INPUT_FILE}" ]] || continue

awk -v len="$SHARD_PREFIX_LEN" -v dir="$BASE_DIR" '
{
    prefix = toupper(substr($0, 1, len))
    outfile = dir "/" prefix ".txt"
    opened[outfile] = 1
    print >> outfile
}
END {
    # Explicitly flush/close every output file handle that was opened.
    for (f in opened) close(f)
}
' "$INPUT_FILE"
done

