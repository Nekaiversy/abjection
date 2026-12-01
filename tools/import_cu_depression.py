"""Build a private Minecraft resource pack from an installed Casualties Unknown copy."""

import argparse
import hashlib
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

import UnityPy


def exactly_one(matches, label):
    matches = list(matches)
    if len(matches) != 1:
        raise SystemExit(f"Expected one {label}; found {len(matches)}")
    return matches[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("data", type=Path, help="CasualtiesUnknown_Data directory")
    parser.add_argument("pack", type=Path, help="Output .zip path (must not exist)")
    args = parser.parse_args()
    source = args.data / "globalgamemanagers.assets"
    if not source.is_file():
        parser.error(f"Not found: {source}")

    environment = UnityPy.load(str(source))
    material = exactly_one((obj for obj in environment.objects if obj.type.name == "Material"
                            and obj.peek_name() == "MainPassScreen"), "MainPassScreen material")
    binding = material.read()
    shader = binding.m_Shader.deref()
    if shader.read().m_ParsedForm.m_Name != "Shader Graphs/ScreenPass":
        raise SystemExit("MainPassScreen does not use the expected ScreenPass shader")
    textures = (entry.m_Texture.deref() for _, entry in binding.m_SavedProperties.m_TexEnvs
                if entry.m_Texture and entry.m_Texture.path_id)
    texture = exactly_one((obj for obj in textures if obj.type.name == "Texture2D"
                           and obj.peek_name() == "depressionoverlay"), "bound depressionoverlay texture")
    native_texture = texture.read()
    image = BytesIO()
    native_texture.image.save(image, format="PNG")
    width, height = native_texture.m_Width, native_texture.m_Height
    assets = "assets/abjection/"
    resources = Path(__file__).resolve().parents[1] / "src/main/resources" / assets
    raw = {"MainPassScreen.material.bin": material.get_raw_data(), "ScreenPass.shader.bin": shader.get_raw_data(),
           "depressionoverlay.texture2d.bin": texture.get_raw_data(), "depressionoverlay.pixels.bin": native_texture.get_image_data()}
    manifest = {"source": source.name, "path_ids": {"material": material.path_id, "shader": shader.path_id,
                 "texture": texture.path_id}, "sha256": {name: hashlib.sha256(data).hexdigest() for name, data in raw.items()}}

    args.pack.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(args.pack, "x", ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta", json.dumps({"pack": {"description": "Abjection: local CU depression overlay",
                                                           "min_format": [97, 1], "max_format": [97, 1]}}))
        pack.writestr(assets + "textures/effect/cu_depressionoverlay.png", image.getvalue())
        for name, strength in (("survival_depression", .32), ("survival_depression_deep", .72)):
            location = f"post_effect/{name}.json"
            chain = json.loads((resources / location).read_text(encoding="utf-8"))
            effect = chain["passes"][0]
            effect["fragment_shader"] = "abjection:post/cu_depression"
            effect["inputs"].append({"sampler_name": "Overlay", "location": "abjection:cu_depressionoverlay",
                                     "width": width, "height": height, "bilinear": False})
            effect["uniforms"] = {"DepressionConfig": [{"name": "Strength", "type": "float", "value": strength}]}
            pack.writestr(assets + location, json.dumps(chain))
        for name, data in raw.items():
            pack.writestr("cu-originals/" + name, data)
        pack.writestr("cu-originals/provenance.json", json.dumps(manifest, indent=2))

    print(args.pack.resolve())


if __name__ == "__main__":
    main()
