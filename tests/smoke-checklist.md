# kkAI 2.7.5 Android acceptance

- Clean start: three native tabs, 消息 selected; tap and horizontal swipe; dark/light restarts. Check for updates in the background without making a model request. Offline startup stays usable.
- Drag the glass selection across all tabs, release and cancel. Check the list and navigation labels stay legible while scrolling at 320 dp in light and dark modes.
- With a newer signed feed, inspect the startup dialog. Ignore once, restart and check that the same version stays hidden. Manual update should still find it. A subsequent version should prompt again. Test download error and retry.
- Long press an AI reply and choose image or video. A user message must have neither option. Check that only preceding text and the selected reply go to the configured chat model. Exclude attachments and unrelated chats. Edit the prompt, retry and return to chat.
- With a short viewport, check that the Generate button stays accessible. Confirm generation and inspect that the media request contains only the final prompt and optional model ID.
- Create/edit/save a persona, ensure 00001 and then 00002, inspect both entry paths to details, and cancel the destructive action once.
- Model select with mock /v1/models, text send with mock /v1/chat/completions, AI persona returns valid JSON, opening three suggestions leaves transcript unchanged until explicit send.
- Edit and regenerate the first of two rounds and preserve the later reply. Delete AI alone; withdraw a user and its paired reply. Relaunch and confirm saved transcript.
- Add file/photo through system picker; preview the imported attachment; image reaches mock in image_url part and text reaches text part. App's own attachment URIs are read-only unless it's a delegated temporary camera output.
- Check same version and a newer local feed. Invalid hash and invalid signer never invoke installer; successful verification leaves final install to Android and the user.
- Dark theme and wallpaper have legible titles, input, menus and text; animation disabled when Android disables animator.

