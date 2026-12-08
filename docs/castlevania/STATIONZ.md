# Station-Z: achievements, icons, the unlock notice and cloud saves

Full game (`games/castlevania-full`, update v131072), Android. Station-Z only reads: the port writes the
achievement list (`conquistas.json`) itself, and the `stationz-cloud` library (from `sdk/android` of the Station-Z
repository) hands that list, the icons and the save to the Station-Z app. Checked on the Galaxy A32 (2026-12-07).

## The pieces

| Piece | File | What it does |
|---|---|---|
| The list | `tools/castlevania_achievements.py` -> `private/castlevania-full/stationz/achievements.tsv` (+ `icons/`) | 30 rows x 2 languages: index, id, language, title, text, https image |
| Recording | `games/castlevania-full/achievements.cpp` | wraps the game's unlock/increment, records the date, writes `conquistas.json`, queues the notice |
| Icons on the phone | `AchievementIconFiles.java` (launcher) | `<data>/conquistas/icons/<id>.jpg`, downloaded once, else copied from the APK |
| Notice | `AchievementToast.java` + `GameActivity.pollAchievements` + `game_activity_jni.cpp` (`nativeAchievementPoll`) | the card of `sdk/GUIA-VISUAL-CONQUISTAS.md` over the game |
| Cloud | `java/br/com/stationz/cloud/*` (the library, unchanged), manifest entries, `LauncherActivity` | `StationCloudGate` before Play; achievements merged after a restore |
| APK | `tools/build_castlevania_apk.sh` | `assets/stationz/achievements.tsv` and `assets/stationz/icons/`; `APPLICATION_ID.` in the manifest -> the package |
| Runtime | `runtime/src/platform_android_assets.cpp` | `read_apk_asset(name, out)`: the table read straight from the APK (an update brings the new one) |

## 1. Finding the game's achievements

1. **Which service the Switch build uses.** `probe_achievements.cpp` (`NX_PROBE_ACH=1`) logs the
   `IAchievementService` methods. Castlevania uses `PlatformAchievementService`; `Init` showed 30 ids, `"0".."29"`,
   with goals in `AchievementsData.MaxValues` (25: 666 candles, 28: 19860 = 19.86 km).
2. **Names for the numbers.** The `Achievement` assets (ScriptableObject, `ID` at +0x18) are named `ID_xxx_<Name>`
   (bundle `aa/Switch/150f09ad...`): UnityPy, `MonoBehaviour.peek_name()` and the int after `m_Name` in the raw data.
3. **Titles, texts, icons.** Steam's public achievements page (app 4231820) embeds every entry, hidden ones
   included, as JSON: `api_name` (= the game's index here), `name`, `description`, `icon_achieved` (the coloured
   icon; `icon_unachieved` is the grey one). Icons:
   `https://shared.fastly.steamstatic.com/community_assets/images/apps/4231820/<icon_achieved>`. Index 0, the
   platinum, has no Steam entry: the Steam library capsule is its image.

```bash
python3 -I tools/castlevania_achievements.py private/castlevania-full/achievements_steam/page_en.html --icons
```

## 2. Recording (`achievements.cpp`)

