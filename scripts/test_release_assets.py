import plistlib
import tempfile
import unittest
import zipfile
from pathlib import Path

from release_assets import check_ipa


class ReleaseAssetsTest(unittest.TestCase):
    def test_reject_mixed_or_invalid_ipa(self):
        with tempfile.TemporaryDirectory() as directory:
            file = Path(directory) / "GWeather.ipa"
            for lite in (True, False):
                with zipfile.ZipFile(file, "w") as ipa:
                    app = "Payload/WeatherLunar.app/"
                    for folder in ([app] if lite else [app, app + "PlugIns/WeatherLunarWidget.appex/"]):
                        ipa.writestr(folder + "Info.plist", plistlib.dumps({
                            "CFBundleShortVersionString": "1.6", "CFBundleVersion": "7",
                            "CFBundleIdentifier": "com.gggnet.gweather" + ("" if folder == app else ".Widget"),
                            "CFBundleDisplayName": "GWeather",
                            "CFBundleExecutable": "GWeather", "DTPlatformName": "iphoneos",
                            "NSWidgetWantsLocation": True,
                        }))
                        ipa.writestr(folder + "GWeather", bytes.fromhex("cffaedfe0c000001"))
                check_ipa(file, "1.6", "7", lite)
                for version, build, variant in [("1.5", "7", lite), ("1.6", "6", lite), ("1.6", "7", not lite)]:
                    with self.assertRaises(ValueError):
                        check_ipa(file, version, build, variant)


if __name__ == "__main__":
    unittest.main()
