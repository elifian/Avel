"""Renders the charts of the README and CurseForge page into docs/page/images, in the style of the banners.

docs/page/art/chart.json holds the texts: `performance` (FPS bars, optional) and `translations` (locales to list and
the chart title). Translation coverage is read from the lang files listed in docs/translation-kit/project.json: a key
counts when the locale has a non-empty value that differs from English, or the key is in its `sameAsEnglish` list.
Colours, plates and the font come from page_banners.py; the project's own bars use its palette, others are grey.
Layout is in plate pixels, but charts are composed at FINE times that, so unifont labels (CJK, Hangul) keep their
half-pixel glyphs as in game.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from page_banners import ART, CLIENT_JAR, DOCS, SCALE, Font, OUT, colour, flat_text, plate, save, title_plate

ROOT = DOCS.parent
INNER_LEFT, INNER_RIGHT = 16, 284
CAPTION_TOP = 14
BAR_TOP = 26
BAR_HEIGHT = 9
BAR_GAP = 3
OTHER_BAR = ('#9a9a9a', '#5c5c5c')
EMPTY_TRACK = ('#2e2622', '#1f1916')
# Darkens the backdrop under a chart so bars and labels read; the frame stays as drawn.
SHADE = 0.45
FINE = 2


def shaded(image):
    pixels = np.asarray(image).copy()
    frame = np.zeros(pixels.shape[:2], bool)
    frame_art = np.asarray(Image.open(ART / 'frame.png').convert('RGBA'))[:, :, 3] > 0
    edge = min(frame_art.shape[0] // 2, pixels.shape[0] // 2)
    frame[:edge] = frame_art[:edge]
    frame[-edge:] = frame_art[-edge:]
    frame[edge:-edge] = frame_art[frame_art.shape[0] // 2]
    backdrop = ~frame
    pixels[backdrop, :3] = (pixels[backdrop, :3] * SHADE).astype(np.uint8)
    return fine(Image.fromarray(pixels))


def fine(image):
    return image.resize((image.width * FINE, image.height * FINE), Image.NEAREST)


def text(font, palette, line):
    """An outlined line at FINE resolution, its outline one plate pixel wide, and the FINE row of its top below the
    top of an ASCII cell, so lines with accents or descenders keep the baseline."""
    mask, top = font.line(line)
    return flat_text(np.kron(mask, np.ones((FINE // 2, FINE // 2), bool)), palette, FINE), top * FINE // 2


def width(layer):
    """Width of a FINE layer in plate pixels, rounded up."""
    return -(-layer.width // FINE)


def fill(pixels, left, right, face, shade):
    """A flat face with a one-pixel shade along its bottom, inside the outline."""
    pixels[1:-2, left:right, :3] = face
    pixels[-2, left:right, :3] = shade


def bar(width, face, shade, outline):
    pixels = np.zeros((BAR_HEIGHT, width, 4), np.uint8)
    pixels[:, :] = (*outline, 255)
    fill(pixels, 1, width - 1, face, shade)
    return Image.fromarray(pixels)


def track(width, share, palette):
    """A full-width outlined track filled to `share`, for percentages."""
    pixels = np.asarray(bar(width, *(colour(code) for code in EMPTY_TRACK), palette['outline'])).copy()
    fill(pixels, 1, 1 + round((width - 2) * share), palette['face_bottom'], palette['side_top'])
    return Image.fromarray(pixels)


def bar_rows(image, font, palette, rows, top):
    """Rows of (label, value text, share, style) as label, bar and value; returns the bottom.

    Style `own` and `other` draw a bar of `share` of the longest one in the project's colours or grey; `track` draws a
    full-width track filled to `share`.
    """
    labels = [text(font, palette, label) for label, _, _, _ in rows]
    values = [text(font, palette, value) for _, value, _, _ in rows]
    bar_left = INNER_LEFT + max(width(label) for label, _ in labels) + 4
    longest = INNER_RIGHT - bar_left - max(width(value) for value, _ in values) - 3
    for index, (_, _, share, style) in enumerate(rows):
        y = top + index * (BAR_HEIGHT + BAR_GAP)
        # Caps are 7 rows high: one plate pixel below the bar top centres them; the outline takes one more above.
        label, label_top = labels[index]
        value, value_top = values[index]
        image.alpha_composite(label, ((bar_left - 4) * FINE - label.width, y * FINE + label_top))
        if style == 'track':
            image.alpha_composite(fine(track(longest, share, palette)), (bar_left * FINE, y * FINE))
            image.alpha_composite(value, ((bar_left + longest + 3) * FINE, y * FINE + value_top))
            continue
        length = max(3, round(longest * share))
        colours = (palette['face_bottom'], palette['side_top']) if style == 'own' else tuple(colour(code) for code in OTHER_BAR)
        image.alpha_composite(fine(bar(length, *colours, palette['outline'])), (bar_left * FINE, y * FINE))
        image.alpha_composite(value, ((bar_left + length + 3) * FINE, y * FINE + value_top))
    return top + len(rows) * (BAR_HEIGHT + BAR_GAP)


def caption(image, font, palette, line, y):
    layer = text(font, palette, line)[0]
    image.alpha_composite(layer, ((image.width - layer.width) // 2, y * FINE))


def performance_chart(font, spec, palette):
    image = shaded(title_plate())
    caption(image, font, palette, spec['caption'], CAPTION_TOP)
    top_fps = max(entry['fps'] for entry in spec['bars'])
    rows = [(entry['label'], str(entry['fps']), entry['fps'] / top_fps, 'own' if entry['own'] else 'other') for entry in spec['bars']]
    bottom = bar_rows(image, font, palette, rows, BAR_TOP)
    caption(image, font, palette, spec['note'], bottom + 2)
    return image


def coverage(locales):
    """Share of English lang keys each locale translates, over every lang file of the translation kit."""
    kit = json.loads((DOCS / 'translation-kit' / 'project.json').read_text(encoding='utf-8'))
    same = set(kit['lang'].get('sameAsEnglish', []))
    totals = dict.fromkeys(locales, 0)
    keys = 0
    for entry in kit['lang']['files']:
        english = json.loads((ROOT / entry['path'].format(locale=kit['source'])).read_text(encoding='utf-8'))
        keys += len(english)
        for locale in locales:
            path = ROOT / entry['path'].format(locale=locale)
            lang = json.loads(path.read_text(encoding='utf-8')) if path.exists() else {}
            totals[locale] += sum(1 for key, value in english.items() if lang.get(key) and (lang[key] != value or key in same or locale == kit['source']))
    return {locale: total / keys for locale, total in totals.items()}


def translations_chart(font, spec, title, palette):
    shares = coverage(list(spec['locales']))
    rows = [(name, f'{round(shares[locale] * 100)}%', shares[locale], 'track') for locale, name in spec['locales'].items()]
    height = BAR_TOP + len(rows) * (BAR_HEIGHT + BAR_GAP) + 18
    image = shaded(plate(height))
    caption(image, font, palette, title, CAPTION_TOP)
    bar_rows(image, font, palette, rows, BAR_TOP)
    return image


def main():
    font = Font(Path(sys.argv[1]) if len(sys.argv) > 1 else CLIENT_JAR)
    palette = {key: colour(value) for key, value in json.loads((ART / 'banners.json').read_text(encoding='utf-8'))['palette'].items()}
    charts = json.loads((ART / 'chart.json').read_text(encoding='utf-8'))
    OUT.mkdir(parents=True, exist_ok=True)
    for lang, suffix in (('en', ''), ('ru', '_ru')):
        if 'performance' in charts:
            save(performance_chart(font, charts['performance'][lang], palette), f'performance_chart{suffix}.png', SCALE // FINE)
        translations = charts['translations']
        save(translations_chart(font, translations, translations['title'][lang], palette), f'translations_chart{suffix}.png', SCALE // FINE)


if __name__ == '__main__':
    main()
