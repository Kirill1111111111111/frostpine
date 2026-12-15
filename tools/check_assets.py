"""Check generated assets and data against Frostpine's client/server contract.

Run from the project root: python tools/check_assets.py [--jar build/libs/...jar]
Requires Pillow. Does not regenerate or modify any files.
"""
import argparse
import json
import math
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageChops, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
ASSETS = ROOT / 'assets/frostpine'
RECIPES = ROOT / 'data/frostpine/recipe'

# Keep this inventory independent of the generator so missing output is detected.
MOBS = set('''zombie skeleton creeper spider enderman witch drowned husk stray bogged
    cave_spider zombie_villager pillager vindicator evoker ravager vex guardian phantom
    slime silverfish endermite breeze'''.split())
TROPHIES = {f'{boss}_trophy' for boss in ('ender_dragon', 'wither', 'elder_guardian', 'warden')}
ITEMS = set('pot gift sapling wrapping bauble icicle pinecone star garland multicolor rgb tinsel rain'.split())
ITEMS |= TROPHIES | {f'{mob}_ornament' for mob in MOBS}
BLOCKS = {'pot', 'gift', 'crown'}
MODELS = ITEMS | {'tree', 'cord', 'bulb', 'ribbon', 'strand'}
GLOW = TROPHIES | {'garland', 'multicolor', 'rgb', 'bulb', 'star'}
GLOW |= {f'{mob}_ornament' for mob in ('spider', 'cave_spider', 'enderman', 'vex', 'phantom',
                                      'guardian', 'silverfish', 'endermite', 'breeze')}
GUI = {'panel': 512, 'tree': 512, 'slot': 256, 'button': 256, 'tab': 256, 'confirm': 256}
FACES = {'up', 'down', 'north', 'south', 'west', 'east'}


def check(ok, message):
    if not ok:
        raise ValueError(message)


def exact(actual, expected, where):
    actual, expected = set(actual), set(expected)
    check(actual == expected, f'{where}: missing {sorted(expected-actual)}, extra {sorted(actual-expected)}')


def inventory(folder, suffix, expected):
    names = {p.name.removesuffix(suffix) for p in folder.glob('*' + suffix)}
    exact(names, expected, folder.relative_to(ROOT))


def unique(pairs):
    data = {}
    for key, value in pairs:
        check(key not in data, f'duplicate JSON key: {key}')
        data[key] = value
    return data


def read(path):
    def invalid(token):
        raise ValueError(f'invalid JSON number {token}')

    try:
        return json.loads(path.read_text(encoding='utf-8'), object_pairs_hook=unique, parse_constant=invalid)
    except ValueError as err:
        raise ValueError(f'{path.relative_to(ROOT)}: {err}') from err


def vector(values, n, context):
    check(len(values) == n and all(type(x) in (int, float) and math.isfinite(x) for x in values),
          f'{context}: expected {n} finite numbers, got {values}')


def texture(group, name):
    with Image.open(ASSETS / 'textures' / group / (name + '.png')) as image:
        check(image.format == 'PNG' and image.width == image.height and image.width in (128, 256, 512),
              f'{name}: bad format or resolution {image.format}, {image.size}')
        image.load()
        img = image.convert('RGBA')
        check(img.getbbox() and any(hi > lo for lo, hi in img.getextrema()[:3]), f'{name}: empty or flat')
        return img


def animations(name, bones):
    doc = read(ASSETS / 'animations' / f'{name}.animation.json')
    check(doc['format_version'] == '1.8.0', 'unexpected animation format')
    clips = doc['animations']
    check('idle' in clips and (name != 'gift' or 'shake' in clips), 'missing idle or gift shake')
    for key, clip in clips.items():
        duration = clip['animation_length']
        check(0 < duration < math.inf and clip['bones'], f'{key}: invalid duration or no tracks')
        for bone, channels in clip['bones'].items():
            check(bone in bones and channels, f'{key}: unknown or empty track {bone}')
            for channel, frames in channels.items():
                context = f'{key}/{bone}/{channel}'
                check(channel in ('rotation', 'position', 'scale') and frames, context)
                previous = -1
                for time, frame in frames.items():
                    t = float(time)
                    check(0 <= t <= duration and t > previous, f'{context}: invalid timestamp {time}')
                    vector(frame, 3, context)
                    previous = t
    if name == 'gift':
        shake = clips['shake']['bones']
        check('name_tag' in shake and len(shake['root']['rotation']) >= 3, 'incomplete shake')