- Wraps `PlatformAchievementService.Unlock(int)` (`main+0x1DF8600`) and `Increment(AchievementIncrementData)`
  (`main+0x1DF7EC0`; the 12-byte struct comes in x1 = index | increment << 32, x2 = current). The original still runs.
  An increment unlocks when `current >= MaxValues[index]` (the service's data at +0x10, `MaxValues` at +0x20).
- `unlock()`: the date (ISO 8601, UTC) goes to `user/save/stationz_conquistas.txt` (`<id> <date>` lines; inside the
  save folder, so it travels with the save and the cloud copy), then `conquistas.json` is written again to
  `<data>/conquistas/conquistas.json` and `Documents/Stationz/castlevania-belmonts-curse/conquistas.json`. The
  platinum unlocks when the other 29 have.
- At start the whole list is written (locked ones with `"desbloqueada_em": null`). Achievements earned before this
  version are not there: the game does not report them again.
- Language: `persist.sys.locale` (pt, else en). Titles are the official English names; texts are translated.

`conquistas.json` (the SDK's format; `jogo`, `versao`, `atualizado_em` and `imagem_local` are extra keys):

```json
{
  "jogo": "castlevania-belmonts-curse", "versao": 1, "atualizado_em": "2026-12-08T00:54:02Z",
  "conquistas": [
    {"id": "DefeatLeon", "titulo": "Blood Tells", "texto": "Derrote o Caído",
     "imagem": "https://shared.fastly.steamstatic.com/community_assets/images/apps/4231820/1f4b1c....jpg",
     "imagem_local": "/storage/emulated/0/Android/data/<package>/files/conquistas/icons/DefeatLeon.jpg",
     "desbloqueada_em": "2026-12-08T00:54:02Z"}
  ]
}
```

Rules checked on the phone's file: unique ids of `[A-Za-z0-9_.:-]{1,64}`, a title on every entry, `imagem` https,
dates ISO 8601 or `null`.

## 3. Icons on the phone

`imagem` must be https (the Station-Z app fetches it itself); the library's `AchievementIcons` also hands the app the
**local** files named by `imagem_local` (a zip, at each sync), so the app shows them without the network.
`AchievementIconFiles.ensureAsync` (launcher `onResume`) fills `<data>/conquistas/icons/<id>.jpg`: a file already
there is kept (downloaded once); a missing one is downloaded (3 s connect, 5 s read) and, without a network, copied
from `assets/stationz/icons/`. On the A32: first open 30 downloaded; offline with the folder deleted, the 30 came
back from the APK.

## 4. The unlock notice

`sdk/GUIA-VISUAL-CONQUISTAS.md`, drawn by `AchievementToast` (a `View` in `GameActivity`'s overlay window, added
after the touch controls so it is on top; not clickable, so touches go through):

- top right (3% / 3.5%), measures at 720 lines scaled by the height; glass `#0E0A14` 88% (no blur), 1 px white 12%
  border, icon 64 with the `#C000C0` ring, label / title / 2-line description / footer, 3 px time bar;
- slide 40 px + fade (320 ms, `cubic-bezier(0.2,0.9,0.3,1.2)`), icon pop at 120 ms, bar over 4 s, exit at 4.4 s;
  "reduce motion" (animator scale 0): fades only;
- up to 3 cards 500 ms apart, the rest in one "+N" card; the 100% card in gold;
- no footer ("Salva na nuvem do Station-Z" / "Só neste celular"): left out on purpose (the user, 2026-12-07);
- icon: the local file first, then the link (1 s), then the trophy.

The runtime queues `"id \t title \t text \t image \t 1 if 100%"`; `GameActivity` polls `nativeAchievementPoll()`
every 150 ms (the same timer as the cutscene player). Simplified: no Poppins (system sans), no blur, no shadow, no
sound or vibration; the trophy is drawn with simple shapes, not Lucide's paths.

## 5. Testing without playing

A file `<data>/stationz_test` with indices (`echo 1 > stationz_test`, `adb push` to the data folder) goes through
`unlock()` exactly as the game's call: date recorded, json written, notice shown; the file is deleted. Undo with
`: > user/save/stationz_conquistas.txt` (the list is written again at the next start). `adb shell screencap` does not
capture the overlay window: take the screenshot on the phone (power + volume down).

## 6. Cloud saves

Manifest (`android/castlevania/AndroidManifest.xml`): the library's `<queries>` (the two Station-Z providers), the
`StationCloudInit` provider (authority `APPLICATION_ID.stationzcloudinit`, filled by the build so the demo and the
full game do not clash), `StationCloudGate`, and:

```xml
<meta-data android:name="br.com.stationz.cloud.SAVE_DIR" android:value="external:user/save"/>
<meta-data android:name="br.com.stationz.cloud.ACHIEVEMENTS_DIR"
    android:value="documents:Stationz/castlevania-belmonts-curse/conquistas.json;external:conquistas/conquistas.json"/>
<meta-data android:name="br.com.stationz.cloud.GAME_ACTIVITY" android:value="io.github.belmantegu.castlevaniarecomp.GameActivity"/>
```

`LauncherActivity.startGame` opens `StationCloudGate.intent(this)` for a result, then the game. When the gate
restored a cloud save (`EXTRA_RESTORED`), `mergeAchievements` adds the dates of the backup the library made
(`StationCloud.lastBackup`) to the restored `stationz_conquistas.txt`, the earliest of each, so a restore never locks
an achievement again. Until the game is approved in the portal the library logs "jogo não liberado no Station-Z
(pacote ou assinatura)" and the game opens normally.

## 7. Doing it in another port (Shinobi)

ShinobiRecomp already records its achievements (`games/shinobi/achievements.cpp`, `docs/STATIONZ.md`: the Switch
stub `AchievementAPIInterface.UnlockAchievement` replaced). To match this:

1. **Icons**: `imagem_local` in its `conquistas.json` (an absolute path in the app's files), the icons shipped in
   `assets/stationz/icons/<id>.jpg` and a launcher class like `AchievementIconFiles` (download once, else the APK
   copy).
2. **Notice queue**: in `unlock()`, push `id \t title \t text \t image \t 100%` and export a poll function; a JNI
   `nativeAchievementPoll` (weak declaration, as in `game_activity_jni.cpp`).
3. **Overlay**: Shinobi's game activity must have a Java overlay window (Castlevania's `GameActivity` adds a
   `FrameLayout` with `WindowManager.addView`, type 1000, `FLAG_NOT_FOCUSABLE`); add `AchievementToast` last in it and
   poll every 150 ms. A plain `android.app.NativeActivity` with no Java subclass has no place for it.
4. **Test file**: the same `stationz_test` tick (`plat::set_input_tick`).
5. **Portal**: its own package and signature (below).
