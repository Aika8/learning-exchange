# Builds one person of «Летопись Ветров» as a rigged GLB, offline, from data (roles.json):
#
#   blender -b --python game3d/tools/people/build_role.py -- <role> <out.glb> [roles.json]
#
# Blender 4.5 LTS + MPFB 2 with the MakeHuman CC0 packs (system assets, faceunits01) in MPFB's user data
# (game3d/ASSETS.md). What comes out is ours (CC0 inputs): a MakeHuman body reshaped towards the concept sheet
# (bigger head and eyes, the sheet's build), on the MakeHuman "game engine" rig (the bone names the game uses),
# with ARKit-style face shape keys, painted in flat colours of the sheet's palette. Clothes are not downloaded:
#   - what lies on the body (shirt, breeches, boots) IS the body's surface, pushed out a little and coloured, so it
#     bends exactly like the body and nothing pokes through;
#   - what stands off the body (coat and its skirt, cuffs, collar, sash, hat, hair, gear) is modelled here from
#     measurements of this body and weighted to its bones.
# No textures except the eyes' and the eyebrows' own small ones.
import bpy, bmesh, sys, os, json, math, gzip
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:]
ROLE, OUT = argv[0], argv[1]
HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = json.load(open(argv[2] if len(argv) > 2 else os.path.join(HERE, "roles.json")))[ROLE]

from bl_ext.blender_org.mpfb.services.humanservice import HumanService
from bl_ext.blender_org.mpfb.services.targetservice import TargetService
from bl_ext.blender_org.mpfb.services.locationservice import LocationService

FACE_KEYS = ["eyeBlinkLeft", "eyeBlinkRight", "eyeWideLeft", "eyeWideRight", "eyeSquintLeft", "eyeSquintRight",
             "browDownLeft", "browDownRight", "browInnerUp", "browOuterUpLeft", "browOuterUpRight",
             "jawOpen", "mouthSmileLeft", "mouthSmileRight", "mouthFrownLeft", "mouthFrownRight", "mouthPucker",
             "mouthFunnel", "mouthPressLeft", "mouthPressRight", "mouthStretchLeft", "mouthStretchRight",
             "mouthUpperUpLeft", "mouthUpperUpRight", "mouthLowerDownLeft", "mouthLowerDownRight",
             "cheekSquintLeft", "cheekSquintRight", "noseSneerLeft", "noseSneerRight", "cheekPuff"]


def rgb(h):
    h = h.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]
    return [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c] + [1.0]


_mats = {}


def mat(name, two_sided=False):
    key = (name, two_sided)
    if key not in _mats:
        m = bpy.data.materials.new("%s_%s" % (ROLE, name))
        m.use_nodes = True
        b = m.node_tree.nodes["Principled BSDF"]
        b.inputs["Base Color"].default_value = rgb(SPEC["colours"][name])
        b.inputs["Roughness"].default_value = 0.8
        b.inputs["Metallic"].default_value = 0.0
        m.use_backface_culling = not two_sided
        _mats[key] = m
    return _mats[key]


# ---------------------------------------------------------------- the body

for o in list(bpy.data.objects):
    bpy.data.objects.remove(o)
hi = HumanService._create_default_human_info_dict()
hi["phenotype"].update({k: v for k, v in SPEC["body"].items() if k != "race"})
hi["phenotype"]["race"] = SPEC["body"].get("race", dict(asian=0.2, caucasian=0.7, african=0.1))
hi.update(name=ROLE, rig="game_engine", proxy="", skin_mhmat="", skin_material_type="NONE",
          eyes="low-poly/low-poly.mhclo", eyes_material_type="MAKESKIN", eyebrows=SPEC.get("eyebrows", "eyebrow001/eyebrow001.mhclo"),
          eyelashes="", hair="", clothes=[], targets=[dict(target=t, value=v) for t, v in SPEC.get("shape", {}).items()])
settings = HumanService.get_default_deserialization_settings()
settings.update(subdiv_levels=0, load_clothes=True)
body = HumanService.deserialize_from_dict(hi, settings)
rig = body.parent
TargetService.bake_targets(body)  # the build and the stylisation become the mesh itself: the only keys left are the face's
for m in list(body.modifiers):
    if m.type == "MASK":
        body.modifiers.remove(m)
