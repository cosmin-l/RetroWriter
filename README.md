# RetroWriter

A distraction-free writing machine for screenplays and books that looks and feels like
writing on a 1980s/90s monochrome CRT terminal. Pure Java + Swing, no dependencies.

![RetroWriter in screenplay mode with CRT effects on, P3 amber phosphor](docs/screenshots/crt-amber.jpg)

## Screenshots

| | |
|---|---|
| ![Screenplay mode, P1 green, CRT effects off](docs/screenshots/screenplay-green.png) | ![Book manuscript mode, P4 white phosphor](docs/screenshots/manuscript-white.jpg) |
| Screenplay mode, P1 green, CRT effects off (the default) | Manuscript mode (F4), P4 white phosphor |
| ![Main menu overlay](docs/screenshots/menu.jpg) | ![CRT & options menu, cyan terminal theme](docs/screenshots/crt-options.jpg) |
| Main menu (Esc / F10) | CRT & options (F6), cyan terminal theme |
| ![Help screen, violet vector theme](docs/screenshots/help.jpg) | |
| Help (F1), violet vector theme | |

## Build & run

Requires JDK 21 or newer.

```powershell
.\build.ps1          # builds out\RetroWriter.jar
.\build.ps1 -Run     # builds and starts it
java -jar out\RetroWriter.jar [file.fountain | file.md | file.txt]
```

On macOS/Linux use `./build.sh` / `./build.sh run`. In IntelliJ, run `retrowriter.Main`.

## Features

**The CRT.** Everything, including menus and dialogs, is drawn "on the tube". A post-processing
layer (`crt/CRTLayerUI`) renders the Swing UI into a frame buffer and applies:
barrel curvature with rounded corners, phosphor glow (bloom), scanlines, vignette and glass
reflection, flicker with a slow rolling refresh bar, static noise, phosphor persistence
(afterglow), an optional low-res "chunky pixel" mode, and a power-on / power-off animation.
The effects are **off by default**; turn them on with **CRT EFFECTS (MASTER)** in **F6**, where
each effect can also be toggled individually.

**Phosphors.** Eight themes, all on a black screen: P1 green, P3 amber, P4 white, cyan,
ice blue, violet, plasma red and deep green (**F5** previews live, **F9** cycles).

**Screenplay mode.** Industry-style layout on a 61-column page:
scene heading, action, character, parenthetical, dialogue, transition.

| Key | Action |
|---|---|
| Enter | finish element and start the usual next one (character → dialogue, scene → action, ...) |
| Enter on empty element | turn it into action |
| Shift+Enter | line break inside the element |
| Tab / Shift+Tab | cycle element type |
| Ctrl+1..6 | scene / action / character / parenthetical / dialogue / transition |
| Right / End | accept the grey autocomplete (character names, scene headings, DAY/NIGHT) |

Typing `int.` or `ext.` in an action line and pressing Enter makes it a scene heading;
`CUT TO:` becomes a transition. Scene headings, characters and transitions are upper-cased
automatically.

**Manuscript mode** (F4) for books: chapter headings, indented body paragraphs, centred
lines/scene breaks (Ctrl+1..3).

**Files.** Screenplays are saved as [Fountain](https://fountain.io) (`.fountain`), which most
screenwriting software can import; title-page metadata is preserved. Manuscripts are saved as
Markdown (`.md`). **Ctrl+E** exports a print-ready plain-text version with page numbers.
Open/save use a DOS-style file browser inside the CRT.

**Other.** Status line with element, scene, page (55 lines/page estimate), word and paragraph
counts; Norton-style clickable function-key bar; word-sized undo/redo (Ctrl+Z/Y);
find (Ctrl+F, Ctrl+G); synthesized keyboard clicks (F7); typewriter scrolling; block or
underline cursor; optional autosave; fake BIOS boot sequence; full screen (F11).
Preferences are stored with `java.util.prefs`.

## Function keys

`F1` help · `F2` save · `F3` open · `F4` mode · `F5` theme · `F6` CRT & options ·
`F7` key click · `F8` font · `F9` next theme · `F10`/`Esc` menu · `F11` full screen

## Notes

- The CRT effects are computed on the CPU. If they're too slow on a very large or 4K
  window, turn on **Low-res chunky pixels** (4× less work) or switch effects off in F6.
- With screen curvature on, the image is slightly bent but mouse input isn't. Clicks near
  the corners land a few pixels off. Keyboard use is unaffected.
- Fonts come from your system. The app picks the first one it finds from Lucida Console,
  Consolas, Courier New and other monospace fonts (change with F8).

## Layout

```
src/retrowriter/
  Main, App            entry point and command controller
  Settings, Theme      preferences and phosphor palettes
  model/               Mode, ElementType, Paragraph, ScriptRules
  editor/              ScriptEditor (JTextPane), RetroCaret, GroupingUndoManager
  crt/                 CRTLayerUI: the CRT shader pipeline
  ui/                  screen, header/status bars, TUI overlays (menu, file, prompt, boot ...)
  io/                  Fountain, Manuscript (Markdown), PlainText export
  audio/               KeySound: synthesized key clicks
```
