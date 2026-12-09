"""Verify the Play bundle's merged manifest and the sideload debug manifest."""

from pathlib import Path
from xml.etree import ElementTree


ROOT = Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"


def manifest(variant: str) -> tuple[ElementTree.Element, ElementTree.Element]:
    path = (
        ROOT
        / "app"
        / "build"
        / "intermediates"
        / "merged_manifests"
        / variant
        / f"process{variant.capitalize()}Manifest"
        / "AndroidManifest.xml"
    )
    if not path.exists():
        raise SystemExit(f"Missing {variant} merged manifest: {path}")
    root = ElementTree.parse(path).getroot()
    app = root.find("application")
    if app is None:
        raise SystemExit(f"Missing application in {path}")
    return root, app


def service(app: ElementTree.Element, name: str) -> ElementTree.Element | None:
    return next(
        (item for item in app.findall("service") if item.get(ANDROID + "name", "").endswith(name)),
        None,
    )


def require(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(message)


for variant in ("debug", "release"):
    root, app = manifest(variant)
    overlay = service(app, "OverlayAssistantService")
    require(overlay is not None, f"{variant}: floating assistant service missing")
    require(
        overlay.get(ANDROID + "foregroundServiceType") == "specialUse",
        f"{variant}: floating assistant must declare specialUse",
    )
    accessibility = service(app, "ScreenAgentService")
    if variant == "debug":
        require(accessibility is not None, "debug: expected direct-install screen service")
        require(app.get(ANDROID + "usesCleartextTraffic") == "true", "debug: expected local HTTP support")
    else:
        require(accessibility is None, "release: AccessibilityService must not be packaged")
        require(app.get(ANDROID + "usesCleartextTraffic") == "false", "release: cleartext must be disabled")
        require(
            not any(
                item.get(ANDROID + "name") == "android.accessibilityservice.AccessibilityService"
                for item in root.iter("action")
            ),
            "release: AccessibilityService action must not be packaged",
        )

print("Play release manifest check passed: no AccessibilityService or cleartext; debug retains both.")
