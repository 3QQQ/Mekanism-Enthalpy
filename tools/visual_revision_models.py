"""Regenerate the revised duct, industrial equipment and lamp JSON models."""
import json
from pathlib import Path

ASSETS = Path("src/main/resources/assets/mekenthalpy")
MODELS = ASSETS / "models"
FACES = ("down", "up", "north", "south", "west", "east")
ROTATIONS = {"down": {"x": 90}, "up": {"x": 270}, "north": {},
             "south": {"y": 180}, "west": {"y": 270}, "east": {"y": 90}}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf8")


def cube(lo, hi, texture, omit=()):
    return {"from": lo, "to": hi, "faces": {side: {"texture": "#" + texture}
            for side in FACES if side not in omit}}


def model(name, textures, elements, render_type="minecraft:solid"):
    write(MODELS / f"block/{name}.json", {"parent": "minecraft:block/block",
          "render_type": render_type, "ambientocclusion": True,
          "textures": textures, "elements": elements})


def section(lo, hi, a, b):
    arm = cube([lo, lo, a], [hi, hi, b], "tube", ("north", "south"))
    for side, entry in arm["faces"].items():
        entry["uv"] = [0, a, 16, b]
        if side in ("west", "east"):
            entry["rotation"] = 90
    return arm


def pipe(name, width, passenger=False):
    lo, hi = (16 - width) // 2, (16 + width) // 2
    textures = {"particle": f"mekenthalpy:block/visual/{name}_hub",
                "hub": f"mekenthalpy:block/visual/{name}_hub",
                "tube": f"mekenthalpy:block/visual/{name}_tube",
                "metal": "mekenthalpy:block/visual/machine_detail",
                "side": "mekenthalpy:block/visual/machine_side",
                "clamp": "mekenthalpy:block/visual/duct_clamp"}
    core = cube([lo]*3, [hi]*3, "hub")
    model(name, textures, [core])
    clamp = cube([lo-.5, lo-.5, 0], [hi+.5, hi+.5, .5], "clamp")
    model(name + "_arm", textures, [section(lo, hi, 0, lo), clamp])
    model(name + "_bore", textures, [section(lo, hi, lo, hi)])
    # A compact flange with an inset collar; only installed attachments have it.
    if not passenger:
        sleeve = cube([lo, lo, 0], [hi, hi, lo], "tube", ("south",))
        flange = cube([3, 3, 0], [13, 13, 1], "metal")
        housing = cube([4, 4, 1], [12, 12, 3], "side")
        model(name + "_collar", textures, [sleeve, flange, housing])
    # Only use the central hub for bends, branches, islands and single-ended connections.
    state = []
    for a, b in (("down","up"), ("north","south"), ("west","east")):
        when = {side: "true" if side in (a,b) else "false" for side in FACES}
        if not passenger:
            when["collar"] = "none|" + a + "|" + b
        state.append({"when": when, "apply": {"model": f"mekenthalpy:block/{name}_bore", **ROTATIONS[a]}})
    core_conditions = [{side: "false" for side in FACES}]
    for a,b in (("down","up"),("north","south"),("west","east")):
        for face,other in ((a,b),(b,a)):
            core_conditions.append({face:"true",other:"false"})
            if not passenger:
                core_conditions.append({"collar":face,face:"false"})
    core_conditions.extend([{"down":"true","north":"true"},{"down":"true","west":"true"},{"north":"true","west":"true"}])
    state.append({"when":{"OR":core_conditions},"apply":{"model":f"mekenthalpy:block/{name}"}})
    for face in FACES:
        when = {face:"true"}
        if not passenger:
            # Collar model includes the arm and replaces the ordinary arm on its face.
            when["collar"]="|".join(["none"]+[d for d in FACES if d!=face])
        state.append({"when":when,"apply":{"model":f"mekenthalpy:block/{name}_arm",**ROTATIONS[face]}})
        if not passenger:
            state.append({"when":{"collar":face},"apply":{"model":f"mekenthalpy:block/{name}_collar",**ROTATIONS[face]}})
    write(ASSETS / f"blockstates/{name}.json", {"multipart":state})
    # Show the same straight body and seam as two joined world half-arms. The
    # exposed end carries the coupling sprite. Keep the native transmitter view
    # angle and leave a pixel around the longer silhouette in a 16px slot.
    straight = section(lo, hi, .5, 15.5)
    ends = []
    for z0, z1, outside in ((0, .5, "north"), (15.5, 16, "south")):
        ring = cube([lo-.5, lo-.5, z0], [hi+.5, hi+.5, z1], "clamp")
        ring["faces"][outside] = {"texture":"#hub", "uv":[0,0,16,16]}
        ends.append(ring)
    scale = .80 if width >= 8 else .90
    write(MODELS / f"item/{name}.json", {
        "parent":f"mekenthalpy:block/{name}", "elements":[straight, *ends],
        "display":{"gui":{"rotation":[30,225,0],"translation":[0,0,0],"scale":[scale]*3}}
    })


