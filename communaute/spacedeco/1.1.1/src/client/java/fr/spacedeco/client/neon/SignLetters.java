package fr.spacedeco.client.neon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Les lettres des enseignes, dessinées comme des tubes pliés. Les capitales tiennent dans une grille de 4 de large et 6 de haut ;
 * l'écriture attachée est posée sur la ligne 0, ses petites lettres montent à 3. Un tracé par morceau entre deux barres obliques.
 */
final class SignLetters {
	/** Un point ; {@code sharp} : un angle vif dans un tracé arrondi. */
	record Point(double x, double y, boolean sharp) {
	}

	/** Un tracé ; {@code closed} : il revient à son départ. */
	record Stroke(List<Point> points, boolean closed) {
	}

	/** Une lettre et la place qu'elle prend en largeur. */
	record Glyph(List<Stroke> strokes, double width) {
	}

	/** Un point suivi de ! est un angle vif, un tracé qui finit par z se referme. */
	private static final String CAPITALS = """
		A 0,0 0,6 4,6 4,0 / 0,2.4 4,2.4
		B 0,3! 0,6! 3.7,6 3.7,3.1 0,3.1! / 0,3.1! 4,3.1 4,0 0,0! 0,3.1!
		C 4,6 0,6 0,0 4,0
		D 0,0! 0,6! 4,6 4,0 z
		E 3.8,6 0,6! 0,0! 3.8,0 / 0,3 3.2,3
		F 3.8,6 0,6! 0,0 / 0,3 3.2,3
		G 4,6 0,6 0,0 4,0 4,2.8! 2.2,2.8
		H 0,0 0,6 / 4,0 4,6 / 0,3 4,3
		I 0,0 0,6
		J 3.4,6 3.4,0 0,0 0,1.8
		K 0,0 0,6 / 3.9,6 0,2.5 / 1.4,3.8 4,0
		L 0,6 0,0! 3.6,0
		M 0,0 0,6! 2.5,2.4! 5,6! 5,0
		N 0,0 0,6! 4,0! 4,6
		O 0,0 0,6 4,6 4,0 z
		P 0,0 0,6! 4,6 4,2.6 0,2.6
		Q 0,0 0,6 4,6 4,0 z / 2.4,1.8 4.3,-.2
		R 0,0 0,6! 4,6 4,2.6 0,2.6 / 1.8,2.6 4,0
		S 3.9,6 0,6 0,3 4,3 4,0 .1,0
		T 0,6 4.2,6 / 2.1,6 2.1,0
		U 0,6 0,0 4,0 4,6
		V 0,6 2.1,0! 4.2,6
		W 0,6 1.4,0! 2.8,4.4! 4.2,0! 5.6,6
		X 0,0 4,6 / 0,6 4,0
		Y 0,6 2.1,2.8! 4.2,6 / 2.1,2.8 2.1,0
		Z 0,6 4,6! 0,0! 4,0
		0 0,0 0,6 4,6 4,0 z
		1 0,4.6 1.6,6! 1.6,0
		2 0,6 4,6 4,3 0,3 0,0! 4,0
		3 0,6 4,6 4,0 0,0 / 1.2,3 4,3
		4 0,6 0,2.6 4,2.6 / 4,6 4,0
		5 3.9,6 0,6! 0,3.3! 4,3.3 4,0 0,0
		6 3.8,6 0,6 0,0 4,0 4,3.2 0,3.2
		7 0,6 4,6! 1.4,0
		8 0,0 0,3.1 4,3.1 4,0 z / 0,3.1 0,6 4,6 4,3.1 z
		9 .2,0 4,0 4,6 0,6 0,2.8 4,2.8
		. 0,0 0,.1
		, .5,.5 0,-1
		! 0,6 0,2.2 / 0,0 0,.1
		? 0,4.8 0,6 4,6 4,3.2 2,3.2 2,2 / 2,0 2,.1
		' 0,6 0,4.5
		" 0,6 0,4.5 / 1.8,6 1.8,4.5
		- 0,3 2.6,3
		+ 0,3 3.4,3 / 1.7,4.7 1.7,1.3
		= 0,1.9 3.2,1.9 / 0,4.1 3.2,4.1
		_ 0,0 4,0
		: 0,1.2 0,1.3 / 0,4.4 0,4.5
		; .4,4.4 .4,4.5 / .5,1.4 0,0
		/ 0,0 3,6
		& 4.2,0 .6,4.4 .6,6 3,6 3,4.2 0,2.4 0,0 2.6,0 4.2,2.2
		# 1,0 1,6 / 3.2,0 3.2,6 / 0,2 4.2,2 / 0,4 4.2,4
		( 1.4,6 0,6 0,0 1.4,0
		) 0,6 1.4,6 1.4,0 0,0
		< 3,5.4 0,3! 3,.6
		> 0,5.4 3,3! 0,.6
		* 1.7,6 1.7,2.8 / 0,5.3 3.4,3.5 / 0,3.5 3.4,5.3
		% 0,0 4,6 / 0,5.2 0,5.4 / 4,.6 4,.8
		$ 3.9,5.3 0,5.3 0,3 4,3 4,.7 .1,.7 / 2,6.4 2,-.4
		€ 4.2,6 .9,6 .9,0 4.2,0 / 0,3.9 3,3.9 / 0,2.1 3,2.1
		° 0,4.2 0,6 1.8,6 1.8,4.2 z
		""";
	/** Ce que le style futuriste dessine autrement : des lettres ouvertes, sans barre inutile. */
	private static final String FUTURE = """
		A 0,0 0,6 4,6 4,0
		B 0,3 3.7,3 / 0,0! 0,6! 4,6 4,3.6 / 4,2.4 4,0 0,0!
		E 0,6 4,6 / 0,3 4,3 / 0,0 4,0
		F 0,0 0,6 4,6 / 1.4,3 4,3
		G 4,6 0,6 0,0 4,0 4,3! 2,3
		H 0,0 0,6 / 4,0 4,6 / 1.4,3 4,3
		K 0,0 0,6 / 4,6 1.5,3! 4,0
		M 0,0 0,6 5,6 5,0 / 2.5,6 2.5,2
		P 0,0 0,6! 4,6 4,2.6 1.2,2.6
		R 0,0 0,6! 4,6 4,2.6 1.2,2.6 / 2,2.6 4,0
		W 0,6 0,0 5,0 5,6 / 2.5,0 2.5,4
		Y 0,6 0,3 4,3 4,6 / 2,3 2,0
		0 0,0 0,6 4,6 4,0 z / 2,2.8 2,3.2
		""";
	/** L'écriture attachée : la largeur, puis des points reliés par une courbe douce. */
	private static final String SCRIPT = """
		a 4.3 3.2,2.4 2.2,3.05 .9,2.6 .5,1.4 1,.2 2.1,.1 3,1.2 3.2,3 / 3.2,3 3.2,.9 3.7,.05 4.6,.5
		b 4.1 -.2,.5 1.4,3 1.9,5.4 1.3,6 .8,4.8 .8,1.4 1.3,.1 2.6,.2 3.1,1.6 2.5,2.7 3.4,2.6 4.3,2.4
		c 3.3 2.9,2.4 2,3.05 .9,2.6 .4,1.4 .9,.2 2.2,0 3.6,.6
		d 4.3 3.2,2.4 2.2,3.05 .9,2.6 .5,1.4 1,.2 2.1,.1 3,1.2 3.2,3 / 3.2,6 3.2,.9 3.7,.05 4.6,.5
		e 3.4 -.2,.5 1.4,1.3 2.8,2.2 2.4,3.05 1.2,2.9 .5,1.5 1,.2 2.2,0 3.6,.6
		f 3 -.2,.5 1,1.8 2.3,4.6 2.1,6 1.3,5.6 1.1,4 1.1,0 1.1,-1.8 1.7,-2.5 2.2,-1.7 1.6,.1 3.3,.6
		g 4.2 3.2,2.4 2.2,3.05 .9,2.6 .5,1.4 1,.3 2.1,.2 3,1.2 3.2,3 / 3.2,3 3.2,-1.4 2.6,-2.5 1.5,-2.4 1.1,-1.6 2.4,-.5 4.5,.6
		h 4.1 -.2,.5 1.3,2.6 2,5.2 1.5,6 .9,5 .8,3 .8,0 / .8,1.6 1.6,2.8 2.6,3 3.1,2.2 3.1,.8 3.6,.05 4.4,.5
		i 1.9 -.2,.4 .5,1.8 .8,3 / .8,3 .8,.9 1.3,.05 2.2,.5
		j 2 -.2,.4 .8,1.9 1.2,3 / 1.2,3 1.2,-1.4 .7,-2.5 -.2,-2.3 -.3,-1.5 .9,-.5 2.3,.6
		k 3.7 -.2,.5 1.3,2.6 2,5.2 1.5,6 .9,5 .8,3 .8,0 / 3.1,3 2.1,1.9 .8,1.5 / 1.7,1.7 2.5,.4 3.1,.05 4,.5
		l 2.1 -.2,.5 1.2,2.4 1.9,5 1.4,6 .8,5 .8,1.2 1.3,.1 2.4,.5
		m 5.4 -.2,.5 .5,2 .8,3 / .8,3 .8,0 / .8,1.6 1.5,2.9 2.3,2.9 2.6,2 2.6,0 / 2.6,1.6 3.3,2.9 4.1,2.9 4.4,2 4.4,.8 4.9,.05 5.7,.5
		n 4 -.2,.5 .5,2 .8,3 / .8,3 .8,0 / .8,1.6 1.6,2.9 2.6,2.9 3,2 3,.8 3.5,.05 4.3,.5
		o 3.9 2.2,3.05 .9,2.7 .4,1.5 .9,.2 2.1,0 3.1,.8 3.2,2.1 2.2,3.05 / 2.3,3 2.8,2.5 3.5,2.4 4.3,2.6
		p 4.2 -.2,.3 .9,2.4 1,3 / 1,3 1,-2.4 / 1,1.8 1.8,2.9 3,2.8 3.5,1.5 2.8,.1 1.7,.1 1,.9 / 2.6,.05 3.6,.1 4.4,.6
		q 4.2 3.2,2.4 2.2,3.05 .9,2.6 .5,1.4 1,.2 2.1,.1 3,1.2 3.2,3 / 3.2,3 3.2,-2.4 / 3.2,-1.2 3.7,-.3 4.4,.5
		r 3.5 -.2,.5 .4,2 .9,3.2 1.5,2.6 2.5,2.7 2.4,1 2.9,.05 3.8,.5
		s 3.4 -.2,.4 1.5,2.2 2,3.2 2.6,2 2.5,.5 1.4,0 .7,.5 / 1.4,0 2.4,0 3.6,.5
		t 2.3 -.2,.4 .6,1.8 1,3.2 / 1,5.2 1,.9 1.5,.05 2.6,.5 / 0,3.6 2.2,3.6
		u 4.1 -.2,.4 .5,1.8 .8,3 / .8,3 .8,1 1.4,.05 2.4,.2 3.1,1.3 3.1,3 / 3.1,3 3.1,.8 3.6,.05 4.4,.5
		v 3.8 -.2,.5 .3,2.2 .7,2.9 1.1,2 1.8,.05 2.9,1.8 3,3 3.4,2.5 4.2,2.6
		w 5.5 -.2,.5 .2,2.2 .6,2.9 .8,1.4 1.5,.05 2.4,.8 2.7,2.7 2.8,1 3.6,.05 4.5,1.2 4.7,3 5.1,2.5 5.9,2.6
		x 3.5 -.2,2.2 .6,2.9 1.3,2.3 2.1,.7 2.7,.05 3.8,.5 / 3,2.9 1.7,1.5 .3,0
		y 4.1 -.2,.4 .5,1.8 .8,3 / .8,3 .8,1 1.4,.05 2.4,.2 3.1,1.3 3.1,3 / 3.1,3 3.1,-1.4 2.5,-2.5 1.5,-2.4 1.1,-1.6 2.3,-.5 4.4,.6
		z 3.4 0,2.7 1.4,3 2.7,2.8 1.5,1.5 .4,.2 1.8,.15 3.6,.5
		""";