bm = bmesh.new()
bm.from_mesh(body.data)
layer = bm.verts.layers.deform.verify()
keep = body.vertex_groups["body"].index
bmesh.ops.delete(bm, geom=[v for v in bm.verts if v[layer].get(keep, 0.0) < 0.5], context="VERTS")  # helper geometry
bm.to_mesh(body.data)
bm.free()
body.data.update()

BONES = {b.name for b in rig.data.bones}
GROUP = {g.index: g.name for g in body.vertex_groups}
W = body.matrix_world


def bone(name):
    b = rig.data.bones[name]
    return rig.matrix_world @ b.head_local, rig.matrix_world @ b.tail_local


def weights_of(v):
    return {GROUP[g.group]: g.weight for g in v.groups if GROUP[g.group] in BONES and g.weight > 0.001}


VERTS = [(W @ v.co, weights_of(v)) for v in body.data.vertices]
NORMALS = [(W.to_3x3() @ v.normal).normalized() for v in body.data.vertices]


def lead(w):
    return max(w, key=w.get) if w else ""


def kind(name):
    n = name.rsplit("_", 1)[0] if name.endswith(("_l", "_r")) else name
    if n in ("head", "neck_01"):
        return "head"
    if n == "hand" or n[:-3] in ("index", "middle", "ring", "pinky", "thumb"):
        return "hand"
    if n in ("upperarm", "lowerarm"):
        return "arm"
    if n in ("thigh", "calf"):
        return "leg"
    if n in ("foot", "ball"):
        return "foot"
    return "torso"


KNEE = bone("calf_l")[0].z
WAIST = bone("spine_01")[0].z + 0.035
NECK = bone("neck_01")[0].z
TOP = max(p.z for p, _ in VERTS)
WEAR = SPEC["wear"]


def region(p, w):
    """What a point of the body's surface is: skin, or the garment that lies on it."""
    k = kind(lead(w))
    if k == "head":
        return "skin"
    if k == "hand":
        return "skin"
    if k == "arm":
        return "shirt" if "shirt" in WEAR else "skin"
    if k == "foot":
        return "boots" if "boots" in WEAR else ("shoes" if "shoes" in WEAR else "skin")
    if k == "leg":
        if "boots" in WEAR and p.z < KNEE - 0.05:
            return "boots"
        if "long_skirt" in WEAR:
            return "stockings"
        return "breeches" if p.z > KNEE - 0.09 or "slops" in WEAR else "stockings"
    return "shirt" if p.z > WAIST else ("breeches" if "long_skirt" not in WEAR else "stockings")


PUFF = dict(skin=0.0, shirt=0.007, breeches=0.02, boots=0.012, shoes=0.008, stockings=0.003)
vert_region = [region(p, w) for p, w in VERTS]
for i, v in enumerate(body.data.vertices):
    puff = PUFF[vert_region[i]]
    if vert_region[i] == "breeches":  # baggy at mid-thigh, gathered at the waist and under the knee
        p = VERTS[i][0]
        f = (p.z - (KNEE - 0.09)) / max(0.01, WAIST - (KNEE - 0.09))
        puff = 0.008 + 0.03 * math.sin(math.pi * min(1.0, max(0.0, f))) ** 0.7
    if puff:
        v.co = v.co + v.normal * puff
body.data.update()
VERTS = [(W @ v.co, VERTS[i][1]) for i, v in enumerate(body.data.vertices)]

# lips: the vertices the «pucker» face unit moves most
lips = set()
unit = os.path.join(LocationService.get_user_data(), "targets", "faceunits", "mouthPucker.target")
moved = {}
if os.path.exists(unit):
    for line in open(unit):
        part = line.split()
        if len(part) == 4:
            moved[int(part[0])] = Vector((float(part[1]), float(part[2]), float(part[3]))).length
# target files index the full base mesh; after deleting helpers the body's own vertices keep their order and come first
if moved:
    most = max(moved.values())
    lips = {i for i, d in moved.items() if d > 0.62 * most and i < len(VERTS)}

slots = {}
for poly in body.data.polygons:
    votes = {}
    for vi in poly.vertices:
        votes[vert_region[vi]] = votes.get(vert_region[vi], 0) + 1
    name = max(votes, key=votes.get)
    if name == "skin" and all(vi in lips for vi in poly.vertices):
        name = "lips"
    if name not in slots:
        body.data.materials.append(mat(name))
        slots[name] = len(body.data.materials) - 1
    poly.material_index = slots[name]
    poly.use_smooth = True

# ---------------------------------------------------------------- measuring this body


