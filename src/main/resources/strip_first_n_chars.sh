#!/usr/bin/env bash
#
# strip_first_n_chars.sh - Reads a text file line by line, strips the first
# N characters from every line (via awk) and writes the result to an
# output file.
#
# Example:
#   N=3, line "abcdef" -> "def"
#   If a line is shorter than N characters, it becomes an empty line.
#
# Usage:
#   ./strip_first_n_chars.sh <n> <input-file> <output-file>
#
set -euo pipefail

usage() {
    echo "Usage: $0 <n> <input-file> <output-file>" >&2
    exit 1
}

if [[ $# -ne 3 ]]; then
    usage
fi

N="$1"
INPUT_FILE="$2"
OUTPUT_FILE="$3"

if ! [[ "${N}" =~ ^[0-9]+$ ]]; then
    echo "<n> must be a non-negative integer: ${N}" >&2
    exit 1
fi

if [[ ! -f "${INPUT_FILE}" ]]; then
    echo "Input file not found: ${INPUT_FILE}" >&2
    exit 1
fi

awk -v n="$N" '
{
    print substr($0, n + 1)
}
' "$INPUT_FILE" > "$OUTPUT_FILE"
