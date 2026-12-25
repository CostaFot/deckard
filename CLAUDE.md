# Claude Instructions

- Do not ask for confirmation before taking actions. Proceed autonomously.
- Never amend commits; always create a new commit. Commit/push only when asked.

## What this is

**deckard** — an Android **AI-slop detector**. An old wizard called Deckard lives in a system
overlay over every app; calling him finds the post on the current screen, has Pangram judge whether it is
AI-generated "slop", and has him mark it up with a red pencil. Of a video on YouTube he judges what is said in it. The text comes from the app in front through
the accessibility service, Claude Haiku (or another AI somebody set up) says which of it is the post, and the
post goes to Pangram.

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
accessibility service to bind), `grant`, `start` / `stop` / `dismiss`, `summon` (a double tap on
his hat), `circle <x> <y>` (hold his hat, then tap there), `read [file.json]` (save the text he would read off this screen), `mode [rules|claude|wheel]` (how
he finds the text — see *Screen reading* below), `limit [1000|5000|10000|none]` (the most of one text
he checks — see *Slop detection* below), `shot`, `log`. It is *On a device* below,
automated — including both traps that make the accessibility setting silently revert, and the rebind
after every reinstall. Every wait polls for the state it wants rather than sleeping a guessed number
of seconds.

To use it after install, open the app and work through `MainActivity`'s setup screen: enable the
accessibility service (it reads the screen's text), grant draw-over-apps, add a Pangram key, then start
Deckard. A **double tap** on his hat at the left edge calls him, and he judges the post in the middle of
the screen. Holding it lets you circle another one.

**The keys are the user's own**, pasted in on the Keys screen (see *Keys* below). Pangram's is needed to
start him at all. Claude's, or another AI in its place, is needed in every app he has no rules for, and
without either he says so. So that nobody has to paste while trying things out, a **debug** build brings
along `AI_DETECTOR_API_KEY`
(Pangram) and `ANTHROPIC_API_KEY` (Claude) from the environment or `local.properties`, and a key that is
pasted in goes before those. A **release build has no keys in it**, whatever is in `local.properties`:
whoever holds an APK can read what is built into it.

### Checking a change to the looks

**Start with the previews, not with an emulator.** The Android CLI draws them to PNG files with no device and no
IDE, in about ten seconds after an edit. Do this for every change to something that is drawn, and look at the pictures
before saying that it is done:

```
android preview list app
android preview render app --fqn=com.costafotiadis.deckard.mascot.OldManPreviewsKt.Slop --output=<folder>/slop.png
android preview render app --output=<folder> $(android preview list app | sed -n 's/^com\./--fqn=com./p')   # all of them
```

- The name needs the class of the file in it (`OldManPreviewsKt`, `PagePreviewsKt`), as `list` prints it. Put the
  pictures somewhere outside of the repo.
- They are in `app/src/debug`: `mascot/OldManPreviews.kt` has him and his pencil over a made-up post,
  `mascot/GreetingPreviews.kt` his greetings on the setup screen, and
  `ui/PagePreviews.kt` the setup, settings and keys screens. **A new state gets a preview there** along with the code.
- Look at the others that a change can reach as well: by night, in large type, on a small phone, over a long post.
- A preview is one moment. For something that moves, draw a few of them with another `at` (milliseconds into the visit).
- Whatever runs by itself has to hold still in a preview, which is what `LocalInspectionMode` is asked for.
- **What a preview can't show needs a device or an emulator**: the overlay windows and where Android puts them,
  touches and gestures, how smooth something is, and anything about reading another app.
- There are no screenshot tests, on purpose. Roborazzi was tried on 2026-12-25 and works, but keeping its pictures
  up to date is not worth it for a project this small.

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

- A plain started `Service` (no Activity host). It keeps one small window up, his hat at the left edge
  (`mascot/HatView.kt`), and runs one **visit** at a time: calling him, judging what was read, and taking
  everything of his off the screen again (see *A visit* below).
- An overlay service has no lifecycle/decor-view callbacks, so the service implements
  `LifecycleOwner` + `ViewModelStoreOwner` + `SavedStateRegistryOwner` itself, drives its own
  `LifecycleRegistry` to RESUMED, and sets the view-tree owners directly on each overlay view — all
  required for Compose to compose and recompose.
- His hat carries **two gestures**, each with a haptic tick. A **double tap** calls him through `summon()` →
  `readScreenAndJudge()`, and **holding** it opens a page to circle a text on (see *The circle* below). They are
  on the hat and not on the post because Android gives an overlay no way to
  notice a tap in the app beneath without taking it away from that app. It declares no
  `setSystemGestureExclusionRects`: a tap never moves, what moves after a long press is no longer the back
  gesture, and a swipe on the hat is the app's back gesture like anywhere else on the edge. While he wears it,
  the window is empty and lets touches through, but it stays up (next point). An OPPO holds every touch at the edge back for 0.2 s until it knows
  that it is not going back, so `HatView` counts a hold from when the finger came down and not from when it heard of it.
- **A Samsung stops everything that moves in an app none of whose windows can be seen** (COS-659, One UI 9): its
  `Choreographer` leaves out the animation callbacks, which is what Compose waits for, and asks for no new frame once a
  window is back. The hat used to be invisible while he wore it, so there was a moment without any window when a visit
  ended, and it never came back. So one window of ours is always visible, and the hat moves by a clock of its own
  (`HatMotion`), because the screen going off is such a moment too. It only happens some four seconds after the
  app's own screen was left: open that, leave it and wait before trying it. `adb logcat | grep -E 'BBA2|SYSPERF_ACTIVE'` tells.
- Requires the draw-over-apps permission (checked in `onCreate`) and the accessibility service (for the
  text, and for the windows of a visit). Started/stopped from `MainActivity`'s setup screen.
- **He comes back by himself.** Android starts the accessibility service again after a restart of the phone or an
  update of the app, and this one never. So being started leaves a mark on disk (`mascot/DutyStore.kt`), only
  **Stop** takes it away, and `DeckardAccessibilityService.onServiceConnected` starts this service when the mark
  is there and he is not. `stop()` therefore sends an action rather than calling `stopService`: a service that is
  only destroyed cannot tell whether somebody meant it. Sharing text to him starts him too, mark and all.

### The circle — `mascot/CircleOnScreen.kt`

Holding his hat is for a text that is not in the middle of the screen (COS-456). The screen goes darker, and the
finger can go on from the hat in one stroke, or be lifted and then draw a circle or tap.

- **It only aims.** What comes out of it is one point (`whatIsMeant` in `DrawnLine.kt`), and that takes the place of
  the middle of the screen everywhere: `ScreenNodes.middle`, `ScreenText.middle`, `WindowReader.middle`. All of
  the text at that point is judged and not just the words inside the line. Finding the text by what lies inside
  the circle, without asking anybody, was tried on the saved screens and was wrong in a quarter of the loose
  or sloppy ones.
- **Only LinkedIn's rules know it from a double tap** (`ScreenNodes.pointedAt`, COS-645). In the feed a post can have a
  comment under its buttons, in the same entry of the list. In the middle of the screen a short one must not get in the
  way of the post, but circled it is what is meant: then he says it is too thin and leaves the post alone.
- **Reading does not wait for the drawing.** The screen is read and Claude is asked as soon as the hat is held, since
  neither depends on where the text is. `ScreenText.aimed` is what waits. In an app with rules there is nothing
  to ask first, so there it waits before looking for the post. When nobody can find any text, the page goes and he says why.
- **The page takes every touch, so there has to be a way out**: going back, tapping his hat, 15 s of nothing, and
  the app underneath going away, which is what Home does (`readScreenAndJudge` watches for that). It closes with
  the visit it belongs to, however that ends.
- **The back gesture is the trap.** A stroke that begins at the left or right edge goes to Android, and
  exclusion rects only help on 200 dp of each edge. So once the finger is up the window takes the focus: then
  going back closes the page, where before it left the app with the text in it. It must not take it any
  sooner, because the app to read is the one that has the focus.
- **Trying it**: `scripts/deckard circle <x> <y>` holds his hat and taps there. To draw, use `scripts/finger`, tried on
  Costa's phone, or on an emulator its console (`event mouse x y 0 1`): `adb shell input motionevent` gives every move
  a new start time, and Android takes a drag after a hold for the back gesture. The saved screens are scored by
  `scripts/check-picker 0 --pointing`: on 2026-12-24 pointing at the top, the middle and the end of 103
  texts found the right one all but 4 times out of 309, and nothing at all those 4 times.

### A visit — `mascot/` + `pencil/`

From the double tap or the circle until he has gone. He leans in from the edge, climbs up behind the post and reads it over
the top edge, and the pencil follows the lines until the verdict is there. Then he writes it on the post.

- **`Visit` is all there is to know about one**: what has happened so far (found, lost, answered, opened,
  left) and when, in milliseconds since he came. Everything on the screen is drawn from those moments and the
  time (`Stage`, `OldMan`, `MarkedPage`), so a frame is a pure function: a preview can show any moment, and
  `VisitTest` needs no screen. The post can be found and judged sooner than he can climb up to it, so `found`
  and `answered` put off a moment he has not had the time for.
- **What he writes** (`pencil/Marks.kt`): a stroke through what a machine wrote, a tick at what a person wrote,
  a wavy line next to what they wrote together, and *Slop*, *Mixed* or *Human* across the bottom corner. A
  mixture gets a mark for each of its parts, everything else one for the whole text. Under a text of a line or two, such as the title
  of a video, the word goes below it: written across, the stroke through the title made *Stop* of *Slop*. He writes only letters
  that `Lettering.kt` has, so **a new word needs its letters first** (`MarksTest` fails without them).
- **He keeps the rest to himself** until he or the word is tapped: his line, the human share, the full
  analysis, the link, Off you go (`WhatHeSays.kt`). With nothing to write, or no page to write it on, he says it
  right away: a text that was shared with him, a post that has moved, and whatever could not be judged.
- **What covers the screen has to be a window of the accessibility service** (`TrustedWindows`,
  `TYPE_ACCESSIBILITY_OVERLAY`). An ordinary overlay with `FLAG_NOT_TOUCHABLE` is faded to 0.8 by Android 13
  and later, and Android 12 keeps the touches from the app underneath (COS-491). A trusted one is drawn as it
  is and lets every touch through. It also lies over the notification shade, the keyboard and the lock screen,
  so something else coming up over the post counts as the page moving, and the screen turning off ends the
  visit. Without the service he stays at the edge, in a window no bigger than he is.
- **Four windows** (`VisitOnScreen`): that one, with everything drawn in it; an invisible one over him and one
  over the word, to be tapped (`TapTarget`); and one for what he says. A swipe that begins on him or on the word
  never gets to the app, so it is **done again** with a gesture of the accessibility service (`Swipe`).
- **When the page moves the marks go**, because they would be next to other lines. An app says when a list
  has scrolled, but Chrome says something once at the start of a scroll and then nothing, so `ScreenInFront`
  also looks every 400 ms whether the three longest texts at the post are where they were. If he has not
  answered yet he goes back to the edge and says it there.
- **Which line is where** (`accessibility/ReadScreen.kt`): Android gives the box of every letter of a text.
  Chrome looks those up only for a screen reader and gives anybody else the box of the whole paragraph, so
  there the lines are worked out from its height. `PartsOnScreen.kt` then finds each line in Pangram's
  parts by its letters and digits alone, since the judged text was put together from what the app says and
  not from what it draws.
- **However it ends, everything of his comes off the screen**: a visit is one coroutine and its `finally`
  takes the windows down. That is what makes it safe to cover the screen with one nobody can touch.
- **An overlay window must never have no size.** Android stops drawing it, and the last picture drawn stays on
  the screen, over every app, with nothing to tap it away by. It takes one hang of a tenth of a second while
  he leaves. So a window is made invisible or taken down, and never shrunk to nothing. `cmd activity freeze`
  right after *Off you go* makes such a hang on purpose.
- **Looking at it**: `-PmockVerdict=mixed` judges for free (see *Slop detection*), and
  the previews in `OldManPreviews.kt` show it without a device (see *Checking a change to the looks*).
  `uiautomator dump` makes Android switch every accessibility service off while it looks, which ends the visit;
  `dumpsys window windows` leaves him alone.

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
- The choices are hoisted to `MainActivity`, which injects `FindModeStore`, `CheckLimitStore` and `FinderStore`
  and passes them down, because each store is a process-wide singleton that
  is read outside the Activity too: the settings screen is one of two things looking at the same
  value, not the place it lives. The keys go through `KeysViewModel` and another AI through `OtherAiViewModel`,
  because checking one takes a moment that a turn of the phone should not cut short.
- What the screens are written with is in `ui/component/PageScaffolding.kt`: the page is a sky (`DeckardPage`)
  with cards on it (`PageCard`), and he looks over the top of one of them (`withHimBehind`). His eyes follow
  whatever is touched (`mascot/Onlooker.kt`), and he says what is still missing before he can start.
- **Once he is on duty he greets you differently each time the setup screen comes into view** (`mascot/Greeting.kt`,
  COS-672): a line, and an `Act` of a few seconds that ends in a pose he then keeps. They are dealt like cards, so
  all of them come up before any does again. His hat stays blue in every one. `GreetingPreviews.kt` draws each as a strip of moments, a
  tenth of a second apart, which is how to look at a change to one. A new one needs an entry there, one in `Greeting` and a line in `DeckardVoice`.
- **`scripts/deckard` knows about the screens behind the setup screen.** A relaunch resumes the back
  stack where it was left, so `open_setup` goes back up (by the `Back to setup` control that is on both of
  them) before anything taps the setup screen, and `open_settings` taps through before the `mode`
  and `limit` verbs can reach a row. The setup and the settings screen are told apart by a line
  only one of them says (`AI-slop detector`, `How I find the text`) — the door's own title is on both.

### Deckard's look — `design/theme/` + `mascot/Wizard.kt`

The old man's pencil: an old wizard in a pointed hat with a red pencil, whom Costa picked out of a handful of
spikes (COS-495). The others are kept on the branch `claude/project-thread-6cjlf0` for reference.

- **He is drawn in code** (`Wizard.kt`), in units of his own with the point between his eyes at 0, 0, so he can
  be any size and come up from behind any edge. A white rim goes round all of him, which is what makes him stand
  out from whatever app he is over.
- **`Mood` is everything on his face that can move**, so any two moods have every mood between them. The hat
  goes with it: blue until he knows, then red for slop, amber for mixed, green for human, so that the verdict
  can be told from across the room. Those three mean a verdict and nothing else wears them. They and the red
  of the pencil are **drawn, not themed**, the same by day and by night.
- **The rest is the Material scheme** (`Color.kt`, mapped in `Theme.kt`), so stock components inherit it: a card
  is `surface`, what he says over an app is `surfaceContainerLow`, the chips on that are `surfaceContainerHigh`,
  and the blue of his hat is `primary`. The one thing the scheme has no role for is the `Sky` behind the cards,
  a gradient that has stars in it at night; reach it as `MaterialTheme.sky`.
- **One typeface**, Bricolage Grotesque (a variable font in `:design`, OFL), told apart by weight and size only.
  Compose has to be told each weight that is used, in `Type.kt`.
- **The pencil** (`pencil/`): a `HandStroke` is a line with a shake and a pressure, always the same for the same
  seed. `Writing` puts strokes one after another in time and knows where the tip is, so that the pencil can be
  drawn at it. `Grain` takes out what a pencil would have missed on rough paper, which only works on a layer
  that has nothing else on it.
- Nothing is animated for its own sake once he is done: from then on only his eyelids move, and in between no
  frame is drawn. On a phone that is told to do without animations he is simply there, and so are the marks.
- **The launcher icon** (`res/drawable-v24/ic_deckard_launcher_*`, adaptive + monochrome) is him too, looking over
  a page that has his red pencil through it. His shapes and colours in it are copies of the ones in `Wizard.kt`,
  so a change to his face there does not reach it. The one-colour layer is drawn apart, with fewer and bigger
  parts, because a themed icon has only the space between them to tell them apart by.
- The app theme (`Theme.Deckard`) is DayNight so the window behind a dark composition isn't white.

### Copy — `app/res/values/strings.xml` + `:textresource`

Every word the product says is a string resource. Nothing is a Kotlin literal, with four
deliberate exceptions: **the word Pangram has for how sure it is** (`confidence`) is server-authored and
rendered verbatim; the wire tokens in `SlopVerdictMapper`
(`"AI"`/`"Mixed"`/`"Human"`) are protocol, not copy; the names `Pangram` and `Claude`
(`AiProvider.label`) and those of the other services (`KnownAi.label`) are not language; and nobody ever sees
the made-up screen an AI is tried out on (`slop/SampleScreen`). What a
provider says about a request it turned down is passed on in its own words too, in quotation marks.

The resources group by where they're said: `voice_*` (his lines), `mark_*` (what he writes on a page),
`said_*` (the rest of his bubble), `setup_*`, `settings_*`, `keys_*`, and `tap_*` for a screen reader. The
screens speak in the first person too, because he is on all of them. What the Keys screen has to say about a
key does not go through `DeckardVoice`: somebody is there to put something right, so it is in plain words.

- **`mascot/DeckardVoice.kt`** decides *which* line each fact gets; `strings.xml` decides *what* the
  line is. The `when`s are exhaustive over the sealed types, so an unwritten line is a compile error
  rather than a blank bubble.
- **Some facts have a few lines and he says any one of them** (`oneOf`): a human or a mixed verdict, reading a
  screen, an empty account. The pick goes by when the visit began, so he sticks to a line until he has gone.
  Costa wrote those lines himself (2026-12-25), so don't tidy them.
- It returns a **`TextResource`**, not a `String`, because most of what Deckard says is decided away
  from the UI — by `DeckardOverlayService`, by `ShareTextActivity` — and those have no business
  resolving copy. Whoever draws it resolves it: `asString()` in a composition,
  `asString(context)` anywhere else. `ShareTextActivity` is the case that earns the type: a plain
  `Activity` with no composition that still has to speak.
- **`:textresource`** is that type: a `fun interface` over `Resources` with `raw` and `simple`
  factories, vendored and trimmed from
  [dkmarkell/textresource](https://github.com/dkmarkell/textresource) (MIT — see
  `THIRD_PARTY_NOTICES.md`) rather than depended on, because the core is one file. Factory instances
  are backed by private data classes so they have **value equality** — safe in anything that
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
  qualifiers in `di/ScreenTextModule.kt`. It says two things before it is done. `onScreenCaptured` is the moment
  **he may be seen**, and not before: a reader that takes a picture of the screen (none does now, COS-455 may)
  would have him in it. `onPostFound` is where the post is (`TextPlace`), which is known long before all of the
  text is, so he can climb up to it while Claude and Pangram are still busy. On a web page it waits for the rest of
  the page, which is mostly there before Claude's answer and was never more than half a second behind it: Claude can
  name several texts there, and he is to mark the one that is judged (`PageText.place`).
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
       **A text cut short with "Show more"** on a web page sits in a box that is too small for it. What such a
       box hides altogether counts as out of sight (`NodeText.beyond`): Firefox says so the way Android does,
       Chrome only in an extra of the node (`AccessibilityNodeInfo.offscreen`). But of a text that is hidden in
       part, both say that it runs on over the reviews below it. `cutShort()` (`accessibility/CutShort.kt`) has
       it end where the box does, or at the button that lies over the end of it. In Firefox a box that hides
       something says that it scrolls. In Chrome it does not, and most boxes that are too small just let a text
       stick out, so there it takes a sign: a button, something hidden in the same box, or the next thing on
       the page right where the text would go on. Only the `top` and `bottom` of a node change and none goes
       missing, since what Claude picked is found again by counting them.
    2. `postByRules()` (`accessibility/AppRules.kt`) looks for the post without asking anybody, in the
       four apps it knows: **Reddit, LinkedIn, X and Gmail**. In all but the last every post, comment and
       advert is an entry of a scrolling list, so the entry under the middle of the screen is the post.
       Reddit nests its lists: the pager around the page is not one, the post inside an entry that
       scrolls by itself does not split that entry up, and a strip of cards that runs across is no
       part of the entry it sits in.
       What says it is a `ScrollView` is a page and never a list: LinkedIn puts one around the feed
       whenever its bars have made way for it, and with that taken for a list the whole feed was one
       entry. An article there is such a page without a list in it.
       **X** (COS-466) puts what an author wrote in the first of the widest pieces of an entry, and a post that is passed on in
       a narrower one under it, of which it never has more than the start. It has a pager that only says it scrolls
       (`arePagesIn`; the same shape on Reddit is a long post), with a "Show less" button floating in it once a post was opened, and an advert whose box says it can't be seen while its parts can.
       It cuts a post off at 280 letters, which is 30 to 58 words, so nearly all that are long enough to judge come cut short.
       The end of one is a link of its own (`linkToRest`), told from a name or an address by the unbreakable space it starts with
       and not by its words. `DeckardAccessibilityService.openRest` follows that link through Android's `ClickableSpan`, so no
       tap is sent and nothing else can be hit, waits for the text to stop growing (0.6 to 0.8 s in all) and reads the
       window again. It does so before he is seen and only once it is known which post is meant, and the post stays open.
       **A post on a page of its own is hidden** from anybody but a screen reader: X draws it and its node says nothing at all,
       also to a service that listens to everything and calls itself spoken (X 12.55, 2026-12-25). What it goes by is Android's
       explore by touch, and it follows that at once. So with that empty box (`openPostOnX`) closest to the middle, `hear` in the
       service turns explore by touch on, takes the text and its lines, and turns it off again, 0.11 to 0.16 s in all. Everything
       else is still from the read before that, because X describes all of its feed in other words meanwhile. The box says
       nothing again afterwards, so `ScreenInFront` remembers the lines. Three things to know: a finger that is on the
       screen may get lost when it goes on or off (not tried), so it waits for the circle to be drawn; Android ignores the flag for a service that listens
       to no events at all; and it is on for the whole phone, so never leave it on. When X says nothing all the same he says so
       (`ScreenReadFailure.PostHidden`), and does not judge a reply in its place.
       An email in Gmail is a web page inside the app, and a whole conversation is one such page. Who
       each email is from is drawn over it by the app, and that tells one email from the next. A list of
       emails has nothing to judge.
    3. `slop/FindMode`, picked in Settings, says what happens next in those apps. **Rules only** judges
       what the rules found and **never sends anything from them to Claude**, not even a screen the
       rules can make nothing of. **Rules, then Claude** (`RulesAndFinder`, the default, named after whoever is
       asked) has Claude take out what the
       rules left in, and hands Claude the whole screen when they found nothing.
       Claude is asked which pieces are **not** the text (`findExtras`), and never gets to take out one the
       rules are sure of (`RulesPost.certain`), because Haiku drops the end of a long post now and then. On
       Reddit that is everything from the first piece of 20 words to the last, and in a comment every
       sentence. With no piece in doubt it is not asked at all, which is everything on LinkedIn and X: a post there
       is one piece, and how an article is built tells it from the rest. An email does have long pieces that
       are not the text.
       **Claude, take the wheel** (`FinderOnly`, COS-670) leaves the rules out: the reader drops what they found, and
       those apps go the way of every other app below. An inbox goes to Claude as well then. How a screen is read stays
       the same, and so do videos, since there is nothing on that screen to find. Only the rules know how to scroll
       through a long post on Reddit, so of one he judges what is on the screen and says so.
       In those apps, and only in this mode, Claude **thinks first** (`PostQuestion.isHard`), because Costa found it too
       often wrong without. Of 369 answers about the 123 saved screens of apps with rules it got 85% right without
       thinking, in 0.8 s, and 92% with, in 2.5 s and one in ten over 4.5 s, on 2026-12-25. The rules get all of them.
       Medium effort got 94% in 3.2 s, which is within what differs from one run to the next. In the other apps it made nothing
       better. Most of what is left is a screen with its middle between two texts, where it takes the other one. Another
       AI is not told how much to think then, whatever it was found to accept when it was set up.
    4. **Every other app goes to Claude Haiku whole**, whichever mode is on. It gets a numbered list
       with how each piece starts and ends (`PostPickerPrompt`) and answers with what kind of screen it
       is and the numbers of the pieces somebody wrote to be read, held to a JSON schema. It never
       writes the text back, so nothing can be reworded on the way to Pangram, which would bias it
       toward "AI". **The app, not Claude, chooses** the text covering the middle of the screen, from
       where the pieces sit, because with thinking off Haiku cannot judge positions. A web page goes on
       saying what is behind a cookie notice, so Claude names the pieces of the notice too, and text
       behind one that takes up the middle is not judged. His marks stop where a notice lies over the end of a
       text (`TextPlace.notBehind`). The list says which pieces are a button, and those are never a text. A line
       in the prompt to explain that made other screens worse.
    5. **All of the text is judged, and not just the part on the screen** (COS-471). There are two ways to the
       rest, and an app that has neither, or a post that has nothing out of sight, costs no time:
        - **A page that is all there** (`WebPage`): Chrome, Firefox, the emails in Gmail and the articles in
          LinkedIn hand over what is past the edges of the screen too, menus, related articles and comments
          along with it. It is read outward from the middle of the screen while Claude is still answering
          (`WindowReader.readOn`), so it adds nothing to the wait. All that is read then counts as out of sight,
          whatever Chrome says about it: what Claude picked is found again by counting the nodes that are on the
          screen. Which of it is the same text is told from
          how the page is built: the paragraphs of a text sit side by side in one box and what goes around it
          sits in others. A second question to Claude was tried on 90 pages, took longer and did worse. With
          several texts on the screen the next name or button is where one ends, and so is a short line or a
          link on a line of its own. The exception is **what somebody typed into a box** (`Box.lines`): a site
          shows that as text with line breaks right in one box, where its own words are in paragraphs or boxes
          next to it. So all from the first to the last sentence in there is one text, with the titles, links
          and verses in between, which is what half of the reviews on Goodreads need (COS-544). A question, an
          answer or a comment is told from the rest of its page by saying who wrote it and when, as the ones
          next to it do (`findPosts`). With several of those, the one that the middle of the screen is in wins
          over what Claude named next to it (`ofPostInTheMiddle`), also when all it shows there is a picture or
          its tags. What Claude calls a notice stays out along with the rest of its box, such as
          Wikipedia's request to donate. Firefox says less than Chrome: a link has no address, plain boxes
          are left out, and a heading is one only in the words that are read out (`roleOf`).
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
          down, and after 12 seconds it gives up (COS-506). What is on the screen is judged then
          (`ScreenReadResult.Text.isPart`), and he says without being asked that it was not the whole post.
- **Whoever is asked is called the finder** (`slop/Finder`), and everything here that says Claude goes for
  another AI as well (see *Another AI* below). `ChosenPostPicker` passes a question on to whichever is in force.
- **On YouTube what counts is what is said in the video** (COS-459), and neither the rules nor Claude have a say in that. `videoScreen()`
  (`accessibility/VideoScreen.kt`) knows the page of a video, its description and its transcript by how they are built, since YouTube names none of its views.
  `ScriptReader` opens the one from the other, goes through the transcript and closes what it opened, all under a `Still` that starts below the
  video, which goes on playing. What makes that hard:
    - Only the four or five lines on the screen are there. Each comes whole, after when it is said ("1 minute, 7 seconds").
    - **The list goes back to the line that is being said whenever a new one is**, also when it was scrolled by a service. Only a finger
      makes it stay (`hold`), and only while that line is out of sight. "Sync to video" is there exactly as long as it stays.
    - A step goes on by all of the list, so what is there after it need not have a line in common with what was before. That is why
      the lines are read **while it moves** as well. Waiting for it to stop made it slower and lost lines.
    - It says that it ends only a moment after it got there, so the last look at it counts even when nothing moved.
    - Near the start it is taken back by a finger and in small steps. Further than its start, an older YouTube closes the panel.
    - The button to the transcript can come later than the rest of the description, so that is gone over twice before he says there is none. It is
      known by its name, in any language that has something like "transcri" or "transkri" in it. Others are not found (COS-666).
    - A panel is closed by its own button. Going back would close what he says, when that is open.
    - The window lives on in a corner when somebody goes home, so `isInUse` is what tells that they left.
    - `uiautomator dump`, and with it `scripts/deckard dismiss`, switches the service off, and then the transcript stays open. A finger on
      *Off you go* does not.
- It reads 200 words a second and more, up to the limit in the settings and for 25 seconds at most. A whole video of 18 minutes takes 17 to
  22 seconds. When there is more, he says that it was not all of it. **YouTube's own API gives captions only to whoever owns the
  video**, and fetching them some other way is against its terms and gets blocked. On 2026-12-25 Pangram got 6 of 6 captions right, by AI and
  by people, with and without punctuation, for 60 cents.
- **`scripts/check-picker` scores all of this** on 299 saved screens, by running the app's own
  code on them (`SavedScreensTest`) and asking Claude three times about each: 298 came out right
  every time on 2026-12-25, half of the answers in under 0.7 s, for under ten cents. On the ones
  that are cut short it checks where the marks go as well (`seen`). **Run it after touching a
  prompt, a rule or `ScreenText.kt`.** A prompt tried through Claude Code instead looks fine when it is
  not. Its answers differ a little from one time to the next, so before blaming a change for a screen that
  is wrong once in three times, ask about it on `main` as well. A few more words in the prompt for one kind
  of page made several others worse, which is why notices are dealt with in the code. The screens are other
  people's posts, so they are gitignored and only in Costa's main checkout; the ones that need no Claude
  also run with the unit tests there, and CI skips them.
- A browser works out what a page says only once somebody asks, so `readWindow()` keeps asking until
  the page is no longer one big empty box, for five seconds at most. Chrome's is a plain frame like the one
  Google Maps leaves over its screen once it has asked somebody to sign in, and what tells them apart is that
  only a page takes keys (COS-550). The service empties its node cache before every read:
  it listens to events only while it scrolls a list and while he is at a post, so nothing else would tell it
  that the screen has changed. Gmail leaves the body of an email out until it is scrolled, and hands it over when
  asked for that view by its id.
- **Some apps hand over nothing**, and no prompt can fix that; it takes a screenshot (COS-455). **Some only say more to a
  service that listens for events.** This one mostly doesn't, and to it YouTube leaves out the title of a video and what is in the
  comments. While he is at a post it does listen, and then YouTube has all of that and calls more things a button. So a screen can look one
  way on the first double tap and another on the second. Whether other apps do the same has not been tried (COS-665). X goes by
  explore by touch instead (see above), so try that too before calling an app closed.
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
- **To try Pangram and Claude without real keys**, put a small server on the machine, point the two addresses in
  `NetworkModule` at `http://10.0.2.2:<port>/` in a copy of the repo with cleartext allowed, and have the
  answer depend on the key. Never type a real key into anything to test it.

### Another AI — `keys/OtherAi*.kt` + `slop/OtherPostPicker.kt`

Any AI that takes questions the way OpenAI does (`POST …/chat/completions`) can find the post in place of
Claude (COS-499). Claude stays the default, and with nothing else set up no screen says otherwise.

- **There is one format and no code for any one service.** `KnownAi` is a list of addresses to save somebody the
  typing, and nothing goes by it. `AiAddress.from` makes up for what is left out of an address or copied along.
- **What differs is what each of them refuses**, and that is found out by asking: `OtherAiChecker` goes through
  `Manner.ALL` (the JSON schema, any JSON or neither; no thinking, little of it or no word about it) until one
  gets an answer, and that manner is saved with the AI. By what their docs said on 2026-12-24, OpenAI and Google turn
  down an effort a model does not have, DeepSeek knows no schema, and Groq takes one with some models only. That is also why
  the shape is described in the prompt as well, and why no limit on the length or temperature is sent.
- **An AI is only kept once it has found the post on `SampleScreen`**, asked by the same code as on a real
  screen. That is a low bar, which the stand-in clears by counting words. `scripts/check-picker` is the real one.
- **When it does not answer, nobody else is asked**, and he says so. Whoever set up an AI at home may have done it
  to keep their screen from going anywhere else.
- `OtherAiStore` keeps it all in one file, with the key locked the way `ApiKeyStore` does it, so that **a key can't
  end up with another address**. The form reuses the saved key only for the same scheme, host and port
  (`isSameServiceAs`), and a key of Claude's is refused anywhere but at Claude.
- **Addresses without encryption work at home and nowhere else.** The network security config can't name a range,
  so it allows them all, and `HomeOnlyInTheClear` goes by the address that is really connected to. It is a
  network interceptor, so nothing has been sent by then. The client for this follows no redirects, and the one for
  Pangram and Claude does no plain HTTP at all.
- **With `targetSdk` 37, reaching a computer at home takes a permission** (`ACCESS_LOCAL_NETWORK`), which he would
  have to ask for. Up to 36 it comes with `INTERNET`, and Android says not to declare it yet.
- **`scripts/stand-in-ai` is an AI service that is none**, for trying all of it on an emulator at
  `http://10.0.2.2:11499/v1`. Its models are awkward in the ways the real ones are.
- `scripts/check-picker --address … --model … --key-from <name in local.properties>` scores any of them on the saved
  screens. Claude itself, asked this way at `api.anthropic.com` once about each, got 276 of 279 right and took twice as long, since
  that address does not let it be told not to think. **No other company's AI has been tried yet**, which is what
  `keys_other_new` and the README tell people. Change both when one has.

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
  pangram-4's 4.0, and 4.2 by now) — so the app and the site (`blog/scripts/pangram.mjs`, which pins the same model)
  would judge the same passage with two different detectors and disagree. `detect()` checks
  `GET /models` once per key before the first submission, so a key without access fails by name
  rather than with an opaque HTTP error mid-detection. `SlopDetectionContractTest`'s fixtures are
  real pangram-4 payloads and assert `version` 4.0 or 4.2; `AiDetectorRepositoryTest` asserts the request
  carries the model at all, which is the regression nothing else would catch.
- **A submitted check is paid for, so it is not dropped lightly.** A poll that fails in a way that may
  pass (no connection, 408, 429, 5xx) is asked again with a growing pause, up to five in a row. A
  check that ends without an answer, or is cancelled by the next double tap, stays in `unanswered`,
  and the next check of the same text on the same key picks it up instead of submitting it again. That
  lasts as long as the process does.
- **Seeing a verdict without spending a Pangram call** (Pangram bills ~5¢ per 100 words):
  `./gradlew :app:installDebug -PmockVerdict=ai|assisted|human|mixed` gives a canned verdict
  instead of calling out. The property lands in `BuildConfig.MOCK_VERDICT` — `off` in `defaultConfig`
  and overridden only in the **debug** build type, so a release build ignores the flag entirely.
  `AiDetectorRepository.mockedDetection` returns an *API* payload, not a domain verdict, so the real
  `SlopVerdictMapper` still derives the label and the mock can't disagree with the app. `mixed` is
  the one with parts, one of each kind (a verdict with one label has nothing to tell apart, and gets one
  mark). A build with a canned verdict needs no Pangram key and never asks for one.
- `slop/DetectSlopUseCase` is the **domain → UI** seam the overlay calls (never the repository
  directly): it returns a `slop/SlopCheck` (`Judged(mascot/UiSlopVerdict)` / `NotEnoughText` /
  `Failed(why)`). It gates on `MIN_WORDS_TO_DETECT` (50, in `slop/WordCount.kt`) — text below the
  threshold returns `NotEnoughText` without hitting Pangram (50 is Pangram's own floor, the same one
  the site's `scripts/pangram.mjs` enforces) — then maps `repository.detect(text)` → `it.toUi()`. For what
  he says about it, it requests a public dashboard link (`publicDashboardLink = true`) and the
  mapper derives `version`, `wordCount`, overall `confidence` (from the longest `window`), and the three-way
  `label`. The `parts` are Pangram's windows with the text and the label of each, which is what a mixture is
  marked by.
- **How much one check may cost is the user's to pick** (`slop/CheckLimit`, in Settings): 1,000,
  5,000 or 10,000 words, or no limit. It is there for the really big texts, not to save on everyday
  ones, so the default is 5,000, $2.50 at most and well over a long blog post (Costa, 2026-12-23).
  `DetectSlopUseCase` sends only the start of anything longer, and `UiSlopVerdict.cutFrom` has him
  say how much that was of the whole. It sits in the use case so that a double tap and shared
  text both go by it.
- **The verdict is three-way, not a boolean.** `slop/SlopLabel` (`AI` / `ASSISTED` / `HUMAN`) is
  read straight off Pangram's own overall call — `prediction_short` is `AI` / `Mixed` / `Human`,
  and `Mixed` is the middle. It rides through `DomainSlopVerdict.label` → `UiSlopVerdict.label` and
  picks his mood, his hat, the marks and the word; a response missing `prediction_short` falls back to the
  largest of the three fractions. Collapsing this to `isAi` early was the old bug: a half-written passage
  was called wholly machine-written.
- He says **the human share, always**, labelled as such — the same figure the site's Pangram badge uses
  (`blog/src/lib/pangram.ts`). Pangram's own `headline` is not shown: next to his word it was a second opinion
  from the same doctor.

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
`:app:testDebugUnitTest`, `:app:lintDebug`). End to end today: a double tap on his hat, or a circle round a text → **the screen's
text** → **rules, Claude or another AI find the post** → he climbs up behind it → **Pangram detection** → he **marks the
post** with his pencil, and says the rest when he is tapped.

Done: the API→domain→UI wiring (`AiDetectorRepository` + `DetectSlopUseCase`, base URL/auth in
`NetworkModule`), the keys everybody brings themselves (see *Keys* above), the old man and his pencil (see
*A visit* and *Deckard's look* above), the settings screen and the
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
nothing ever collected, in a product whose only surface is an overlay with no Activity at all), the
on-device model with the two readers that photographed the screen for it (see `notes/on-device-model.md`), and
the look before the old man's (COS-495): the emoji on a plate, the stamped report card, and the four screenshot
effects with their picker.

**What's left is on the board, not in this file.** See below.

## Board

This repo is the Linear project **deckard** on Costa's board, which is private. The `board` skill has
the commands. Issues for this repo carry that project and one area label (`android`).

**All future work lives there, not in this file.** No TODO sections, no roadmaps, no "next session"
lists on disk — a plan is an issue's description, a roadmap is issues in the project. Follow-ups (a
deferred fix, a check that waits on something external, a TODO you were about to write down) become
an issue before the session ends, and the closing message names it. A note in this file is not a
substitute.