def section(z, x_min=-9.0, x_max=9.0, slab=0.02):
    """The body's outline at a height: centre and half-widths (x: side to side, y: front to back)."""
    pts = [p for p, w in VERTS if abs(p.z - z) < slab and x_min <= p.x <= x_max and kind(lead(w)) in ("torso", "leg", "head")]
    if not pts:
        return Vector((0, 0, z)), 0.1, 0.1
    xs = [p.x for p in pts]
    ys = [p.y for p in pts]
    return Vector(((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, z)), (max(xs) - min(xs)) / 2, (max(ys) - min(ys)) / 2


def limb(name, t, slab=0.02):
    """A limb's bone at `t` along it: the point, the bone's direction, two axes across it, and the limb's radius."""
    head, tail = bone(name)
    axis = (tail - head).normalized()
    p = head.lerp(tail, t)
    family = {"lowerarm": ("lowerarm", "upperarm", "hand"), "upperarm": ("upperarm", "lowerarm"), "calf": ("calf", "thigh", "foot"), "thigh": ("thigh", "calf")}[name[:-2]]
    side = name[-2:]
    radii = sorted(((q - p) - axis * (q - p).dot(axis)).length for q, w in VERTS
                   if abs((q - p).dot(axis)) < slab and lead(w) in [f + side for f in family])
    r = radii[int(len(radii) * 0.9)] if radii else 0.05
    u = axis.cross(Vector((0, 1, 0))).normalized()
    v = axis.cross(u).normalized()
    return p, axis, u, v, r


def nearest_weights(p):
    best = min(range(len(VERTS)), key=lambda i: (VERTS[i][0] - p).length_squared)
    return dict(VERTS[best][1])


# ---------------------------------------------------------------- making a garment

parts = []


class Piece:
    def __init__(self, name):
        self.name, self.verts, self.faces, self.face_mats, self.weights = name, [], [], [], []

    def vert(self, p, w):
        self.verts.append(Vector(p))
        self.weights.append(w)
        return len(self.verts) - 1

    def face(self, idx, material):
        self.faces.append(idx)
        self.face_mats.append(material)

    def band(self, rings, weight, material, closed=True, flip=False, edge=None, edge_rows=()):
        """Rings of points (all as long) joined into a surface. `weight`: dict, or a function of (ring, i, point)."""
        first = len(self.verts)
        n = len(rings[0])
        for r, ring in enumerate(rings):
            for i, p in enumerate(ring):
                self.vert(p, weight(r, i, p) if callable(weight) else weight)
        for r in range(len(rings) - 1):
            for i in range(n if closed else n - 1):
                j = (i + 1) % n
                quad = (first + r * n + i, first + r * n + j, first + (r + 1) * n + j, first + (r + 1) * n + i)
                on_edge = edge and (r in edge_rows or (not closed and i in (0, n - 2)))
                self.face(quad[::-1] if flip else quad, edge if on_edge else material)

    def blob(self, c, r, weight, material, squash=1.0, rings=4, segs=7):
        first = len(self.verts)
        top = self.vert(c + Vector((0, 0, r * squash)), weight)
        for i in range(1, rings):
            lat = math.pi * i / rings
            for s in range(segs):
                lon = 2 * math.pi * (s + 0.5 * (i % 2)) / segs
                self.vert(c + Vector((math.sin(lat) * math.cos(lon) * r, math.sin(lat) * math.sin(lon) * r, math.cos(lat) * r * squash)), weight)
        bottom = self.vert(c - Vector((0, 0, r * squash)), weight)
        row = lambda i: first + 1 + (i - 1) * segs
        for s in range(segs):
            n = (s + 1) % segs
            self.face((top, row(1) + s, row(1) + n), material)
            self.face((bottom, row(rings - 1) + n, row(rings - 1) + s), material)
            for i in range(1, rings - 1):
                self.face((row(i) + s, row(i + 1) + s, row(i + 1) + n, row(i) + n), material)

    def box(self, c, size, weight, material, turn=0.0):
        first = len(self.verts)
        ca, sa = math.cos(turn), math.sin(turn)
        for dx in (-1, 1):
            for dy in (-1, 1):
                for dz in (-1, 1):
                    x, y = dx * size[0] / 2, dy * size[1] / 2
                    self.vert(c + Vector((x * ca - y * sa, x * sa + y * ca, dz * size[2] / 2)), weight)
        for q in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)):
            self.face(tuple(first + i for i in q), material)

    def build(self, two_sided=False, smooth=True):
        if not self.verts:
            return None
        mesh = bpy.data.meshes.new("%s.%s" % (ROLE, self.name))
        mesh.from_pydata([tuple(v) for v in self.verts], [], self.faces)
        names = []
        for m in self.face_mats:
            if m not in names:
                names.append(m)
                mesh.materials.append(mat(m, two_sided))
        for poly, m in zip(mesh.polygons, self.face_mats):
            poly.material_index = names.index(m)
            poly.use_smooth = smooth
        mesh.update()
        obj = bpy.data.objects.new("%s.%s" % (ROLE, self.name), mesh)
        bpy.context.scene.collection.objects.link(obj)
        for i, w in enumerate(self.weights):
            total = sum(w.values()) or 1.0
            for b, x in w.items():
                g = obj.vertex_groups.get(b) or obj.vertex_groups.new(name=b)
                g.add([i], x / total, "REPLACE")
        obj.parent = rig
        mod = obj.modifiers.new("Armature", "ARMATURE")
        mod.object = rig
        parts.append(obj)
        return obj


