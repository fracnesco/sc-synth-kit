// =====================================================================
// SynthVoicePlayer - what a SynthVoiceWindow plays through when a voice is
// on its own: the voice's solo def on a server, its presets (the class's, or
// this machine's list in SynthVoicePresets), a meter on the output it plays
// into, and a line of SuperCollider for what is dialled.
//
//   SynthVoiceWindow.open(SynthVoicePlayer(DMKick, s));    // what DMKick.gui does
//
// SuperDirtGUI has its own player (SDGVoicePlayer) with the same messages,
// playing \dirt events into an orbit and keeping presets in SuperDirt.
// A player notifies \presets when its presets change.
// =====================================================================

SynthVoicePlayer {
	var <voice, <server, <output = 0, meterSynth, meterFunc, meterID;

	*new { |voice, server| ^super.newCopyArgs(voice, server ? Server.default).init }

	init {
		meterID = 1000.rand + 7000;
		voice.soloDef.add;
	}

	name { ^voice.voiceName }
	title { ^voice.name.asString }
	desc { ^SynthDescLib.global[voice.soloName] }
	notes { ^voice.notes }
	isDrum { ^voice.isDrum }

	panel {
		var file = voice.panelFile, p;
		if(File.exists(file).not) { ^nil };
		p = try { file.load } { |err| "SynthVoicePlayer: % - %".format(file.basename, err.errorString).warn; nil };
		^if(p.isKindOf(Dictionary)) { p.as(Event) }
	}

	// ----- presets

	presetList { ^SynthVoicePresets.read(this.name) ?? { voice.presets } }
	presetNames { ^this.presetList.collect { |p, i| (p[\presetName] ? "preset %".format(i)).asString } }

	presetValues { |i|
		var p = this.presetList[i ? 0] ? (), out = ();
		p.keysValuesDo { |key, v| if(#[\presetName, \unitDuration].includes(key).not and: { v.isNumber }) { out[key] = v } };
		^out
	}

	// how long preset i's note lasts when nothing says otherwise: a ringing preset's unitDuration, or nil
	presetLength { |i| ^(this.presetList[i ? 0] ? ())[\unitDuration] }

	hasOwnPresets { ^SynthVoicePresets.exists(this.name) }

	savePreset { |str, values|
		var list = this.presetList.collect(_.copy).asArray, p = (presetName: str.asString);
		values.keysValuesDo { |k, v| if(v.isNumber) { p[k] = v } };
		list = list.add(p);
		SynthVoicePresets.write(this.name, list);
		this.changed(\presets, this.name);
		^list.size - 1
	}

	removePreset { |i|
		var list = this.presetList.collect(_.copy).asArray;
		if(i.isNil or: { i < 0 } or: { i >= list.size }) { ^false };
		list.removeAt(i);
		SynthVoicePresets.write(this.name, list);
		this.changed(\presets, this.name);
		^true
	}

	restorePresets {
		SynthVoicePresets.forget(this.name);
		this.changed(\presets, this.name);
	}

	// ----- playing

	outputs { ^(0..7).collect { |i| "out %-%".format(i * 2, i * 2 + 1) } }
	output_ { |i| output = i ? 0 }

	play { |values, n, note, sustain|
		var args = (freq: 261.6256 * (note ? 0).midiratio, out: output * 2);
		if(server.serverRunning.not) { ^"SynthVoicePlayer: % is not running - boot it to hear the voice".format(server).warn };
		values.keysValuesDo { |k, v| if(v.isNumber) { args[k] = v } };
		sustain !? { args[\sustain] = sustain };
		^Synth(voice.soloName, args.asPairs, server)
	}

	codeLabel { ^"copy code" }

	// the sound as SuperCollider: the preset, the note, what moved away from it
	codeFor { |n, note, sustain, changed|
		var parts = ["n: " ++ n];
		if(note != 0) { parts = parts.add("note: " ++ note) };
		sustain !? { parts = parts.add("sustain: " ++ SynthVoice.codeNumber(sustain)) };
		changed.keys.asArray.sort.do { |k| parts = parts.add("%: %".format(k, changed[k].round(0.0001))) };
		^"%.play((%))".format(voice.name, parts.join(", "))
	}

	edit {
		var file = voice.filenameSymbol.asString, doc = \Document.asClass;
		if(doc.notNil and: { \ScIDE.asClass.notNil } and: { \ScIDE.asClass.connected }) { doc.open(file) } { file.openOS };
	}

	// ----- the meter: peak and rms of the output it plays into, func gets [peakL, rmsL, peakR, rmsR]

	startMeter { |func|
		this.stopMeter;
		if(server.serverRunning.not) { ^this };
		SynthDef(\synthvoice_meter, { |bus, id|
			SendPeakRMS.kr(In.ar(bus, 2), 20, 1.5, '/synthvoice_meter', id)
		}).add;
		meterFunc = OSCFunc({ |msg| if(msg[2] == meterID) { func.value(msg.copyToEnd(3)) } }, '/synthvoice_meter', server.addr).fix;
		fork {
			server.sync;
			meterSynth = Synth.tail(server.defaultGroup, \synthvoice_meter, [\bus, output * 2, \id, meterID]);
		};
	}

	stopMeter {
		meterFunc !? (_.free);
		meterFunc = nil;
		meterSynth !? { if(server.serverRunning) { meterSynth.free } };
		meterSynth = nil;
	}

	free { this.stopMeter }
}
