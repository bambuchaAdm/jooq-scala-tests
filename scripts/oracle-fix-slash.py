#!/usr/bin/env python3
"""Drop lone '/' lines that follow a plain ';' statement (sqlplus would re-run it).
Keep '/' after PL/SQL blocks (previous line is END;)."""
import sys
last = ""
for line in sys.stdin:
    if line.strip() == "/" and last.endswith(";") and last.upper() != "END;":
        continue
    if line.strip():
        last = line.strip()
    sys.stdout.write(line)