def ellipse(c, rx, ry, n, start=0.0, end=2 * math.pi, closed=True, hem=0.0):
    """Points round a centre, seen from above; angle 0 is the person's front (−y), going to their left (+x).
    `hem` > 0 (an open band): the first and last columns are that wide in metres — a narrow edge for a trim."""
    out = []
    count = n if closed else n - 1
    for i in range(n):
        a = start + (end - start) * i / count
        if hem and not closed:
            narrow = hem / max(rx, ry, 0.01)
            if i == 1:
                a = start + narrow
            elif i == n - 2:
                a = end - narrow
        out.append(Vector((c.x + math.sin(a) * rx, c.y - math.cos(a) * ry, c.z)))
    return out


def circle(p, u, v, r, n):
    return [p + (u * math.cos(2 * math.pi * i / n) + v * math.sin(2 * math.pi * i / n)) * r for i in range(n)]


def side_of(p):
    return "_l" if p.x >= 0 else "_r"


# ---------------------------------------------------------------- the wardrobe (each reads like its drawing)


def boot_tops():
    piece = Piece("boot_tops")
    for s in ("_l", "_r"):
        rings = []
        for t, grow in ((0.2, 0.012), (0.1, 0.03), (0.035, 0.046), (0.07, 0.056), (0.17, 0.05)):  # up, out, and folded down
            p, axis, u, v, r = limb("calf" + s, t)
            rings.append(circle(p, u, v, min(r, 0.075) + grow, 12))
        piece.band(rings, {"calf" + s: 1.0}, "boot_top")
    piece.build(two_sided=True)


def boot_feet():
    """The foot of a boot or shoe: the bare foot is taken away and a shoe is built over where it was."""
    piece = Piece("feet")
    material = "boots" if "boots" in WEAR else "shoes"
    for s in ("_l", "_r"):
        pts = [p for p, w in VERTS if lead(w) in ("foot" + s, "ball" + s)]
        ankle = bone("foot" + s)[0]
        x0, x1 = min(p.x for p in pts), max(p.x for p in pts)
        y0, y1 = min(p.y for p in pts), max(p.y for p in pts)  # y0: the toes (the person faces −y)
        cx, half = (x0 + x1) / 2, (x1 - x0) / 2 * 0.82 + 0.008
        rings = []
        # from the heel to the toe: [how far along, half width, height of the top]
        for t, wide, high in ((-0.06, 0.55, 0.11), (0.0, 0.8, 0.125), (0.22, 0.95, 0.125), (0.45, 1.0, 0.085), (0.75, 1.0, 0.06), (0.95, 0.8, 0.05), (1.04, 0.45, 0.035)):
            y = (y1 + 0.008) + (y0 - 0.004 - (y1 + 0.008)) * max(0.0, t) + (0.015 if t < 0 else 0.0)
            w = half * wide
            top = ankle.z + 0.05 if t <= 0.22 else high
            rings.append([Vector((cx - w, y, 0.012)), Vector((cx - w, y, top * 0.6)), Vector((cx - w * 0.6, y, top)), Vector((cx + w * 0.6, y, top)),
                          Vector((cx + w, y, top * 0.6)), Vector((cx + w, y, 0.012)), Vector((cx + w * 0.7, y, 0.0)), Vector((cx - w * 0.7, y, 0.0))])
        piece.band(rings, lambda r, i, p, s=s: {"foot" + s: 1.0} if r < 4 else {"foot" + s: 0.4, "ball" + s: 0.6}, material, flip=True)
        first = len(piece.verts) - 8 * len(rings)
        piece.face(tuple(first + i for i in range(8)), material)  # the back of the heel
        piece.face(tuple(first + 8 * (len(rings) - 1) + i for i in reversed(range(8))), material)  # the toe cap
        heel = [Vector((cx - half * 0.6, y1 + 0.03, 0.0)), Vector((cx + half * 0.6, y1 + 0.03, 0.0)), Vector((cx + half * 0.6, y1 - 0.05, 0.0)), Vector((cx - half * 0.6, y1 - 0.05, 0.0))]
        piece.band([[q + Vector((0, 0, -0.0)) for q in heel], [q + Vector((0, 0, 0.022)) for q in heel]], {"foot" + s: 1.0}, "boot_top")
    piece.build(two_sided=True, smooth=False)


