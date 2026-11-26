// =====================================================================
// SynthVoicePanes - what the display of a synth's window (SynthVoiceWindow) can
// draw: a pane per idea, drawn from the window's values with Pen.
//
//   voices    oscillators as bars at their detune in cents, a tooth each, the stereo field
//   filter    a low/high/band pass on log Hz as the knobs set it, opened by an envelope or moving
//   env       levels in time: one filled curve, others dashed on the same clock
//   pitch     the pitch in time, in semitones from the note
//   fm        modulator and carrier, the sidebands they make (reflected ones in another colour)
//   partials  what rings: a stick a partial on log Hz
//   wave      one or two cycles of the wave, the plain one dashed behind
//   hits      hits in time (a stick each, or dots at their pitch)
//   stops     a knob that morphs between named things
//   vowel     three formants over the voice's harmonics
//   curve     a value across the keyboard or a knob
//
// A pane is an Event: (type: \filter, w: 1.2, cut: { |p| p[\sdgcut] }, ...) - every
// value may be a function of the window's values p. A panel file (panels/<synth>.scd)
// lists them; SynthVoicePanes.draw(type, rect, pane, p, colour) draws one.
// =====================================================================

SynthVoicePanes {
	classvar <panes, p, id, small, tiny, font, dim, txt, wave, area, fmt, col;

	*initClass {
		Class.initClassTree(Color);
		dim = Color(0.55, 0.56, 0.62);
		txt = Color(0.86, 0.87, 0.89);
		wave = Color(0.42, 0.76, 0.95);
		fmt = { |v, u| this.format(v, u) };
		col = { |c| switch(c, \wave, { wave }, \dim, { dim }, \id, { id }, { c ? id }) };
		// a titled pane: caption and readout on the top line, answers the plot rect
		area = { |r, title, readout, left = 30|
			var tw;
			title = (title ? "").asString;
			tw = title.bounds(small).width + 6;
			Pen.stringLeftJustIn(title, Rect(r.left + 8, r.top + 3, tw, 14), small, dim);
			Pen.stringRightJustIn(readout ? "", Rect(r.left + 12 + tw, r.top + 3, r.width - tw - 20, 14), small, this.fade(txt, 0.8));
			Rect(r.left + left, r.top + 24, r.width - left - 12, r.height - 44)
		};
		panes = (
			// oscillators: a bar a voice at its detune in cents, a tooth on top, a line for the stereo field
			voices: { |r, a|
				var vs = a[\voices].value(p), range = a[\range] ? 120, st = a[\stereo].value(p);
				var b = area.(r, a[\title] ? "oscillators", a[\readout].value(p), 14);
				var top = Rect(b.left, b.top + 12, b.width, b.height - if(st.notNil) { 42 } { 12 });
				var x = { |ct| top.left + ct.linlin(range.neg, range, 8, top.width - 8) };
				Pen.fillColor = SynthVoicePanes.fade(id, 0.06); Pen.fillRect(top);
				[range.neg, range.neg / 2, 0, range / 2, range].do { |ct|
					Pen.strokeColor = SynthVoicePanes.fade(dim, if(ct == 0) { 0.5 } { 0.2 });
					Pen.line(Point(x.(ct), top.top), Point(x.(ct), top.bottom)); Pen.stroke;
					Pen.stringCenteredIn(if(ct == 0) { "0 ct" } { ct.round.asInteger.asString }, Rect(x.(ct) - 20, top.bottom + 1, 40, 11), small, dim);
				};
				vs.do { |v, i|
					var h = v[\level].clip(0.04, 1) * (top.height - 22), px = x.(v[\ct]), c = if(v[\main] == true) { wave } { id };
					Pen.fillColor = SynthVoicePanes.fade(c, 0.35); Pen.fillRect(Rect(px - 3, top.bottom - h, 6, h));
					Pen.strokeColor = c; Pen.width = 1.5;
					switch(v[\shape] ? \saw,
						\saw, { Pen.moveTo(Point(px - 7, top.bottom - h)); Pen.lineTo(Point(px + 7, top.bottom - h - 9)); Pen.lineTo(Point(px + 7, top.bottom - h)) },
						\square, { Pen.moveTo(Point(px - 7, top.bottom - h)); Pen.lineTo(Point(px - 7, top.bottom - h - 8)); Pen.lineTo(Point(px, top.bottom - h - 8)); Pen.lineTo(Point(px, top.bottom - h)); Pen.lineTo(Point(px + 7, top.bottom - h)) },
						\sine, { 15.do { |k| var pt = Point(px - 7 + k, top.bottom - h - 4 - (sin(k / 14 * 2pi) * 4)); if(k == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } } },
						\noise, { 15.do { |k| var pt = Point(px - 7 + k, top.bottom - h - 4 - (sin(k * 7.3) * cos(k * 3.1) * 5)); if(k == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } } }
					);
					Pen.stroke; Pen.width = 1;
					v[\label] !? { |l| Pen.stringCenteredIn(l, Rect(px - 34, top.bottom - h - 24, 68, 11), tiny, SynthVoicePanes.fade(c, 0.9)) };
				};
				st !? {
					var y = b.bottom + 9;
					Pen.strokeColor = SynthVoicePanes.fade(dim, 0.5); Pen.line(Point(b.left + 12, y), Point(b.right - 12, y)); Pen.stroke;
					Pen.stringLeftJustIn("L", Rect(b.left, y - 6, 10, 12), small, dim);
					Pen.stringRightJustIn("R", Rect(b.right - 10, y - 6, 10, 12), small, dim);
					st.do { |pos, i|
						Pen.fillColor = if(vs[i].notNil and: { vs[i][\main] == true }) { wave } { id };
						Pen.addOval(Rect(pos.linlin(-1, 1, b.left + 12, b.right - 12) - 3, y - 3, 6, 6)); Pen.fill;
					}
				};
			},

			// a filter on log Hz: as the knobs say, solid; opened by the note or moved, dashed
			filter: { |r, a|
				var cut = a[\cut].value(p), q = a[\q].value(p) ? 0.1, open = a[\open].value(p), move = a[\move].value(p);
				var mode = a[\mode] ? \lp, fund = a[\fund].value(p), k = q * 3.6;
				var b = area.(r, a[\title] ? "filter", a[\readout].value(p));
				var x = { |f| b.left + f.clip(30, 20000).explin(30, 20000, 0, b.width) }, y = { |db| b.top + db.linlin(-36, 18, b.height, 0) };
				var lp = { |w| var mag = (1 + (w * w)).squared, ph = 4 * atan(w); 20 * log10((1 + k) / sqrt(mag.squared + k.squared + (2 * mag * k * cos(ph)))) };
				var gain = { |f, fc|
					var w = f / fc;
					switch(mode,
						\lp, { lp.(w) },
						\hp, { lp.(1 / w) },
						\bp, { var bq = 0.6 + (q * 12); -10 * log10(1 + (bq.squared * (w - (1 / w)).squared)) }
					)
				};
				var curve = { |fc| 90.do { |i| var f = i.linexp(0, 89, 30, 20000), pt = Point(x.(f), y.(gain.(f, fc)).clip(b.top, b.bottom)); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } } };
				[100, 1000, 10000].do { |f, i|
					Pen.strokeColor = SynthVoicePanes.fade(dim, 0.2); Pen.line(Point(x.(f), b.top), Point(x.(f), b.bottom)); Pen.stroke;
					Pen.stringCenteredIn(["100", "1k", "10k"][i], Rect(x.(f) - 20, b.bottom + 1, 40, 11), small, dim);
				};
				[0, -12, -24].do { |db|
					Pen.strokeColor = SynthVoicePanes.fade(dim, if(db == 0) { 0.4 } { 0.15 }); Pen.line(Point(b.left, y.(db)), Point(b.right, y.(db))); Pen.stroke;
					Pen.stringRightJustIn(db.asString, Rect(b.left - 28, y.(db) - 6, 24, 12), small, dim);
				};
				if(fund.notNil) {
					40.do { |n| var f = fund * (n + 1); if(f < 20000) {
						Pen.strokeColor = SynthVoicePanes.fade(wave, 0.28); Pen.line(Point(x.(f), b.bottom), Point(x.(f), y.((-6 - (20 * log10(n + 1))) * 0.6))); Pen.stroke } }
				} {
					// noise: everything is there to be filtered
					Pen.fillColor = SynthVoicePanes.fade(wave, 0.10); Pen.fillRect(Rect(b.left, y.(-9), b.width, b.bottom - y.(-9)));
				};
				open !? {
					open = open.clip(30, 18000);
					Pen.fillColor = SynthVoicePanes.fade(id, 0.08); Pen.fillRect(Rect.fromPoints(Point(x.(cut), b.top), Point(x.(open), b.bottom)));
					Pen.strokeColor = SynthVoicePanes.fade(id, 0.55); Pen.width = 1.5; Pen.lineDash = FloatArray[4, 3]; curve.(open); Pen.stroke; Pen.lineDash = FloatArray[1, 0];
					if((x.(open) - x.(cut)).abs > 30) {
						Pen.strokeColor = SynthVoicePanes.fade(id, 0.7); Pen.width = 1;
						Pen.line(Point(x.(cut) + 6, b.top + 8), Point(x.(open) - 4, b.top + 8)); Pen.stroke;
						Pen.stringCenteredIn(a[\openLabel] ? "env", Rect(min(x.(cut), x.(open)), b.top + 9, (x.(open) - x.(cut)).abs, 12), small, SynthVoicePanes.fade(id, 0.9));
					}
				};
				move !? {
					var lo = (cut * (2 ** move.neg)).clip(30, 18000), hi = (cut * (2 ** move)).clip(30, 18000);
					Pen.fillColor = SynthVoicePanes.fade(id, 0.08); Pen.fillRect(Rect.fromPoints(Point(x.(lo), b.top), Point(x.(hi), b.bottom)));
					Pen.strokeColor = SynthVoicePanes.fade(id, 0.5); Pen.width = 1.5; Pen.lineDash = FloatArray[4, 3]; curve.(lo); Pen.stroke; curve.(hi); Pen.stroke; Pen.lineDash = FloatArray[1, 0];
					Pen.stringCenteredIn(a[\openLabel] ? "moves", Rect(x.(lo), b.top + 2, x.(hi) - x.(lo), 12), small, SynthVoicePanes.fade(id, 0.9));
				};
				Pen.strokeColor = id; Pen.width = 2; curve.(cut); Pen.stroke; Pen.width = 1;
				Pen.fillColor = SynthVoicePanes.handle; Pen.addOval(Rect(x.(cut) - 4, y.(gain.(cut, cut)).clip(b.top, b.bottom) - 4, 8, 8)); Pen.fill;
			},

			// levels in time: one filled curve, the others dashed on the same clock
			env: { |r, a|
				var len = a[\len].value(p), curves = a[\curves].value(p);
				var b = area.(r, a[\title] ? "note", a[\readout].value(p) ?? { "% long".format(fmt.(len, "s")) }, 14);
				var x = { |t| b.left + t.linlin(0, len, 0, b.width) }, y = { |v| b.bottom - (v.clip(0, 1) * (b.height - 6)) };
				[0, len / 2, len].do { |t, i|
					Pen.strokeColor = SynthVoicePanes.fade(dim, 0.25); Pen.line(Point(x.(t), b.top), Point(x.(t), b.bottom)); Pen.stroke;
					if(i == 2) { Pen.stringRightJustIn(fmt.(t, "s"), Rect(b.right - 60, b.bottom + 1, 60, 11), small, dim) } {
						Pen.stringCenteredIn(if(i == 0) { "0" } { fmt.(t, "s") }, Rect(x.(t) - 24, b.bottom + 1, 48, 11), small, dim) };
				};
				curves.do { |c, ci|
					var colour = col.(c[\colour] ? if(ci == 0) { \wave } { \id }), peakT = 0, peakV = 0;
					100.do { |i|
						var t = i / 99 * len, v = c[\func].value(t), pt = Point(x.(t), y.(v));
						if(v > peakV) { peakV = v; peakT = t };
						if(i == 0) { Pen.moveTo(Point(x.(0), y.(0))) }; Pen.lineTo(pt)
					};
					Pen.lineTo(Point(x.(len), y.(0)));
					Pen.strokeColor = colour; Pen.width = 1.5;
					if(ci == 0) { Pen.fillColor = SynthVoicePanes.fade(colour, 0.18); Pen.fillStroke } { Pen.lineDash = FloatArray[4, 3]; Pen.stroke; Pen.lineDash = FloatArray[1, 0] };
					Pen.width = 1;
					c[\label] !? { |l|
						var ly = b.top + 4 + (ci * 13), lw = l.bounds(small).width;
						Pen.strokeColor = colour; Pen.width = 1.5; if(ci > 0) { Pen.lineDash = FloatArray[4, 3] };
						Pen.line(Point(b.right - lw - 26, ly + 6), Point(b.right - lw - 8, ly + 6)); Pen.stroke; Pen.lineDash = FloatArray[1, 0]; Pen.width = 1;
						Pen.stringRightJustIn(l, Rect(b.right - lw - 4, ly, lw + 2, 12), small, colour) };
				};
			},

			// the pitch in time, in semitones from the note
			pitch: { |r, a|
				var len = a[\len].value(p), range = a[\range].value(p), f = a[\func];
				var b = area.(r, a[\title] ? "pitch", a[\readout].value(p), 30);
				var lo = range[0], hi = range[1];
				var x = { |t| b.left + t.linlin(0, len, 0, b.width) }, y = { |s| b.bottom - s.linlin(lo, hi, 4, b.height - 4) };
				var step = if((hi - lo) > 30) { 12 } { if((hi - lo) > 8) { 6 } { 1 } };
				(lo.round(step), lo.round(step) + step .. hi).do { |s|
					Pen.strokeColor = SynthVoicePanes.fade(dim, if(s == 0) { 0.5 } { 0.18 }); Pen.line(Point(b.left, y.(s)), Point(b.right, y.(s))); Pen.stroke;
					Pen.stringRightJustIn(if(s == 0) { a[\zero] ? "note" } { if(s > 0) { "+" ++ s.asInteger } { s.asInteger.asString } }, Rect(b.left - 30, y.(s) - 6, 26, 12), small, dim);
				};
				Pen.stringLeftJustIn("0", Rect(b.left, b.bottom + 1, 30, 11), small, dim); Pen.stringRightJustIn(fmt.(len, "s"), Rect(b.right - 60, b.bottom + 1, 60, 11), small, dim);
				a[\more].do { |g|
					Pen.strokeColor = SynthVoicePanes.fade(id, 0.55); Pen.width = 1.5; Pen.lineDash = FloatArray[4, 3];
					160.do { |i| var t = i / 159 * len, pt = Point(x.(t), y.(g.value(t, p).clip(lo, hi))); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } };
					Pen.stroke; Pen.lineDash = FloatArray[1, 0];
				};
				Pen.strokeColor = id; Pen.width = 2;
				160.do { |i| var t = i / 159 * len, pt = Point(x.(t), y.(f.value(t, p).clip(lo, hi))); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } };
				Pen.stroke; Pen.width = 1;
				Pen.fillColor = SynthVoicePanes.handle; Pen.addOval(Rect(x.(0) - 4, y.(f.value(0, p).clip(lo, hi)) - 4, 8, 8)); Pen.fill;
				a[\note] !? { |s| Pen.stringLeftJustIn(s, Rect(b.left + 14, b.top, b.width - 14, 12), small, SynthVoicePanes.fade(id, 0.9)) };
			},

			// two operators and what they make: sidebands at the carrier plus and minus the modulator
			fm: { |r, a|
				var ratio = a[\ratio].value(p), index = a[\index].value(p).clip(0, 14);
				var b = area.(r, a[\title] ? "fm", a[\readout].value(p) ?? { "x% · index %".format(ratio.round(0.01), index.round(0.1)) }, 14);
				var boxY = b.top + 2, sp = Rect(b.left, b.top + 52, b.width, b.height - 52), maxH = a[\span] ? 16;
				var bessel = { |n, xx| var sum = 0, term; 40.do { |m|
					term = ((xx / 2) ** ((2 * m) + n)) * (-1 ** m);
					m.do { |j| term = term / (j + 1) }; (m + n).do { |j| term = term / (j + 1) };
					sum = sum + term }; sum };
				var x = { |h| sp.left + h.linlin(0, maxH, 6, sp.width - 6) };
				var op = { |rect, label, sub, c|
					Pen.fillColor = SynthVoicePanes.fade(c, 0.18); Pen.strokeColor = c; Pen.addRoundedRect(rect, 4, 4); Pen.fillStroke;
					Pen.stringCenteredIn(label, Rect(rect.left, rect.top + 3, rect.width, 13), font, txt);
					Pen.stringCenteredIn(sub, Rect(rect.left, rect.top + 17, rect.width, 12), small, c);
				};
				var m = Rect(b.left + (b.width * 0.08), boxY, b.width * 0.32, 34), c = Rect(b.left + (b.width * 0.60), boxY, b.width * 0.32, 34);
				op.(m, "modulator", "x " ++ ratio.round(0.01), id); op.(c, "carrier", (a[\carrierLabel].value(p) ? "the note").asString, wave);
				Pen.strokeColor = id; Pen.width = index.linlin(0, 14, 1, 7);
				Pen.line(Point(m.right + 3, m.center.y), Point(c.left - 8, m.center.y)); Pen.stroke; Pen.width = 1;
				Pen.fillColor = id; Pen.moveTo(Point(c.left - 2, m.center.y)); Pen.lineTo(Point(c.left - 10, m.center.y - 5)); Pen.lineTo(Point(c.left - 10, m.center.y + 5)); Pen.fill;
				Pen.stringCenteredIn("index " ++ index.round(0.1), Rect(m.right, m.top - 1, c.left - m.right, 11), small, id);
				a[\extra].value(p) !? { |s| Pen.stringCenteredIn(s, Rect(b.left, m.bottom + 3, b.width, 11), small, dim) };
				Pen.strokeColor = SynthVoicePanes.fade(dim, 0.4); Pen.line(Point(sp.left, sp.bottom), Point(sp.right, sp.bottom)); Pen.stroke;
				[1, 4, 8, 12, 16].do { |h| if(h <= maxH) { Pen.stringCenteredIn(if(h == 1) { "note" } { "x" ++ h }, Rect(x.(h) - 16, sp.bottom + 1, 32, 11), small, dim) } };
				(-12..12).do { |kk|
					var raw = (a[\carrier].value(p) ? 1) + (kk * ratio), h = raw.abs, amp = bessel.(kk.abs, index).abs;
					if(h <= maxH and: { amp > 0.02 }) {
						Pen.strokeColor = case { kk == 0 } { wave } { raw < 0 and: { a[\reflect] == true } } { SynthVoicePanes.gain } { id }; Pen.width = 2;
						Pen.line(Point(x.(h), sp.bottom), Point(x.(h), sp.bottom - (amp.clip(0, 1) * (sp.height - 4)))); Pen.stroke;
					}
				};
				Pen.width = 1;
				if(a[\reflect] == true) {
					Pen.stringRightJustIn("folded back below 0 Hz", Rect(sp.right - 200, sp.top, 200, 11), small, SynthVoicePanes.gain);
					Pen.stringRightJustIn("sidebands", Rect(sp.right - 200, sp.top + 12, 200, 11), small, id);
				};
			},

			// a value across something (the keyboard, a knob): one curve, 0..1 up
			curve: { |r, a|
				var b = area.(r, a[\title], a[\readout].value(p), 30), xs = a[\xs], ref = a[\ref];
				var x = { |u| b.left + (u * b.width) }, y = { |v| b.bottom - (v.clip(0, 1.1) * (b.height - 8)) };
				xs.do { |l, i| var u = i / (xs.size - 1);
					Pen.strokeColor = SynthVoicePanes.fade(dim, 0.18); Pen.line(Point(x.(u), b.top), Point(x.(u), b.bottom)); Pen.stroke;
					Pen.stringCenteredIn(l, Rect(x.(u) - 24, b.bottom + 1, 48, 11), small, dim) };
				a[\ylabels] !? { |yl| yl.do { |pair| Pen.stringRightJustIn(pair[1], Rect(b.left - 30, y.(pair[0]) - 6, 26, 12), small, dim);
					Pen.strokeColor = SynthVoicePanes.fade(dim, 0.15); Pen.line(Point(b.left, y.(pair[0])), Point(b.right, y.(pair[0]))); Pen.stroke } };
				ref !? { Pen.strokeColor = SynthVoicePanes.fade(wave, 0.6); Pen.lineDash = FloatArray[4, 3];
					120.do { |i| var u = i / 119, pt = Point(x.(u), y.(ref.value(u, p))); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } }; Pen.stroke; Pen.lineDash = FloatArray[1, 0] };
				Pen.strokeColor = id; Pen.width = 2;
				120.do { |i| var u = i / 119, pt = Point(x.(u), y.(a[\func].value(u, p))); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } };
				Pen.stroke; Pen.width = 1;
				a[\label] !? { |l| Pen.stringLeftJustIn(l, Rect(b.left + 6, b.top + 2, b.width - 6, 12), small, id) };
				a[\refLabel] !? { |l| Pen.stringLeftJustIn(l, Rect(b.left + 6, b.top + 15, b.width - 6, 12), small, wave) };
				a[\mark] !? { |m| var u = m.value(p); Pen.fillColor = SynthVoicePanes.handle; Pen.addOval(Rect(x.(u) - 4, y.(a[\func].value(u, p)) - 4, 8, 8)); Pen.fill };
			},

			// what rings: a stick a partial on log Hz, its height how loud, its fade how soon it dies
			partials: { |r, a|
				var list = a[\list].value(p);
				var b = area.(r, a[\title] ? "partials", a[\readout].value(p), 14);
				var lo = a[\lo] ? 30, hi = a[\hi] ? 20000;
				var x = { |f| b.left + f.clip(lo, hi).explin(lo, hi, 4, b.width - 4) };
				[100, 1000, 10000].do { |f, i| if(f > lo and: { f < hi }) {
					Pen.strokeColor = SynthVoicePanes.fade(dim, 0.2); Pen.line(Point(x.(f), b.top), Point(x.(f), b.bottom)); Pen.stroke;
					Pen.stringCenteredIn(["100", "1k", "10k"][i], Rect(x.(f) - 20, b.bottom + 1, 40, 11), small, dim) } };
				a[\band].value(p) !? { |band| if((band[2] ? 0.5) > 0.05) {
					Pen.fillColor = SynthVoicePanes.fade(wave, 0.12); Pen.fillRect(Rect.fromPoints(Point(x.(band[0]), b.top + (b.height * (1 - (band[2] ? 0.5)))), Point(x.(band[1]), b.bottom)));
					Pen.stringCenteredIn(band[3] ? "noise", Rect(x.(band[0]), b.top + (b.height * (1 - (band[2] ? 0.5))) - 12, x.(band[1]) - x.(band[0]), 11), tiny, wave);
					} };
				Pen.strokeColor = SynthVoicePanes.fade(dim, 0.4); Pen.line(Point(b.left, b.bottom), Point(b.right, b.bottom)); Pen.stroke;
				list.do { |e|
					var c = col.(e[\colour] ? \id), h = e[\level].clip(0.03, 1) * (b.height - 14), px = x.(e[\hz]);
					Pen.strokeColor = SynthVoicePanes.fade(c, e[\fade] ? 1); Pen.width = e[\width] ? 2.5;
					Pen.line(Point(px, b.bottom), Point(px, b.bottom - h)); Pen.stroke;
					e[\label] !? { |l| Pen.stringCenteredIn(l, Rect(px - 30, b.bottom - h - 12, 60, 11), tiny, c) };
				};
				Pen.width = 1;
			},

			// one or two cycles of the wave, the plain one dashed behind
			wave: { |r, a|
				var b = area.(r, a[\title] ? "wave", a[\readout].value(p), 14), cycles = a[\cycles] ? 2;
				var x = { |ph| b.left + (ph / cycles * b.width) }, y = { |v| b.center.y - (v.clip(-1.1, 1.1) * (b.height * 0.42)) };
				var draw = { |f| 240.do { |i| var ph = i / 239 * cycles, pt = Point(x.(ph), y.(f.value(ph % 1, p, ph))); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } } };
				Pen.strokeColor = SynthVoicePanes.fade(dim, 0.4); Pen.line(Point(b.left, b.center.y), Point(b.right, b.center.y)); Pen.stroke;
				a[\ref] !? { |f| Pen.strokeColor = SynthVoicePanes.fade(wave, 0.6); Pen.lineDash = FloatArray[4, 3]; draw.(f); Pen.stroke; Pen.lineDash = FloatArray[1, 0] };
				Pen.strokeColor = id; Pen.width = 2; draw.(a[\func]); Pen.stroke; Pen.width = 1;
				a[\refLabel] !? { |l| Pen.stringLeftJustIn(l, Rect(b.left + 4, b.bottom - 12, 120, 12), small, wave) };
				a[\label] !? { |l| Pen.stringRightJustIn(l, Rect(b.right - 124, b.bottom - 12, 120, 12), small, id) };
			},

			// hits in time: a stick each, or a dot at its pitch
			hits: { |r, a|
				var len = a[\len].value(p), list = a[\list].value(p), pitched = a[\pitched] == true, range = a[\range].value(p) ? [-12, 12];
				var b = area.(r, a[\title] ? "hits", a[\readout].value(p), if(pitched) { 30 } { 14 });
				var x = { |t| b.left + t.linlin(0, len, 6, b.width - 6) }, y = { |s| b.bottom - s.linlin(range[0], range[1], 8, b.height - 8) };
				Pen.stringLeftJustIn("0", Rect(b.left, b.bottom + 1, 30, 11), small, dim); Pen.stringRightJustIn(fmt.(len, "s"), Rect(b.right - 60, b.bottom + 1, 60, 11), small, dim);
				Pen.strokeColor = SynthVoicePanes.fade(dim, 0.4); Pen.line(Point(b.left, b.bottom), Point(b.right, b.bottom)); Pen.stroke;
				if(pitched) {
					[range[0], 0, range[1]].do { |s|
						Pen.strokeColor = SynthVoicePanes.fade(dim, if(s == 0) { 0.45 } { 0.15 }); Pen.line(Point(b.left, y.(s)), Point(b.right, y.(s))); Pen.stroke;
						Pen.stringRightJustIn(if(s == 0) { "note" } { if(s > 0) { "+" ++ s.round.asInteger } { s.round.asInteger.asString } }, Rect(b.left - 30, y.(s) - 6, 26, 12), small, dim);
					};
					Pen.strokeColor = SynthVoicePanes.fade(id, 0.35); list.do { |e, i| var pt = Point(x.(e[\t]), y.(e[\pitch])); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } }; Pen.stroke;
					list.do { |e| var d = e[\level].linlin(0, 1, 3, 10);
						Pen.fillColor = SynthVoicePanes.fade(id, e[\level].linlin(0, 1, 0.45, 1)); Pen.addOval(Rect(x.(e[\t]) - (d / 2), y.(e[\pitch]) - (d / 2), d, d)); Pen.fill };
				} {
					list.do { |e|
						var x0 = x.(e[\t]), h = e[\level] * (b.height - 10), w = ((e[\len] ? 0.01) / len * b.width).max(3);
						Pen.fillColor = SynthVoicePanes.fade(col.(e[\colour] ? \id), 0.75);
						Pen.moveTo(Point(x0, b.bottom)); Pen.lineTo(Point(x0, b.bottom - h)); Pen.lineTo(Point(x0 + w, b.bottom)); Pen.fill;
					}
				};
			},

			// a knob that morphs between named things: the names along a line, the place on it, a picture above
			stops: { |r, a|
				var names = a[\names], pos = a[\pos].value(p).clip(0, 1);
				var b = area.(r, a[\title] ? "source", a[\readout].value(p), 14);
				var pic = Rect(b.left, b.top, b.width, b.height - 34), y = b.bottom - 14;
				var x = { |u| b.left + (u * (b.width - 24)) + 12 };
				a[\glyph] !? { |g|
					Pen.strokeColor = id; Pen.width = 1.5;
					200.do { |i| var u = i / 199, pt = Point(pic.left + (u * pic.width), pic.center.y - (g.value(u, pos, p).clip(-1, 1) * pic.height * 0.42)); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } };
					Pen.stroke; Pen.width = 1;
				};
				Pen.strokeColor = SynthVoicePanes.fade(dim, 0.5); Pen.line(Point(x.(0), y), Point(x.(1), y)); Pen.stroke;
				names.do { |n, i|
					var u = i / (names.size - 1), near = (1 - ((pos - u).abs * (names.size - 1))).clip(0, 1);
					Pen.fillColor = SynthVoicePanes.fade(dim, 0.8); Pen.addOval(Rect(x.(u) - 2, y - 2, 4, 4)); Pen.fill;
					Pen.stringCenteredIn(n, Rect(x.(u) - 34, y + 5, 68, 12), small, dim.blend(id, near));
				};
				Pen.fillColor = SynthVoicePanes.handle; Pen.addOval(Rect(x.(pos) - 5, y - 5, 10, 10)); Pen.fill;
			},

			// a vowel: the three formants over the voice's harmonics, and the five vowels to move between
			vowel: { |r, a|
				var v = a[\pos].value(p).clip(0, 4), table = #[[800, 1150, 2900], [350, 2000, 2800], [270, 2140, 2950], [450, 800, 2830], [325, 700, 2700]];
				var f = table[v.floor.asInteger].blend(table[v.ceil.asInteger], v.frac), names = #["a", "e", "i", "o", "u"];
				var b = area.(r, "vowel", "formants % · % · % Hz".format(*f.round(10).collect(_.asInteger)), 14);
				var pic = Rect(b.left, b.top, b.width, b.height - 30), yy = b.bottom - 12;
				var x = { |hz| pic.left + hz.explin(100, 5000, 0, pic.width) };
				var env = { |hz| f.collect { |fc, i| [1, 0.7, 0.4][i] / (1 + ((hz - fc) / (60 + (fc * 0.07))).squared) }.sum.clip(0, 1) };
				[200, 1000, 4000].do { |hz, i| Pen.stringCenteredIn(["200", "1k", "4k"][i], Rect(x.(hz) - 16, pic.bottom - 1, 32, 10), tiny, dim) };
				30.do { |n| var hz = 196 * (n + 1); if(hz < 5000) {
					Pen.strokeColor = SynthVoicePanes.fade(wave, 0.45); Pen.line(Point(x.(hz), pic.bottom - 10), Point(x.(hz), pic.bottom - 10 - (env.(hz) * (pic.height - 16)))); Pen.stroke } };
				Pen.strokeColor = id; Pen.width = 2;
				120.do { |i| var hz = i.linexp(0, 119, 100, 5000), pt = Point(x.(hz), pic.bottom - 10 - (env.(hz) * (pic.height - 16))); if(i == 0) { Pen.moveTo(pt) } { Pen.lineTo(pt) } };
				Pen.stroke; Pen.width = 1;
				names.do { |n, i|
					var px = b.left + 14 + (i / 4 * (b.width - 28)), near = (1 - (v - i).abs).clip(0, 1);
					Pen.stringCenteredIn(n, Rect(px - 12, yy - 2, 24, 16), SynthVoicePanes.boldFont, dim.blend(id, near));
				};
				Pen.fillColor = SynthVoicePanes.handle; Pen.addOval(Rect(b.left + 14 + (v / 4 * (b.width - 28)) - 3, yy - 8, 6, 6)); Pen.fill;
			}
		);
	}

	// draw one pane into rect: its values from p (an Event), its own colour
	*draw { |type, rect, pane, values, colour|
		var f = panes[type.asSymbol];
		small = small ?? { Font(Font.defaultSansFace, 9) };
		tiny = tiny ?? { Font(Font.defaultSansFace, 7) };
		font = font ?? { Font(Font.defaultSansFace, 11) };
		p = values;
		id = colour ? wave;
		if(f.isNil) { ^Pen.stringCenteredIn("no pane " ++ type, rect, small, dim) };
		Pen.use {
			Pen.addRect(rect);
			Pen.clip;
			f.value(rect, pane);
		};
	}

	*types { ^panes.keys.asArray.sort }

	// what the panes share with sc fx kit's palette, kept here so it is not needed
	*fade { |c, a = 1| ^Color(c.red, c.green, c.blue, c.alpha * a) }
	*gain { ^Color(0.92, 0.50, 0.96) }
	*handle { ^Color(0.95, 0.95, 0.97) }
	*boldFont { ^Font(Font.defaultSansFace, 12, true) }

	// a value as a person reads it: Hz to kHz, s to ms
	*format { |v, units|
		var a;
		if(v.isNil) { ^"" };
		a = v.abs;
		^switch(units ? "",
			"Hz", { if(a >= 1000) { this.num(v / 1000, 0.01) ++ " kHz" } { this.num(v, if(a < 100) { 0.1 } { 1 }) ++ " Hz" } },
			"s", { if(a < 1) { this.num(v * 1000, if(a < 0.01) { 0.1 } { 1 }) ++ " ms" } { this.num(v, 0.01) ++ " s" } },
			{ this.num(v, 0.01) ++ if(units.notNil and: { units.notEmpty }) { " " ++ units } { "" } }
		)
	}

	// a number rounded to step, without a trailing .0 when it is whole
	*num { |v, step|
		var r = v.round(step);
		^if(r == r.round) { r.round.asInteger.asString } { r.asString }
	}

	// a frequency as Tidal names notes (c5 is midi 60)
	*noteName { |freq|
		var midi = freq.max(1).cpsmidi.round.asInteger;
		^#["c", "cs", "d", "ds", "e", "f", "fs", "g", "gs", "a", "as", "b"][midi % 12] ++ (midi div: 12)
	}
}
