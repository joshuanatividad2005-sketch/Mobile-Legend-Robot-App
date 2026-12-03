# Robot Controller 2.0 (Android app)

Drive the ESP32-S3 robot, see its camera, hear its microphone, talk through its speaker, play recorded clips and move the claw,
from anywhere with internet.

Screen, top to bottom:
1. **DATA / CAMERA** toggle, online status, settings
2. **Mode**: Manual / Line / Obstacle, and the red **STOP**
3. **Controls**: joystick + speed (Manual) or START/STOP (Line, Obstacle), and the **claw** (slider, OPEN, CLOSE)
4. **Audio**: **LISTEN** (robot microphone), **MIC ON/OFF** (your phone's microphone to the robot's speaker), **CLIPS** (recorded sounds)
5. **Text data**: a plain-language "right now" summary, ultrasonic distance, the 5 line sensors (pin HIGH/LOW and what it means),
   servo scan, claw, robot info, connections, and an event log. With CAMERA on, the camera picture shows here instead.

## Build the APK

### Option A: GitHub (nothing to install, recommended)
1. On github.com, click **+ > New repository**. Name it e.g. `robot-app`. Choose **Private** (keeps your settings private).
2. Click **uploading an existing file**. Unzip `RobotController.zip` on your computer, open the `RobotController` folder,
   select **everything inside it** (including the `.github` folder; on Windows turn on View > Hidden items) and drag it into the page.
   Click **Commit changes**.
3. Open the **Actions** tab. "Build APK" starts by itself (if not: click it, then **Run workflow**). Wait about 3-5 minutes for the green tick.
4. Click the finished run, scroll down to **Artifacts**, download **RobotController-apk**, unzip it: `app-debug.apk`.

### Option B: Android Studio
File > Open > the `RobotController` folder > wait for Gradle sync > Build > Build App Bundle(s) / APK(s) > **Build APK(s)** > "locate".

### Install on a phone
Send `app-debug.apk` to the phone (Messenger, Google Drive, USB, ...), open it, allow **Install unknown apps** when Android asks.
Android 8.0 or newer.

## Use it from anywhere / share it with friends
- Driving, modes, claw and all the data go through Firebase: they work on any network right away.
- Video, the robot's microphone, talking and clips go through the relay server: open **Settings** and enter the **robot key**
  (the `VIEW_KEY` from Render). The first start asks for it.
- To share: send your friends the same APK and the robot key. Or put the key in `DEFAULT_VIEW_KEY` at the top of the script in
  `app/src/main/assets/index.html` before you build, so nobody has to type it. Only do that in a **private** GitHub repository.
- Anyone with the APK and the key can control the robot, so only share it with people you trust.
- The first video after a while can take about a minute: the free Render server is waking up.

## Robot side (needed for the new buttons)
| Feature | Board | Wiring | Sketch |
|---|---|---|---|
| Claw | main robot board | servo signal GPIO 10, red 5 V (separate supply), brown GND | `esp32s3_robot_v2.ino` |
| Robot microphone | camera board | INMP441: SCK 41, WS 42, SD 14, L/R GND, VDD 3V3 | `esp32s3_ov3660_camera_v2.ino` |
| Speaker (talk + clips) | camera board | MAX98357A: BCLK 21, LRC 47, DIN 1, VIN 5 V, GND; speaker on + / - | `esp32s3_ov3660_camera_v2.ino` |
| Clips | camera board | microSD card (FAT32) in the board's slot, folder `clips`, files like `hello.wav` | same |
| Relay | Render | replace `server.js` in the robot-relay repository | `server.js` |

Clips: WAV, 16-bit, mono, 16000 Hz is best (Audacity: Tracks > Resample 16000, File > Export > WAV, Signed 16-bit PCM).
Other sample rates work too. A clip named `startup.wav` plays when the camera board starts.

## Safety
- Letting go of the joystick stops the wheels. While you hold it, the app sends a heartbeat; if the robot hears nothing for
  1.5 s (your phone lost internet, the app crashed) it stops by itself.
- If the app goes to the background while driving, it sends a stop, turns your microphone off and stops listening.
- Line and Obstacle mode keep running when the phone is locked (the robot drives itself). Press STOP to end them.

## Firebase / relay paths
- writes `/robot/command`: `mode`, `run`, `left`, `right` (-255..255), `hb` (heartbeat), `claw` (0 open .. 100 closed)
- reads `/robot/status`: `mode`, `running`, `state`, `sensors` (fl l c r fr), `dist` (f l r), `lineIsHigh`, `detected`, `claw`, `rssi`, `ip`, `lastSeen`
- relay (all `?key=VIEW_KEY`): `/stream` video, `/listen.pcm` robot microphone, `/talk` your voice, `/say?clip=` play a clip, `/clips` list, `/status`

## Changing the screen
Everything you see is in `app/src/main/assets/index.html` (HTML + CSS + JavaScript). Edit it, then build again.
