// =====================================================================
// SynthVoice - a synth voice as a class: its SynthDef, what its parameters
// mean, its presets, and the window that explores it. Playable on its own
// (a plain Synth, a Pbind) and, built the other way, inside SuperDirt and
// Tidal with exactly the sound it always had.
//
// A voice is a subclass that says:
//   *voiceName     the Tidal word, \sdgkick
//   *description   one paragraph, what it is
//   *params        [(name: \sdgfreq, range: "30 to 120 Hz", text: "its pitch at note 0"), ...]
//   *presets       [(presetName: "808 long boom", sdgfreq: 49.5, ...), ...]
//   *isDrum        true: it lasts as long as it rings (SuperDirt's useSynthDefSustain)
//   *graph { |output| ^{ |out, sustain, pan, freq, accelerate, sdg...| ... output.(out, sig, pan, env) } }
//                  the SynthDef function itself; the last line hands its signal to output
//
//   DMKick.add;                               // the solo def on the default server
//   DMKick.play((n: 1, note: -2));            // preset 1, two semitones down
//   Pbind(\instrument, DMKick.soloName, \dur, 0.5, \sdgdecay, Pseq([0.4, 1.6], inf)).play;
//   DMKick.gui;                               // its window (needs sc-fx-kit)
//   SynthVoice.all;                           // every voice compiled
//
// The solo def plays at the level SuperDirt plays it at gain 1 (its 0.4, then
// pan): amp 1 there is Tidal's gain 1. pan goes 0 (left) to 1 (right), 0.5 the
// centre, as in Tidal. note 0 is c5, 261.63 Hz, Tidal's note 0.
// =====================================================================

