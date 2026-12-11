# kkAI 1.0.0 Android acceptance

- Clean start: three native tabs, 消息 selected; tap and horizontal swipe; dark/light restarts. No network requests on automatic launch.
- Create/edit/save a persona, ensure 00001 and then 00002, inspect both entry paths to details, and cancel the destructive action once.
- Model select with mock /v1/models, text send with mock /v1/chat/completions, AI persona returns valid JSON, opening three suggestions leaves transcript unchanged until explicit send.
- Edit and regenerate the first of two rounds and preserve the later reply. Delete AI alone; withdraw a user and its paired reply. Relaunch and confirm saved transcript.
- Add file/photo through system picker; preview the imported attachment; image reaches mock in image_url part and text reaches text part. App's own attachment URIs are read-only unless it's a delegated temporary camera output.
- Check same version and a newer local feed. Invalid hash and invalid signer never invoke installer; successful verification leaves final install to Android and the user.
- Dark theme and wallpaper have legible titles, input, menus and text; animation disabled when Android disables animator.

