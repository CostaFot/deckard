# Claude Instructions

- Do not ask for confirmation before taking actions. Proceed autonomously.
- Never amend commits; always create a new commit. Commit/push only when asked.

## What this is

**deckard** — an Android **AI-slop detector**. A floating "Deckard" mascot lives in a system
overlay over every app; summoning it finds the post on the current screen and has Pangram judge
whether it is AI-generated "slop". The text comes from the app in front through the accessibility
service, Claude Haiku says which of it is the post, and the post goes to Pangram.

The UI is Jetpack Compose, but it's rendered into `WindowManager` overlay windows from a plain
`Service` (and driven by an `AccessibilityService`), **not** a normal Activity — the only Activity
is
a small setup screen (`MainActivity`) for granting permissions and starting/stopping the overlay,
with a settings screen and a screen for the API keys behind it.

> History: this started as a custom soft-keyboard (IME) and was pivoted to the slop detector. The
> keyboard, its predictive-suggestion engine (dictionary + n-gram learning), and the Room DB have
> been removed. Its on-device LLM read screenshots for a while and is gone too: what it taught is in
> `notes/on-device-model.md`. If you find lingering references to either, they're stragglers worth
> cleaning up.

- applicationId / namespace: `com.costafotiadis.deckard` (debug variant: `.debug`)
- Build variants: `debug` / `release` only (no product flavors)
- DI: Hilt. App class: `DeckardApplication` (`@HiltAndroidApp`)

## Module layout

- `app` — the slop detector (overlay + accessibility services) + the setup/settings `MainActivity`
- `design` — theme/UI (`AppTheme`)
- `textresource` — `TextResource`, a string that resolves at the draw site (see *Copy* below)
- `common`, `common-test`, `logging`, `testing` — shared libs
  (one namespace root across the whole repo: the app is `com.costafotiadis.deckard`, each lib is
  `com.costafotiadis.<module>`)
- `build-logic/convention` — Gradle convention plugins (`application.common`,
  `application.compose.common`, `hilt.common`, `library.common`, `library.compose.common`)

## Build / run

The daemon's JDK is pinned by `gradle/gradle-daemon-jvm.properties` (Java 21, any vendor), so the
build does not depend on `JAVA_HOME`: the wrapper only needs *some* Java to launch, then finds a 21
among the installed JDKs or downloads one into `~/.gradle/jdks` from the addresses in that file.
`./gradlew --version` shows both the launcher JVM and the daemon criteria. To move the pin, put
`plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }` into
`settings.gradle.kts`, run `./gradlew updateDaemonJvm --jvm-version=N`, commit the regenerated file
rather than editing it by hand, and take the plugin out again: nothing else needs it, and F-Droid
builds no app that has it. The SDK comes from `sdk.dir` in `local.properties`.

- Compile: `./gradlew :app:compileDebugKotlin`
- Build APK: `./gradlew :app:assembleDebug`
- Install: `./gradlew :app:installDebug`
- Unit tests: `./gradlew :app:testDebugUnitTest`

**The checks CI runs, in the order it runs them** (`.github/workflows/ci.yml`, borrowed from
nowinandroid and wired through the convention plugins so every module gets them):
`./gradlew :build-logic:convention:check` (strict `validatePlugins` plus androidx's Gradle-plugin
lint on build-logic), `spotlessCheck` (ktlint, Android style, rules in `.editorconfig`, no licence
headers; `spotlessApply` fixes), `dependencyGuard` (the app's release runtime classpath against
`app/dependencies/releaseRuntimeClasspath.txt`; `dependencyGuardBaseline` refreshes it, and read
the diff before you do), `testDebugUnitTest`, `:app:assembleDebug :app:assembleRelease`,
`:app:lintRelease lint` (every library too, with `checkDependencies`), and
`:app:checkReleaseBadging` (aapt2's badging of the release APK against `app/release-badging.txt`,
so a permission or component arriving through a library shows in a diff; `:app:updateReleaseBadging`
refreshes it). Library modules enforce a `<module>_` resource prefix, and lint's `ResourceName` is
what fails when one is missing.

**`scripts/deckard` drives the debug build on a connected device** and is the fast way to see a
change working: `install [ai|assisted|human|mixed]` (build, install, re-grant, wait for the
accessibility service to bind), `grant`, `start` / `stop` / `dismiss`, `summon` (a double tap on the
tab), `read [file.json]` (save the text he would read off this screen), `mode [rules|claude]` (how
he finds the text — see *Screen reading* below), `limit [1000|5000|10000|none]` (the most of one text
he checks — see *Slop detection* below), `effect [name]` / `shutter [package]` (pick and
fire the screenshot effect — see *The shutter* below), `shot`, `log`. It is *On a device* below,
automated — including both traps that make the accessibility setting silently revert, and the rebind
after every reinstall. Every wait polls for the state it wants rather than sleeping a guessed number
of seconds.