SynthVoice {

	// ----- what a voice says (subclasses answer these)

	*voiceName { ^nil }
	*description { ^"" }
	*params { ^[] }
	*presets { ^[] }
	*isDrum { ^false }
	*graph { |output| ^{ |out| output.(out, DC.ar(0), 0.5, nil) } }

	// ----- the voices

	// every voice compiled: the subclasses that name themselves
	*all { ^this.allSubclasses.select { |c| c.voiceName.notNil }.sort { |a, b| a.voiceName <= b.voiceName } }

	// the voice of a Tidal word, or nil
	*named { |name| name = name.asSymbol; ^this.all.detect { |c| c.voiceName == name } }

	*soloName { ^(this.voiceName.asString ++ "_solo").asSymbol }

	// ----- the defs

	// as SuperDirt plays it: DirtPan over the orbit's channels, by name (SuperDirt is not needed here)
	*dirtDef { |numChannels = 2|
		var pan = \DirtPan.asClass;
		^SynthDef(this.voiceName, this.graph({ |out, sig, panPos, env|
			if(pan.isNil) { Error("SynthVoice: dirtDef needs SuperDirt's DirtPan").throw };
			Out.ar(out, if(env.isNil) { pan.ar(sig, numChannels, panPos) } { pan.ar(sig, numChannels, panPos, env) })
		}))
	}

	// on its own: SuperDirt's gain stage (0.4 at gain 1) and a stereo pan, amp on top
	*soloDef {
		^SynthDef(this.soloName, this.graph({ |out, sig, panPos, env|
			var amp = \amp.kr(1), p = (panPos * 2 - 1).clip(-1, 1);
			sig = sig * (env ? 1) * 0.4 * amp;
			Out.ar(out, if(sig.size == 2) { Balance2.ar(sig[0], sig[1], p) } { Pan2.ar(sig, p) })
		}))
	}

	*add { |server|
		this.soloDef.add;
		server !? { server.sync };
	}

	// ----- presets

	// preset n's values (controls only), or an empty Event
	*presetValues { |n = 0|
		var p = this.presets[n ? 0] ? ();
		var out = ();
		p.keysValuesDo { |key, v| if(#[\presetName, \unitDuration].includes(key).not and: { v.isNumber }) { out[key] = v } };
		^out
	}

	*presetNames { ^this.presets.collect { |p, i| (p[\presetName] ? "preset %".format(i)).asString } }

	// what SuperDirt's sound library holds for a preset: note 0 so n does not also transpose
	*dirtPreset { |preset| ^(instrument: this.voiceName, note: 0) ++ preset }

	// the solo def's arguments for (n:, note:, sustain:, amp:, pan:, out:, and any control)
	*args { |event|
		var e = (event ? ()).copy, args = (freq: 261.6256 * (e[\note] ? 0).midiratio);
		// a preset that rings out (unitDuration) lasts that long unless the event says
		(this.presets[e[\n] ? 0] ? ())[\unitDuration] !? { |len| args[\sustain] = len };
		this.presetValues(e[\n] ? 0).keysValuesDo { |k, v| args[k] = v };
		e.keysValuesDo { |k, v| if(#[\n, \note].includes(k).not and: { v.isNumber }) { args[k] = v } };
		^args.asPairs
	}

	// one note: preset n, at note, with any control changed; answers the Synth
	*play { |event, target, server|
		server = server ? Server.default;
		^Synth(this.soloName, this.args(event), target ? server)
	}

	// ----- the window

	*panelFile { ^PathName(this.filenameSymbol.asString).pathOnly.dirname +/+ "panels" +/+ this.voiceName.asString ++ ".scd" }

	*gui { |server|
		var w = \SynthVoiceWindow.asClass, p = \SynthVoicePlayer.asClass;
		if(w.isNil or: { w.isAvailable.not }) { "SynthVoice: the window needs sc-fx-kit".warn; ^nil };
		^w.open(p.new(this, server ? Server.default))
	}

	// what a window reads of the voice: its description and parameters, as SuperDirtGUI's headers give them
	*notes { ^(description: this.description, params: this.params, listed: true) }

	// ----- helpers the window and players share

	// a control's default in a SynthDesc, or nil
	*controlDefault { |desc, key|
		var control = desc !? { desc.controls.detect { |c| c.name.asSymbol == key } };
		^control !? { |c| if(c.defaultValue.isNumber) { c.defaultValue } }
	}

	// a knob's spec from a range, "30 to 120 Hz": exponential where the top is twenty times the
	// bottom or more; with no range, 0 to twice the default
	*specFor { |range, default|
		var m = range !? { range.asString.findRegexp("^\\s*(-?[0-9]*\\.?[0-9]+)\\s+to\\s+(-?[0-9]*\\.?[0-9]+)") };
		var lo, hi;
		default = default ? 0;
		if(m.notNil and: { m.size >= 3 }) { lo = m[1][1].asFloat; hi = m[2][1].asFloat } { lo = min(0, default); hi = max(1, default.abs * 2) };
		if(hi <= lo) { hi = lo + 1 };
		^ControlSpec(lo, hi, if(lo > 0 and: { hi / lo >= 20 }) { \exp } { \lin }, 0, default.clip(lo, hi))
	}

	// a number for code: rounded, a negative one in brackets (Tidal reads -2 as a pattern)
	*codeNumber { |v|
		var r = if(v.abs >= 100) { v.round(1) } { v.round(0.0001) };
		var str = if(r == r.round) { r.round.asInteger.asString } { r.asFloat.asStringPrec(6) };
		^if(r < 0) { "(" ++ str ++ ")" } { str }
	}

	// a shell command that puts text on the clipboard, or nil
	*clipboardCommand { |text|
		^switch(thisProcess.platform.name,
			\osx, { "printf %s" + text.shellQuote + "| pbcopy" },
			\linux, { "printf %s" + text.shellQuote + "| xclip -selection clipboard" },
			\windows, {
				var file = Platform.defaultTempDir +/+ "synth-voice-clipboard.txt";
				var ok = try { File.use(file, "w", { |f| f.write(text.asString) }); true } { false };
				if(ok) { "powershell -NoProfile -NonInteractive -Command \"Get-Content -Raw -Encoding UTF8 -LiteralPath '"
					++ file.tr($/, $\\).replace("'", "''") ++ "' | Set-Clipboard\"" }
			}
		)
	}
}
