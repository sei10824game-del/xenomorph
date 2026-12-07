"""Makes a video readable for me: contact sheets of evenly spaced frames (+ optional audio spectrogram).
Usage: python3 -I tools/video_to_sheet.py <video> <outdir> [frames=24] [cols=4]
Then ask me to Read <outdir>/sheet_*.png (and spectrogram.png)."""
import subprocess, sys, os, glob
from PIL import Image, ImageDraw
v, out = sys.argv[1], sys.argv[2]; n = int(sys.argv[3]) if len(sys.argv) > 3 else 24; cols = int(sys.argv[4]) if len(sys.argv) > 4 else 4
os.makedirs(out, exist_ok=True)
dur = float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', v], capture_output=True, text=True).stdout.strip() or 1)
subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', v, '-vf', f'fps={n / dur:.4f},scale=480:-2', out + '/f_%03d.png'], check=True)
fr = sorted(glob.glob(out + '/f_*.png'))[:n]; per = cols * 3; sheets = 0
for s in range(0, len(fr), per):
    ims = [Image.open(f).convert('RGB') for f in fr[s:s + per]]; w, h = ims[0].size; rows = (len(ims) + cols - 1) // cols
    sh = Image.new('RGB', (w * cols, h * rows)); d = ImageDraw.Draw(sh)
    for i, im in enumerate(ims):
        sh.paste(im, ((i % cols) * w, (i // cols) * h)); d.text(((i % cols) * w + 4, (i // cols) * h + 4), f't={(s + i) * dur / len(fr):.1f}s', fill=(255, 255, 0))
    sh.save(f'{out}/sheet_{sheets}.png'); sheets += 1
for f in fr: os.remove(f)
r = subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', v, '-lavfi', 'showspectrumpic=s=1200x400:legend=0', out + '/spectrogram.png'], capture_output=True)
print(f'{dur:.1f}s video -> {sheets} sheet(s)' + (' + spectrogram' if r.returncode == 0 else ' (no audio track)'))
