# Colour Vision

The accessibility settings on the Special Features page: colour blindness correction with its test, flash protection and the brightness limit. All three work with or without a shader pack.

## Colour blindness correction

A short test finds out how you see colours, and Avel then corrects the whole screen for that type and severity. Colours you confuse are told apart mostly by lightness, with a slight shift of the hue you can still see. Which of two colours gets lighter depends on the colour itself, so colours that already differ, like the dark red and light green of dyes, keep their order. The **Calibration** button in the Color Blindness row opens the test.

Before the test, turn off night light and blue light filters, and keep your usual brightness and distance to the screen.

![The calibration screen at the tuning step, with the Samples and Color picker panels](../images/colour-vision/calibration_en.png)

The test has four steps:

1. Rings of dots on a noisy grey background, about two minutes. Click the side of the ring with the gap, or the middle when there is no ring; the arrow keys work too. The colours get weaker until the ring disappears, which shows which colours you confuse and how strongly. A few rings are made of two dye colours of the game at equal brightness. When the gap is unclear, guess: the test expects it.
2. Three pictures at a time; click the one unlike the other two.
3. Fifteen colours to put in a row by similarity. You can skip this step.
4. Tuning the correction while looking at items and the world: the type, the red-green and blue-yellow loss, the strength, and the correction switch. Hold **Compare** to see the picture without correction; **Measure** checks how much contrast you need with and without it and which dye colour pairs become distinguishable. The Samples and Color picker panels give colours to look at.

The result names the type (protan, weak red; deutan, weak green; tritan, weak blue) and the degree in percent. When the test finds nothing, you can still choose the type by hand. **Test again** starts over, **Save** keeps the result.

![Wool and concrete without correction (top) and with the protan 100% correction (bottom), as a player with normal vision sees them](../images/colour-vision/correction.png)

## From doctor

If you already have a diagnosis, enter it instead of taking the test. The **From doctor** grid has a row per cone type and a column per degree:

| Degree | Rabkin type | Loss |
| --- | --- | --- |
| Mild | C | 40% |
| Moderate | B | 60% |
| Strong | A | 80% |
| Missing cones (-anopia) | | 100% |

Rows are Protan (L, red), Deutan (M, green) and Tritan (S, blue). A red-green row and the tritan row can be combined; clicking a selected cell again clears it. You can fine tune the severity afterwards.

## Flash protection

**Flash Protection** (off by default) watches the world view for repeated flashing over a large part of the screen, the kind that can trigger photosensitive seizures or discomfort: lightning, strobing lights, pack effects. While it lasts, the whole picture is softened. Single changes such as one explosion, a camera turn or flying are left alone, and so are small blinking spots. The first flash of a sequence still gets through. The rules follow ITU-R BT.1702, WCAG 2.3.1 and Apple's Video Flashing Reduction. The HUD and menus are not affected.

## Brightness limit

**Brightness Limit** softly caps the brightest parts of the world view, such as snow, sky and bloom, for light sensitivity. It runs from 40% to 100% in steps of 5; 100% turns it off. Colours keep their hue, and the HUD and menus are not affected.

## Config keys

| Key | Default | Range | Effect |
| --- | --- | --- | --- |
| `colorBlindness` | `null` | `protan`, `deutan`, `null` | red-green type of the correction |
| `colorBlindnessSeverity` | `0` | 0 to 1 | red-green loss, 1 = dichromacy |
| `colorBlindnessBlueYellow` | `0` | 0 to 1 | blue-yellow loss, 1 = tritanopia |
| `colorCorrectionStrength` | `1` | 0 to 2 | strength of the correction |
| `colorCorrectionEnabled` | `true` | | the correction is applied |
| `flashProtection` | `false` | | Flash Protection |
| `brightnessLimit` | `100` | 40 to 100 | Brightness Limit in percent, 100 = no limit |

An older value `tritan` in `colorBlindness` is read as a blue-yellow loss.

See also: [Getting Started](Getting-Started.md), [Configuration](Configuration.md), [FAQ](FAQ.md).