def cuffs():
    piece = Piece("cuffs")
    for s in ("_l", "_r"):
        rings = []
        for t, grow in ((0.5, 0.014), (0.62, 0.03), (0.9, 0.05), (0.93, 0.05)):
            p, axis, u, v, r = limb("lowerarm" + s, t)
            rings.append(circle(p, u, v, r + grow, 12))
        piece.band(rings, {"lowerarm" + s: 1.0}, "coat", edge="trim", edge_rows=(2,))
        if "lace" in WEAR:
            rings = []
            for t, grow in ((0.86, 0.012), (0.97, 0.03), (1.04, 0.04)):
                p, axis, u, v, r = limb("lowerarm" + s, t)
                rings.append(circle(p, u, v, r + grow, 10))
            piece.band(rings, {"lowerarm" + s: 0.6, "hand" + s: 0.4}, "shirt")
    piece.build(two_sided=True)


def coat():
    """The long coat: a shell over the shirt and sleeves, open down the front, and a flared skirt to `hem`."""
    cfg = WEAR["coat"]
    gap = cfg.get("open", 0.05)
    piece = Piece("coat")
    index = {}
    for poly in body.data.polygons:
        centre = sum((VERTS[i][0] for i in poly.vertices), Vector()) / len(poly.vertices)
        if any(vert_region[i] != "shirt" for i in poly.vertices):
            continue
        k = kind(lead(VERTS[poly.vertices[0]][1]))
        if k == "torso" and centre.y < section(centre.z)[0].y and abs(centre.x) < gap + max(0.0, centre.z - (NECK - 0.2)) * 0.25:
            continue  # the open front; it widens into lapels towards the neck
        if k == "torso" and centre.z > NECK - 0.035:
            continue
        if k == "arm":
            head, tail = bone("lowerarm" + side_of(centre))
            if (centre - head).dot((tail - head).normalized()) > (tail - head).length * 0.93:
                continue
        for i in poly.vertices:
            if i not in index:
                index[i] = piece.vert(VERTS[i][0] + NORMALS[i] * 0.022, dict(VERTS[i][1]))
        piece.face(tuple(index[i] for i in poly.vertices), "coat")
        if "coat" not in slots:
            body.data.materials.append(mat("coat"))
            slots["coat"] = len(body.data.materials) - 1
        poly.material_index = slots["coat"]  # under the coat the body is the coat's colour: nothing shows through a bend
    # the skirt: from the waist, flaring out to the hem, open in front
    hem = KNEE + cfg.get("hem", -0.06)
    hip_c, hip_x, hip_y = section(bone("thigh_l")[0].z - 0.03)
    waist_c, waist_x, waist_y = section(WAIST + 0.03)
    open_angle = math.atan2(gap + 0.01, waist_y)
    rows = 8
    rings = []
    for r in range(rows):
        f = min(1.0, r / (rows - 2))
        z = (WAIST + 0.05) + (hem - (WAIST + 0.05)) * f - (0.022 if r == rows - 1 else 0.0)  # the last row is the trim
        c = waist_c.lerp(hip_c, min(1.0, f * 2.5))
        rx = (waist_x + (hip_x - waist_x) * min(1.0, f * 2.5)) + 0.03 + cfg.get("flare", 0.11) * f
        ry = (waist_y + (hip_y - waist_y) * min(1.0, f * 2.5)) + 0.03 + cfg.get("flare", 0.11) * f * 0.8
        spread = open_angle * (1.0 + 0.9 * f)  # the fronts fall away from each other towards the hem
        rings.append(ellipse(Vector((c.x, c.y, z)), rx, ry, 28, spread, 2 * math.pi - spread, closed=False, hem=0.022))

    def skirt_weight(r, i, p):
        f = min(1.0, r / (rows - 2))
        leg = min(0.7, f * 0.9)
        if abs(p.x) < 0.05:
            return {"pelvis": 1.0 - leg, "thigh_l": leg / 2, "thigh_r": leg / 2}
        return {"pelvis": 1.0 - leg, "thigh" + side_of(p): leg}

    piece.band(rings, skirt_weight, "coat", closed=False, edge="trim", edge_rows=(rows - 2,))
    piece.build(two_sided=True)
    # buttons down both fronts
    if cfg.get("buttons", 0):
        buttons = Piece("buttons")
        for k in range(cfg["buttons"]):
            z = WAIST + 0.06 + (NECK - 0.22 - WAIST - 0.06) * k / max(1, cfg["buttons"] - 1)
            c, rx, ry = section(z)
            for sx in (-1, 1):
                x = sx * (gap + 0.022)
                y = c.y - ry * math.sqrt(max(0.0, 1.0 - (x / max(rx, 0.01)) ** 2)) - 0.03
                buttons.blob(Vector((x, y, z)), 0.011, nearest_weights(Vector((x, y, z))), "trim", rings=3, segs=6)
        buttons.build()


