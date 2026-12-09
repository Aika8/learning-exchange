// The comic post-effect of a rendered panel (ADR-0045), laid over the island's own technique: flat colour in a few
// tone steps, a dark line where the picture's tone or colour jumps, halftone dots in the mid shadows and cross
// hatching in the deep ones — both in the island's ink — and the island's paper in the lights. Only for the panel
// renders (scripts/comic_render.gd); the game itself never draws with it.
shader_type canvas_item;

uniform sampler2D screen : hint_screen_texture, filter_linear_mipmap;
uniform vec4 ink : source_color = vec4(0.13, 0.1, 0.09, 1.0);  // IslandStyle "ink"
uniform vec4 paper : source_color = vec4(0.93, 0.87, 0.75, 1.0);  // IslandStyle "paper"
uniform float steps = 5.0;  // tone steps of the flat colour; 0 keeps the tones as the technique drew them
uniform float line = 1.0;  // strength of the line from edges
uniform float line_width = 1.6;  // pixels at the render's size
uniform float dots = 0.6;  // strength of the halftone dots in the mid shadows
uniform float hatch = 0.6;  // strength of the hatching in the deep shadows
uniform float cell = 9.0;  // halftone cell and hatching gap, pixels at the render's size
uniform float paper_light = 0.35;  // how much of the lights turns to paper
uniform float saturation = 1.1;
uniform float grain = 0.03;  // paper grain

float luma(vec3 c) {
	return dot(c, vec3(0.299, 0.587, 0.114));
}

float hash(vec2 p) {
	return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void fragment() {
	vec2 px = SCREEN_PIXEL_SIZE * line_width;
	vec3 c = textureLod(screen, SCREEN_UV, 0.0).rgb;
	float l = luma(c);

	// the line: a Sobel on tone and on colour, so a red coat on a red-brown wall still gets its edge
	float tl = luma(textureLod(screen, SCREEN_UV + vec2(-px.x, -px.y), 0.0).rgb);
	float t = luma(textureLod(screen, SCREEN_UV + vec2(0.0, -px.y), 0.0).rgb);
	float tr = luma(textureLod(screen, SCREEN_UV + vec2(px.x, -px.y), 0.0).rgb);
	float le = luma(textureLod(screen, SCREEN_UV + vec2(-px.x, 0.0), 0.0).rgb);
	float r = luma(textureLod(screen, SCREEN_UV + vec2(px.x, 0.0), 0.0).rgb);
	float bl = luma(textureLod(screen, SCREEN_UV + vec2(-px.x, px.y), 0.0).rgb);
	float b = luma(textureLod(screen, SCREEN_UV + vec2(0.0, px.y), 0.0).rgb);
	float br = luma(textureLod(screen, SCREEN_UV + vec2(px.x, px.y), 0.0).rgb);
	float gx = (tr + 2.0 * r + br) - (tl + 2.0 * le + bl);
	float gy = (bl + 2.0 * b + br) - (tl + 2.0 * t + tr);
	vec3 cr = textureLod(screen, SCREEN_UV + vec2(px.x, 0.0), 0.0).rgb;
	vec3 cb = textureLod(screen, SCREEN_UV + vec2(0.0, px.y), 0.0).rgb;
	float hue_jump = length(cr - c) + length(cb - c);
	float edge = smoothstep(0.22, 0.5, length(vec2(gx, gy))) + smoothstep(0.35, 0.7, hue_jump) * 0.6;

	// flat colour: the tone in steps, the hue kept
	if (steps > 0.0) {
		float q = (floor(l * steps) + 0.5) / steps;
		c = c * (q / max(l, 0.02));
	}
	c = mix(vec3(luma(c)), c, saturation);
	c = clamp(c, 0.0, 1.0);
	float lq = luma(c);

	// the lights turn to paper
	c = mix(c, c * paper.rgb + paper.rgb * 0.12, smoothstep(0.55, 0.95, lq) * paper_light);

	vec2 p = FRAGCOORD.xy;
	// halftone dots on a 45° grid: bigger where it is darker, only in the mid shadows
	vec2 g = mat2(vec2(0.7071, -0.7071), vec2(0.7071, 0.7071)) * p / cell;
	vec2 f = fract(g) - 0.5;
	float shade = smoothstep(0.46, 0.16, lq);
	float radius = 0.5 * sqrt(shade);
	float dot_in = 1.0 - smoothstep(radius - 0.08, radius + 0.08, length(f));
	c = mix(c, mix(c, ink.rgb, 0.55), dot_in * dots * step(0.01, shade));

	// cross hatching in the deep shadows: one way below 0.28, both ways below 0.16
	float s1 = abs(fract((p.x + p.y) / cell) - 0.5);
	float s2 = abs(fract((p.x - p.y) / cell) - 0.5);
	float h1 = (1.0 - smoothstep(0.08, 0.16, s1)) * smoothstep(0.28, 0.2, lq);
	float h2 = (1.0 - smoothstep(0.08, 0.16, s2)) * smoothstep(0.16, 0.1, lq);
	c = mix(c, ink.rgb, clamp(h1 + h2, 0.0, 1.0) * hatch * 0.7);

	c = mix(c, ink.rgb, clamp(edge, 0.0, 1.0) * line);
	c *= 1.0 - grain * hash(floor(p / 2.0));
	COLOR = vec4(c, 1.0);
}
