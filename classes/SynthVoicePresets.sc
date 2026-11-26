// =====================================================================
// SynthVoicePresets - a voice's presets as changed in its window (save as...,
// delete), kept on this machine outside the repo: a file per voice in
// SynthVoicePresets.folder holding the whole list. While a voice has one, it
// replaces the presets its class gives; forget takes it away. One preset a
// line, plain SuperCollider, editable by hand.
//
//   SynthVoicePresets.read(\sdgkick);      // nil until one was saved or deleted
//   SynthVoicePresets.folder.openOS;
//
// SuperDirtGUI keeps its own (SDGSynthPresets, the same format) for what plays
// in SuperDirt; a voice played on its own uses this one.
// =====================================================================

SynthVoicePresets {
	classvar folder;

	*folder { ^folder ?? { Platform.userAppSupportDir +/+ "synth-voice-presets" } }
	*folder_ { |path| folder = path }

	*fileFor { |voice| ^this.folder +/+ voice.asString ++ ".scd" }

	*exists { |voice| ^File.exists(this.fileFor(voice)) }

	*read { |voice|
		var file = this.fileFor(voice), list;
		if(File.exists(file).not) { ^nil };
		list = try { File.readAllString(file).interpret } { nil };
		if(list.isKindOf(SequenceableCollection).not) {
			"SynthVoicePresets: % could not be read - the voice's own presets play".format(file).warn;
			^nil
		};
		^list.select { |p| p.isKindOf(Dictionary) }.collect { |p| p.as(Event) }
	}

	*write { |voice, list|
		var file = this.fileFor(voice), text;
		File.mkdir(this.folder);
		text = "// presets of % saved from its window, one per n\n[\n".format(voice)
			++ list.collect { |p|
				var keys = p.keys.asArray.reject { |k| k == \presetName }.sort;
				"\t(presetName: " ++ (p[\presetName] ? "").asString.asCompileString
				++ keys.collect { |k| ", " ++ k ++ ": " ++ p[k].asCompileString }.join ++ ")"
			}.join(",\n") ++ "\n]\n";
		File.use(file, "w", { |f| f.write(text) });
		^file
	}

	*forget { |voice|
		var file = this.fileFor(voice);
		if(File.exists(file)) { File.delete(file) };
	}
}