def collar():
    piece = Piece("collar")
    c0, rx0, ry0 = section(NECK - 0.03, -0.12, 0.12)
    c1, rx1, ry1 = section(NECK + 0.035, -0.1, 0.1)
    gap = 1.25  # open under the chin
    rings = [ellipse(c1 + Vector((0, 0.012, -0.075)), rx1 + 0.04, ry1 + 0.03, 14, gap, 2 * math.pi - gap, closed=False),
             ellipse(c1 + Vector((0, 0.014, -0.03)), rx1 + 0.03, ry1 + 0.028, 14, gap, 2 * math.pi - gap, closed=False),
             ellipse(c1 + Vector((0, 0.018, 0.0)), rx1 + 0.04, ry1 + 0.036, 14, gap, 2 * math.pi - gap, closed=False)]
    piece.band(rings, {"spine_03": 0.6, "neck_01": 0.4}, "coat", closed=False)
    piece.build(two_sided=True)


def jabot():
    piece = Piece("jabot")
    c, rx, ry = section(NECK - 0.08)
    for k in range(2):
        z = NECK - 0.075 - k * 0.045
        cc, rxx, ryy = section(z)
        piece.blob(Vector((0, cc.y - ryy - 0.004, z)), 0.03 - k * 0.004, {"spine_03": 1.0}, "shirt", squash=0.9, rings=3, segs=6)
    piece.build()


def sash():
    cfg = WEAR["sash"]
    piece = Piece("sash")
    rings = []
    for dz, grow in ((-0.045, 0.012), (-0.05, 0.02), (0.0, 0.024), (0.04, 0.02), (0.035, 0.012)):
        c, rx, ry = section(WAIST + dz)
        rings.append(ellipse(c, rx + grow, ry + grow, 20))
    piece.band(rings, {"pelvis": 0.5, "spine_01": 0.5}, "sash")
    c, rx, ry = section(WAIST)
    side = cfg.get("knot", 1)  # 1 = the person's left hip
    knot = Vector((side * rx * 0.55, c.y - ry * 0.8 - 0.03, WAIST - 0.01))
    piece.blob(knot, 0.045, {"pelvis": 1.0}, "sash", squash=0.8)
    for k, (dx, length) in enumerate(((0.0, 0.34), (0.035, 0.27))):
        top = knot + Vector((side * dx, -0.005, -0.02))
        strip = []
        for r in range(5):
            f = r / 4
            z = top.z - length * f
            half = 0.03 + 0.012 * f
            strip.append([Vector((top.x - half, top.y - 0.012 * f + 0.004 * k, z)), Vector((top.x + half, top.y - 0.03 * f - 0.004 * k, z))])
        piece.band(strip, lambda r, i, p: {"pelvis": 1.0 - 0.6 * r / 4, "thigh" + ("_l" if side > 0 else "_r"): 0.6 * r / 4}, "sash", closed=False)
    if "belt" in WEAR:
        rings = []
        for dz in (0.03, 0.062):
            c, rx, ry = section(WAIST + dz)
            rings.append(ellipse(c, rx + 0.028, ry + 0.028, 20))
        piece.band(rings, {"pelvis": 0.4, "spine_01": 0.6}, "leather")
        c, rx, ry = section(WAIST + 0.046)
        piece.box(Vector((0, c.y - ry - 0.034, WAIST + 0.046)), (0.06, 0.012, 0.05), {"spine_01": 1.0}, "trim")
    piece.build(two_sided=True)


