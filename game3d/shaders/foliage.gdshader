// Leaves and trunks that move in the island's wind: the whole tree leans with the gusts and rocks, each mass of
// leaves bobs on its own. Colour comes from the vertices (flat palette colours, as everything built in code);
// UV.x is how much a vertex follows the wind (0 at the foot of the trunk, 1 at the top), UV.y its own phase.
// Geometry moves, nothing is animated on the screen (ADR-0031/0033). Own work, CC0.
shader_type spatial;
render_mode world_vertex_coords;

uniform vec3 wind = vec3(0.94, 0.0, 0.33); // direction × strength in the world; Wind sets it

void vertex() {
	float follow = UV.x;
	float phase = UV.y * 6.2832;
	vec3 foot = MODEL_MATRIX[3].xyz;
	float strength = length(wind);
	vec3 along = strength > 0.001 ? wind / strength : vec3(1.0, 0.0, 0.0);
	vec3 across = cross(vec3(0.0, 1.0, 0.0), along);
	float gust = 0.5 + 0.5 * sin(TIME * 0.6 + foot.x * 0.13 + foot.z * 0.17);
	float rock = sin(TIME * 1.7 + foot.x * 0.9 + foot.z * 0.7);
	VERTEX += along * strength * follow * follow * (0.07 + 0.11 * gust + 0.03 * rock);
	VERTEX += along * strength * follow * 0.022 * sin(TIME * 2.1 + phase);
	VERTEX += across * strength * follow * 0.018 * sin(TIME * 1.4 + phase * 1.7);
	VERTEX.y += strength * follow * 0.014 * sin(TIME * 2.6 + phase * 2.3);
}

void fragment() {
	// vertex colours are written as the palette's sRGB values; light works in linear
	ALBEDO = mix(COLOR.rgb / 12.92, pow((COLOR.rgb + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), COLOR.rgb));
	ROUGHNESS = 0.75;
}
