"""Verify that the challenge edition heading is outside the enrollment gate."""

from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parents[2]
NAME = "scripts/tests/challenge_heading_test.py::edition_heading_sits_above_wallet_states"

try:
    app = ROOT / "app/src/main/java/be/sigmadelta/solwallet"
    activity = (app / "MainActivity.kt").read_text()
    screen = (app / "ui/HomeScreen.kt").read_text()
    setup = (ROOT / "app/src/release/java/be/sigmadelta/solwallet/WalletSetup.kt").read_text()
    strings = ElementTree.parse(ROOT / "app/src/main/res/values/strings.xml")
    assert "ChallengeHeading()" in activity, "edition heading is missing from first launch"
    assert activity.index("ChallengeHeading()") < activity.index("WalletSetup {")
    assert "stringResource(R.string.app_name)" in screen
    assert strings.findtext("./string[@name='app_name']") == "HackMeMirage_2"
    assert ".verticalScroll(rememberScrollState())" in setup, "setup controls must fit a short viewport"
except AssertionError:
    print(f"test {NAME} ... FAILED")
    raise
print(f"test {NAME} ... ok")
