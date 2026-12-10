#!/usr/bin/env python3
"""Résume les erreurs d'un build en UNE annotation GitHub (lisible via l'API check-runs).

Usage :
  annotate.py gradle <fichier-log>        erreurs Kotlin/Gradle -> ::error
  annotate.py junit <dossier> [titre]     échecs de tests JUnit -> ::error
  annotate.py report <fichier> [titre]    lignes d'un rapport -> ::notice
GitHub limite le nombre d'annotations par étape : tout est regroupé en un seul message.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

WORKSPACE = os.environ.get("GITHUB_WORKSPACE", "")


def esc(s: str) -> str:
    return s.replace("%", "%25").replace("\r", "").replace("\n", "%0A")


def emit(kind: str, title: str, lines: list[str], limit: int = 80) -> None:
    if not lines:
        return
    if len(lines) > limit:
        lines = lines[:limit] + [f"… {len(lines) - limit} ligne(s) de plus"]
    print(f"::{kind} title={title}::" + esc("\n".join(lines)))


def gradle(path: str) -> None:
    out, seen = [], set()
    what_went_wrong, capture = [], 0
    with open(path, encoding="utf-8", errors="replace") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if re.match(r"^e: ", line):
                msg = line[3:].replace("file://", "").replace(WORKSPACE + "/", "")
                if msg not in seen:
                    seen.add(msg)
                    out.append(msg)
            elif line.startswith("* What went wrong:"):
                capture = 8
            elif capture:
                if line.startswith("* Try:"):
                    capture = 0
                elif line.strip():
                    what_went_wrong.append(line.strip())
                    capture -= 1
    emit("error", "Compilation", out)
    emit("error", "Gradle", what_went_wrong, 30)


def junit(folder: str, title: str) -> None:
    out = []
    for xml in sorted(glob.glob(os.path.join(folder, "**", "TEST-*.xml"), recursive=True)):
        try:
            root = ET.parse(xml).getroot()
        except ET.ParseError:
            continue
        for case in root.iter("testcase"):
            for tag in ("failure", "error"):
                node = case.find(tag)
                if node is not None:
                    msg = (node.get("message") or node.text or "").strip().splitlines()
                    out.append(f"{case.get('classname')}.{case.get('name')} : {msg[0] if msg else tag}"[:400])
    emit("error", title, out)


def report(path: str, title: str) -> None:
    if not os.path.exists(path):
        return
    with open(path, encoding="utf-8", errors="replace") as f:
        lines = [l.rstrip("\n")[:600] for l in f if l.strip()]
    emit("notice", title, lines)


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "gradle":
        gradle(sys.argv[2])
    elif cmd == "junit":
        junit(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else "Tests")
    elif cmd == "report":
        report(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else "Rapport")