To use it after install, open the app and work through `MainActivity`'s setup screen: enable the
accessibility service (it reads the screen's text), grant draw-over-apps, add a Pangram key, then start
Deckard. A **double tap** on the left-edge tab summons the mascot, who judges the post in the middle of
the screen.

**The keys are the user's own**, pasted in on the Keys screen (see *Keys* below). Pangram's is needed to
start him at all. Claude's is needed in every app he has no rules for, and without it he says so. So that
nobody has to paste while trying things out, a **debug** build brings along `AI_DETECTOR_API_KEY`
(Pangram) and `ANTHROPIC_API_KEY` (Claude) from the environment or `local.properties`, and a key that is
pasted in goes before those. A **release build has no keys in it**, whatever is in `local.properties`:
whoever holds an APK can read what is built into it.

### On a device

`scripts/deckard install` does this whole step. By hand it is `./gradlew :app:installDebug` plus
granting overlay + accessibility (once per install) via adb — note this **overwrites** the
enabled-a11y-services list, so re-enable any others (e.g. TalkBack) afterwards:

```
PKG=com.costafotiadis.deckard.debug
SVC=$PKG/com.costafotiadis.deckard.accessibility.DeckardAccessibilityService
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell appops set $PKG ACCESS_RESTRICTED_SETTINGS allow
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1   # launch FIRST, see below
adb shell "settings put secure enabled_accessibility_services $SVC"
adb shell "settings put secure accessibility_enabled 1"
```

Three traps, the last two of which make the setting **silently revert to `null`** on Android 14+
(verified on API 37):

- Some phones refuse `appops set` from adb altogether (an OPPO on Android 15 did, with
  `MANAGE_APP_OPS_MODES`). The accessibility setting still took; drawing over apps had to be switched
  on by hand, once.
- Without `ACCESS_RESTRICTED_SETTINGS allow`, Enhanced Confirmation Mode reverts the write within
  a second or two. `adb shell dumpsys accessibility | grep "Bound services"` is the real check —
  `settings get` can still read back the value it is about to lose.
- **`am force-stop` on the package disables the service**, so enable it *after* the app is
  running, never before. To make `MainActivity` re-read the state, background and foreground it
  (`input keyevent KEYCODE_HOME`, then launch again) rather than force-stopping.

Changing `accessibility_service_config.xml` only takes effect after the service re-binds — toggle
it off/on by re-running the `settings put` lines. Then open the app → **Start Deckard**.

### Releases, and F-Droid

`./gradlew :app:assembleRelease` leaves `app-release-unsigned.apk`, on purpose: the key is not in the
repository, and a release that got out with the debug key on it could never be updated. To sign one, or
to try one with `~/.android/debug.keystore`:

```
apksigner sign --alignment-preserved true --v1-signing-enabled false --ks <keystore> --out deckard.apk app-release-unsigned.apk
```

- **F-Droid builds the tagged commit itself**, and can only ship our signature when its APK comes out
  byte for byte like ours. It did on 2026-12-23, with its own tool, and three things matter for that.
  The two flags above: without them `apksigner` moves the files in the APK or adds some of its own, and
  the signature fits no other build. A plain clone: in a git worktree Gradle can't find the commit to
  write into `META-INF/version-control-info.textproto`. And `--no-build-cache`: with what earlier builds
  had left in the cache, `classes.dex` came out different.
- It reads `versionCode` and `versionName` out of `app/build.gradle.kts` to notice a release, so they
  stay literal numbers there.
- The store page comes from `fastlane/metadata/android/en-US`: the summary is one line of 80 characters
  at most, a release has its notes in `changelogs/<versionCode>.txt` (500 at most), and
  `images/icon.png` is the launcher icon in a circle, to be drawn again when that changes.
- What it turns down: a library that is not free software (Play Services, Firebase, ML Kit), the foojay
  plugin, and the list of libraries AGP puts into an APK for Google (`dependenciesInfo`).
- An APK that was downloaded in a browser gets "App was denied access" for the accessibility service,
  until App info → ⋮ → **Allow restricted settings**. One installed by a store is mostly let through:
  Android blocks it only where the phone's maker lists the stores it trusts.

## Architecture notes (the non-obvious bits)

### Overlay service — `mascot/DeckardOverlayService.kt`

- A plain started `Service` (no Activity host) that hosts two `WindowManager` overlay windows: the
  draggable mascot (`mascot/DeckardComposeView.kt` — `mascot/DeckardMascot.kt`'s plated 🧙 with a
  tailed bubble or the verdict report card beneath him, and an always-present X close control riding
  the plate's corner), and the always-present left-edge summon tab
  (`mascot/DeckardEdgeHandleView.kt`).
- The overlay window is WRAP_CONTENT, so any shadow drawn outside the content is clipped square at
  the window edge. `DeckardComposeView` pads the root by `OVERLAY_SHADOW_ROOM` to give the mascot's
  and the card's shadows room inside the window; the service's x offset compensates for that padding.
- **An overlay window must never have no size.** Android stops drawing it, and the last picture drawn
  stays on the screen, over every app, with nothing to tap it away by. It takes one hang of a tenth of a
  second while he fades. So `DeckardComposeView` keeps 1 dp of nothing in its window while he is away.
  `cmd activity freeze` right after the X makes such a hang on purpose.
- An overlay service has no lifecycle/decor-view callbacks, so the service implements
  `LifecycleOwner` + `ViewModelStoreOwner` + `SavedStateRegistryOwner` itself, drives its own
  `LifecycleRegistry` to RESUMED, and sets the view-tree owners directly on each overlay view — all
  required for Compose to compose and recompose.
- The edge tab (`mascot/DeckardEdgeHandleView.kt`) carries **one gesture**: a **double tap** (with a
  haptic tick) summons through `summon()` → `readScreenAndJudge()`. It is on the tab and not on the
  post because Android gives an overlay no way to notice a tap in the app beneath without taking it
  away from that app. It declares no `setSystemGestureExclusionRects`: a tap never moves, so the
  back gesture has nothing to take, and a swipe on the tab is the app's back gesture like anywhere
  else on the edge.
- Requires the draw-over-apps permission (checked in `onCreate`) and the accessibility service
  (for the text). Started/stopped from `MainActivity`'s setup screen.

### The Activity's three screens — `ui/`

`MainActivity` is the only Activity and it hosts three destinations: the **setup** checklist
(`ui/setup/SetupScreen.kt`), and behind it the **settings** screen (`ui/settings/SettingsScreen.kt`)
and the one for the **keys** (`ui/keys/KeysScreen.kt`), with `ui/DeckardApp.kt` holding the back stack
and the display that renders the top of it. They are split because they are different kinds of screen —
setup is a list you work down once and never return to, settings is a preference you come back to and
change your mind about, a key is something you put in and forget — and because the settings screen is
meant to grow a section at a time.

- **Navigation 3**, not `navigation-compose`. `Destination` is a sealed interface of
  `@Serializable data object`s implementing `NavKey`, and `rememberNavBackStack` saves the stack
  through kotlinx serialization rather than route strings, so a destination is an object you
  construct and a wrong one is a compile error. Both nav3 artifacts were already declared in
  `app/build.gradle.kts` by the template; `androidx.navigation.compose` is still declared there and
  is now dead (COS-246).
- The `entry<T> { }` builder inside `entryProvider { }` is a **member** of `EntryProviderScope`, not
  a top-level function — importing `androidx.navigation3.runtime.entry` does not resolve.
- The three choices are hoisted to `MainActivity`, which injects `FindModeStore`, `CheckLimitStore`
  and `ShutterEffectStore` and passes them down, because each store is a process-wide singleton that
  is read outside the Activity too: the settings screen is one of two things looking at the same
  value, not the place it lives. The keys go through `KeysViewModel`, because checking one takes a moment
  that a turn of the phone should not cut short.
- The page frame the screens are written on is `ui/component/PageScaffolding.kt` (`DeckardPage`,
  `PageHeading`, `SectionLabel`, `Detail`, `PageButton`). It is a column rather than a Surface so a
  caller can draw over it — the settings screen plays an effect full-size on top of its own page.
- **`scripts/deckard` knows about the screens behind the setup screen.** A relaunch resumes the back
  stack where it was left, so `open_setup` goes back up (by the `Back to setup` control that is on both of
  them) before anything taps the setup screen, and `open_settings` taps through before the `mode`,
  `limit` and `effect` verbs can reach a row. The setup and the settings screen are told apart by a line
  only one of them says (`WHAT HE NEEDS`, `HOW HE FINDS THE TEXT`) — the door's own title is on both.

### The shutter — `shutter/`

A read of your screen says so, and every summon reads it, so every summon says so. (Shared text — `ShareTextActivity` — reads no screen and stays silent.)

- **The constraint that shapes it**: the effect must not be in the way of the read. A picture of the
  display has the overlay windows in it, so a reader that takes one (none does now, COS-455 may) would read
  the effect along with the post. So the window goes up inside `ScreenTextReader.read`'s
  `onScreenCaptured` callback and never a moment earlier — the same seam `show(Thinking)` hangs off
  (see `a7613cc`). Ordering: double tap, haptic, capture, effect + Deckard, picking, verdict.
- **The seam** — `ShutterPainter` is a painter over a rectangle: the size, where it is in the run
  (`ShutterFrame`), and one ink. Knowing nothing else is what lets the same code draw full-screen
  over another app and miniature in the settings screen's picker. `ShutterFrame.scale` is 1 at full
  size and a fraction in the miniature, so every dp shrinks with it — **the picker is not a mock-up
  of the effect, it is the effect**.
- **Four at once, on purpose** (`ShutterEffect`): `CropMarks`, `Bloom`, `Highlight`, `Stamp`, and
  `None`, because a comparison needs a baseline. All of them are ink (`onSurface`) at some alpha:
  there are no accent roles here and each `StampInk` means one specific verdict, so borrowing one
  would be a naming lie. Nothing blurs — a full-screen blur is the heaviest thing to draw, and an effect that
  stutters exactly when it is meant to reassure is a failed effect. `key` is what is persisted, so
  it outlives a renamed constant (`ShutterEffectTest`).
- **`ShutterSurface`** drives a run: Snap → Working (loops while `running`) → Release →
  `onFinished`. One `withFrameMillis` loop writes a frame that is read **only inside `drawBehind`**,
  so sixty frames a second invalidate the draw and recompose nothing. Two traps, both load-bearing:
    - `running` is read through a `State` inside `snapshotFlow`. A captured `Boolean` parameter is
      fixed at the composition that started the effect, so the run never hears that it is over and
      the window sits there until the safety release.
    - Working self-releases after 30s. A full-screen overlay that never leaves is worse than an
      effect that never plays.
- **The window** (`DeckardShutterView` + `DeckardOverlayService.shutterParams`): `MATCH_PARENT`,
  `FLAG_NOT_TOUCHABLE` so it cannot take a gesture from the app under it, and
  `FLAG_LAYOUT_IN_SCREEN` + `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` — without those last two it stops
  at the system bars, and an edge effect that misses the edges has nothing left to be. It is removed
  on `onFinished`, not when the run is closed: the release has to finish playing first.
- **The re-entrancy trap**: a second summon cancels the first, whose `finally` then runs *after* the
  second has opened its own shutter. Each run carries a token and only closes the shutter while it
  still owns it. Get this wrong and a full-screen window is left over every app the user opens.
- **Trying them** — the picker on the settings screen, with a live miniature per row; tapping a row
  selects it *and* plays it full-size over the Activity, so a variant costs no Claude and no Pangram
  call. Over a real app, which is the only place the edges read correctly,
  `scripts/deckard effect <name>` picks one and `scripts/deckard shutter [package]` fires it: the
  read that normally triggers one goes on to both of them, so debug builds carry a
  runtime-registered broadcast receiver that just plays it.
- **Open**: the ink follows the *device* theme, not the app's. An effect reads over an app whose
  ground matches the device theme and washes out when they diverge — a light-themed phone over a
  dark app draws near-black on near-black. Whatever fixes that applies to all four, since all four
  are staying (COS-247).

### Deckard's look — `design/theme/` + `mascot/DeckardLook.kt`

The overlay draws on top of arbitrary apps, so it can't inherit its surroundings — it carries its
own register, and the setup screen wears it too so the app and the overlay read as one product. That
register **is** the Material scheme rather than a palette sitting beside one: `design/theme/Color.kt`
holds the paint and `AppTheme` (`design/theme/Theme.kt`) maps it onto the M3 roles, so stock
components inherit it and nothing has to be hand-plumbed at the call site.

- **The mapping**: paper → `surface`/`background`, ink → `onSurface`/`primary`, inkMuted →
  `onSurfaceVariant`/`outline`, hairline → `surfaceVariant`/`outlineVariant`. Read them through
  `MaterialTheme.colorScheme`. **`ink` and `paper` invert with the theme**, which is what makes the
  mascot's plate work: it's drawn in `onSurface`, so it's near-black over a light app and near-white
  over a dark one, in contrast either way. There are no accent roles — `primary` is ink, because the
  one filled control in the product is drawn in it.
- **`StampInks`** (`ai` / `assisted` / `human`) is the one thing that can't be a scheme role: M3 has
  a single `error` and no success or warning counterpart, so a three-way verdict has nowhere honest
  to sit and borrowing `error`/`tertiary`/`secondary` would be a naming lie. `AppTheme` provides it
  off the **same `useDarkTheme` parameter** as the scheme, so the two can never disagree; reach it
  as `MaterialTheme.stampInks`.
- Type (`mascot/DeckardLook.kt`): a heavy, tight, upper-case sans for the stamp, plain sans for body,
  and **monospace for the machine's readings** (word count, model version, confidence) — those are
  data, so they're set as data. Actions are never monospace.
- `SpeechBubbleShape` — the tailed shape worn by both the bubble and the report card, so whatever
  Deckard is showing points back at him instead of floating beside him.
- Everything carries a 1dp `outlineVariant` border as well as a shadow: on a dark device the card's
  paper and the app behind it are both near-black and a shadow doesn't read, so the edge does the
  work.
- Launcher icon (`res/drawable-v24/ic_deckard_launcher_*`, adaptive + monochrome): the same idea as
  the card — a page with a verdict stamped across it, on the ink ground. The app theme
  (`Theme.Deckard`) is DayNight so the window behind a dark composition isn't white.

### Copy — `app/res/values/strings.xml` + `:textresource`

Every word the product says is a string resource. Nothing is a Kotlin literal, with three
deliberate exceptions: **Pangram's own text** (`headline`, `confidence`, `prediction`,
`analyzedText`) is server-authored and rendered verbatim; the wire tokens in `SlopVerdictMapper`
(`"AI"`/`"Mixed"`/`"Human"`) are protocol, not copy; and glyph ornament (`"01"`, `"✓"`, `"—"`, the
`%` after the human share, the vendor names `PANGRAM`, `Pangram` and `Claude`) is not language. What a
provider says about a request it turned down is passed on in its own words too, in quotation marks.

The resources group by where they're said: `voice_*`, `setup_*`, `settings_*`, `keys_*`, `card_*`,
`stamp_*`. The shutter picker's row names are `settings_shutter_*` and belong to the settings screen,
not to Deckard — they name an effect, they are not something he says, so they never go through
`DeckardVoice`. Nor does what the Keys screen has to say about a key: somebody is there to put something
right, so it is in plain words.

- **`mascot/DeckardVoice.kt`** decides *which* line each fact gets; `strings.xml` decides *what* the
  line is. The `when`s are exhaustive over the sealed types, so an unwritten line is a compile error
  rather than a blank bubble.
- It returns a **`TextResource`**, not a `String`, because most of what Deckard says is decided away
  from the UI — by `DeckardOverlayService`, by `ShareTextActivity` — and those have no business
  resolving copy. Whoever draws it resolves it: `asString()` in a composition,
  `asString(context)` anywhere else. `ShareTextActivity` is the case that earns the type: a plain
  `Activity` with no composition that still has to speak.
- **`:textresource`** is that type: a `fun interface` over `Resources` with `raw` and `simple`
  factories, vendored and trimmed from
  [dkmarkell/textresource](https://github.com/dkmarkell/textresource) (MIT — see
  `THIRD_PARTY_NOTICES.md`) rather than depended on, because the core is one file. Factory instances
  are backed by private data classes so they have **value equality** — safe in `DeckardState`, which
  rides a `StateFlow`. A SAM instance has reference equality only.
- It resolves against **`Resources`**, not `Context`, which is the seam Compose's own
  `stringResource()` reads. That makes the composable extension one line over `LocalResources` —
  the local that invalidates its readers on a configuration change, where `LocalContext` (a
  `staticCompositionLocalOf`) does not.
- Two traps, both load-bearing:
    - `android.nonFinalResIds=true` in `gradle.properties`, so `R.string.*` is not a compile-time
      constant — the voice's lines cannot be `const val`.
    - `app_name` is a per-build-type `resValue` ("Deckard Debug" on debug), so the setup screen's
      wordmark is its own `setup_wordmark` and must never point at `@string/app_name`.
- Routing args through `TextResource.simple(resId, vararg)` hides them from lint's
  `StringFormatMatches`, so a mismatch in one of the formatted lines (`voice_too_thin`, the `voice_*` and
  `keys_*` lines that name a provider) is a runtime `IllegalFormatException`, not a build failure.

### Screen reading — `slop/` + `accessibility/`

- `slop/ScreenTextReader` is the seam (returns `slop/ScreenReadResult`), with its impls behind Hilt
  qualifiers in `di/ScreenTextModule.kt`.
- **`PickedPostScreenTextReader`** (`@PickedPostScreenText`, **in use**) works in steps, and which one
  does what is the design:
    1. `DeckardAccessibilityService` copies the nodes of the front app window (`WindowReader`), and
       `screenText()` (`accessibility/ScreenText.kt`) turns them into pieces of text in the app's own order. For each
       node it keeps the longer of `text` and `contentDescription`, which is what gets a **collapsed
       LinkedIn post whole**: the node draws "… more" and describes all of it. The exception is a
       description that is the same text plus who sent it and when, which is how a chat does it. What
       pictures say is dropped, and password and editable fields are never read.
       **Google Maps** puts what a reviewer ticked on a form ("Food: 5", "Wait time: No wait") at the end
       of the review, in the same text, and that made reviews of 35 words long enough to judge. It names
       the language of the review alone (`NodeText.withLanguage`, a `LocaleSpan`), so `withoutExtras()`
       cuts it there. The box around a review describes all of it, also in a list searched for a word that
       shows only a few lines. Such a review is known to be whole, so whatever Claude answers it is never
       joined with the owner's reply (`ScreenTextItem.isWhole`). The name over that reply is left out as
       well: Claude takes a long one for a text, and then it was picked over the review above it. Maps
       translates reviews by itself and says so nowhere, so what gets judged can be a translation.
    2. `postByRules()` (`accessibility/AppRules.kt`) looks for the post without asking anybody, in the
       three apps it knows: **Reddit, LinkedIn and Gmail**. In the first two every post, comment and
       advert is an entry of a scrolling list, so the entry under the middle of the screen is the post.
       Reddit nests its lists: the pager around the page is not one, the post inside an entry that
       scrolls by itself does not split that entry up, and a strip of cards that runs across is no
       part of the entry it sits in.
       What says it is a `ScrollView` is a page and never a list: LinkedIn puts one around the feed
       whenever its bars have made way for it, and with that taken for a list the whole feed was one
       entry. An article there is such a page without a list in it.
       An email in Gmail is a web page inside the app, and a whole conversation is one such page. Who
       each email is from is drawn over it by the app, and that tells one email from the next. A list of
       emails has nothing to judge.
    3. `slop/FindMode`, picked in Settings, says what happens next in those apps. **Rules only** judges
       what the rules found and **never sends anything from them to Claude**, not even a screen the
       rules can make nothing of. **Rules, then Claude** (the default) has Claude take out what the
       rules left in, and hands Claude the whole screen when they found nothing.
       Claude is asked which pieces are **not** the text (`findExtras`), and never gets to take out one the
       rules are sure of (`RulesPost.certain`), because Haiku drops the end of a long post now and then. On
       Reddit that is everything from the first piece of 20 words to the last, and in a comment every
       sentence. With no piece in doubt it is not asked at all, which is everything on LinkedIn: a post there
       is one piece, and how an article is built tells it from the rest. An email does have long pieces that
       are not the text.
    4. **Every other app goes to Claude Haiku whole**, whichever mode is on. It gets a numbered list
       with how each piece starts and ends (`PostPickerPrompt`) and answers with what kind of screen it
       is and the numbers of the pieces somebody wrote to be read, held to a JSON schema. It never
       writes the text back, so nothing can be reworded on the way to Pangram, which would bias it
       toward "AI". **The app, not Claude, chooses** the text covering the middle of the screen, from
       where the pieces sit, because with thinking off Haiku cannot judge positions. A web page goes on
       saying what is behind a cookie notice, so Claude names the pieces of the notice too, and text
       behind one that takes up the middle is not judged.
    5. **All of the text is judged, and not just the part on the screen** (COS-471). There are two ways to the
       rest, and an app that has neither, or a post that has nothing out of sight, costs no time:
        - **A page that is all there** (`WebPage`): Chrome, Firefox, the emails in Gmail and the articles in
          LinkedIn hand over what is past the edges of the screen too, menus, related articles and comments
          along with it. It is read outward from the middle of the screen while Claude is still answering
          (`WindowReader.readOn`), so it adds nothing to the wait. Which of it is the same text is told from
          how the page is built: the paragraphs of a text sit side by side in one box and what goes around it
          sits in others. A second question to Claude was tried on 90 pages, took longer and did worse. With
          several texts on the screen the next name or button is where one ends, so an article that opens
          with somebody's comments can come out cut short (COS-507 has the pages that do).
        - **A long post on Reddit** (`LongPost`, `LiveList`): that app says no more than it draws, so the list
          is scrolled to where the post starts, then to where it ends, and back to where it was. A picture of
          the window (`Still`) hides it from Android 14 on; before that it can be seen. A read of a list that
          is moving has pieces missing and in the wrong place, so one only counts when it has all but stopped.
          Two looks are put together where a text that is in both only once says how they fit, and only if all
          else they share is the same (`joinedWith`): "=====" or a name can be anywhere in a story. When
          nothing says so, as with a big picture in between, it is **the whole post or what is on the screen,
          never a text with a gap in it**. How far to go back is known for certain or not at all: either plenty
          of text agrees on it, or it is how far the list was dragged, or it is what the list's own scroll
          events say. Never send it back past the top, which is how Reddit is asked to refresh. Claude only
          has a say in what comes before the first paragraph, since it took the last line of a story for a
          link now and then. About 800 words a second from the top of a post and half that from further
          down, and after 12 seconds it gives up (COS-506).
- **`screenshots/picker/check.py` scores all of this** on 239 saved screens, by running the app's own
  code on them (`SavedScreensTest`) and asking Claude three times about each: 238 came out right every
  time on 2026-12-24, half of the answers in under 0.7 s, for under ten cents. **Run it after touching a
  prompt, a rule or `ScreenText.kt`.** A prompt tried through Claude Code instead looks fine when it is
  not. The screens are other people's posts, so they are gitignored and only in Costa's main checkout;
  the ones that need no Claude also run with the unit tests there, and CI skips them.
- A browser works out what a page says only once somebody asks, so `readWindow()` keeps asking until
  the page is no longer one big empty box, and the service empties its node cache before every read:
  it listens to no events but those of a list it is scrolling, so nothing else would tell it that the
  screen has changed. Gmail leaves the body of an email out until it is scrolled, and hands it over when
  asked for that view by its id.
- **Some apps hand over nothing.** YouTube exposes the names and buttons around its comments and not
  the comments, not even in hidden nodes. No prompt can fix that; it takes a screenshot (COS-455).
  Android does it too: while an app has a menu or a tip open that takes every touch, it lists only
  that window, and what is under it cannot be read until it is closed.
- `DetectSlopUseCase.prepare()` runs Pangram's model check and opens the connection while Claude is
  still answering, which is worth about 0.8 s on the first check.
- **Keep the rules for an app small.** The first accessibility reader was nothing but per-app
  extractors (LinkedIn, X, a generic walk) and was retired for it (COS-249, 2026-09-14; tag
  **`a11y-reader`**, kept for COS-225): every app was a fresh reverse-engineering job, and a wrong read
  hands the detector chrome. Rules came back on 2026-12-23 for the big apps only, at Costa's word,
  because now one that stops matching falls back to Claude, unless **Rules only** is on. Everything
  has to work without them.

### Keys — `keys/`

- **Every call names the key it goes out on** (a `@Header` parameter in `PangramService` and
  `AnthropicService`), rather than an interceptor adding one. A check that is under way finishes on the
  key it was submitted with, a key can be tried before it is kept, and one client can serve both
  providers, which use the same `x-api-key` header. `NetworkModule` redacts that header in the log, and
  there is no HTTP cache: it would write the judged texts to disk.
- `ApiKeyStore` keeps each key in a file of its own in `noBackupFilesDir`, which Android leaves out of
  cloud backups and of what it copies to a new phone. The key is locked with AES-GCM under a secret of the
  Android Keystore (`KeyCipher`, `keystoreSecret`), and only its last four characters are there in the
  clear, so that a screen can say which key it is without unlocking anything. `has()` is for the main
  thread, `keyFor()` is not. One that no longer unlocks counts as missing.
- `ApiKey` never prints itself, and `ApiKey.from` throws out everything but printable ASCII. That is not
  only for the blanks of a sloppy paste: OkHttp refuses a header with anything else in it, with an
  exception that quotes the whole value.
- `KeyChecker` tries a key before it is kept, on the very model Deckard uses. With Pangram that is free
  (`/models`, then `/balance`). With Claude it is a message of one token, because the free calls say
  nothing about an empty account. A key that only lacks credit is kept, since Claude shows a key once.
- **`ServiceFailure` (in `net/`) is why a provider was no help**, for both of them: `NoKey`,
  `KeyRefused`, `OutOfCredit`, `NoModel`, `TurnedDown(words)` or `NoAnswer`. It goes by status and error
  code and never by the wording of a message. Claude has no code of its own for an empty account that is
  sure to come (its docs show a 400 like any other), so there he passes on what Claude says.
  `ScreenReadFailure.PickerFailed` and `NoVerdict.DetectorFailed` carry it to `DeckardVoice`.
- Without a Pangram key nothing is read and nothing is sent: `DeckardOverlayService` asks
  `DetectSlopUseCase.isReady` first, since the last key can go while he is running.
- **To try it without real keys**, put a small server on the machine, point the two addresses in
  `NetworkModule` at `http://10.0.2.2:<port>/` in a copy of the repo with cleartext allowed, and have the
  answer depend on the key. Never type a real key into anything to test it.

### Slop detection — `slop/AiDetectorRepository.kt`

- The provider-agnostic boundary: callers hand it the on-screen text and get back a domain
  `slop/DomainSlopVerdict` (API → domain only, no UI knowledge). Backed by **Pangram**
  (`net/PangramService`, base URL in `di/NetworkModule.kt`, key from `ApiKeyStore`). Pangram is async:
  `detect()` does `POST /task` then polls
  `GET /task/{id}` until a terminal stage, mapping success via `slop/SlopVerdictMapper`
  (`ApiPangramDetection` → `DomainSlopVerdict`). Both repo and use case are main-safe
  (`withContext(io)`).
- **The detector is pinned to `pangram-4`**, sent as `model` on every `POST /task`. Sending no model
  is not an error — Pangram just answers with its default, an older detector (`version` 3.3.2 against
  pangram-4's 4.0) — so the app and the site (`blog/scripts/pangram.mjs`, which pins the same model)
  would judge the same passage with two different detectors and disagree. `detect()` checks
  `GET /models` once per key before the first submission, so a key without access fails by name
  rather than with an opaque HTTP error mid-detection. `SlopDetectionContractTest`'s fixtures are
  real pangram-4 payloads and assert `version` 4.0; `AiDetectorRepositoryTest` asserts the request
  carries the model at all, which is the regression nothing else would catch.
- **A submitted check is paid for, so it is not dropped lightly.** A poll that fails in a way that may
  pass (no connection, 408, 429, 5xx) is asked again with a growing pause, up to five in a row. A
  check that ends without an answer, or is cancelled by the next double tap, stays in `unanswered`,
  and the next check of the same text on the same key picks it up instead of submitting it again. That
  lasts as long as the process does.
- **Seeing a verdict without spending a Pangram call** (Pangram bills ~5¢ per 100 words):
  `./gradlew :app:installDebug -PmockVerdict=ai|assisted|human|mixed` stamps a canned verdict
  instead of calling out. The property lands in `BuildConfig.MOCK_VERDICT` — `off` in `defaultConfig`
  and overridden only in the **debug** build type, so a release build ignores the flag entirely.
  `AiDetectorRepository.mockedDetection` returns an *API* payload, not a domain verdict, so the real
  `SlopVerdictMapper` still derives the label and the mock can't disagree with the app. `mixed` is
  the one that shows all three inks (a single-label verdict hides `SlopReportCard`'s composition bar
  by design). A build with a canned verdict needs no Pangram key and never asks for one.
- `slop/DetectSlopUseCase` is the **domain → UI** seam the overlay calls (never the repository
  directly): it returns a `slop/SlopCheck` (`Judged(mascot/UiSlopVerdict)` / `NotEnoughText` /
  `Failed(why)`). It gates on `MIN_WORDS_TO_DETECT` (50, in `slop/WordCount.kt`) — text below the
  threshold returns `NotEnoughText` without hitting Pangram (50 is Pangram's own floor, the same one
  the site's `scripts/pangram.mjs` enforces) — then maps `repository.detect(text)` → `it.toUi()`. To
  support the report card it requests a public dashboard link (`publicDashboardLink = true`) and the
  mapper derives `version`, `wordCount`, `analyzedText`, overall `confidence` (from the longest
  `window`), and the three-way `label`.
- **How much one check may cost is the user's to pick** (`slop/CheckLimit`, in Settings): 1,000,
  5,000 or 10,000 words, or no limit. It is there for the really big texts, not to save on everyday
  ones, so the default is 5,000, $2.50 at most and well over a long blog post (Costa, 2026-12-23).
  `DetectSlopUseCase` sends only the start of anything longer, and `UiSlopVerdict.cutFrom` has the
  card say how much that was of the whole. It sits in the use case so that a double tap and shared
  text both go by it.
- **The verdict is three-way, not a boolean.** `slop/SlopLabel` (`AI` / `ASSISTED` / `HUMAN`) is
  read straight off Pangram's own overall call — `prediction_short` is `AI` / `Mixed` / `Human`,
  and `Mixed` is the middle. It rides through `DomainSlopVerdict.label` → `UiSlopVerdict.label` and
  picks the ink via `mascot/forLabel`; a response missing `prediction_short` falls back to the
  largest of the three fractions. Collapsing this to `isAi` early was the old bug: `StampInks.assisted`
  was unreachable and a half-written passage was stamped as wholly machine-written.
- The verdict renders as `mascot/SlopReportCard`, shown via `DeckardState.Verdict`: a marked-up
  document rather than a reproduction of Pangram's dashboard — the judgement lands as a **stamp**
  (a ruled box tilted off the grid), the judged passage sits under it behind a side rule, and the
  machine's readings run along the bottom in monospace. The stamp pairs Pangram's own `headline`
  phrase ("Mostly Human Written", "Lightly AI-Assisted") with **the human share, always**, labelled
  as such — the same pairing the site's Pangram badge uses (`blog/src/lib/pangram.ts`), and the
  reason the word and the figure can't contradict each other. The three-part composition bar appears
  only when the text is actually a mixture; under a single-label verdict the stamp already says it.

## Testing

`CoroutinesTestRule(eager = …)`: `eager = true` (default) → `UnconfinedTestDispatcher` (runs
immediately; for hot flows / fire-and-forget launches); `eager = false` → `StandardTestDispatcher`
(manual virtual-clock; for asserting debounce timing).

Code comments: KDoc on classes and public functions only, no inline narration inside function
bodies.

## Logging

`logDebug { … }` (`com.costafotiadis.logging`) is the standard logger. It plants Timber's
`DebugTree` (in `AppInitializer`, debug builds only), so the tag is the calling class's simple name
(e.g. `DetectSlopUseCase`, `DeckardOverlayService`).

## Where it stands

The pivot + rename are done and the build is green (`:app:compileDebugKotlin`,
`:app:testDebugUnitTest`, `:app:lintDebug`). End to end today: summon Deckard (a double tap on
the edge tab) → **the screen's text** (announced with the chosen `shutter/` effect) → **rules or
Claude find the post** → **Pangram detection** → the bubble shows the verdict as a **report card**
(`mascot/SlopReportCard`).

Done: the API→domain→UI wiring (`AiDetectorRepository` + `DetectSlopUseCase`, base URL/auth in
`NetworkModule`), the keys everybody brings themselves (see *Keys* above), the report-card UI, Deckard's
look (see above), the four screenshot effects and the picker
that chooses between them (see *The shutter* above), the settings screen the picker now lives on and the
Navigation 3 back stack behind it (see *The Activity's three screens* above), and every word the app
says now living in `strings.xml` behind `:textresource` (see *Copy* above).

Cleared out along the way: the JSONPlaceholder/Todo demo (repository, mapper, domain/API models,
service, the `jsonPlaceHolderRepository()` entry-point method, `NetworkModule`'s todo wiring,
`:work`'s `ExpeditedGetTodoWorker`, the dead strings), `drawable/cheems.jpg`, the duplicate template
theme under `ui/ui/theme/`, `:design`'s template teal (the `md_theme_*` colours and the
`Theme.Template` / `AppTheme` / splash XML styles that consumed them), the custom `:lint` module
(it held only the Android Studio sample detector, and its Java/Kotlin JVM targets disagreed, which
broke `lintDebug` outright), and the per-app language plumbing (`ProdLocaleManager` and its Hilt
module, the `app_language`/`app_region` strings and every `values-en`/`values-en-rAU`/`values-it`
dir, `locales_config.xml` with the manifest's `localeConfig` and `AppLocalesMetadataHolderService`,
and the `localeFilters` — activity-lifecycle machinery reading two strings into a `StateFlow`
nothing ever collected, in a product whose only surface is an overlay with no Activity at all), and the
on-device model with the two readers that photographed the screen for it (see `notes/on-device-model.md`).

**What's left is on the board, not in this file.** See below.

## Board

This repo is the Linear project **deckard** on Costa's board, which is private. The `board` skill has
the commands. Issues for this repo carry that project and one area label (`android`).

**All future work lives there, not in this file.** No TODO sections, no roadmaps, no "next session"
lists on disk — a plan is an issue's description, a roadmap is issues in the project. Follow-ups (a
deferred fix, a check that waits on something external, a TODO you were about to write down) become
an issue before the session ends, and the closing message names it. A note in this file is not a
substitute.
