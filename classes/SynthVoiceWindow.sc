// =====================================================================
// SynthVoiceWindow - a synth voice in a window of its own, to explore it and
// make presets: a display of what the knobs do, its presets (as pads for a
// drum, beside a keyboard for a pitched voice), four macros that move the
// sound around the preset, a morph between two presets, vary (random around
// the preset), and the knobs in cards. Every knob plays on release; save as...
// keeps the knobs as a new preset.
//
//   DMKick.gui;                                            // on its own
//   SynthVoiceWindow.open(SynthVoicePlayer(DMKick, s));     // the same
//   SynthVoiceWindow.all;                                  // the open ones
//
// What it plays through is a player: SynthVoicePlayer (a voice's solo def on a
// server) or SuperDirtGUI's SDGVoicePlayer (\dirt events into an orbit). A
// player answers name, title, desc, notes, isDrum, panel, presetNames,
// presetValues, savePreset, removePreset, restorePresets, hasOwnPresets,
// play, outputs, output_, codeFor, codeLabel, edit, startMeter, stopMeter,
// and notifies \presets.
//
// What it shows is the voice's panel (panels/<voice>.scd beside its class,
// documented in *panelFor), else one made from its parameters. The widgets are
// sc fx kit's, looked up by name: without that quark there is no window.
// =====================================================================

