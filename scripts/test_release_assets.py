import plistlib
import tempfile
import unittest
import zipfile
from pathlib import Path

from release_assets import check_ipa
from release_plan import requires_version, select


class PlanTest(unittest.TestCase):
    def test_ios_test_targets_do_not_ship(self):
        self.assertFalse(requires_version("iosApp/UITests/NavigationTests.swift"))
        self.assertFalse(requires_version("iosApp/Tests/DashboardTests.swift"))
        for path in ("iosApp/Shared/Dashboard.swift", "iosApp/iosApp/CommuteSection.swift",
                     "iosApp/WeatherLunarWidget/GGGWidget.swift", "iosApp/project.yml"):
            self.assertTrue(requires_version(path))

    old = {"android": ("1.1", 2), "ios": ("1.1", 2)}

    def test_select_by_bump_or_key(self):
        for platform in self.old:
            for name in ("1.1.1", "1.2.0", "2.0.0"):
                new = {**self.old, platform: (name, 3)}
                self.assertEqual(select(self.old, new, "auto", "fix"), {platform})
                self.assertEqual(select(self.old, new, "auto", f"fix [ci:{platform}]"), {platform})
                self.assertEqual(select(self.old, new, platform, ""), {platform})
        both = {key: ("1.2.0", 3) for key in self.old}
        self.assertEqual(select(self.old, both, "both", ""), set(both))
        self.assertEqual(select(self.old, self.old, "auto", ""), set())
        with self.assertRaises(ValueError):
            select(self.old, both, "auto", "[ci:ios]")

    def test_invalid_bumps(self):
        for value in (("1.1.0", 3), ("1.2", 3), ("2.1.0", 3), ("1.1.1", 2), ("1.2.1", 4)):
            with self.assertRaises(ValueError):
                select(self.old, {**self.old, "ios": value}, "auto", "")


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
