---
name: watch-video
description: Review a video (local file or direct media URL) by turning it into frame contact sheets and a spectrogram, then reading the images. Use when the user gives a video to learn animation or behaviour from.
---
1. Get the file: a path in the repo/sandbox, or a direct media URL (mp4/webm/gif) via `curl -L -o /tmp/scratch/v.mp4 <url>`. Do NOT try to bypass download blocks (YouTube returns 403 here); ask the user to upload the file instead.
2. Run `python3 -I tools/video_to_sheet.py <video> /tmp/scratch/vsheet 24 4` (increase frames, or pass a trimmed clip, for fast actions; `ffmpeg -ss S -t D -i in.mp4 clip.mp4` trims).
3. Read `/tmp/scratch/vsheet/sheet_*.png` (and `spectrogram.png` for audio level). Describe poses by timestamp, then apply to `XenoModel.pose(...)`.
