"""Renders the README and CurseForge banners into docs/page/images.

Plates come from the frame in docs/page/art (frame.png over backdrop.png, 1x pixel art), titles are the Minecraft
font extruded like the game logo, texts and colours come from docs/page/art/banners.json. Everything is drawn at
1x and scaled by SCALE with nearest neighbour. The Minecraft font is read from the 1.21.1 client jar, which is
not redistributed: pass its path or let the script find the Loom copy in ~/.gradle. Characters outside its bitmap
sheets (CJK, Hangul) come from the game's unifont asset, found through the asset indexes Gradle keeps in ~/.gradle.
"""
import json
import sys
import zipfile
from io import BytesIO
from pathlib import Path

import numpy as np
from PIL import Image

DOCS = Path(__file__).resolve().parent.parent
ART = DOCS / 'page' / 'art'
OUT = DOCS / 'page' / 'images'
CLIENT_JAR = Path.home() / '.gradle/caches/fabric-loom/1.21.1/minecraft-client.jar'
ASSET_ROOTS = (Path.home() / '.gradle/caches/neoformruntime/assets', Path.home() / '.gradle/caches/fabric-loom/assets')
SCALE = 4
SECTION_HEIGHT = 48
# Rows kept from the top and the bottom of the frame for a section plate; they hold the corner ornaments.
SECTION_EDGE = 24
# Rows over which a plate taller than the backdrop fades the backdrop's top and bottom into its darkest colour.
FADE = 24
# Rows of the title plate the text block is centred in, inside the frame bars.
TITLE_INNER = (15, 93)
TITLE_GAP = 8


def unifont_hex():
    """Lines of the game's unifont .hex by code point, from the first asset index that lists unifont.zip."""
    for root in ASSET_ROOTS:
        for index in sorted((root / 'indexes').glob('*.json')):
            entry = json.loads(index.read_text())['objects'].get('minecraft/font/unifont.zip')
            if entry is None:
                continue
            with zipfile.ZipFile(root / 'objects' / entry['hash'][:2] / entry['hash']) as archive:
                name = next(name for name in archive.namelist() if name.endswith('.hex'))
                lines = archive.read(name).decode('ascii').split()
            return {int(code, 16): bits for code, bits in (line.split(':') for line in lines)}
    raise FileNotFoundError('no Minecraft asset index with font/unifont.zip under ' + ', '.join(map(str, ASSET_ROOTS)))


