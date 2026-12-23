# The on-device model, and why it is gone

Until December 2026 Deckard could read a screen with a model on the phone: it photographed the display and had
a Gemma build copy the post out of the picture, through Google's LiteRT-LM. It was too slow to use while
scrolling, so the text now comes from the app in front (`e34dd2e`), and after that nothing used the model any
more. It was taken out before the first release, because its native code was 52 MB of a 59 MB APK.

**`2c5d6fa` is the last commit that has it.** Look there for `llm/LlmEngine.kt`, `slop/OcrScreenTextReader.kt`,
`accessibility/ScreenshotCapturer.kt` and the prompt in `llm/OcrPrompt.kt`.

What it took to get it running, in case something like it comes back:

- **The GPU needs `<uses-native-library>` in the manifest.** The GPU delegate is OpenCL, and since Android 12 an
  app can't load the vendor's `libOpenCL.so` unless it says so (`libOpenCL.so`, `libvndksupport.so`,
  `libcdsprpc.so` and `libedgetpu_litert.so`, all `required="false"`). Without it the GPU fails with nothing but
  `INTERNAL`, and the model quietly runs on the CPU, about ten times slower. This was the hardest bug in the
  project.
- **LiteRT-LM was pinned to 0.11.0.** 0.12.0 made the GPU worse for these Gemma builds. 0.11.0 is what AI Edge
  Gallery used, the app it was compared with.
- **Starting the engine takes seconds**, so it ran in `@ApplicationCoroutineScope` and `engineOrNull()` gave null
  until it was up.
- **`EngineConfig`**: set `maxNumTokens` (the size of the KV cache), leave `cacheDir` null (the GPU's weight cache
  then lands next to the model), and for the multimodal Gemma on the GPU set `visionBackend = GPU` and
  `audioBackend = CPU`. The order tried was GPU, CPU, NPU. These Gemma builds don't support the NPU.
- **The model is a file of 2.4 to 3.5 GB** that had to be pushed to
  `/sdcard/Android/data/<applicationId>/files/models/` over adb. `Android/data` can't be written to with a trailing
  slash if `models/` isn't there yet, so make the folder first and push to a full file name.