def tricorn():
    """A cocked hat: a low crown and a wide brim turned up on three sides, a point over the brow and two behind."""
    cfg = WEAR["tricorn"]
    piece = Piece("hat")
    head_c, rx, ry = section(TOP - 0.07, -0.2, 0.2)
    base = TOP - 0.05
    w = {"head": 1.0}
    crown = []
    for dz, k in ((0.0, 1.0), (0.04, 0.98), (0.075, 0.8), (0.092, 0.45)):
        crown.append(ellipse(Vector((head_c.x, head_c.y, base + dz)), (rx + 0.012) * k, (ry + 0.012) * k, 18))
    piece.band(crown, w, "hat")
    top = piece.vert(Vector((head_c.x, head_c.y, base + 0.098)), w)
    n0 = len(piece.verts) - 1 - 18
    for i in range(18):
        piece.face((n0 + i, n0 + (i + 1) % 18, top), "hat")
    brim = []
    reach = cfg.get("brim", 0.13)
    for f in (0.0, 0.45, 0.8, 1.0):
        ring = []
        for i in range(36):
            a = 2 * math.pi * i / 36
            cocked = (1.0 - math.cos(3 * a)) / 2  # 0 at the three points (front, and two behind), 1 on the sides between
            out = reach * f * (1.0 - 0.5 * cocked * f)
            lift = 0.095 * cocked * f ** 1.4 - 0.012 * (1.0 - cocked) * f
            ring.append(Vector((head_c.x + math.sin(a) * (rx + 0.012 + out), head_c.y - math.cos(a) * (ry + 0.012 + out), base + 0.004 + lift)))
        brim.append(ring)
    piece.band(brim, w, "hat", edge="trim", edge_rows=(2,))
    piece.build(two_sided=True)


def hair():
    """Hair as locks: long masses that hang from the crown over the back and sides of the head, down to `length`
    below the crown, overlapping into one tousled shape; a few shorter ones over the brow under the hat."""
    import random
    cfg = WEAR["hair"]
    rnd = random.Random(sum(ord(ch) for ch in ROLE))
    piece = Piece("hair")
    c, rx, ry = section(TOP - 0.09, -0.2, 0.2)
    reach = cfg.get("length", 0.2)
    count = cfg.get("locks", 30)
    for k in range(count):
        a = math.radians(78 + (360 - 156) * (k + rnd.uniform(-0.3, 0.3)) / (count - 1))  # ear to ear round the back
        long = reach * rnd.uniform(0.75, 1.0)
        mid = TOP - 0.05 - long / 2
        sc, sx, sy = section(max(mid, NECK + 0.06), -0.2, 0.2)
        r = rnd.uniform(0.03, 0.04) * cfg.get("curl", 1.0)
        p = Vector((sc.x + math.sin(a) * (sx + r * 0.1), sc.y - math.cos(a) * (sy + r * 0.1), mid))
        tone = "hair" if k % 3 else "hair_light"
        piece.blob(p, r, {"head": 1.0}, tone, squash=(long / 2) / r, rings=5, segs=6)
        tip = Vector((p.x + math.sin(a) * 0.012, p.y - math.cos(a) * 0.012, mid - long / 2 + 0.01))  # the end of a lock turns out
        piece.blob(tip, r * 0.85, {"head": 0.7, "neck_01": 0.3}, tone, squash=0.9, rings=4, segs=6)
    for k in range(5):  # the brow: short locks under the hat's brim
        a = math.radians(-50 + 25 * k)
        sc, sx, sy = section(TOP - 0.075, -0.2, 0.2)
        p = Vector((sc.x + math.sin(a) * (sx + 0.004), sc.y - math.cos(a) * (sy + 0.004), TOP - 0.075))
        piece.blob(p, 0.026, {"head": 1.0}, "hair" if k % 2 else "hair_light", squash=1.3, rings=4, segs=6)
    piece.build()


