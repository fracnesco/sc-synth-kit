# sc-synth-kit

**Synth voices as classes - a SynthDef, what its parameters mean, its presets - that play on their own or inside SuperDirt, with a window to explore each one and save new presets.** A SuperCollider extension.

```supercollider
DMKick.add(s);                      // a voice of sc-drum-machine, built on this kit
DMKick.play((n: 1, note: -2));      // preset 1, two semitones down
DMKick.gui;                         // its window
```

A voice is one class: its SynthDef function, a table of its parameters (range and meaning), and its presets. From that
it builds two defs: a solo one for a plain `Synth`, a `Pbind` or its window, and one for SuperDirt, under its Tidal name,
through SuperDirt's `DirtPan`. The solo def plays at the level SuperDirt gives the voice at gain 1, so a voice sounds the
same in a pattern of yours and in Tidal. Keeping those two the same is the one thing this kit has to get right: the voices
of [sc-drum-machine](https://github.com/fracnesco/sc-drum-machine) were proved sample-identical to the SuperDirtGUI files
they came from, every preset rendered offline both ways.

## What it needs

Nothing to play voices. The windows need [sc-fx-kit](https://github.com/fracnesco/sc-fx-kit) (its knobs, cards and menus,
looked up by name: without it there is no window and everything else works). The SuperDirt defs need
[SuperDirt](https://github.com/musikinformatik/SuperDirt), also looked up by name.

## Install

As a quark, hands-off:

```supercollider
Quarks.install("https://github.com/fracnesco/sc-synth-kit.git");
thisProcess.recompile;
```

Or, for a clone you edit, open `install.scd` and evaluate its first block: it links the folder into the extensions folder
as `SynthKit`. Then recompile. One or the other, not both: two copies on the class path is a duplicate class error. `ln -s`
is macOS and Linux; on Windows, use the quark.

## Check that it took

```supercollider
SynthVoice.all;          // the voices compiled (sc-drum-machine's, yours)
```

## The window

`AVoice.gui` opens a voice in a window of its own. From the top: the preset browser and save as..., a display of what the
knobs do (a filter's curve, a pitch drop, FM sidebands...) beside the output meter, the presets as pads for a drum or a
keyboard for a pitched voice, four macros with the same names on every voice (brightness, timbre, time, movement) that
move the sound around the preset, a morph between two presets, vary (random around the preset), the knobs in cards, and the
sound as a line of code, a click away from the clipboard. Every knob plays on release; a right click keeps a knob still
when varying. What a voice's window shows is its panel, `panels/<voice>.scd` beside its classes.

Saved presets of a voice played on its own are kept on your machine, in `SynthVoicePresets.folder`.
[SuperDirtGUI](https://github.com/fracnesco/superdirt-gui) opens the same window inside SuperDirt, playing into an orbit.

## Writing a voice

Copy a voice of sc-drum-machine and change it: `*voiceName`, `*description`, `*params`, `*presets`, `*isDrum`, and
`*graph`, which answers the SynthDef function itself. Its last line hands the signal, the pan and an envelope (or nil) to
`output`; that is what makes it a solo or a SuperDirt def. The `SynthVoice` help file has an example.

## Files

| file | what it is |
|---|---|
| `classes/SynthVoice.sc` | a voice: its defs, parameters, presets, play, gui |
| `classes/SynthVoiceWindow.sc` | the window |
| `classes/SynthVoicePanes.sc` | what the window's display draws |
| `classes/SynthVoicePlayer.sc` | what the window plays through when a voice is on its own |
| `classes/SynthVoicePresets.sc` | a voice's saved presets, on this machine |
| `install.scd` | link the clone into the extensions folder, check, unlink |
| `HelpSource/Classes/` | a help file per class |

## Issues

https://github.com/fracnesco/sc-synth-kit/issues

## License

MIT