def geometry(name):
    doc = read(ASSETS / 'geo' / f'{name}.geo.json')
    check(doc['format_version'] == '1.12.0', 'unexpected geometry format')
    model, = doc['minecraft:geometry']
    desc = model['description']
    check(desc['identifier'] == 'geometry.frostpine.' + name, 'wrong geometry ID')
    base = texture('geo', name)
    check(base.size == (desc['texture_width'], desc['texture_height']), 'texture size mismatch')
    coverage = Image.new('L', base.size)
    draw = ImageDraw.Draw(coverage)
    bones = set()
    cubes = 0
    for i, bone in enumerate(model['bones']):
        label = bone['name']
        check(label and label not in bones, f'duplicate or empty bone {label}')
        # Generator emits the root first, then parents before children. This also rules out cycles.
        check(('parent' not in bone if i == 0 else bone['parent'] in bones), f'{label}: invalid parent')
        bones.add(label)
        vector(bone['pivot'], 3, label)
        if 'rotation' in bone:
            vector(bone['rotation'], 3, label)
        for cube in bone.get('cubes', []):
            cubes += 1
            vector(cube['origin'], 3, label)
            vector(cube['size'], 3, label)
            check(min(cube['size']) > 0, f'{label}: degenerate cube')
            if 'rotation' in cube:
                vector(cube['pivot'], 3, label)
                vector(cube['rotation'], 3, label)
            exact(cube['uv'], FACES, label)
            for face, entry in cube['uv'].items():
                ctx = f'{label}/{face}'
                vector(entry['uv'], 2, ctx)
                vector(entry['uv_size'], 2, ctx)
                u, v = entry['uv']
                w, h = entry['uv_size']
                check(0 <= u < u+w <= base.width and 0 <= v < v+h <= base.height,
                      f'{ctx}: UV outside atlas {entry}')
                draw.rectangle((math.floor(u), math.floor(v), math.ceil(u+w)-1, math.ceil(v+h)-1), fill=255)
    check(cubes and coverage.getbbox(), 'no cubes')
    check(not ImageChops.subtract(coverage, base.getchannel('A')).getbbox(), 'UV samples transparent pixels')
    if name == 'tree':
        check({'pot', 'soil', 'rim', *(f'stage{i}' for i in range(5))} <= bones, 'missing growth bones')
        for i in range(5):
            check(any(b.startswith(f'stage{i}_tier_') and '_branch_' in b for b in bones),
                  f'stage {i} has no branches')
    if name == 'gift':
        check({'box', 'lid', 'bow', 'name_tag'} <= bones, 'incomplete gift rig')
    if name in GLOW:
        mask = texture('geo', name + '_glowmask')
        check(mask.size == base.size, 'glowmask dimensions')
        # Glow tiles include bleed outside face rectangles. Measure actual drawn pixels.
        alpha = mask.getchannel('A')
        check(not ImageChops.subtract(alpha, base.getchannel('A')).getbbox(), 'mask outside base')
        check(ImageChops.multiply(coverage, alpha).getbbox(), 'no sampled glow')
        check(ImageChops.subtract(coverage, alpha).getbbox(), 'entire model glows')
        check(Image.composite(base, mask, alpha).tobytes() == mask.tobytes(), 'mask differs from base')
    animations(name, bones)
    return cubes


