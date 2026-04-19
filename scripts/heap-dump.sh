#!/bin/bash
# =============================================================================
# heap-dump.sh - Trigger a heap dump via jcmd
# =============================================================================
# Usage: docker exec <container> heap-dump.sh
# Output: /dumps/heap-YYYYMMDD-HHMMSS.hprof
# =============================================================================

set -e

DUMP_DIR="/dumps"
TIMESTAMP=$(date +%Y%m%d-%H%M%S)
DUMP_FILE="${DUMP_DIR}/heap-${TIMESTAMP}.hprof"

echo "Creating heap dump: ${DUMP_FILE}"
jcmd 1 GC.heap_dump "${DUMP_FILE}"

echo "Heap dump completed: $(ls -lh "${DUMP_FILE}")"