for name, width in (("item_duct",8),("fluid_duct",8),("energy_duct",4),
                    ("signalum_item_duct",8),("signalum_fluid_duct",8),("cryo_energy_duct",6),
                    ("viaduct",10),("express_viaduct",10)):
    pipe(name,width,name.endswith("viaduct"))


def machine(name, parent, extra_textures=None):
    # Same project bodies and north-facing front as the established machines.
    front = f"mekenthalpy:block/machine/{name}"
    write(MODELS / f"block/{name}.json", {
        "parent": f"mekenthalpy:block/{parent}",
        "textures": {"front": front, **(extra_textures or {})}
    })
    write(MODELS / f"block/{name}_active.json", {
        "parent": f"mekenthalpy:block/{name}",
        "textures": {"front": front + "_active"}
    })


machine("autonomous_activator", "pulverizer_body")
machine("terrain_breaker", "pulverizer_body")
machine("creature_encapsulator", "pulverizer_body", {
    "up": "mekanism:block/osmium_compressor/top",
    "down": "mekanism:block/osmium_compressor/bottom",
    "south": "mekanism:block/osmium_compressor/back",
    "east": "mekanism:block/osmium_compressor/left",
    "west": "mekanism:block/osmium_compressor/right",
    "sides": "mekanism:block/osmium_compressor/right"
})
machine("thermal_mediator", "fractionator_body")

for name in ("viaduct_station", "redstone_relay"):
    write(MODELS / f"block/{name}.json", {
        "parent": "mekenthalpy:block/pulverizer_body",
        "textures": {"front": f"mekenthalpy:block/visual/{name}"}
    })

COLORS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()
for name, texture in (("glowstone_illuminator", "lamp"), ("lumium_lamp", "lumium_lamp")):
    overrides = []
    for color_id, color in enumerate(COLORS):
        for lit, state in enumerate(("off", "on")):
            path = f"block/{name}_{color}_{state}"
            write(MODELS / f"{path}.json", {"parent":"minecraft:block/cube_all",
                  "textures":{"all":f"mekenthalpy:block/visual/{texture}_{color}_{state}"}})
            overrides.append({"predicate":{"mekenthalpy:lamp_appearance":(2*color_id + lit)/32},
                              "model":f"mekenthalpy:{path}"})
    write(MODELS / f"item/{name}.json", {"parent":f"mekenthalpy:block/{name}_white_on", "overrides":overrides})

for entity in "blaze chicken cow creeper magma_cube pig sheep slime spider zombie".split():
    write(MODELS / f"item/captured_{entity}.json", {"parent":"minecraft:item/generated",
          "textures":{"layer0":"mekenthalpy:item/capture_capsule","layer1":f"mekenthalpy:item/capsule_mark/{entity}"}})

for fluid, light in (("pyrotheum", 15), ("cryotheum", 6), ("aerotheum", 4), ("petrotheum", 0)):
    bucket = {"parent":"minecraft:item/generated",
              "textures":{"layer0":"minecraft:item/bucket","layer1":f"mekenthalpy:item/bucket_fill/{fluid}"}}
    if light:
        bucket.update({"loader":"neoforge:item_layers","neoforge_data":{"layers":{"1":{"block_light":light}}}})
    write(MODELS / f"item/{fluid}_bucket.json", bucket)