class Font:
    """Bitmap providers of minecraft:default, enough for Latin and Cyrillic (й and ё live in accented.png), with the
    game's unifont for the rest. Unifont glyphs are 16 rows drawn at half a font pixel, as in game."""

    def __init__(self, jar):
        self.glyphs = {}
        self.unifont = None
        with zipfile.ZipFile(jar) as archive:
            providers = json.loads(archive.read('assets/minecraft/font/include/default.json'))['providers']
            for provider in providers:
                if provider['type'] != 'bitmap':
                    continue
                path = 'assets/minecraft/textures/' + provider['file'].split(':')[1]
                sheet = np.array(Image.open(BytesIO(archive.read(path))).convert('RGBA'))[:, :, 3] > 0
                rows = provider['chars']
                cell_h, cell_w = sheet.shape[0] // len(rows), sheet.shape[1] // len(rows[0])
                top = 7 - provider['ascent']
                for row_index, row in enumerate(rows):
                    for col_index, char in enumerate(row):
                        if char == '\0' or char in self.glyphs:
                            continue
                        cell = sheet[row_index * cell_h:(row_index + 1) * cell_h, col_index * cell_w:(col_index + 1) * cell_w]
                        used = np.nonzero(cell.any(axis=0))[0]
                        self.glyphs[char] = (cell[:, :used[-1] + 1], top) if len(used) else None

    def half_pixel_glyph(self, char):
        """A glyph in half font pixels with its top row: a bitmap glyph doubled, or the unifont glyph as is."""
        if char in self.glyphs:
            glyph = self.glyphs[char]
            return None if glyph is None else (np.kron(glyph[0], np.ones((2, 2), bool)), glyph[1] * 2)
        if self.unifont is None:
            self.unifont = unifont_hex()
        bits = self.unifont[ord(char)]
        width = len(bits) // 4
        cell = np.array([[int(bits[row * width // 4:(row + 1) * width // 4], 16) >> (width - 1 - col) & 1 for col in range(width)] for row in range(16)], bool)
        return cell[:, :np.nonzero(cell.any(axis=0))[0][-1] + 1], 0

    def line(self, text):
        """Glyph pixels of one line in half font pixels, trimmed to the ink, and the row its top has below the top of
        an ASCII cell (negative above it). Advance is width + 1 font pixel as in game."""
        glyphs = [self.half_pixel_glyph(c) for c in text]
        top = min(g[1] for g in glyphs if g)
        bottom = max(g[1] + g[0].shape[0] for g in glyphs if g)
        width = sum(8 if g is None else g[0].shape[1] + 2 for g in glyphs) - 2
        line = np.zeros((bottom - top, width), bool)
        x = 0
        for glyph in glyphs:
            if glyph is None:
                x += 8
                continue
            cell, glyph_top = glyph
            line[glyph_top - top:glyph_top - top + cell.shape[0], x:x + cell.shape[1]] |= cell
            x += cell.shape[1] + 2
        rows = np.nonzero(line.any(axis=1))[0]
        return line[rows[0]:rows[-1] + 1], top + rows[0]

    def mask(self, text, scale):
        """Glyph pixels of one line, each font pixel scale x scale. Unifont glyphs need an even scale, since their
        pixels are half a font pixel."""
        line = self.line(text)[0]
        if scale % 2:
            if any(c not in self.glyphs for c in text):
                raise ValueError(f'{text!r} has unifont glyphs, which need an even scale')
            return np.kron(line[::2, ::2], np.ones((scale, scale), bool))
        return np.kron(line, np.ones((scale // 2, scale // 2), bool))


def colour(hex_code):
    return tuple(int(hex_code[i:i + 2], 16) for i in (1, 3, 5))


def gradient(height, top, bottom):
    t = np.linspace(0, 1, height)[:, None]
    return (np.array(top) * (1 - t) + np.array(bottom) * t).astype(np.uint8)


def dilate(mask):
    grown = mask.copy()
    grown[1:] |= mask[:-1]
    grown[:-1] |= mask[1:]
    grown[:, 1:] |= mask[:, :-1]
    grown[:, :-1] |= mask[:, 1:]
    return grown


def logo_text(mask, depth, palette):
    """Face over a downward extrusion with a 1px outline, like the Minecraft logo."""
    height, width = mask.shape[0] + depth + 2, mask.shape[1] + 2
    face = np.zeros((height, width), bool)
    face[1:1 + mask.shape[0], 1:1 + mask.shape[1]] = mask
    side = np.zeros_like(face)
    for offset in range(1, depth + 1):
        side[offset:] |= face[:-offset]
    side &= ~face
    image = np.zeros((height, width, 4), np.uint8)
    image[dilate(face | side)] = (*palette['outline'], 255)
    for layer, top, bottom in ((side, palette['side_top'], palette['side_bottom']), (face, palette['face_top'], palette['face_bottom'])):
        rows = np.repeat(gradient(height, top, bottom)[:, None, :], width, axis=1)
        image[layer, :3] = rows[layer]
        image[layer, 3] = 255
    return Image.fromarray(image)


def flat_text(mask, palette, outline=1):
    """Tagline with an outline `outline` pixels wide so it reads over the busy backdrop."""
    image = np.zeros((mask.shape[0] + 2 * outline, mask.shape[1] + 2 * outline, 4), np.uint8)
    face = np.zeros(image.shape[:2], bool)
    face[outline:-outline, outline:-outline] = mask
    border = face
    for _ in range(outline):
        border = dilate(border)
    image[border] = (*palette['outline'], 255)
    image[face] = (*palette['tagline'], 255)
    return Image.fromarray(image)


def title_plate():
    image = Image.open(ART / 'backdrop.png').convert('RGBA')
    image.alpha_composite(Image.open(ART / 'frame.png').convert('RGBA'))
    return image


def plate(height):
    """The frame's top and bottom bars with their ornaments, its side bars repeated in between, over the backdrop.

    A plate lower than the backdrop takes a band from its middle; a taller one centres it, fades its top and bottom
    FADE rows into the backdrop's darkest colour that fills the rest, and stretches the backdrop's outline (its
    transparent corners) the same way as the frame.
    """
    backdrop = Image.open(ART / 'backdrop.png').convert('RGBA')
    frame = Image.open(ART / 'frame.png').convert('RGBA')
    width = frame.width
    if height <= backdrop.height:
        band = (backdrop.height - height) // 2
        image = backdrop.crop((0, band, width, band + height))
    else:
        pixels = np.asarray(backdrop)
        opaque = pixels[pixels[:, :, 3] > 0, :3]
        darkest = opaque[opaque.astype(int).sum(axis=1).argmin()]
        image = Image.new('RGBA', (width, height), (*darkest, 255))
        weight = np.clip(np.minimum(np.arange(backdrop.height), np.arange(backdrop.height)[::-1]) / FADE, 0, 1)[:, None, None]
        faded = pixels[:, :, :3] * weight + darkest * (1 - weight)
        image.paste(Image.fromarray(faded.astype(np.uint8)), (0, (height - backdrop.height) // 2))
        alpha = pixels[:, :, 3]
        outline = np.concatenate([alpha[:SECTION_EDGE], np.repeat(alpha[alpha.shape[0] // 2:alpha.shape[0] // 2 + 1], height - 2 * SECTION_EDGE, axis=0), alpha[-SECTION_EDGE:]])
        image.putalpha(Image.fromarray(outline))
    side = frame.crop((0, frame.height // 2, width, frame.height // 2 + 1))
    for y in range(SECTION_EDGE, height - SECTION_EDGE):
        image.alpha_composite(side, (0, y))
    image.alpha_composite(frame.crop((0, 0, width, SECTION_EDGE)), (0, 0))
    image.alpha_composite(frame.crop((0, frame.height - SECTION_EDGE, width, frame.height)), (0, height - SECTION_EDGE))
    return image


def centred(image, layer, y):
    image.alpha_composite(layer, ((image.width - layer.width) // 2, y))


def save(image, name, scale=SCALE):
    image.resize((image.width * scale, image.height * scale), Image.NEAREST).save(OUT / name, optimize=True)
    print(OUT / name)


def main():
    font = Font(Path(sys.argv[1]) if len(sys.argv) > 1 else CLIENT_JAR)
    spec = json.loads((ART / 'banners.json').read_text(encoding='utf-8'))
    palette = {key: colour(value) for key, value in spec['palette'].items()}
    OUT.mkdir(parents=True, exist_ok=True)
    for lang, suffix in (('en', ''), ('ru', '_ru')):
        title = spec['title'][lang]
        image = title_plate()
        name = logo_text(font.mask(title['name'], 4), 4, palette)
        tagline = flat_text(font.mask(title['tagline'], 1), palette)
        top = (TITLE_INNER[0] + TITLE_INNER[1] - name.height - TITLE_GAP - tagline.height) // 2
        centred(image, name, top)
        centred(image, tagline, top + name.height + TITLE_GAP)
        save(image, f'logo{suffix}.png')
        for key, label in spec['sections'][lang].items():
            image = plate(SECTION_HEIGHT)
            text = logo_text(font.mask(label, 2), 2, palette)
            centred(image, text, (SECTION_HEIGHT - text.height) // 2)
            save(image, f'{key}{suffix}.png')


if __name__ == '__main__':
    main()
