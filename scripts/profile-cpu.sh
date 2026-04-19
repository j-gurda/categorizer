#!/bin/bash
# =============================================================================
# profile-cpu.sh - Profile CPU usage with async-profiler
# =============================================================================
# Usage: docker exec <container> profile-cpu.sh <duration_seconds>
# Output: /dumps/cpu-<epoch>.html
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
OUTPUT_FILE="${DUMP_DIR}/cpu-${EPOCH}.html"

echo "Starting CPU profiling for ${DURATION} seconds..."
echo "Output will be: ${OUTPUT_FILE}"

/opt/async-profiler/bin/asprof -d "${DURATION}" -f "${OUTPUT_FILE}" 1

echo "CPU profiling completed: $(ls -lh "${OUTPUT_FILE}")"
