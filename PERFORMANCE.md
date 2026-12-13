# Android TV performance test

The target is a 16.7 ms frame budget on a 60 Hz device. Measure on the actual
box and display mode. Emulator debug runs can reveal regressions but cannot
establish BuzzTV frame rate or smoothness.

Use a dedicated test box with permission. Never downgrade the user's production
installation or clear its data. Compare the same catalogue, device, HDMI mode,
resolution, network, thermal conditions and power settings. Record firmware,
available RAM, refresh rate and enabled effects. Test both cold and warm artwork.
Use the same build type and signing identity on each run.

1. Select a single approved device with ANDROID_SERIAL. Start on Home with
   focus on the Home rail entry. Wait eight seconds after launch.
2. Clear only the app's graphics counters, run three rail cycles and record
   the frame summary and memory. The following commands reproduce the emulator
   navigation sequence. Verify the screen visits Search, Library and Profile
   on each cycle. Direction codes 20 and 19 move down and up. Code 23 selects.

```sh
adb shell dumpsys gfxinfo app.nekodrama reset
adb shell 'for i in 1 2 3; do for k in 20 20 20 19 19 19; do input keyevent $k 23; sleep 0.4; done; done'
adb shell dumpsys gfxinfo app.nekodrama
adb shell dumpsys meminfo app.nekodrama
```

3. Repeat at least five times per configuration. Report median and range for
   frame-time percentiles and janky frame percentages, total frames, memory PSS
   and launch time separately. Do not infer FPS by dividing frames by wall time
   because the test includes idle periods.
4. With the physical remote, navigate 20 posters horizontally, alternate shelves,
   open and back out of details, move through Search and return from Settings.
   Record missed presses, focus restoration, clipping and input delay.
5. Repeat with reduced effects off and on. If stalls persist, capture a short
   Android Studio system trace on a fixture profile. Inspect main and render
   thread stalls, decoding, garbage collection and memory pressure. Keep raw
   traces private. Do not enter credentials during profiling.
