#!/usr/bin/env python3
"""Sauvegarde Gradle propre à Matcho. Python 3.9+, sans module tiers."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
CACHE = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")).expanduser().resolve()
TASKS = [":app:assembleDebug", ":app:assembleDebugAndroidTest", ":app:testDebugUnitTest", ":app:assembleRelease"]
FLAGS = ["--offline", "--no-daemon", "--no-build-cache", "--no-configuration-cache",
         "--console=plain", "-Pandroid.builder.sdkDownload=false",
         "-Porg.gradle.java.installations.auto-download=false"]
METADATA = "verification-metadata.xml"


def sha256(file):
    digest = hashlib.sha256()
    with file.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def gradle_distribution():
    wrapper = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text()
    archive = next(line.rsplit("/", 1)[-1] for line in wrapper.splitlines()
                   if line.startswith("distributionUrl="))
    dist = CACHE / "wrapper/dists" / Path(archive).stem
    candidates = [p.parent.parent for p in dist.glob("*/gradle-*/bin/gradle")
                  if (p.parents[2] / (archive + ".ok")).is_file()]
    if len(candidates) != 1:
        raise SystemExit(f"Distribution Gradle installée introuvable ou ambiguë dans {dist}")
    return candidates[0]


def environment():
    env = os.environ.copy()
    jbr = Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home")
    if jbr.is_dir() and not env.get("JAVA_HOME"):
        env["JAVA_HOME"] = str(jbr)
    props = ROOT / "local.properties"
    if props.exists() and not env.get("ANDROID_HOME"):
        for line in props.read_text().splitlines():
            if line.startswith("sdk.dir="):
                env["ANDROID_HOME"] = line.partition("=")[2].replace("\\ ", " ")
    return env


def stage(project):
    project.mkdir()
    for name in ("build.gradle.kts", "settings.gradle.kts", "gradle.properties"):
        shutil.copyfile(ROOT / name, project / name)
    shutil.copytree(ROOT / "gradle", project / "gradle")
    (project / "app").mkdir()
    shutil.copyfile(ROOT / "app/build.gradle.kts", project / "app/build.gradle.kts")
    (project / "app/src").symlink_to(ROOT / "app/src", target_is_directory=True)


def collect(metadata, repo):
    """Sélectionner uniquement les fichiers résolus, en vérifiant aussi les POM et .module."""
    root = ET.parse(metadata)
    files = CACHE / "caches/modules-2/files-2.1"
    count = 0
    for component in root.iterfind(".//{*}component"):
        group, name, version = (component.attrib[key] for key in ("group", "name", "version"))
        for artifact in component.findall("{*}artifact"):
            filename = artifact.attrib["name"]
            parts = [*group.split("."), name, version, filename]
            if any(not p or p in (".", "..") or "/" in p or "\\" in p for p in parts):
                raise SystemExit(f"Coordonnées inattendues : {parts}")
            hashes = {e.attrib["value"] for e in artifact.findall("{*}sha256")}
            source = files / group / name / version
            matches = [p for p in source.glob("*/*") if p.name == filename and sha256(p) in hashes]
            if len(matches) != 1:
                raise SystemExit(f"Artefact absent ou ambigu : {group}:{name}:{version} / {filename}")
            dest = repo.joinpath(*parts)
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(matches[0], dest)
            count += 1
    restore_published_names(repo)
    if not count:
        raise SystemExit("Aucun artefact à sauvegarder")
    print(f"{count} fichiers de dépendances sauvegardés", flush=True)


def restore_published_names(repo):
    # Gradle conserve parfois « material-ripple.aar » sous un nom différent de son URL Maven.
    for module in repo.rglob("*.module"):
        for variant in json.loads(module.read_text()).get("variants", []):
            for entry in variant.get("files", []):
                name, url = entry["name"], entry["url"]
                if name == url or Path(name).name != name or Path(url).name != url:
                    continue
                source = module.with_name(name)
                dest = module.with_name(url)
                if not source.is_file():
                    continue
                if dest.exists() or (entry.get("sha256") and sha256(source) != entry["sha256"]):
                    raise SystemExit(f"URL Maven ambiguë ou empreinte incorrecte : {url}")
                source.rename(dest)


def inventory(folder):
    return {str(p.relative_to(folder)): sha256(p) for p in sorted(folder.rglob("*"))
            if p.is_file() and p != folder / "sha256.json"}


def save(folder):
    if folder.exists():
        raise SystemExit("Choisir un nouveau répertoire pour conserver la sauvegarde précédente.")
    gradle = gradle_distribution()
    with tempfile.TemporaryDirectory() as work:
        project = Path(work) / "source"
        stage(project)
        subprocess.run([gradle / "bin/gradle", *FLAGS, "--write-verification-metadata", "sha256",
                        *TASKS], cwd=project, env=environment(), check=True)
        snapshot(folder, project / "gradle" / METADATA, gradle)


def snapshot(folder, metadata, gradle):
    folder.mkdir(parents=True)
    shutil.copyfile(metadata, folder / METADATA)
    collect(folder / METADATA, folder / "maven")
    shutil.copytree(gradle, folder / "gradle")
    (folder / "sha256.json").write_text(json.dumps(inventory(folder), indent=2) + "\n")
    print(f"Sauvegarde créée dans {folder}. Exécuter verify avant de la conserver.", flush=True)


def check_apk(apk):
    main = ROOT / "app/src/main"
    required = ["assets/intel0095_float32.tflite", "assets/licenses/intel0095.txt", "assets/NOTICE.txt",
                "assets/safety.tflite", "assets/nsfw_model_LICENSE.txt",
                "assets/licenses/bricolage_grotesque_OFL.txt", "assets/licenses/plus_jakarta_sans_OFL.txt",
                "res/font/bricolage_grotesque.ttf", "res/font/plus_jakarta_sans.ttf",
                "assets/materials/companion.filamat", "assets/materials/companion_fade.filamat",
                "assets/materials/plush.filamat"]
    with zipfile.ZipFile(apk) as package:
        for path in required:
            if hashlib.sha256(package.read(path)).hexdigest() != sha256(main / path):
                raise SystemExit(f"Ressource différente : {path}")
        if any(package.getinfo("assets/" + name).compress_type != zipfile.ZIP_STORED
               for name in ("safety.tflite", "intel0095_float32.tflite")):
            raise SystemExit("Le modèle doit rester accessible par mappage mémoire.")
        for library in ("libface_detector_v2_jni.so", "libjingle_peerconnection_so.so", "libtensorflowlite_jni.so",
                        "libfilament-jni.so"):
            package.getinfo("lib/arm64-v8a/" + library)
    print("Ressources locales et bibliothèques ARM64 de l’APK debug vérifiées.")


def verify(folder):
    expected = json.loads((folder / "sha256.json").read_text())
    actual = inventory(folder)
    if actual != expected:
        diff = [p for p in set(expected) | set(actual) if expected.get(p) != actual.get(p)]
        raise SystemExit(f"Sauvegarde incomplète ou modifiée : {sorted(diff)[:5]}")
    with tempfile.TemporaryDirectory() as work:
        project = Path(work) / "source"
        stage(project)
        env = environment()
        env["GRADLE_USER_HOME"] = str(Path(work) / "gradle-home")
        env.pop("GRADLE_RO_DEP_CACHE", None)
        subprocess.run([folder / "gradle/bin/gradle", *FLAGS,
                        "-Pmatcho.offlineRepo=" + str(folder / "maven"), *TASKS],
                       cwd=project, env=env, check=True)
        check_apk(project / "app/build/outputs/apk/debug/app-debug.apk")
        print("Reconstruction hors ligne réussie avec un cache Gradle initialement vide.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["save", "verify"])
    parser.add_argument("folder", type=Path)
    args = parser.parse_args()
    action = save if args.action == "save" else verify
    action(args.folder.expanduser().resolve())