for name in ("destabilized_redstone_mineral","energized_glowstone_mineral","resonant_ender_mineral"):
    write(MODELS / f"item/{name}.json", {"parent":"minecraft:item/generated","textures":{"layer0":f"mekenthalpy:item/{name}"}})

plate = cube([1, 6.5, 1], [15, 8.5, 15], "plate")
for side, face in plate["faces"].items():
    face["uv"] = [0,0,16,16] if side in ("up", "down") else [0,14,16,16]
write(MODELS / "item/duct_cover.json", {"parent":"minecraft:block/block",
      "textures":{"particle":"#plate","plate":"mekenthalpy:item/duct_cover"},"elements":[plate]})

for name in ("signal_plate","impulse_plate","shift_plate","charge_plate","traction_plate","teleport_plate"):
    base = cube([0,0,0], [16,2,16], "edge")
    for face in base["faces"].values():
        face["uv"] = [0,14,16,16]
    base["faces"]["up"] = {"texture":"#body", "uv":[0,0,16,16]}
    base["faces"]["down"] = {"texture":"#edge", "uv":[0,0,16,16]}
    model(name, {"particle":"#body","body":f"mekenthalpy:block/{name}","edge":"mekenthalpy:block/visual/plate_edge"}, [base])
    write(MODELS / f"item/{name}.json", {"parent":f"mekenthalpy:block/{name}","display":{
          "gui":{"rotation":[30,225,0],"translation":[0,3.75,0],"scale":[.625]*3}}})

for name in ("reactant","steam"):
    for active in (False, True):
        front = name + "_dynamo" + ("_active" if active else "")
        textures = {"front":"mekenthalpy:block/machine/"+front, "fuel_indicator":"mekenthalpy:block/visual/"+name+"_inlet"}
        if active:
            textures["coil"] = "mekenthalpy:block/machine/coil_active"
        write(MODELS / f"block/{front}.json", {"parent":"mekenthalpy:block/machine/dynamo", "textures":textures})

# The default liquid input of the automation machines is BACK (south on the
# north-facing model). Layer the same rear port into both block states and items.
rear = cube([5,5,15.5], [11,11,15.95], "metal", ("north",))
rear["faces"]["south"] = {"texture":"#socket","uv":[0,0,8,8]}
gasket = {"from":[5,5,15.97],"to":[11,11,15.97],"faces":{
          "south":{"texture":"#gasket","uv":[0,8,8,16]}}}
model("machine/rear_fluid_port", {"metal":"mekanism:block/enrichment_chamber/bottom",
      "socket":"mekanism:block/models/ports","gasket":"mekanism:block/models/ports_led","particle":"#metal"}, [rear,gasket], "minecraft:cutout")
for name in ("arcane_ensorcellator","fluid_fabricator"):
    for active in (False, True):
        front = name + ("_active" if active else "")
        body = {"parent":"mekenthalpy:block/fractionator_body","textures":{"front":"mekenthalpy:block/machine/"+front}}
        write(MODELS / f"block/{front}.json", {"parent":"mekenthalpy:block/fractionator_body","loader":"neoforge:composite",
              "textures":body["textures"], "children":{"chamber":body, "fluid_input":{"parent":"mekenthalpy:block/machine/rear_fluid_port"}}})

for name in ("fluivac", "heatproof_sponge", "plate_link"):
    variants = ([(1, "_recorded")] if name == "plate_link" else [(.5, "_filled"), (1, "_full")])
    predicate = "plate_recorded" if name == "plate_link" else "field_fluid_level"
    base = {"parent":"minecraft:item/generated", "textures":{"layer0":f"mekenthalpy:item/{name}"}}
    base["overrides"] = []
    for threshold, suffix in variants:
        model_path = f"item/{name}{suffix}"
        write(MODELS / f"{model_path}.json", {"parent":"minecraft:item/generated","textures":{"layer0":"mekenthalpy:"+model_path}})
        base["overrides"].append({"predicate":{"mekenthalpy:"+predicate:threshold},"model":"mekenthalpy:"+model_path})
    write(MODELS / f"item/{name}.json", base)
