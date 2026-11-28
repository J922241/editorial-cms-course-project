"""Count source files, Unicode characters and physical lines for the coursework."""
from collections import defaultdict
from json import dumps
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "src" / "main"
SUFFIXES = {".java", ".sql", ".html", ".css", ".js"}
groups = defaultdict(lambda: {"files": 0, "chars": 0, "lines": 0, "bytes_utf8": 0})
for path in sorted(ROOT.rglob("*")):
    if path.suffix not in SUFFIXES or not path.is_file():
        continue
    content = path.read_text(encoding="utf-8")
    category = groups[path.suffix.lstrip(".")]
    category["files"] += 1
    category["chars"] += len(content)
    category["lines"] += len(content.splitlines())
    category["bytes_utf8"] += len(content.encode("utf-8"))

total = {key: sum(group[key] for group in groups.values()) for key in ("files","chars","lines","bytes_utf8")}
print(dumps({"scope":"src/main Java, SQL, HTML, CSS, JavaScript; newlines normalized to LF",
             **total,"by_extension":dict(groups)}, indent=2, ensure_ascii=False))

