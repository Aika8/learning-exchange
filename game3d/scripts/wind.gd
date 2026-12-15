## The island's wind, one for everything that moves in it (leaves now; cloth, flags and smoke join it): a direction
## and a strength, pushed into every material made by `Wind.material`. `Archipelago.weather` raises it in a storm.
class_name Wind
extends RefCounted

const CALM := 1.0  ## an ordinary day's breeze
const STORM := 2.6

static var direction := Vector3(0.94, 0.0, 0.33).normalized()
static var strength := CALM
static var still := false  ## a windless world for pictures that are compared (the golden views): nothing sways
static var _materials: Dictionary = {}  ## shader path → ShaderMaterial, shared by everything drawn with it


## The one material of a wind shader (`uniform vec3 wind`), kept in step with the wind.
static func material(shader_path: String) -> ShaderMaterial:
	if not _materials.has(shader_path):
		var m := ShaderMaterial.new()
		m.shader = load(shader_path)
		m.set_meta("vertex_colours", true)  # LookCheck: the colours are in the mesh
		m.set_shader_parameter("wind", direction * strength)
		_materials[shader_path] = m
	return _materials[shader_path]


## Sets how hard it blows (CALM .. STORM) and, optionally, from where.
static func blow(how_hard: float, towards: Vector3 = direction) -> void:
	strength = 0.0 if still else maxf(0.0, how_hard)
	if towards.length() > 0.001:
		direction = towards.normalized()
	for m: ShaderMaterial in _materials.values():
		m.set_shader_parameter("wind", direction * strength)
