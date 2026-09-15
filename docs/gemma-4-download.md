# Downloading Gemma 4 from inside the app

COS-272. Gemini Nano is closed (`gemini-nano-speed.md`): decode-bound at 22 tokens a second, and
whether AICore ever serves Gemma 4 depends on the device and Google's eligibility list. The other
local path is the one that already works, the LiteRT-LM engine over a `.litertlm` in the app's
`models/` dir, and its only problem is that the file gets there by `adb push`. This is what it
would take for the app to fetch it itself, read off AI Edge Gallery (open source,
https://github.com/google-ai-edge/gallery) and off Hugging Face directly.

## The short version

It is viable and cheaper than expected. The Gemma 4 mobile builds are on Hugging Face under
`litert-community`, **not gated**, **Apache-2.0**, served with `Range` support off a CDN, and
Gallery pins the same LiteRT-LM (0.11.0) this repo does. The build is a resumable HTTP download
into the directory `LlmEngine` already scans, a setup-screen row for it, and a free-space check.
No account, no token, no terms click-through, no self-hosting needed.

## Which build

Gallery's current allowlist (`model_allowlists/1_0_19.json`) lists two Gemma 4 mobile builds:

| Name | Hugging Face repo | File | Size | Min device RAM |
|---|---|---|---|---|
| Gemma-4-E2B-it | `litert-community/gemma-4-E2B-it-litert-lm` | `gemma-4-E2B-it.litertlm` | 2.59 GB | 8 GB |
| Gemma-4-E4B-it | `litert-community/gemma-4-E4B-it-litert-lm` | `gemma-4-E4B-it.litertlm` | 3.66 GB | 12 GB |

Both take image input, both run vision on GPU (`visionAccelerator: gpu`), both carry the
`speculative_decoding` capability (see *Speed* below). E4B is the one the talk slides push today,
so the engine is known to load it. The verbatim rule from the Nano write-up still applies: a
smaller model is a worse copier, and E2B is the pick only if it transcribes as faithfully. That is
a measurement on the device, not a decision this doc can make; the download flow should be able to
fetch either, and the choice can start as a constant.

Gallery pins each file to a commit hash and builds the URL as
`https://huggingface.co/<repo>/resolve/<commit>/<file>?download=true`, and lists a newer commit
under `updatableModelFiles` when the file has been refreshed in place. The current pins in the
allowlist are `7fa1d784…` for E2B (2,583,085,056 bytes) and `9695417f…` for E4B; `main` on E2B is
already ahead of that (`b3ca0d2f…`, 2,588,147,712 bytes), so pinning matters: a file that changes
under a fixed name is one a resumed download would corrupt.

## Where it is hosted, and whether we can use it

Checked on 16 September 2026 against the Hugging Face API and with anonymous `curl`:

- `gated: false` on both litert-community repos and on the base `google/gemma-4-E2B-it`. An
  anonymous request for the file returns a 302 to `cdn.hf.co` and the CDN answers a `Range`
  request with 206 and a `Content-Range`. No login, no token, no terms page.
- Licence tag on all three repos is **`apache-2.0`**, not the Gemma Terms of Use that gated the
  Gemma 3 generation. That is the change that makes this easy: the earlier `google/gemma-3n-*`
  repos needed a Hugging Face account and a click-through, which is why Gallery carries an OAuth
  client (`ProjectConfig.kt`, AppAuth) and a custom-tab agreement flow for a 403.
- Self-hosting is therefore *allowed* under Apache-2.0 but *unnecessary*. Hugging Face's CDN is
  faster and more reliable than anything on the site, and the E2B repo shows 1.1M downloads, so it
  is not a link that goes away. Hosting our own copy would only buy insulation against a future
  re-gating, and a pinned commit URL already protects against a silent replacement. Not worth a
  bucket.

The pins should be re-checked when bumping: the API's `sha` field gives `main`, and
`X-Repo-Commit` and `X-Linked-Size` on a `HEAD` of the resolve URL give the file's commit and size
without downloading it.

## How Gallery does it

`worker/DownloadWorker.kt` in the Gallery Android app, plain `HttpURLConnection` inside a
WorkManager `CoroutineWorker`:

- Writes to a `.tmp` next to the final name, and on retry sends `Range: bytes=<size>-` with
  `Accept-Encoding: identity`, accepting either 200 (start over) or 206 (append). Renames on
  completion. This is what makes a 2.6 GB download survive a dropped connection.
- Runs as a foreground worker (`setForeground` with a progress notification), so the download
  keeps going with the app backgrounded, and reports progress through WorkManager's `Progress`.
- Stores under `context.filesDir` rather than external storage, with a comment that external
  storage's FUSE layer breaks DMA mapping for the GPU delegate. `LlmEngine` here loads from
  `getExternalFilesDir("models")` and GPU works on the Magic V5, so that is a claim to test rather
  than follow blindly; internal storage does have the advantage that a file manager cannot delete it.
- Sends `Authorization: Bearer <token>` only when it has one. For an ungated Apache-2.0 repo it
  never needs to.
- The allowlist itself is fetched from GitHub raw at runtime, so Gallery can add models without a
  release. For one model in one app, a constant is fine.

## Speed

The E2B model card, LiteRT-LM on a Galaxy S26 Ultra:

| Backend | Prefill tok/s | Decode tok/s | Decode with speculative decoding |
|---|---|---|---|
| GPU | 3,808 | 52 | 67 to 92, task-dependent |
| CPU | 557 | 47 | 36 to 48 |

Against Nano's 22 tokens a second that is the 2 to 4× the Nano write-up said was the one lever
left, before speculative decoding. Two caveats: those are a flagship's numbers and the Magic V5 is
its own device; and the model card's "speculative decoding" is Gemma 4's built-in multi-token
prediction, which Gallery turns on through `ExperimentalFlags.enableSpeculativeDecoding` before
`Engine(config)` and checks first with `Capabilities(modelPath).hasSpeculativeDecodingSupport()`.
Both exist in the 0.11.0 AAR this repo pins (`ExperimentalFlags.class` is in its `classes.jar`),
so it is a one-line experiment, and a separate one from the download.

## What the build is

1. A `ModelDownload` (or similar) in `llm/` that owns the pinned URL, file name, byte size and
   commit for the chosen build, downloads to `<models>/<name>.litertlm.part` with `Range` resume
   and a foreground notification, verifies the final length against the pinned size, and renames
   into place. `LlmEngine` then finds it on the next warm-up with no change. OkHttp is already a
   dependency; WorkManager is not, and is worth adding for the foreground notification and the
   retry-across-process-death that a 2.6 GB file needs.
2. A row on the setup screen, between the permissions and *Start Deckard*: the size, a free-space
   check against `StatFs` before starting, progress while it runs, and the "no eyes yet" state
   Deckard already has for the no-model case pointing at it.
3. Wi-Fi only by default, since 2.6 GB on mobile data is a bill.
4. Not in scope: a model picker, updating a downloaded model, Hugging Face login. E2B vs E4B is a
   constant until the transcription comparison says otherwise.
