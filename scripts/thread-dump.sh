#!/bin/bash
# =============================================================================
# thread-dump.sh - Capture thread dumps (text + VT-aware JSON format)
# =============================================================================
# Usage: docker exec <container> thread-dump.sh
# Output: 
#   - /dumps/threads-YYYYMMDD-HHMMSS.txt (standard format)
#   - /dumps/threads-vt-YYYYMMDD-HHMMSS.json (VT-aware JSON format)
# =============================================================================

set -e

DUMP_DIR="/dumps"
TIMESTAMP=$(date +%Y%m%d-%H%M%S)
TEXT_FILE="${DUMP_DIR}/threads-${TIMESTAMP}.txt"
JSON_FILE="${DUMP_DIR}/threads-vt-${TIMESTAMP}.json"

echo "Creating thread dump (text): ${TEXT_FILE}"
jcmd 1 Thread.print > "${TEXT_FILE}"

echo "Creating thread dump (VT-aware JSON): ${JSON_FILE}"
jcmd 1 Thread.dump_to_file -format=json "${JSON_FILE}"

echo "Thread dumps completed:"
ls -lh "${TEXT_FILE}" "${JSON_FILE}"