SynthVoiceWindow {
	classvar <all, colours;

	var <player, <name, <desc, <spec, <window, <values, <start, <n = 0, <note = 0, <orbit = 0, <sustain = 1;
	var <knobs, kspecs, entries, notes, <macroPos, <morphPos = 0, morphA = 0, morphB = 1, <varyAmount = 0.2, <locked, <edited = false;
	var display, meter, meterRoutine, levels, strip, hintText, tidalText, presetChoice, orbitChoice;
	var morphFader, morphChoices, macroKnobs, macroObjs, refreshPending = false, startSustain = 1, foldView, foldButton;

	*initClass {
		all = IdentityDictionary.new;
		Class.initClassTree(Color);
		colours = (
			coral: Color(1.0, 0.56, 0.44),	// keys, pads, leads: a voice
			rose: Color(0.98, 0.52, 0.66),	// basses
			gold: Color(0.93, 0.78, 0.45),	// the analog drum machine
			aqua: Color(0.45, 0.85, 0.82),	// fm, modal, digital percussion
			orchid: Color(0.85, 0.62, 0.98)	// the hyper-real ones
		);
	}

	*isAvailable { ^\FxKnob.asClass.notNil and: { \FxCard.asClass.notNil } }

	// the window of a synth, made or brought to the front; must run on AppClock
	// a player's window, made or brought to the front; must run on AppClock
	*open { |player|
		var w, key;
		if(this.isAvailable.not) { "SynthVoiceWindow: the windows need sc-fx-kit".warn; ^nil };
		if(player.isNil) { ^nil };
		key = this.keyOf(player);
		w = all[key];
		if(w.notNil and: { w.isOpen }) { w.front; ^w };
		if(player.desc.isNil) { "SynthVoiceWindow: % has no SynthDef".format(player.name).warn; ^nil };
		w = super.newCopyArgs(player, player.name.asSymbol).init;
		all[key] = w;
		^w
	}

	// one window per voice and kind of player: the same voice in SuperDirt and on its own are two
	*keyOf { |player| ^(player.class.name.asString ++ ":" ++ player.name).asSymbol }

	*colourOf { |c| ^if(c.isKindOf(Color)) { c } { colours[c.asSymbol] ? colours[\coral] } }

	// What a synth's window shows, an Event:
	//   colour: \coral | \rose | \gold | \aqua | \orchid | a Color
	//   drum: true            presets as pads, no keyboard, no sustain knob
	//   key: 0                the key lit on the keyboard (Tidal's note)
	//   panes: [(type: \filter, w: 1, ...)]   see SynthVoicePanes
	//   macros: [(name: "brightness", text: "...", targets: [[\sdgcut, 0.5], ...])]  depth in knob travel
	//   cards: [(title: "filter", coloured: true, knobs: [knob, ...])]
	//   fold: (title: "more", knobs: [...])   a card that opens on a click
	//   links: (sdgdecay: [\sdgbend])         these follow the key in proportion
	//   derive: { |v| (sdgratio: ...) }       sent values made from the knobs (keys from \ui_ ones)
	//   split: { |v| ... }                    the other way, when a preset is loaded
	//   tidal: "a line of Tidal", hint: "the hint bar at rest"
	// a knob: (key: \sdgcut, label: "cutoff", size: \big, spec: ControlSpec(...), box: \pct,
	//   floor: "off", dec: 0, steps: [0.5, 1, 2], switch: ["808", "909"], values: [0, 1],
	//   sub: "a caption", vary: false). Without spec, the header's range makes one.
	*panelFor { |player|
		^player.panel ?? { this.autoPanel(player) }
	}

	// a window from the voice's parameters alone: five to a card
	*autoPanel { |player|
		var params = player.notes[\params] ? [];
		var drum = player.isDrum;
		^(
			colour: if(drum) { \gold } { \coral }, drum: drum,
			panes: [(type: \env, title: "note", len: 1, curves: { [(func: { |t| exp(t.neg * 5) }, label: "level")] })],
			cards: params.clump(5).collect { |group, i|
				(title: if(i == 0) { "sound" } { "more" }, coloured: i == 0,
					knobs: group.collect { |pp, j| (key: pp[\name].asSymbol, size: if(i == 0 and: { j == 0 }) { \big } { \medium }) })
			}
		)
	}

	isOpen { ^window.notNil and: { window.isClosed.not } }
	front { if(this.isOpen) { window.front } }
	close { if(this.isOpen) { window.close } }

	colour { ^this.class.colourOf(spec[\colour]) }

	init {
		desc = player.desc;
		spec = this.class.panelFor(player);
		notes = player.notes;
		values = ();
		start = ();
		locked = Set.new;
		knobs = List.new;
		kspecs = IdentityDictionary.new;
		entries = IdentityDictionary.new;
		macroPos = (spec[\macros] ? []).collect { 0 };
		levels = [0, 0, 0, 0];
		note = (spec[\key] ? 0).asInteger;	// the panel's lit key
		this.prCollectEntries;
		this.loadPreset(0, false);
		this.prBuild;
		player.addDependant(this);
	}

	// every knob of the panel, the folded ones too, with its ControlSpec
	prCollectEntries {
		var all = (spec[\cards] ? []).collect { |c| c[\knobs] ? [] }.flatten ++ (spec[\fold] !? { |f| f[\knobs] } ? []);
		all.do { |e|
			var key = e[\key].asSymbol;
			entries[key] = entries[key] ?? { e };
			kspecs[key] = kspecs[key] ?? { this.prSpecFor(e) };
		};
	}

	// a knob's spec: the panel's, else the header's range (SDGWindow:previewSpec), with its unit
	prSpecFor { |e|
		var key = e[\key].asSymbol, range, sp, unit;
		if(e[\steps].notNil) { ^ControlSpec(e[\steps].minItem, e[\steps].maxItem, \lin, 0, e[\steps].first) };
		if(e[\switch].notNil) { ^ControlSpec((e[\values] ? [0, 1]).minItem, (e[\values] ? [0, 1]).maxItem) };
		if(e[\spec].notNil) { ^e[\spec].asSpec };
		range = notes[\params].detect { |pp| pp[\name].asSymbol == key } !? { |pp| pp[\range] };
		sp = SynthVoice.specFor(range, SynthVoice.controlDefault(desc, key) ? 0);
		unit = range !? { range.asString.findRegexp("^\\s*-?[0-9.]+\\s+to\\s+-?[0-9.]+\\s*(.*)$") };
		unit = if(unit.notNil and: { unit.size >= 2 }) { unit[1][1].stripWhiteSpace } { "" };
		unit = (semitones: "st", octaves: "oct", x: "x")[unit.asSymbol] ? unit;
		if(unit.size > 3) { unit = "" };
		^ControlSpec(sp.minval, sp.maxval, sp.warp, 0, sp.default, unit)
	}

	// the def's default of a control, or the spec's
	prDefault { |key|
		^SynthVoice.controlDefault(desc, key) ?? { kspecs[key] !? { |s| s.default } } ? 0
	}

	presetNames { ^player.presetNames }

	// preset i's values onto every knob (a def default where it says nothing); play if asked
	loadPreset { |i, play = true|
		var names = this.presetNames, defSustain;
		n = if(names.isEmpty) { 0 } { i.asInteger.clip(0, names.size - 1) };
		start = ();
		kspecs.keysDo { |key| if(key.asString.beginsWith("ui").not) { start[key] = this.prDefault(key) } };
		player.presetValues(n).keysValuesDo { |key, v| start[key] = v };
		spec[\split] !? { |f| f.value(start) };
		values = start.copy;
		macroPos = macroPos.collect { 0 };
		morphPos = 0;
		defSustain = SynthVoice.controlDefault(desc, \sustain);
		startSustain = case
			{ player.isDrum and: { defSustain.isNumber } } { defSustain.clip(0.05, 8) }
			{ player.respondsTo(\presetLength) and: { player.presetLength(n).isNumber } } { player.presetLength(n).clip(0.05, 8) }
			{ 1 };
		sustain = startSustain;
		edited = false;
		if(this.isOpen) { this.prShowValues; this.prShowPresets };
		if(play) { this.play };
	}

	// what an event sends: the knobs that are controls, and what derive makes of the rest
	sendValues { |from|
		var out = ();
		from = from ? values;
		from.keysValuesDo { |key, v| if(key.asString.beginsWith("ui").not and: { v.isNumber }) { out[key] = v } };
		spec[\derive] !? { |f| f.value(from).keysValuesDo { |key, v| out[key] = v } };
		^out
	}

	play { ^player.play(this.sendValues, n, note, sustain) }

	// the sound as code (Tidal in SuperDirt, SuperCollider on its own): the preset, the note,
	// and the controls moved away from it
	code {
		var sent = this.sendValues, base = this.sendValues(start), changed = ();
		sent.keysValuesDo { |key, v|
			var b = base[key];
			if(b.isNil or: { (v - b).abs > (max(v.abs, b.abs) * 1e-4).max(1e-6) }) { changed[key] = v }
		};
		^player.codeFor(n, note, if((sustain - startSustain).abs > 1e-4) { sustain }, changed)
	}

	copyCode {
		var code = this.code, cmd = SynthVoice.clipboardCommand(code);
		code.postln;
		cmd !? (_.unixCmd);
		this.prHint(if(cmd.notNil) { "on the clipboard: " ++ code } { "no clipboard here - the code is in the post window" });
	}

	// a knob's value: the model, what follows it, the display; play is the knob's release
	setValue { |key, v|
		var old = values[key];
		values[key] = v;
		(spec[\links] ? ())[key] !? { |follow|
			if(old.isNumber and: { old != 0 } and: { v.isNumber }) {
				follow.do { |k| values[k] !? { |fv| values[k] = kspecs[k] !? { |s| s.constrain(fv * (v / old)) } ? (fv * (v / old)) } }
			}
		};
		edited = true;
		this.prScheduleRefresh;
	}

	// macros: each target moves from the preset by the macro times its depth, in knob travel
	setMacro { |i, pos|
		macroPos[i] = pos.clip(-1, 1);
		this.prApplyMacros;
	}

	prApplyMacros {
		var offsets = IdentityDictionary.new;
		(spec[\macros] ? []).do { |m, i|
			(m[\targets] ? []).do { |pair| offsets[pair[0]] = (offsets[pair[0]] ? 0) + (macroPos[i] * pair[1]) }
		};
		offsets.keysValuesDo { |key, off|
			kspecs[key] !? { |s| start[key] !? { |b| values[key] = s.map((s.unmap(b) + off).clip(0, 1)) } }
		};
		edited = true;
		this.prShowValues;
		this.prScheduleRefresh;
	}

	// the two presets of the morph, and where it stands between them (0 A, 1 B)
	setMorph { |pos, a, b|
		var va, vb;
		morphPos = pos.clip(0, 1);
		a !? { morphA = a };
		b !? { morphB = b };
		va = this.prPresetKnobValues(morphA);
		vb = this.prPresetKnobValues(morphB);
		kspecs.keysValuesDo { |key, s|
			var x = va[key], y = vb[key];
			if(x.isNumber and: { y.isNumber }) { values[key] = s.map(blend(s.unmap(x), s.unmap(y), morphPos)) }
		};
		edited = true;
		this.prShowValues;
		this.prScheduleRefresh;
	}

	prPresetKnobValues { |i|
		var v = ();
		kspecs.keysDo { |key| if(key.asString.beginsWith("ui").not) { v[key] = this.prDefault(key) } };
		player.presetValues(i).keysValuesDo { |key, x| v[key] = x };
		spec[\split] !? { |f| f.value(v) };
		^v
	}

	// every knob not locked and not marked vary: false, somewhere within amount of the preset
	vary {
		kspecs.keysValuesDo { |key, s|
			var e = entries[key];
			if(locked.includes(key).not and: { e[\vary] != false } and: { start[key].isNumber }) {
				values[key] = s.map((s.unmap(start[key]) + varyAmount.rand2).clip(0, 1));
				if(e[\steps].notNil) { values[key] = e[\steps][e[\steps].indexIn(values[key])] };
			}
		};
		edited = true;
		this.prShowValues;
		this.prScheduleRefresh;
		this.play;
	}

	randomPreset {
		var count = this.presetNames.size;
		if(count < 2) { ^this.play };
		this.loadPreset((n + (count - 1).rand + 1) % count, true);
	}

	lock { |key, bool = true|
		if(bool) { locked.add(key) } { locked.remove(key) };
		this.prShowLocks;
	}

	// the knobs as preset n of the synth under a name; answers n
	saveAs { |str|
		var i;
		str = (str ? "").asString.stripWhiteSpace;
		if(str.isEmpty) { str = "preset %".format(this.presetNames.size) };
		i = player.savePreset(str, this.sendValues);
		this.loadPreset(i, false);
		this.prHint("saved as % \"%\" - on this machine".format(i, str));
		^i
	}

	deletePreset {
		var names = this.presetNames;
		if(names.size < 2) {
			// the last of this machine's list: back to the file's (a synth whose file has none, sdgsine)
			if(player.hasOwnPresets) { ^this.filePresets };
			^this.prHint("the last preset stays")
		};
		player.removePreset(n);
		this.prHint("% deleted - the ones after it moved down by one".format(names[n]));
	}

	filePresets {
		player.restorePresets;
		this.prHint("% plays its own presets again".format(name));
	}

	update { |object, what ... args|
		if(what == \presets and: { args[0].asSymbol == name }) {
			{ if(this.isOpen) { this.loadPreset(n.min(this.presetNames.size - 1), false) } }.defer
		};
		if(what == \cmdPeriod or: { what == \output }) { { if(this.isOpen) { this.prStartMeter } }.defer };
	}

	// ------------------------------------------------------------------- the window

	prBuild {
		var col = this.colour, kit = this.class.prKit, cards, headerRow, perform, foot, panes;
		var bounds = Rect(140, 120, 1240, if(spec[\drum] == true) { 720 } { 740 });
		window = Window(name.asString, bounds).background_(Color(0.13, 0.13, 0.15));
		if(GUI.id == \qt) { window.view.palette = QPalette.dark };
		hintText = StaticText().font_(Font(Font.defaultSansFace, 9)).stringColor_(Color(0.55, 0.56, 0.62)).minWidth_(300);
		tidalText = StaticText().font_(Font(Font.defaultMonoFace, 10)).stringColor_(Color(0.40, 0.86, 0.60)).align_(\right).minWidth_(360);
		tidalText.mouseDownAction = { this.copyCode; nil };
		headerRow = this.prHeader(kit, col);
		display = UserView().minHeight_(170).background_(Color(0.09, 0.10, 0.12));
		display.drawFunc = { |v| this.prDrawDisplay(v) };
		meter = UserView().fixedWidth_(46).background_(Color(0.09, 0.10, 0.12));
		meter.drawFunc = { |v| this.prDrawMeter(v) };
		strip = UserView().fixedHeight_(34).background_(Color(0.13, 0.13, 0.15));
		strip.drawFunc = { |v| this.prDrawStrip(v) };
		strip.mouseDownAction = { |v, x, y| this.prStripClick(v, x, y); nil };
		perform = this.prPerformRow(kit, col);
		cards = this.prCards(kit, col);
		foot = HLayout(hintText, nil, tidalText).margins_([8, 0, 8, 0]);
		window.layout = VLayout(
			headerRow,
			[HLayout([display, stretch: 1], meter).spacing_(2).margins_(0), stretch: 1],
			strip,
			perform,
			cards,
			foot
		).margins_(8).spacing_(8);
		window.view.keyDownAction = { |v, char, mod, uni, keycode, key|
			if(char == $ ) { this.play; true } { nil }
		};
		window.onClose = { this.prClosed };
		this.prShowValues;
		this.prShowPresets;
		this.prStartMeter;
		this.prHint(spec[\hint] ? "drag a knob and let go to hear it - space plays - right click a knob to lock it against vary");
		window.front;
	}

	*prKit {
		^(knob: \FxKnob.asClass, choice: \FxChoice.asClass, button: \FxButton.asClass,
			card: \FxCard.asClass, pad: \FxPad.asClass, switch: \FxSwitch.asClass)
	}

	prHeader { |kit, col|
		var title = StaticText().string_(name.asString.replace("sdg", "").toUpper)
			.font_(Font(Font.defaultSansFace, 12, true)).stringColor_(col);
		var prev = kit[\button].new("<", { this.loadPreset(n - 1) }, 22);
		var next = kit[\button].new(">", { this.loadPreset(n + 1) }, 22);
		var save = kit[\button].new("save as...", { this.prSaveDialog }, 76);
		var more = kit[\button].new("...", { this.prMoreMenu }, 30);
		var copy = kit[\button].new(player.codeLabel, { this.copyCode }, 74);
		var edit = kit[\button].new("edit file", { player.edit }, 62);
		presetChoice = kit[\choice].new(nil, [], 200);
		presetChoice.action = { |c| this.loadPreset(c.value) };
		orbitChoice = kit[\choice].new(nil, player.outputs, 84);
		orbitChoice.action = { |c| orbit = c.value; player.output_(c.value); this.prStartMeter };
		^HLayout(title, View().fixedWidth_(12), prev.view, presetChoice.view, next.view, save.view, more.view,
			nil, orbitChoice.view, copy.view, edit.view).spacing_(6).margins_(0)
	}

	prMoreMenu {
		var names = this.presetNames;
		Menu(
			MenuAction("back to " ++ (names[n] ? "the preset"), { this.loadPreset(n) }),
			MenuAction("delete " ++ (names[n] ? "preset"), { this.deletePreset }).enabled_(names.size > 1),
			MenuAction("its own presets again", { this.filePresets }).enabled_(player.hasOwnPresets),
			MenuAction.separator,
			MenuAction("play on release", { }).checkable_(true).checked_(true).enabled_(false)
		).front;
	}

	prSaveDialog {
		var win, field, save, kit = this.class.prKit;
		win = Window("save a preset of %".format(name), Rect(window.bounds.left + 320, window.bounds.top + 300, 360, 76), false)
			.background_(Color(0.13, 0.13, 0.15));
		if(GUI.id == \qt) { win.view.palette = QPalette.dark };
		field = TextField().string_("my % %".format(name.asString.replace("sdg", ""), this.presetNames.size));
		save = { this.saveAs(field.string); win.close };
		field.action = { save.value };
		win.layout = VLayout(
			StaticText().string_("the knobs as %:% - a name to know it by".format(name, this.presetNames.size))
				.font_(Font(Font.defaultSansFace, 9)).stringColor_(Color(0.55, 0.56, 0.62)),
			HLayout(field, kit[\button].new("save", save, 52).view).spacing_(6)
		).margins_(8).spacing_(6);
		win.front;
		field.focus(true);
		^win
	}

	// four macros, the morph between two presets, vary
	prPerformRow { |kit, col|
		var macros, morph, vary, amount, small = Font(Font.defaultSansFace, 8);
		var dim = Color(0.55, 0.56, 0.62), names = this.presetNames.collect { |s, i| "% %".format(i, s) };
		macroObjs = List.new;
		macroKnobs = (spec[\macros] ? []).collect { |m, i|
			var k = kit[\knob].new(m[\name], ControlSpec(-100, 100, \lin, 0, 0, "%"), \medium, true);
			macroObjs.add(k);
			k.dec = 0;
			k.mapped_(0);
			k.hint = m[\text] ? "";
			k.hints = hintText;
			k.action = { |kk| this.setMacro(i, kk.mapped / 100) };
			k.view.mouseUpAction = { k.prUp; this.play; true };
			VLayout([k.view, align: \center],
				StaticText().string_(m[\text] ? "").font_(small).stringColor_(dim).align_(\center).fixedWidth_(104)
			).spacing_(1).margins_(0)
		};
		morphChoices = [
			kit[\choice].new("A", names, 130).value_(0),
			kit[\choice].new("B", names, 130).value_(1.min(names.size - 1).max(0))
		];
		morphChoices[0].action = { |c| this.setMorph(morphPos, c.value, nil) };
		morphChoices[1].action = { |c| this.setMorph(morphPos, nil, c.value) };
		morphFader = UserView().fixedSize_(Size(190, 40));
		morphFader.drawFunc = { |v| this.prDrawFader(v) };
		morphFader.mouseDownAction = { |v, x| this.setMorph(((x - 6) / (v.bounds.width - 12))); nil };
		morphFader.mouseMoveAction = { |v, x| this.setMorph(((x - 6) / (v.bounds.width - 12))); nil };
		morphFader.mouseUpAction = { this.play; nil };
		morph = kit[\card].new("morph", VLayout(
			HLayout(morphChoices[0].view, nil, morphChoices[1].view).spacing_(8),
			[morphFader, align: \center]).margins_(0).spacing_(2));
		amount = kit[\knob].new("amount", ControlSpec(0, 100, \lin, 0, 20, "%"), \medium);
		amount.dec = 0;
		amount.mapped_(varyAmount * 100);
		amount.action = { |k| varyAmount = k.mapped / 100 };
		amount.hints = hintText;
		amount.hint = "how far vary goes from the preset";
		vary = kit[\card].new("vary", HLayout(
			amount.view,
			VLayout(kit[\button].new("vary", { this.vary }, 110).view,
				kit[\button].new("random preset", { this.randomPreset }, 110).view,
				StaticText().string_("around the preset; right click\na knob to keep it still").font_(small).stringColor_(dim),
				nil).spacing_(5),
			nil).margins_(0).spacing_(8));
		^HLayout(
			[kit[\card].new("macros", HLayout(*(macroKnobs ++ [nil])).margins_(0).spacing_(4)).view, stretch: 5],
			[morph.view, stretch: 3],
			[vary.view, stretch: 2]
		).spacing_(8).margins_(0)
	}

	prCards { |kit, col|
		var row = (spec[\cards] ? []).collect { |c|
			var hs = (c[\knobs] ? []).collect { |e| this.prWidget(kit, e, col) };
			[kit[\card].new(c[\title], HLayout(*(hs ++ [nil])).margins_(0).spacing_(6), if(c[\coloured] == true) { col }).view,
				stretch: (c[\knobs] ? []).size * 10 + 6]
		};
		spec[\fold] !? { |f|
			// the fold's knobs are made the first time it opens: Qt counts hidden views in the window's width
			var built = false;
			foldView = View().layout_(HLayout().margins_(0).spacing_(6)).visible_(false);
			foldButton = kit[\button].new((f[\title] ? "more") ++ "  >", {
				if(built.not) {
					built = true;
					(f[\knobs] ? []).do { |e| foldView.layout.add(this.prWidget(kit, e, col)) };
					foldView.layout.add(nil);
					this.prShowValues;
				};
				foldView.visible = foldView.visible.not;
				foldButton.string = (f[\title] ? "more") ++ if(foldView.visible) { "  <" } { "  >" };
			}, 84);
			row = row.add([kit[\card].new(f[\title] ? "more", VLayout(foldButton.view, foldView).margins_(0).spacing_(4)).view, stretch: 12]);
		};
		if(spec[\drum] != true) { row = row.add([this.prPlayCard(kit, col), stretch: 26]) } { row = row.add([this.prPlayCard(kit, col), stretch: 14]) };
		^HLayout(*row).spacing_(8).margins_(0)
	}

	prPlayCard { |kit, col|
		var pad = kit[\pad].new("play", \trigger, 68, 90, nil, "space"), items = [];
		var sus;
		pad.colour = col;
		pad.action = { |p| if(p.value) { this.play } };
		if(spec[\drum] != true) {
			sus = kit[\knob].new("sustain", ControlSpec(0.05, 8, \exp, 0, 1, "s"), \medium);
			sus.mapped_(sustain);
			sus.action = { |k| sustain = k.mapped; this.prScheduleRefresh };
			sus.hints = hintText;
			sus.hint = "how long the note is held";
			knobs.add([\sustain, sus, ()]);
			items = items.add(sus.view);
		};
		^kit[\card].new("play", HLayout(*(items ++ [pad.view, nil])).margins_(0).spacing_(6)).view
	}

	// one knob (or a switch, or a stepped knob) and its caption
	prWidget { |kit, e, col|
		var key = e[\key].asSymbol, s = kspecs[key], w, holder, width, cap, size = e[\size] ? \medium;
		var label = e[\label] ?? { key.asString.replace("sdg", "") };
		if(e[\switch].notNil) {
			w = kit[\switch].new(e[\switch], false, nil, label);
			w.action = { |sw| this.setValue(key, (e[\values] ? [0, 1])[sw.value]); this.play };
			width = (w.view.bounds.width + 12).max(64);
		} {
			w = kit[\knob].new(label, s, size, e[\bipolar] ?? { s.minval < 0 and: { s.maxval > 0 } }, if(size == \big) { col });
			e[\box] !? { |b| w.box = b };
			e[\dec] !? { |d| w.dec = d };
			e[\floor] !? { |f| w.floorText = f };
			if(e[\steps].notNil) {
				w.stepNames = e[\names] ?? { e[\steps].collect { |x| x.asString } };
				w.action = { |k| this.setValue(key, e[\steps][k.mapped.round.asInteger]) };
			} {
				w.action = { |k| this.setValue(key, k.mapped) };
			};
			w.hints = hintText;
			w.hint = e[\text] ?? { notes[\params].detect { |pp| pp[\name].asSymbol == key } !? { |pp| pp[\text] } } ? "";
			w.view.mouseUpAction = { w.prUp; this.play; true };
			// right click: lock against vary, back to the preset, type a value
			w.view.mouseDownAction = { |v, x, y, mod, button, count|
				if((button ? 0) == 1) { this.prKnobMenu(key, w); true } { w.prDown(x, y, mod, button, count) }
			};
			width = kit[\knob].cellWidth(size);
		};
		knobs.add([key, w, e]);
		cap = e[\sub] !? { |t| StaticText().string_(t).font_(Font(Font.defaultSansFace, 8))
			.stringColor_(Color(0.55, 0.56, 0.62)).align_(\center).fixedWidth_(width + 8) };
		holder = View().fixedWidth_(width + 8);
		holder.layout = VLayout(*([[w.view, align: \center], cap].reject(_.isNil))).margins_(0).spacing_(1);
		^holder
	}

	prKnobMenu { |key, w|
		var isLocked = locked.includes(key);
		Menu(
			MenuAction(if(isLocked) { "let vary move it" } { "keep it still when varying" }, { this.lock(key, isLocked.not) }),
			MenuAction("back to the preset", { start[key] !? { |v| values[key] = v; this.prShowValues; this.prScheduleRefresh } }),
			MenuAction("type a value...", { w.prEdit })
		).front;
	}

	// the widgets to the model
	prShowValues {
		knobs.do { |triple|
			var key = triple[0], w = triple[1], e = triple[2], v;
			if(key == \sustain) { w.mapped_(sustain) } {
				v = values[key];
				if(v.isNumber) {
					case
					{ e[\switch].notNil } { w.value = (e[\values] ? [0, 1]).indexIn(v) }
					{ e[\steps].notNil } { w.mapped_(e[\steps].indexIn(v)) }
					{ w.mapped_(v) };
					if(w.respondsTo(\default_)) {
						start[key] !? { |sv| w.default = if(e[\steps].notNil) { e[\steps].indexIn(sv) } { sv } }
					};
				}
			}
		};
		macroObjs !? { macroObjs.do { |k, i| k.mapped_(macroPos[i] * 100) } };
		this.prShowLocks;
		this.prScheduleRefresh;
	}

	prShowLocks {
		knobs.do { |triple| if(triple[1].respondsTo(\highlight_)) { triple[1].highlight = locked.includes(triple[0]) } };
	}

	prShowPresets {
		var names = this.presetNames.collect { |s, i| "% %".format(i, s) };
		presetChoice !? {
			presetChoice.items = if(names.isEmpty) { ["no presets yet"] } { names };
			presetChoice.value = n;
			presetChoice.override = if(edited and: { names.notEmpty }) { names[n] ++ " *" };
			presetChoice.refresh;
		};
		morphChoices !? { morphChoices.do { |c| c.items = names; c.refresh } };
		strip !? { strip.refresh };
	}

	prScheduleRefresh {
		if(refreshPending) { ^this };
		refreshPending = true;
		{
			refreshPending = false;
			if(this.isOpen) {
				display.refresh;
				morphFader.refresh;
				tidalText.string = this.code;
				presetChoice.override = if(edited and: { this.presetNames.notEmpty }) { this.presetNames[n].asString ++ " *" };
				presetChoice.refresh;
			}
		}.defer(0.03);
	}

	prHint { |str| hintText !? { if(hintText.isClosed.not) { hintText.string = str } } }

	// ------------------------------------------------------------------- drawing

	prDrawValues { ^values.copy.putAll((sustain: sustain, note: note, n: n)) }

	prDrawDisplay { |v|
		var w = v.bounds.width, h = v.bounds.height, list = spec[\panes] ? [];
		var total = list.collect { |e| e[\w] ? 1 }.sum.max(0.001), x = 0, p = this.prDrawValues, col = this.colour;
		list.do { |e, i|
			var pw = (e[\w] ? 1) / total * w;
			SynthVoicePanes.draw(e[\type], Rect(x, 0, pw, h), e, p, col);
			if(i > 0) { Pen.strokeColor = Color.grey(1, 0.07); Pen.line(Point(x, 6), Point(x, h - 6)); Pen.stroke };
			x = x + pw;
		};
	}

	prDrawMeter { |v|
		var h = v.bounds.height, small = Font(Font.defaultSansFace, 9), tiny = Font(Font.defaultSansFace, 7);
		var dim = Color(0.55, 0.56, 0.62), y = { |db| db.linlin(-60, 6, h - 16, 24, \minmax) };
		var peak = max(levels[0], levels[2]);
		Pen.stringCenteredIn("OUT", Rect(0, 2, 30, 10), small, dim);
		Pen.stringCenteredIn(if(peak > 0.00001) { peak.ampdb.round(0.1).asString } { "-inf" }, Rect(0, 12, 30, 10), small, Color(0.86, 0.87, 0.89));
		[0, -6, -12, -24, -48].do { |db|
			Pen.strokeColor = Color(0.55, 0.56, 0.62, 0.4);
			Pen.line(Point(28, y.(db)), Point(32, y.(db)));
			Pen.stroke;
			Pen.stringLeftJustIn(db.asString, Rect(33, y.(db) - 6, 14, 12), tiny, dim);
		};
		[[6, levels[1], levels[0]], [17, levels[3], levels[2]]].do { |t|
			var y0 = y.(-60), yr = y.(if(t[1] > 0.000001) { t[1].ampdb } { -60 }), yp = y.(if(t[2] > 0.000001) { t[2].ampdb } { -60 });
			Pen.fillColor = Color.grey(0.16);
			Pen.fillRect(Rect(t[0], y.(6), 8, y0 - y.(6)));
			Pen.fillColor = Color(0.42, 0.76, 0.95);
			Pen.fillRect(Rect(t[0], yr, 8, y0 - yr));
			Pen.fillColor = Color(0.95, 0.96, 0.98);
			Pen.fillRect(Rect(t[0], yp - 1, 8, 1.5));
		};
	}

	// a keyboard for a pitched voice (c5 is note 0), the presets as pads for a drum
	prDrawStrip { |v|
		var w = v.bounds.width, h = v.bounds.height, names = this.presetNames, col = this.colour;
		var font = Font(Font.defaultSansFace, 9), tiny = Font(Font.defaultSansFace, 7);
		if(spec[\drum] == true) {
			var count = names.size.max(1), pw = w / count;
			names.do { |s, i|
				var r = Rect(i * pw + 1, 0, pw - 3, h - 1), on = (i == n);
				Pen.fillColor = if(on) { Color(0.98, 0.65, 0.20) } { Color(0.25, 0.25, 0.29) };
				Pen.addRoundedRect(r, 4, 4);
				Pen.fill;
				if(on.not) { Pen.strokeColor = SynthVoicePanes.fade(col, 0.45); Pen.addRoundedRect(r.insetBy(0.75, 0.75), 4, 4); Pen.stroke };
				Pen.stringCenteredIn(i.asString, Rect(r.left, 2, r.width, 12), font, if(on) { Color(0.13, 0.13, 0.15) } { Color(0.55, 0.56, 0.62) });
				Pen.stringCenteredIn(s, Rect(r.left + 2, 14, r.width - 4, 16), font, if(on) { Color(0.13, 0.13, 0.15) } { Color(0.86, 0.87, 0.89) });
			}
		} {
			var count = 21, kw = w / count, whites = #[0, 2, 4, 5, 7, 9, 11];
			count.do { |i|
				var k = whites[i % 7] + (12 * (i div: 7)) - 12;
				Pen.fillColor = if(k == note) { Color(0.98, 0.65, 0.20) } { Color.grey(0.78) };
				Pen.fillRect(Rect(i * kw + 0.5, 0, kw - 1, h - 1));
				if(k % 12 == 0) {
					Pen.stringCenteredIn(if(k == 0) { "c5 · note 0" } { "c" ++ (5 + (k div: 12)) }, Rect(i * kw - 14, h - 13, kw + 28, 12), tiny, Color.grey(0.25))
				};
			};
			count.do { |i|
				var k = whites[i % 7] + (12 * (i div: 7)) - 12;
				if(#[0, 1, 3, 4, 5].includes(i % 7) and: { i < (count - 1) }) {
					Pen.fillColor = if(k + 1 == note) { Color(0.98, 0.65, 0.20) } { Color.grey(0.1) };
					Pen.fillRect(Rect((i + 1) * kw - (kw * 0.3), 0, kw * 0.6, h * 0.58));
				}
			};
		}
	}

	prStripClick { |v, x, y|
		var w = v.bounds.width, h = v.bounds.height;
		if(spec[\drum] == true) {
			this.loadPreset((x / w * this.presetNames.size.max(1)).floor.asInteger, true)
		} {
			var kw = w / 21, i = (x / kw).floor.asInteger, frac = (x / kw) - i, whites = #[0, 2, 4, 5, 7, 9, 11];
			var k = whites[i % 7] + (12 * (i div: 7)) - 12;
			// a black key: the upper part of the strip, near the edge between two white keys
			if(y < (h * 0.58)) {
				if(frac > 0.7 and: { #[0, 1, 3, 4, 5].includes(i % 7) }) { k = k + 1 };
				if(frac < 0.3 and: { #[1, 2, 4, 5, 6].includes(i % 7) }) { k = k - 1 };
			};
			note = k;
			v.refresh;
			this.prScheduleRefresh;
			this.play;
		}
	}

	prDrawFader { |v|
		var w = v.bounds.width, cy = 14, col = this.colour;
		Pen.fillColor = Color(0.25, 0.25, 0.29);
		Pen.addRoundedRect(Rect(6, cy - 3, w - 12, 6), 3, 3);
		Pen.fill;
		Pen.fillColor = SynthVoicePanes.fade(col, 0.8);
		Pen.addRoundedRect(Rect(6, cy - 3, (w - 12) * morphPos, 6), 3, 3);
		Pen.fill;
		Pen.fillColor = Color(0.95, 0.95, 0.97);
		Pen.addRoundedRect(Rect(6 + ((w - 12) * morphPos) - 5, cy - 10, 10, 20), 3, 3);
		Pen.fill;
		Pen.stringCenteredIn("% \\% B - the knobs move with it".format((morphPos * 100).round.asInteger),
			Rect(0, cy + 12, w, 12), Font(Font.defaultSansFace, 8), Color(0.55, 0.56, 0.62));
	}

	// ------------------------------------------------------------------- the meter

	prStartMeter {
		player.startMeter({ |l| levels = l.collect(_.asFloat) });
		meterRoutine !? (_.stop);
		meterRoutine = SkipJack({ levels = levels * 0.92; meter.refresh }, 0.05, { this.isOpen.not }, name.asString ++ " meter");
	}

	prClosed {
		player.stopMeter;
		meterRoutine !? (_.stop);
		player.removeDependant(this);
		all.keysValuesDo { |k, w| if(w === this) { all.removeAt(k) } };
	}
}
