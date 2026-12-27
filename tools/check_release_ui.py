from pathlib import Path
base = Path("app/src/main/java/com/interhost/sizefit")
home = (base/"ui/screens/HomeScreen.kt").read_text()
main = (base/"MainActivity.kt").read_text()
app = (base/"SizeFitApplication.kt").read_text()
sdk = Path("interhostAds/src/main/java/kz/interhost/ads/core/Interhost.kt").read_text()
failures=[]
for desc, ok in [
 ("no age or Yandex switches on Home", "adult_confirmation" not in home and "yandex_contextual" not in home),
 ("privacy link moved to settings", "privacy_policy" not in home and "SettingsScreen" in main),
 ("bottom navigation with home, history, settings", all(x in main for x in ["NavigationBarItem","Screen.HISTORY","Screen.SETTINGS"])),
 ("no stored 18+ opt-in needed for general audience", 'getBoolean("adult_confirmed", false)' not in app),
 ("Yandex requires UMP readiness", '"yandex"->yandex&&google' in sdk),
 ("late interstitial can be cancelled on touch", "cancelPendingInterstitial" in main and "cancelPendingInterstitial" in sdk),
 ("bounded late interstitial", 'format=="interstitial")1500L' in sdk),
 ("bottom banner preserved", "BannerAdBar(" in main),
]:
 if not ok: failures.append(desc)
print("\n".join("FAIL: "+x for x in failures) or "PASS: 8 UI/ad contract checks")
raise SystemExit(bool(failures))
