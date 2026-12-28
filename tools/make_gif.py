#!/usr/bin/env python3
"""Turn a folder of numbered PNG frames into a looping GIF and an animated WebP.

    python3 tools/make_gif.py <frames-dir> <output-path-without-extension> [--width 1280] [--fps 30] [--hold 1200]

Needs only Pillow. The GIF uses one palette for the whole clip and a position-stable (ordered)
dither, so pixels that don't move stay identical from frame to frame and only the moving part of
each frame is stored; that keeps a 1280 px, 30 fps clip of a few seconds well under 10 MB.
"""
import argparse
import pathlib

from PIL import Image, ImageChops

BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5]


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("frames", type=pathlib.Path, help="folder of PNG frames, played in name order")
    parser.add_argument("out", type=pathlib.Path, help="output path without extension; writes .gif and .webp")
    parser.add_argument("--width", type=int, default=1280, help="output width in pixels (default 1280)")
    parser.add_argument("--fps", type=float, default=30, help="capture rate of the frames (default 30)")
    parser.add_argument("--step", type=int, default=1, help="keep every Nth frame, for a smaller file at the same speed")
    parser.add_argument("--hold", type=int, default=1200, help="extra milliseconds on the last frame before looping")
    parser.add_argument("--colors", type=int, default=255, help="GIF palette size (default 255)")
    parser.add_argument("--dither", type=float, default=10, help="ordered dither strength in levels, 0 for none")
    parser.add_argument("--quality", type=int, default=82, help="WebP quality (default 82)")
    args = parser.parse_args()

    files = sorted(args.frames.glob("*.png"))[::max(1, args.step)]
    if not files:
        parser.error(f"no PNG frames in {args.frames}")
    with Image.open(files[0]) as first:
        size = (args.width, round(first.height * args.width / first.width))
    # GIF delays are whole centiseconds: round the running time, not each frame, so the clip keeps its speed.
    frame_ms = 1000 * max(1, args.step) / args.fps
    durations = [round((i + 1) * frame_ms) - round(i * frame_ms) for i in range(len(files))]
    gif_durations = [10 * (round((i + 1) * frame_ms / 10) - round(i * frame_ms / 10)) for i in range(len(files))]
    durations[-1] += args.hold
    gif_durations[-1] += args.hold

    def frames():
        for path in files:
            with Image.open(path) as image:
                yield image.convert("RGB").resize(size, Image.Resampling.LANCZOS)

    args.out.parent.mkdir(parents=True, exist_ok=True)
    clip = frames()
    next(clip).save(args.out.with_suffix(".webp"), save_all=True, append_images=list(clip), duration=durations,
                    loop=0, quality=args.quality, method=6)

    # One palette from frames spread across the clip, so colours don't flicker between frames. The octree
    # keeps small saturated details such as item icons, which median cut averages away.
    picks = files[:: max(1, len(files) // 8)][:8]
    sample = Image.new("RGB", (size[0], size[1] * len(picks)))
    for i, path in enumerate(picks):
        with Image.open(path) as image:
            sample.paste(image.convert("RGB").resize(size, Image.Resampling.LANCZOS), (0, i * size[1]))
    palette = sample.quantize(args.colors, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
    # A tiled 4x4 Bayer pattern, added before snapping to the palette, smooths gradients without crawling.
    tile = Image.new("L", (4, 4))
    tile.putdata([round(v * args.dither / 16) for v in BAYER])
    noise = Image.new("L", size)
    for x in range(0, size[0], 4):
        for y in range(0, size[1], 4):
            noise.paste(tile, (x, y))
    noise = Image.merge("RGB", (noise, noise, noise))
    offset = -round(args.dither / 2)
    gif = [ImageChops.add(frame, noise, 1, offset).quantize(palette=palette, dither=Image.Dither.NONE) for frame in frames()]
    gif[0].save(args.out.with_suffix(".gif"), save_all=True, append_images=gif[1:], duration=gif_durations, loop=0, disposal=1)

    for suffix in (".gif", ".webp"):
        path = args.out.with_suffix(suffix)
        print(f"{path}  {size[0]}x{size[1]}  {len(files)} frames  {path.stat().st_size / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