	private static final Map<Character, Glyph> CAPS = read(CAPITALS, false), FUTURES = read(FUTURE, false), SCRIPTS = read(SCRIPT, true);

	private SignLetters() {
	}

	static Glyph capital(char letter, boolean future) {
		Glyph own = future ? FUTURES.get(letter) : null;
		return own != null ? own : CAPS.get(letter);
	}

	static Glyph script(char letter) {
		return SCRIPTS.get(letter);
	}

	private static Map<Character, Glyph> read(String text, boolean widths) {
		Map<Character, Glyph> glyphs = new HashMap<>();
		for (String line : text.lines().toList()) {
			String[] words = line.strip().split(" ");
			List<Stroke> strokes = new ArrayList<>();
			List<Point> points = new ArrayList<>();
			double width = widths ? Double.parseDouble(words[1]) : 0;
			for (int i = widths ? 2 : 1; i <= words.length; i++) {
				String word = i < words.length ? words[i] : "/";
				if (word.equals("/")) {
					if (!points.isEmpty()) {
						strokes.add(new Stroke(List.copyOf(points), false));
						points.clear();
					}
				} else if (word.equals("z")) {
					strokes.add(new Stroke(List.copyOf(points), true));
					points.clear();
				} else {
					boolean sharp = word.endsWith("!");
					String[] at = (sharp ? word.substring(0, word.length() - 1) : word).split(",");
					Point point = new Point(Double.parseDouble(at[0]), Double.parseDouble(at[1]), sharp);
					points.add(point);
					width = widths ? width : Math.max(width, point.x);
				}
			}
			glyphs.put(words[0].charAt(0), new Glyph(List.copyOf(strokes), width));
		}
		return glyphs;
	}
}
