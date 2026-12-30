"""Package the supplied 1280x720 clip. Only the importer needs FFmpeg."""
import argparse
import subprocess
import tempfile
import zipfile
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/abjection"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("video", type=Path)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as tmp:
        folder = Path(tmp)
        # The figure spans y=112..607. Captions start at y=624.
        subprocess.run([
            args.ffmpeg, "-loglevel", "error", "-i", str(args.video),
            "-an", "-vf", "crop=512:512:384:104,fps=30,scale=384:384:flags=lanczos",
            "-pix_fmt", "yuvj420p", "-q:v", "4", str(folder / "%04d.jpg"),
            "-vn", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5",
            str(folder / "death_surprise.ogg")
        ], check=True)
        frames = sorted(folder.glob("*.jpg"))
        if len(frames) != 590:
            raise ValueError(f"Expected 590 frames, got {len(frames)}")
        target = ASSETS / "afterlife"
        target.mkdir(exist_ok=True)
        with zipfile.ZipFile(target / "death_surprise.zip", "w") as archive:
            for frame in frames:
                archive.writestr(zipfile.ZipInfo(frame.name), frame.read_bytes())
        (ASSETS / "sounds/death_surprise.ogg").write_bytes((folder / "death_surprise.ogg").read_bytes())


if __name__ == "__main__":
    main()
