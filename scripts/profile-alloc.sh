#!/bin/bash
# =============================================================================
# profile-alloc.sh - Profile memory allocations with async-profiler
# =============================================================================
# Usage: docker exec <container> profile-alloc.sh <duration_seconds>
# Output: /dumps/alloc-<epoch>.html
# 
# Requires container to run with: --cap-add=SYS_ADMIN --cap-add=SYS_PTRACE
# =============================================================================

set -e

if [ -z "$1" ]; then
    echo "Usage: $0 <duration_seconds>"
    echo "Example: $0 30"
    exit 1
fi

DURATION=$1
DUMP_DIR="/dumps"
EPOCH=$(date +%s)
OUTPUT_FILE="${DUMP_DIR}/alloc-${EPOCH}.html"

echo "Starting allocation profiling for ${DURATION} seconds..."
echo "Output will be: ${OUTPUT_FILE}"

/opt/async-profiler/bin/asprof -d "${DURATION}" -e alloc -f "${OUTPUT_FILE}" 1

echo "Allocation profiling completed: $(ls -lh "${OUTPUT_FILE}")"
