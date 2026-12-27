#!/usr/bin/env python3
"""Catalog converter. Specification: contracts/catalog/README.md, section 3."""

import argparse
import sys
from pathlib import Path

import documents
from common import Layout, UsageError

REPOSITORY = Path(__file__).resolve().parents[3]


def parser():
    result = argparse.ArgumentParser(prog="cli.py", description=__doc__)
    result.add_argument("--root", default=REPOSITORY,
                        help="repository root with infra/catalog and backend (default: this one)")
    commands = result.add_subparsers(dest="command", required=True)
    convert = commands.add_parser("convert", help="originals -> ready files and files.lock.json")
    convert.add_argument("--originals", required=True)
    convert.add_argument("--out", required=True)
    convert.add_argument("--only", metavar="KEY", help="one model key")
    convert.add_argument("--force", action="store_true")
    render = commands.add_parser("render", help="description and lock -> backend JSON")
    render.add_argument("--check", action="store_true")
    check = commands.add_parser("check", help="id and version rules against another git ref")
    check.add_argument("--base", required=True)
    verify = commands.add_parser("verify", help="ready files match assets.json")
    verify.add_argument("--files", required=True)
    return result


def main(argv=None):
    args = parser().parse_args(argv)
    layout = Layout(Path(args.root).resolve())
    try:
        if args.command == "convert":
            try:
                import convert  # needs requirements.txt; the other commands do not
            except ImportError as e:
                raise UsageError(f"{e}: встановіть requirements.txt (див. README.md)") from e
            errors, count = convert.run(layout, args.originals, args.out, args.only, args.force)
            summary = f"converted: {count}"
        elif args.command == "render":
            errors, summary = documents.render(layout, args.check), "render: ok"
        elif args.command == "check":
            errors, summary = documents.check_base(layout, args.base), "check: ok"
        else:
            errors, summary = documents.verify(layout, args.files), "verify: ok"
    except UsageError as e:
        print(f"error: {e}", file=sys.stderr)
        return 2
    for line in errors:
        print(line, file=sys.stderr)
    if not errors:
        print(summary)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
