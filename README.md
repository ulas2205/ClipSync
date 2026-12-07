<p align="center"><img src="icon-512.png" width="128" alt="ClipSync logo"></p>

# ClipSync (PC <-> Phone)

Clipboard and file sync between your PC and Android phone over your local network — no cloud, no account.

By **Ulaş Çavuşoğlu** ([@ulas2205](https://github.com/ulas2205))

## Download

- Android APK: [clip-sync.apk (v1.0)](https://github.com/ulas2205/ClipSync/releases/download/v1.0/clip-sync.apk)
- PC app: [ClipSyncPc.exe (v1.0)](https://github.com/ulas2205/ClipSync/releases/download/v1.0/ClipSyncPc.exe)

## Folders (fixed)

- PC: `C:\Pano`
- Phone: `/sdcard/Pano` (top-level folder)

File transfers happen between these two folders. For downloads to be written to `/sdcard/Pano` on the phone, "all files access" must be enabled in the app (its button opens the system settings screen; already granted on the author's phone). Without it, downloads fall back to `Download/Pano`.

## PC side

- Run: `pc\ClipSyncPc.exe` (runs in the system tray)
- Build: `powershell -ExecutionPolicy Bypass -File pc\build-pc.ps1`
- Listening port: `8765` (fixed)
- Token: `ulas-pano` — to change it, put a `token.txt` next to the exe with the token on the first line.
- Clipboard changes on the PC sync automatically; text arriving from the phone is copied to the PC clipboard and a tray notification is shown.
- Tray menu: Show status / Open shared folder / Start at logon / Exit
- Log: `pc\clip-sync.log`

## Phone side

- APK: `android\build\clip-sync.apk`
- Build: `powershell -ExecutionPolicy Bypass -File android\build.ps1`
- Screen is minimal: only **Start sync / Stop sync** and a status line. PC settings are stored and used in the background (no fields shown on screen).
- While sync is on, text copied on either side goes to the other side automatically — no send button needed.
- Sharing text or files to "ClipSync" from any app sends the text to the PC clipboard and the file to the `C:\Pano` folder.

## Notes

- Clipboard sync is for text; files travel their own path.
- There is no file size limit: transfers are streamed.
- While sync is on, the `C:\Pano` folder and the phone's `Pano` folder stay in sync automatically (added/changed files; deletions are not propagated).
- Progress: a bar on the phone screen while the app is open, percentage in the notification when it is closed, and a transfer window on the PC.
- Android restricts clipboard reading for background apps. So text copied on the phone reaches the PC when the app is opened (automatic) or via the share sheet; receiving from the PC works in the background.
- Both devices use static IPs on the home LAN. The PC app only talks over the LAN and never reaches the internet.

## Verified (2026-12-05)

- PC clipboard -> phone clipboard (button and background service)
- Phone clipboard/text -> PC clipboard (share flow)
- `C:\Pano` -> phone `/sdcard/Pano` file download

## Support

If this app is useful to you, you can buy me a coffee:

<p><img src="assets/bitcoin-512.png" width="48" alt="Bitcoin logo"> <b>Bitcoin (BTC):</b></p>

```
bc1qwldk2dzlvxc6xqyvtxqz6ade90srvlxkvxfazs
```

**IBAN (bank transfer):**

```
TR22 0003 2000 0000 0090 2780 07
Ulaş Çavuşoğlu
```