def gear():
    piece = Piece("gear")
    c, rx, ry = section(WAIST - 0.06)
    if "pouch" in WEAR:
        side = WEAR["pouch"].get("side", 1)  # 1 = the person's left hip (+x)
        leg = "thigh_l" if side > 0 else "thigh_r"
        p = Vector((side * (rx + 0.045), c.y - ry * 0.35, WAIST - 0.11))
        piece.box(p, (0.05, 0.11, 0.12), {"pelvis": 0.7, leg: 0.3}, "leather", turn=-0.25 * side)
        piece.box(p + Vector((side * 0.012, 0, 0.03)), (0.045, 0.115, 0.06), {"pelvis": 0.7, leg: 0.3}, "leather_light", turn=-0.25 * side)
    if "spyglass" in WEAR:
        side = WEAR["spyglass"].get("side", -1)  # −1 = the person's right hip
        a = Vector((side * (rx + 0.05), c.y - ry * 0.5, WAIST - 0.03))
        b = a + Vector((side * 0.035, -0.06, -0.3))
        axis = (b - a).normalized()
        u = axis.cross(Vector((1, 0, 0))).normalized()
        v = axis.cross(u)
        rings = [circle(a.lerp(b, t), u, v, r, 8) for t, r in ((0.0, 0.016), (0.45, 0.019), (0.46, 0.024), (1.0, 0.03))]
        piece.band(rings, {"pelvis": 0.7, "thigh_l" if side > 0 else "thigh_r": 0.3}, "trim", flip=side < 0)
    piece.build(two_sided=True)


for item in WEAR:
    if item in ("boots", "shoes"):
        boot_feet()
    fn = {"boots": boot_tops, "cuffs": cuffs, "coat": coat, "collar": collar, "jabot": jabot, "sash": sash,
          "tricorn": tricorn, "hair": hair, "pouch": gear}.get(item)
    if fn:
        fn()

if "boots" in WEAR or "shoes" in WEAR:  # the bare feet are inside the shoes that were built over them
    bm = bmesh.new()
    bm.from_mesh(body.data)
    bm.verts.ensure_lookup_table()
    gone = [bm.verts[i] for i, (p, w) in enumerate(VERTS) if kind(lead(w)) == "foot" and p.z < bone("foot_l")[0].z + 0.02]
    bmesh.ops.delete(bm, geom=gone, context="VERTS")
    bm.to_mesh(body.data)
    bm.free()
    body.data.update()

# ---------------------------------------------------------------- the face: shape keys, eyes, brows

units = os.path.join(LocationService.get_user_data(), "targets", "faceunits")
for key in FACE_KEYS:
    path = os.path.join(units, key + ".target")
    if os.path.exists(path):
        TargetService.load_target(body, path, weight=0.0, name=key)
for kb in (body.data.shape_keys.key_blocks if body.data.shape_keys else []):
    kb.value = 0.0

for child in rig.children:
    if child is body or child in parts:
        continue
    for slot in child.material_slots:  # the eyes and the eyebrows keep their own drawing, small
        m = slot.material
        for n in m.node_tree.nodes:
            if n.type == "TEX_IMAGE" and n.image and max(n.image.size) > 256:
                n.image.scale(256, 256)
        if "eyebrow" in child.name:
            m.blend_method = "CLIP"
            b = next((n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED"), None)
            if b:
                for l in list(b.inputs["Base Color"].links):
                    m.node_tree.links.remove(l)
                b.inputs["Base Color"].default_value = rgb(SPEC["colours"]["hair"])

# ---------------------------------------------------------------- out

objs = [rig] + [o for o in rig.children]
bpy.ops.object.select_all(action="DESELECT")
for o in objs:
    o.hide_set(False)
    o.select_set(True)
bpy.context.view_layer.objects.active = rig
tris = sum(len(p.vertices) - 2 for o in objs if o.type == "MESH" for p in o.data.polygons)
bpy.ops.export_scene.gltf(filepath=OUT, export_format="GLB", use_selection=True, export_yup=True, export_apply=False,
                          export_skins=True, export_animations=False, export_morph=True, export_morph_normal=False,
                          export_image_format="JPEG", export_jpeg_quality=80)
print("BUILT", json.dumps(dict(role=ROLE, tris=tris, bytes=os.path.getsize(OUT), height=round(TOP, 3),
                               parts=[o.name for o in objs], keys=len(body.data.shape_keys.key_blocks) - 1 if body.data.shape_keys else 0,
                               lips=len(lips), bones=len(rig.data.bones))))
