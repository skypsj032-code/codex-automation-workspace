"""Stage the Wear library resources and classes for the existing phone APK build."""

import argparse
import io
import re
import subprocess
from collections import defaultdict
from pathlib import Path
from xml.etree import ElementTree as ET
from zipfile import ZIP_DEFLATED, ZipFile


def resource_key(element):
    return element.get("type", element.tag), element.get("name")


def stage(libraries, decoded, jar):
    # ponytail: Keep incumbent classes/resources when the old APK already supplies them.
    classes = {
        file.relative_to(folder).with_suffix(".class").as_posix()
        for folder in decoded.glob("smali*")
        if folder.is_dir()
        for file in folder.rglob("*.smali")
    }
    res = decoded / "res"
    values = defaultdict(set)
    for xml_file in res.glob("values*/*.xml"):
        root = ET.parse(xml_file).getroot()
        values[xml_file.parent.name].update(map(resource_key, root))
        values[xml_file.parent.name].update(
            resource_key(attr) for attr in root.findall("declare-styleable/attr")
            if len(attr) or "format" in attr.attrib
        )

    def copy_classes(source, target):
        for name in source.namelist():
            if name.endswith(".class") and name not in classes:
                target.writestr(name, source.read(name))
                classes.add(name)

    with ZipFile(jar, "w", ZIP_DEFLATED) as target:
        for file in sorted(libraries.iterdir()):
            if file.suffix == ".jar":
                with ZipFile(file) as archive:
                    copy_classes(archive, target)
                continue
            if file.suffix != ".aar":
                continue
            with ZipFile(file) as archive:
                for name in archive.namelist():
                    if name == "classes.jar" or name.startswith("libs/") and name.endswith(".jar"):
                        with ZipFile(io.BytesIO(archive.read(name))) as source:
                            copy_classes(source, target)
                    elif name.startswith("res/") and not name.endswith("/"):
                        relative = Path(name)
                        destination = decoded / relative
                        folder = relative.parent.name
                        if folder.startswith("values"):
                            root = ET.Element("resources")
                            for entry in ET.fromstring(archive.read(name)):
                                key = resource_key(entry)
                                if key in values[folder]:
                                    continue
                                if entry.tag == "declare-styleable":
                                    for attr in entry.findall("attr"):
                                        if resource_key(attr) in values[folder]:
                                            attr_name = attr.get("name")
                                            attr.clear()
                                            attr.set("name", attr_name)
                                        elif len(attr) or "format" in attr.attrib:
                                            values[folder].add(resource_key(attr))
                                root.append(entry)
                                values[folder].add(key)
                            if len(root):
                                library = re.sub(r"[^a-z0-9_]", "_", file.stem)
                                destination = destination.with_name(f"wear_{library}_{relative.name}")
                                destination.parent.mkdir(parents=True, exist_ok=True)
                                ET.ElementTree(root).write(destination, encoding="utf-8", xml_declaration=True)
                        elif not destination.exists():
                            destination.parent.mkdir(parents=True, exist_ok=True)
                            destination.write_bytes(archive.read(name))


def resource_ids(aapt, apk):
    result = subprocess.run([aapt, "dump", "resources", apk], check=True, capture_output=True)
    return {
        (kind, name.replace(".", "_")): int(value, 16)
        for value, kind, name in re.findall(
            rb"resource (0x[\da-f]+) ([\w]+)/([\w.]+)", result.stdout
        )
        for kind, name in [(kind.decode(), name.decode())]
    }


def write_symbols(libraries, apk, platform, aapt, output, decoded):
    ids = resource_ids(aapt, apk)
    platform_ids = resource_ids(aapt, platform)
    for file in sorted(libraries.glob("*.aar")):
        with ZipFile(file) as archive:
            package = ET.fromstring(archive.read("AndroidManifest.xml")).get("package")
            if "R.txt" not in archive.namelist():
                continue
            symbols = [line.split(maxsplit=3) for line in archive.read("R.txt").decode().splitlines()]
        if not package or not symbols:
            continue
        folder = Path(*package.split("."))
        if any((smali / folder / "R.smali").exists() for smali in decoded.glob("smali*")):
            continue
        fields = defaultdict(list)
        arrays = [name for java, kind, name, _ in symbols if java == "int[]" and kind == "styleable"]
        for java, kind, name, _ in symbols:
            if java == "int" and kind != "styleable" and (kind, name) in ids:
                fields[kind].append(f"public static final int {name}=0x{ids[kind, name]:08x};")
        for array in arrays:
            prefix = array + "_"
            members = []
            for java, kind, name, _ in symbols:
                if java != "int" or kind != "styleable" or not name.startswith(prefix):
                    continue
                field = name[len(prefix):]
                value = (platform_ids.get(("attr", field[8:])) if field.startswith("android_")
                         else ids.get(("attr", field)))
                if value is not None:
                    members.append((value, name))
            members.sort()
            data = ",".join(f"0x{value:08x}" for value, _ in members)
            fields["styleable"].append(f"public static final int[] {array}={{{data}}};")
            for index, (_, member) in enumerate(members):
                fields["styleable"].append(f"public static final int {member}={index};")
        target = output / folder / "R.java"
        target.parent.mkdir(parents=True, exist_ok=True)
        types = "\n".join(
            f"public static final class {kind} {{\n" + "\n".join(lines) + "\n}"
            for kind, lines in fields.items()
        )
        target.write_text(f"package {package};\npublic final class R {{\n{types}\n}}\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    prepare = commands.add_parser("stage")
    for key in ("libraries", "decoded", "jar"):
        prepare.add_argument(key, type=Path)
    symbols = commands.add_parser("symbols")
    for key in ("libraries", "apk", "platform", "aapt", "output", "decoded"):
        symbols.add_argument(key, type=Path)
    args = vars(parser.parse_args())
    command = args.pop("command")
    (stage if command == "stage" else write_symbols)(**args)