def static_models():
    inventory(ASSETS / 'blockstates', '.json', BLOCKS)
    inventory(ASSETS / 'models/block', '.json', BLOCKS)
    inventory(ASSETS / 'models/item', '.json', ITEMS)
    for block in BLOCKS:
        state = read(ASSETS / 'blockstates' / f'{block}.json')
        ref = state['variants']['']['model']
        check(ref == 'frostpine:block/' + block, f'{block}: wrong model reference {ref}')
        model = read(ASSETS / 'models' / (ref.split(':')[1] + '.json'))
        check(model['textures']['particle'] in {'minecraft:block/spruce_leaves', 'minecraft:block/terracotta',
                                               'minecraft:block/red_wool'}, f'{block}: unknown particle')
    for name in ITEMS:
        model = read(ASSETS / 'models/item' / f'{name}.json')
        check(model['parent'] == 'builtin/entity' and 'gui' in model['display'], f'{name}: missing GeoItem display')
        for pose, transform in model['display'].items():
            for key in ['translation', 'rotation', 'scale']:
                vector(transform[key], 3, f'{name}/{pose}/{key}')
    labels = {f'block.frostpine.{n}' for n in BLOCKS} | {f'item.frostpine.{n}' for n in ITEMS - BLOCKS}
    en = read(ASSETS / 'lang/en_us.json')
    ru = read(ASSETS / 'lang/ru_ru.json')
    exact(en, ru, 'translation keys')
    check(labels <= en.keys(), f'missing translations: {sorted(labels - en.keys())}')
    check(all(isinstance(v, str) and v.strip() for lang in (en, ru) for v in lang.values()),
          'empty or invalid translation')


def recipes():
    names = {'pot', 'icicle', 'star', 'multicolor', 'pinecone', 'rgb', 'wrapping', 'workshop'}
    inventory(RECIPES, '.json', names)
    vanilla = set('brick dirt packed_ice amethyst_shard blue_dye red_dye yellow_dye brown_dye '
                  'spruce_sapling stick gold_ingot glowstone_dust paper string diamond echo_shard redstone'.split())
    valid = {f'minecraft:{n}' for n in vanilla} | {f'frostpine:{n}' for n in ITEMS}
    for name in names:
        data = read(RECIPES / f'{name}.json')
        kind = data['type']
        check(data.get('category', 'misc') == 'misc', name)
        if name == 'workshop':
            check(kind == 'frostpine:workshop', 'wrong custom serializer')
            continue
        if kind == 'minecraft:crafting_shaped':
            rows = data['pattern']
            check(1 <= len(rows) <= 3 and 1 <= len(rows[0]) <= 3 and all(len(r) == len(rows[0]) for r in rows),
                  f'{name}: bad grid')
            exact(data['key'], set(''.join(rows)) - {' '}, name)
            ingredients = list(data['key'].values())
        else:
            check(kind == 'minecraft:crafting_shapeless', f'{name}: unknown serializer {kind}')
            ingredients = data['ingredients']
        check(1 <= len(ingredients) <= 9, f'{name}: invalid ingredient count')
        for entry in ingredients:
            check(set(entry) == {'item'} and entry['item'] in valid, f'{name}: bad ingredient {entry}')
        result = data['result']
        count = result.get('count', 1)
        check(result['id'] == 'frostpine:' + name and name in ITEMS and type(count) is int and 1 <= count <= 64,
              f'{name}: bad result {result}')
    return len(names)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path, help='also compare source assets and recipes against a built mod')
    args = parser.parse_args()
    check(read(ROOT / 'pack.mcmeta')['pack']['pack_format'] == 34, 'wrong resource pack format')
    files = [p for p in ROOT.rglob('*') if p.suffix in ('.json', '.mcmeta', '.png')]
    for p in files:
        if p.suffix != '.png':
            read(p)
    inventory(ASSETS / 'geo', '.geo.json', MODELS)
    inventory(ASSETS / 'animations', '.animation.json', MODELS)
    inventory(ASSETS / 'textures/geo', '.png', MODELS | {n + '_glowmask' for n in GLOW})
    inventory(ASSETS / 'textures/gui', '.png', GUI)
    for name, size in GUI.items():
        check(texture('gui', name).size == (size, size), f'{name}: incorrect GUI size')
    cubes = 0
    for name in sorted(MODELS):
        try:
            cubes += geometry(name)
        except (ValueError, KeyError, TypeError, OSError) as err:
            raise ValueError(f'{name}: {err}') from err
    static_models()
    count = recipes()
    print(f'OK: {len(MODELS)} rigs, {cubes} cubes, {len(GLOW)} glowmasks, {len(GUI)} GUI textures, '
          f'{len(ITEMS)} items, {len(BLOCKS)} blocks, 2 locales, {count} recipes')
    if args.jar:
        with ZipFile(args.jar) as jar:
            for file in files:
                path = file.relative_to(ROOT).as_posix()
                check(jar.read(path) == file.read_bytes(), f'{path}: packaged version differs')
        print(f'OK: {len(files)} resource files match {args.jar.name}')


if __name__ == '__main__':
    main()
