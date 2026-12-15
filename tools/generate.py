"""Generate Frostpine's GeckoLib models, matched face UVs and winter UI."""
from pathlib import Path
import json
from math import cos, sin, pi

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/frostpine'

import zlib


def output(path, value):
    target = ROOT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(value, Image.Image):
        value.save(target)
    else:
        target.write_text(json.dumps(value, ensure_ascii=False, separators=(',', ':')) + '\n',
                          encoding='utf-8')


# A material is (linear pattern identifier, sRGB base, emission). Every 64px
# cell has a 2px safety margin. No face samples an adjacent luminous cell.
gold = ('metal', 'f6b54c')
silver = ('metal', 'dfefe9')
brass = ('metal', 'b47734')
dark = ('stone', '152731')
wood = ('wood', '785039')
coal = ('stone', '303344')
snow = ('stone', 'e5fffa')
light = ('glass', 'fffaca', True)
red = ('silk', 'c8344b')
ice = ('glass', '86dcff')
jade = ('glaze', '0d7162')
paper = ('paper', 'fff1ca')
white = ('metal', 'f2f4f6')
moss = ('needle', '42794b')
pine = [('needle', c) for c in ['12564d', '196959', '287b5e', '439971', '75ba85']]


def swatch(material):
    kind, base, *_ = material
    rng = np.random.default_rng(zlib.crc32(str(material).encode()))
    color = np.array(tuple(bytes.fromhex(base)), dtype=float)
    y, x = (np.mgrid[:64, :64] - 2) / 59
    noise = rng.normal(size=x.shape)
    edge = np.minimum.reduce([x, y, 1-x, 1-y]).clip(0, 1)
    shade = .97 + .18 * (.68-y) + .05 * noise - .17 * np.exp(-edge*38)
    gloss = np.zeros_like(x)
    if kind == 'needle':
        # Short diagonal tufts meet at the woody branch axis.
        t = x + .65 * abs(y-.5) + .02 * noise
        shade += .135 * np.sin(t*97) + .1 * noise + .085 * np.cos(t*32)
        shade -= .25 * np.exp(-abs(y-.5)*25)
        gloss = 25 * (np.sin(t*81) > .72) * abs(y-.5)
    elif kind == 'wood':
        shade += .11 * np.sin(45*x + 2*np.cos(5*y)) + .09 * noise
    elif kind in ('glaze', 'glass'):
        r = np.hypot(x-.48, y-.47)
        shade += .17 - .62*r + .06*np.sin(9*x)
        gloss = 142 * np.exp(-((x-.25)**2/.005 + (y-.22)**2/.017))
        gloss += 54*np.exp(-((r-.4)*23)**2) * (y>.59)
        if kind == 'glaze':
            gloss *= .57
            shade += .024*np.sin(130*y)
    elif kind == 'metal':
        t = y + .46*x + .012*noise
        shade += .15 * np.sin(16*t) + .07 * np.sin(27*t)
        gloss = 80*np.exp(-((t-.39)*11)**2) + 47*np.exp(-((t-1)*14)**2)
    elif kind in ('silk', 'paper'):
        shade += .05*np.sin(154*x) * np.sin(151*y) + .065*np.sin(6*x)
        if kind == 'silk':
            # Repeating diamond jacquard.
            diamond = abs((x*4) % 1 - .5) + abs((y*4) % 1 - .5)
            gloss = (abs(diamond-.4) < .063)*24 + (diamond < .12)*27
    else:
        shade += .1*noise + .06*np.sin(x*24)*np.cos(y*35)
    rgb = color * shade[..., None] + gloss[..., None]
    return Image.fromarray(rgb.clip(0, 255).astype('uint8')).convert('RGBA')


def rounded(values):
    return [round(v, 4) for v in values]


def motion(axis, degrees, period=4, start=0):
    return {'rotation': {str(i*period/4): [start + degrees * v if j == axis else 0
                                           for j in range(3)]
                         for i, v in enumerate([0, 1, 0, -1, 0])}}


class Model:
    def __init__(self, name, root='root', pivot=(0, 0, 0)):
        self.name, self.root = name, root
        self.bones, self.materials, self.idle = {}, {}, {}
        self.bone(root, pivot)
        self.animations = {'idle': {'animation_length': 4, 'loop': True, 'bones': self.idle}}

    def bone(self, name, pivot=(0, 0, 0), parent=None, rot=None):
        assert name not in self.bones, name
        b = self.bones[name] = dict(name=name, pivot=rounded(pivot))
        if name != self.root:
            b['parent'] = parent or self.root
            assert b['parent'] in self.bones
        if rot:
            b['rotation'] = rounded(rot)
        return name

    def box(self, bone, mat, x, y, z, w, h, d, rot=None, pivot=None):
        # Positions are centers in Bedrock model pixels. The six faces get
        # rectangular UVs cropped to aspect, also on narrow trims and cords.
        assert min(w, h, d) > 0
        center, size = (x, y, z), (w, h, d)
        slot = self.materials.setdefault(mat, len(self.materials))
        u, v = slot % 4 * 64, slot // 4 * 64
        uv = {}
        for face, a, b in [('north', w, h), ('south', w, h), ('up', w, d),
                           ('down', w, d), ('east', d, h), ('west', d, h)]:
            aw, bh = [max(5, round(60 * l/max(a, b))) for l in [a, b]]
            uv[face] = {'uv': [u+(64-aw)//2, v+(64-bh)//2], 'uv_size': [aw, bh]}
        cube = dict(origin=rounded(p-q/2 for p, q in zip(center, size)), size=rounded(size), uv=uv)
        if rot:
            cube.update(rotation=rounded(rot), pivot=rounded(pivot or center))
        self.bones[bone].setdefault('cubes', []).append(cube)

    def emit(self, item=True, block=False):
        assert 0 < len(self.materials) <= 16, self.name
        base = Image.new('RGBA', (256, 256))
        mask = Image.new('RGBA', base.size)
        for mat, slot in self.materials.items():
            origin = (slot % 4 * 64, slot // 4 * 64)
            tex = swatch(mat)
            base.paste(tex, origin)
            if len(mat) == 3 and mat[2]:
                mask.paste(tex, origin)
        name = self.name
        output(f'textures/geo/{name}.png', base)
        if mask.getbbox():
            output(f'textures/geo/{name}_glowmask.png', mask)
        desc = dict(identifier='geometry.frostpine.' + name, texture_width=256, texture_height=256,
                    visible_bounds_width=4, visible_bounds_height=4, visible_bounds_offset=[0, 1.5, 0])
        body = dict(description=desc, bones=list(self.bones.values()))
        output(f'geo/{name}.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [body]})
        if not self.idle:
            self.idle[self.root] = motion(2, 1.8 if item and not block else 0)
        output(f'animations/{name}.animation.json',
               {'format_version': '1.8.0', 'animations': self.animations})
        if item:
            display = {}
            for key, rot, pos, scale in [
                ('gui', [18, 30, 0], [0, 0, 0], .91 if block else 1.06),
                ('ground', [0, 15, 0], [0, 3, 0], .52),
                ('fixed', [0, 180, 0], [0, 0, 0], .85),
                ('thirdperson_righthand', [70, 35, 0], [0, 3, 1], .42),
                ('thirdperson_lefthand', [70, 35, 0], [0, 3, 1], .42),
                ('firstperson_righthand', [0, 35, 0], [2, 3, 0], .57),
                ('firstperson_lefthand', [0, 35, 0], [2, 3, 0], .57),
            ]:
                display[key] = dict(rotation=rot, translation=pos, scale=[scale]*3)
            output(f'models/item/{name}.json', dict(parent='builtin/entity', display=display))
        if block:
            invisible_block(name, 'minecraft:block/terracotta' if name == 'pot' else 'minecraft:block/red_wool')


def invisible_block(name, particle):
    output(f'blockstates/{name}.json', {'variants': {'': {'model': f'frostpine:block/{name}'}}})
    output(f'models/block/{name}.json', {'textures': {'particle': particle}, 'elements': []})


def pot(m):
    c = m.box
    c('pot', jade, 0, .7, 0, 10, 1.4, 10)
    c('pot', brass, 0, 1.55, 0, 10.4, .36, 10.4)
    for s in [-1, 1]:
        wall = m.bone('wall_' + ('front' if s == -1 else 'back'))
        c(wall, jade, 0, 5.1, 5*s, 11.2, 7.1, 1.35, (s*7, 0, 0))
        c(wall, jade, 5*s, 5.1, 0, 1.35, 7.1, 11.2, (0, 0, -s*7))
        for i in [-1, 0, 1]:
            for angle in [0, 60, -60]:
                c(wall, gold, i*3, 5, 5.7*s, .19, 2.1, .14, (s*7, 0, angle))
                c(wall, gold, 5.7*s, 5, i*3, .14, 2.1, .19, (angle, 0, -s*7))
    rim = m.bone('rim', (0, 8, 0))
    for y, w, h, mat in [(2, 11, .23, gold), (7.5, 12.6, .33, gold),
                         (8.55, 13, 1.85, jade), (9.65, 13.25, .45, gold)]:
        thick = 1.35
        for s in [-1, 1]:
            c(rim, mat, 0, y, s*(w-thick)/2, w, h, thick)
            c(rim, mat, s*(w-thick)/2, y, 0, thick, h, w-2*thick)
    soil = m.bone('soil', (0, 9, 0))
    c(soil, ('stone', '4c3223'), 0, 8.21, 0, 10.52, 1.8, 10.52)
    for i in range(18):
        r = 1 + .19*i
        c(soil, wood, r*cos(i*2.4), 9.1, r*sin(i*2.4), .8, .45, .55, (5, 29*i, 8))


def boughs(m, stage, start, top, radius, levels):
    peak = top - start
    trunk = m.bone(stage, (0, start, 0))
    c = m.box
    width = max(.62, radius*.22)
    c(trunk, wood, 0, start + peak*.47, 0, width, peak*.94, width)
    for level in range(levels):
        t = level/levels
        r = radius*(1-.83*t)
        y = start + peak*(.14+.76*t)
        height = peak/levels
        tier = m.bone(f'{stage}_tier_{level}', (0, y, 0), trunk)
        m.idle[tier] = motion(1, .7 + .6*t)
        # Stagger overlapping fans and alternate needle depth at the tips.
        count = 10 if r > 6 else 7
        for i in range(count):
            yaw = i*360/count + level*31
            branch = m.bone(f'{tier}_branch_{i}', (0, y, 0), tier, (0, yaw, 0))
            length = r*(.88+.115*cos(13*i+7*level))
            c(branch, pine[level % 2], 0, y+.24*height, -length*.45,
              .56*length, .53*height, length*.94, (-15, 0, 0), (0, y, 0))
            for sign in [-1, 1]:
                c(branch, pine[1+(i+level+(sign>0)) % 3], sign*length*.18, y-.045*height,
                  -length*.71, length*.29, .32*height, .62*length, (-24, -sign*22, sign*9))
            c(branch, pine[2+(i%3==0)], 0, y-.14*height, -.9*length,
              length*.26, .225*height, .42*length, (-31, 0, 0))
    tip = m.bone(stage+'_leader', (0, top-.13*peak, 0), trunk)
    for i in range(4):
        c(tip, pine[2+i%3], 0, top-peak*.11, 0, .15*radius, .22*peak, .13*radius,
          (0, 45*i, 11*(-1)**i))
    m.idle[tip] = motion(2, 2.25)


def flora():
    m = Model('pot', 'pot')
    pot(m)
    m.emit(block=True)
    m = Model('tree', 'pot')
    pot(m)
    for i, (top, radius, levels) in enumerate([(15, 3, 2), (22, 5.3, 3), (29, 8, 4),
                                               (37, 11, 5), (46, 14, 6)]):
        boughs(m, f'stage{i}', 9, top, radius, levels)
    m.emit(item=False)
    m = Model('sapling')
    boughs(m, 'sprout', 1, 15, 5.5, 3)
    m.emit()
    invisible_block('crown', 'minecraft:block/spruce_leaves')


def presents():
    m = Model('gift', pivot=(0, 6, 0))
    c = m.box
    base = m.bone('box')
    c(base, red, 0, 5, 0, 12, 10, 12)
    c(base, brass, 0, .45, 0, 12.15, .4, 12.15)
    lid = m.bone('lid', (0, 10, 0))
    c(lid, ('silk', 'e24b49'), 0, 11, 0, 13, 2, 13)
    c(lid, gold, 0, 10.15, 0, 13.1, .29, 13.1)
    for width, y, h, parent in [(12.16, 5.07, 10, base), (13.15, 11, 2.12, lid)]:
        c(parent, gold, 0, y, 0, width, h, 1.74)
        c(parent, gold, 0, y, 0, 1.74, h+.035, width)
    knot = m.bone('bow', (0, 12, 0), lid)
    c(knot, gold, 0, 13, 0, 2.3, 1.9, 2.1)
    for i in [-1, 1]:
        wing = m.bone('loop_' + str(i+1), (0, 12, 0), knot)
        c(wing, gold, 2.49*i, 13.98, 0, 4.25, .52, 1.8, (0, 0, 21*i))
        c(wing, gold, 2.55*i, 12.65, 0, 4.25, .55, 1.84, (0, 0, 7*i))
        c(wing, gold, 4.53*i, 13.82, 0, .53, 2.05, 1.81, (0, 0, 9*i))
        c(wing, gold, 1.29*i, 12.35, 2.26*i, 1.54, .38, 5.1, (3*i, 32, 0))
    tag = m.bone('name_tag', (2.1, 9, -6.65), lid)
    c(tag, brass, 1.76, 10.9, -6.68, .22, 5.3, .24, (0, 0, 18))
    c(tag, paper, 3, 7, -6.65, 4, 4, .31, (0, 0, 11))
    c(tag, gold, 2.72, 8.4, -6.87, .53, .51, .12)
    c(tag, red, 3.25, 6.78, -6.88, 1.1, 1.1, .16, (0, 0, 45))
    m.idle[tag] = motion(2, 3)
    m.animations['shake'] = dict(loop=True, animation_length=.5, bones={
        'root': motion(2, 10, .5), 'name_tag': motion(2, -24, .5),
        'lid': {'position': {'0': [0, 0, 0], '0.125': [0, .8, 0], '0.25': [0, 0, 0],
                             '0.375': [0, .8, 0], '0.5': [0, 0, 0]}}})
    m.emit(block=True)
    m = Model('wrapping', pivot=(0, 8, 0))
    for i, mat in enumerate([red, jade, paper]):
        tube = m.bone(f'roll_{i}', (0, 8, 0), rot=(0, 0, 17-18*i))
        for angle in [0, 45]:
            m.box(tube, mat, (i-1)*2.6, 8, 0, 2.5, 13-i, 2.5, (0, angle, 0))
        m.box(tube, gold, (i-1)*2.6, 8, 0, 3.11, 1.4, 3.11)
    m.emit()


def cap(m):
    ring = m.bone('hanger', (0, 14, 0))
    m.box(ring, gold, 0, 13, 0, 2.25, 1.26, 2.25)
    for i in [-1, 1]:
        m.box(ring, gold, .8*i, 14.36, 0, .38, 1.6, .4)
    m.box(ring, gold, 0, 15.18, 0, 2, .42, .4)


def decorations():
    m = Model('bauble', pivot=(0, 15, 0))
    cap(m)
    sphere = m.bone('crystal')
    for y, width, h in [(7.25, 10, 5.4), (3.8, 8, 1.65), (10.7, 8, 1.65),
                        (2.4, 5.3, 1.15), (12.1, 5.3, 1.15)]:
        for angle in [0, 45]:
            m.box(sphere, ('glass', 'fffefe'), 0, y, 0, width, h, width, (0, angle, 0))
    for a in [0, 45]:
        m.box(sphere, silver, 0, 7, 0, 10.18, .7, 10.18, (0, a, 0))
    m.emit()
    for name in ['icicle', 'pinecone']:
        m = Model(name, pivot=(0, 15, 0))
        cap(m)
        for i in range(6):
            row = m.bone(f'row_{i}', (0, 12-2*i, 0))
            if name == 'icicle':
                w = 4.8-i*.79
                m.box(row, ice, 0, 11.65-1.89*i, 0, w, 2, w, (0, i*14, 0))
                m.box(row, silver, 0, 11.72-1.89*i, 0, w*.76, 2, w*1.2, (0, i*14+60, 0))
            else:
                r = 1 + 2.25*sin((i+.3)*pi/5.4)
                m.box(row, wood, 0, 11-1.78*i, 0, r*1.6, 2, r*1.6)
                for k in range(6):
                    a = 60*k + 30*(i%2)
                    p = m.bone(f'{row}_{k}', (0, 11-1.78*i, 0), row, (0, a, 0))
                    m.box(p, brass if i % 2 == 0 else wood, 0, 11-1.78*i, -r, r*.9, 2.7, 1, (32, 0, 0))
        m.emit()
    m = Model('star', pivot=(0, 8, 0))
    for i in range(5):
        ray = m.bone(f'ray_{i}', (0, 8, 0), rot=(0, 0, 72*i))
        m.box(ray, gold, 0, 10.5, 0, 3.75, 4.4, 2.6)
        m.box(ray, gold, 0, 13.2, 0, 2.1, 2.35, 1.76)
        m.box(ray, light, 0, 14.85, 0, .97, 1.3, 1)
        m.box(ray, light, 0, 11, -1.42, .82, 3.15, .45)
    m.box('root', light, 0, 8, 0, 4.45, 4.45, 3.8, (0, 0, 45))
    m.box('root', brass, 0, 3.2, 0, 2, 5, 2)
    m.emit()


def strings():
    luminous = ('glass', 'fafbff', True)
    for name, thickness, mat in [('cord', .19, dark), ('ribbon', .68, white), ('strand', .16, white)]:
        m = Model(name)
        m.box('root', mat, 0, 8, 0, thickness, 16, thickness)
        if name == 'ribbon':
            for i in range(22):
                m.box('root', white, 0, .4+i*.72, 0, 1.64, .27, .32, (0, i*37, 28*(-1)**i))
        m.emit(item=False)
    m = Model('bulb')
    m.box('root', silver, 0, 12, 0, 4.25, 2, 4.25)
    m.box('root', luminous, 0, 8, 0, 7, 6.5, 7)
    m.box('root', luminous, 0, 4.2, 0, 5, 1.6, 5)
    m.emit(item=False)
    for name in ['garland', 'multicolor', 'rgb', 'tinsel', 'rain']:
        m = Model(name, pivot=(0, 8, 0))
        for i in range(10):
            a = i*2*pi/10
            loop = m.bone(f'link_{i}', (0, 8, 0), rot=(0, 0, i*36))
            wire = name not in ('tinsel', 'rain')
            m.box(loop, dark if wire else white, 0, 12.65, 0, 3.28, .65, .76)
            if wire:
                tone = luminous
                if name == 'multicolor':
                    tone = ('glass', ['ff3255', '57ffd6', 'ffdb6f', '8b76ff', '75d8ff'][i%5], True)
                m.box(loop, silver, 0, 13.2, 0, 1.2, .6, 1.2)
                m.box(loop, tone, 0, 14.2, 0, 1.87, 1.83, 1.87, (0, 45, 0))
                m.box(loop, tone, 0, 15.3, 0, 1, .54, 1)
                if name == 'rgb':
                    m.box(loop, white, 0, 11.5, 0, .8, 1.8, .8)
            elif name == 'tinsel':
                for j in range(5):
                    m.box(loop, white, j*.65-1.3, 12.65, 0, .5, 3.74, .7, (j*37, 0, 15))
            else:
                m.box('root', white, 4.65*cos(a), 6+2*sin(a), 1.2, .38, 9+4*sin(a), .45)
        m.emit()


MOBS = {
    'zombie': '739749', 'skeleton': 'dbe1da', 'creeper': '87cc59', 'spider': '3a2a31',
    'enderman': '221731', 'witch': '953d80', 'drowned': '238577', 'husk': 'cb965f',
    'stray': '8dadbf', 'bogged': '77914e', 'cave_spider': '165164', 'zombie_villager': '649859',
    'pillager': '928e90', 'vindicator': '899390', 'evoker': '697778', 'ravager': '766970',
    'vex': 'acddf7', 'guardian': '499487', 'phantom': '4450a7', 'slime': '83dc63',
    'silverfish': 'a3a9ba', 'endermite': '965dc7', 'breeze': '778ed7',
    'ender_dragon': '29203e', 'wither': '383641', 'elder_guardian': 'dac9ab', 'warden': '125158',
}


def figurine(mob):
    boss = mob in ('ender_dragon', 'wither', 'elder_guardian', 'warden')
    m = Model(mob + ('_trophy' if boss else '_ornament'), pivot=(0, 15, 0))
    c = m.box
    cap(m)
    skin = ('stone', MOBS[mob])
    crystal = ('glass', '72faff', True)
    jewel = ('glass', 'ed8aff', True)
    ruby = ('glass', 'ff4742', True)
    face = m.bone('charm', (0, 12.5, 0))

    def eyes(color, y=9, z=-3.62, sep=1.8):
        for side in (-1, 1):
            c(face, color, side*sep, y, z, 1.67, 1.12, .38)

    if mob in ('zombie', 'husk', 'drowned'):
        c(face, skin, 0, 8.4, 0, 4.3, 8.1, 4.3)
        c(face, jade if mob == 'zombie' else wood if mob == 'husk' else ice,
          0, 11.3, 0, 5, 2.71, 5)
        for i in range(4):
            c(face, skin, i-1.5, 3.4, -.2, .83, 4-i*.36, 2.6, (11, 0, 0))
        c(face, skin, 2.65, 5.1, -1.07, 1.53, 3.44, 1.8, (23, 0, 23))
    elif mob in ('spider', 'cave_spider', 'silverfish', 'endermite'):
        c(face, silver, 0, 11, 0, .32, 4, .32)
        c(face, skin, 0, 7, 1.5, 5, 5, 5)
        c(face, skin, 0, 6, -2, 4.5, 3.7, 3.8)
        eyes(ruby if 'spider' in mob else jewel, 6.45, -4, 1.08)
        for s in (-1, 1):
            for i in range(4):
                c(face, skin, 4.3*s, 5.6, i*1.6-2.2, 5, .63, .69,
                  (0, s*(1.5-i)*18, s*(22 if 'spider' in mob else -24)))
        if 'spider' not in mob:
            for i in range(5):
                c(face, silver, 0, 9.5, i-1, .63, 1.5, .56, (36, 0, 0))
    elif mob in ('guardian', 'elder_guardian'):
        c(face, skin, 0, 8, 0, 8, 8, 8)
        c(face, jade, 0, 8, -4, 6, 4, 1)
        c(face, paper, 0, 8, -4.62, 4, 3, .35)
        c(face, ruby, 0, 8, -4.9, 1.8, 2, .37)
        c(face, skin, 0, 6.7, 5, 3, 3, 3)
        c(face, gold, 0, 6.7, 6.3, .62, 4.8, 1.4)
        for i in range(8):
            ray = m.bone(f'spine_{i}', (0, 8, 0), face, (0, 0, 45*i))
            c(ray, gold, 0, 13, 0, 1.75, 3, 2)
            if boss:
                c(ray, crystal, 0, 14.8, 0, 1, 1.4, 1)
                c(ray, brass, 0, 11.27, -3.86, 1.7, .73, .77)
    elif mob == 'wither':
        c(face, skin, 0, 5, 0, 2.2, 6, 2)
        c(face, coal, 0, 6, 0, 11.7, 1.65, 1.7)
        for i in [-1, 0, 1]:
            skull = m.bone(f'skull_{i+1}', (4.76*i, 6, 0), face)
            y = 10-abs(i)*2
            c(skull, skin, 4.76*i, y, 0, 4.58, 4.78, 4.58)
            for s in [-1, 1]:
                c(skull, light, 4.76*i+1.15*s, y, -2.37, 1.25, .68, .36)
            c(skull, silver, 4.76*i, y-1.37, -2.41, 2.2, .34, .27)
            m.idle[skull] = motion(1, i*12)
        for y in [3, 4.45]:
            c(face, silver, 0, y, -.4, 2+y, .61, .7)
    else:
        c(face, skin, 0, 9, 0, 7, 7, 7)
        eye = {'ender_dragon': jewel, 'enderman': jewel, 'phantom': crystal,
               'vex': light, 'breeze': light}.get(mob, dark)
        if mob != 'warden':
            eyes(eye)
        if mob in ('ender_dragon', 'vex', 'phantom'):
            c(face, skin, 0, 5, 0, 4.2, 5.2, 3.7)
            for i in [-1, 1]:
                wing = m.bone('wing_'+str(1+i), (2*i, 6, 0), face)
                c(wing, skin, 5*i, 6.6, 0, 5, 3, 1, (0, 0, i*22))
                c(wing, silver, 5*i, 8.1, 0, 5.3, .51, 1.23, (0, 0, i*22))
                m.idle[wing] = motion(1, i*18)
                if boss:
                    c(wing, jewel, i*6, 5.33, 0, .64, 2.7, .63, (0, 0, i*17))
                    c(face, coal, i*2.25, 12.86, .8, 1.31, 4.2, 1.23, (35, 0, -i*18))
                    c(face, dark, i*1.46, 8.5, -5, .77, .53, 1.16)
            if boss:
                c(face, skin, 0, 7.4, -4.8, 5.2, 2.1, 3.2)
                c(face, silver, 0, 6.48, -6.43, 4.43, .53, .35)
        elif mob == 'warden':
            c(face, dark, 0, 7.5, -3.58, 4, 1.5, .45)
            c(face, skin, 0, 4, 0, 8.4, 4.8, 4.33)
            c(face, crystal, 0, 4, -2.36, 2.58, 2.58, .63, (0, 0, 45))
            for i in [-1, 1]:
                tendril = m.bone('tendril_'+str(1+i), (3*i, 9, 0), face)
                c(tendril, jade, 5*i, 11, 0, 1.4, 6.6, 1.65, (0, 0, -i*29))
                m.idle[tendril] = motion(2, i*7)
                for j in range(3):
                    c(tendril, crystal, i*(5.2+.76*j), 10+j*1.62, 0, 1.7, .67, .89)
                    c(face, paper, i*2.6, 3+j*1.15, -2.35, 2.9, .5, .63, (0, 0, -i*14))
        elif mob in ('witch', 'pillager', 'evoker', 'vindicator', 'zombie_villager', 'ravager'):
            c(face, skin, 0, 7.7, -4, 1.51, 2.86, 1.38)
            c(face, coal, 0, 10.2, -3.6, 5.3, .74, .47)
            c(face, {'vindicator': jade, 'evoker': dark, 'pillager': red}.get(mob, wood),
              0, 4, 0, 5.52, 3.5, 4)
            if mob == 'witch':
                c(face, coal, 0, 11.4, 0, 10.6, .73, 9.2)
                c(face, gold, 0, 12, -3.66, 1.78, 1.47, .68)
            elif mob == 'ravager':
                for i in [-1, 1]:
                    c(face, brass, 4*i, 11.3, 0, 1.88, 4.84, 1.66, (0, 0, -19*i))
            elif mob == 'evoker':
                c(face, gold, 0, 4.21, -2.12, 1.2, 3.27, .23)
        elif mob in ('skeleton', 'stray', 'bogged'):
            c(face, dark, 0, 7.5, -3.55, .95, 1, .31)
            for i in range(4):
                c(face, skin, i*1.5-2.25, 5.28, -2.44, 1.07, 1.55, 1.8)
            if mob != 'skeleton':
                c(face, moss if mob == 'bogged' else ice, 0, 12, 0, 8, 1.7, 8)
        elif mob == 'creeper':
            c(face, dark, 0, 7, -3.47, 2.21, 2.1, .45)
            c(face, skin, 0, 4, 0, 4, 4, 4)
            for i in [-1, 1]:
                c(face, skin, i*1.6, 1.97, 0, 2.1, 1.74, 4.76)
        elif mob == 'breeze':
            for i in range(4):
                c(face, silver, 0, 2.28+i, 0, 3+i, .54, 3+i, (0, 27*i, 0))
        elif mob == 'enderman':
            c(face, jade, 0, 4, 0, 3.67, 3.67, 3.67, (0, 45, 0))
            for i in [-1, 1]:
                c(face, skin, i*3.3, 4, 0, 1.45, 4.7, 1.8)
        elif mob == 'slime':
            c(face, skin, 0, 4.75, 0, 8.76, 1.75, 8.76)
            c(face, silver, 2.28, 11.22, -3.53, 1.64, .58, .36)
    m.emit()


def gui():
    folder = ROOT / 'textures/gui'
    folder.mkdir(parents=True, exist_ok=True)
    rng = np.random.default_rng(72121)

    def snowflake(d, x, y, size, squash, color):
        for k in range(6):
            a = k * pi / 3
            def point(u, v=0):
                return (x + size * squash * (u*cos(a) - v*sin(a)),
                        y + size * (u*sin(a) + v*cos(a)))
            d.line([point(0), point(1)], color, max(1, round(size / 10)))
            d.line([point(.79, -.24), point(.54), point(.79, .24)], color, max(1, round(size / 13)))

    def grain(image, strength):
        rgba = np.array(image)
        noise = rng.normal(0, strength, (*rgba.shape[:2], 1))
        rgba[:, :, :3] = np.clip(rgba[:, :, :3] + noise, 0, 255)
        return Image.fromarray(rgba)

    # The atlas tiles are square on disk. Compensate for scaling to the widget's aspect.
    for name, n, ratio, base, light in [
        ('panel', 512, 1.7, (9, 24, 38), (27, 66, 74)),
        ('slot', 256, 1, (5, 16, 27), (26, 53, 64)),
        ('button', 256, 4.5, (19, 43, 57), (39, 96, 102)),
        ('tab', 256, 3, (56, 28, 46), (141, 57, 62)),
        ('confirm', 256, 4.5, (8, 61, 50), (36, 144, 83))
    ]:
        y, x = np.mgrid[:n, :n] / (n-1)
        t = np.clip(.9 - .75*y - (x-.5)**2 + .05*np.sin(19*x+6*y), 0, 1)[..., None]
        tile = Image.fromarray(((1-t)*np.array(base) + t*np.array(light)).astype('uint8')).convert('RGBA')
        d = ImageDraw.Draw(tile)
        for _ in range(120 if name == 'panel' else 14):
            u, v = map(int, rng.integers(0, n, 2))
            d.ellipse((u-1, v-2, u+1, v+2), '#659495')
        width = {'panel': 2, 'slot': 10}.get(name, 3)
        for step, ink in enumerate(('#091e28', '#edc882', '#92643e')):
            x0, y0 = step*width, round(step*width*ratio)
            x1, y1 = n-1-x0, n-1-y0
            d.line([(x0, y0), (x1, y0)], ink, round(width*ratio))
            d.line([(x0, y1), (x1, y1)], ink, round(width*ratio))
            for edge in (x0, x1):
                d.line([(edge, y0), (edge, y1)], ink, width)
        for sign in (1, -1):
            edge = 0 if sign > 0 else n-1
            if name == 'panel':
                for top in (1, -1):
                    border = 0 if top > 0 else n-1
                    for i in range(12):
                        h = 31 + 5*i
                        d.line([(edge+sign*h, border+top*11),
                                (edge+sign*(h-10), border+top*(21-i//2))], '#65998a', 2)
                    snowflake(d, edge+sign*20, border+top*31, 19, 1/ratio, '#cdf4ee')
            elif name == 'slot':
                for corner in (38, 217):
                    cx = edge + sign*38
                    d.polygon([(cx-17,corner), (cx,corner-17), (cx+17,corner), (cx,corner+17)], '#ffdfa0')
            else:
                snowflake(d, edge+sign*15, 128, 34, 1/ratio, '#ffde9c')
        grain(tile, 3).save(folder / (name + '.png'))

    tree = Image.new('RGBA', (512, 512))
    d = ImageDraw.Draw(tree)
    d.polygon([(190, 409), (322, 409), (309, 501), (203, 501)], '#12564d')
    d.polygon([(197, 420), (266, 420), (263, 492), (210, 492)], '#297666')
    d.rounded_rectangle((182, 403, 330, 437), 8, '#196959', '#ffca79', 5)
    d.line([(206, 490), (306, 490)], '#f7c773', 5)
    snowflake(d, 256, 464, 23, 1.2, '#ffe4ac')
    d.rectangle((238, 324, 274, 413), '#593d37')
    # Build each bough in three passes, from shaded undersides to tiny mint tips.
    for tier in range(7):
        h, r = 415-52*tier, 231-32*tier
        for layer, ink in enumerate(('#0c3235', '#126052', '#25836a')):
            ridge = [(256, max(25, h-103))]
            for i in range(41):
                u = (i-20)/20
                v = h - 14*layer - 24*abs(u) + (11 if i % 2 else -6) + int(rng.integers(-6, 6))
                ridge.append((256+u*r*(1-.065*layer), v))
            d.polygon(ridge, ink)
            if layer == 2:
                for j in range(2, 42, 2):
                    sx, sy = ridge[j]
                    d.line([ridge[j-1], (sx,sy-6), ridge[j+1]], '#5caf91', 3)
        for _ in range(18):
            u = rng.uniform(-.72, .72)
            sx, sy = 256+r*u, h-78+48*abs(u)+rng.uniform(-3, 8)
            d.line([(sx, sy), (sx+u*27, sy+10)], '#a3dbc5', 4)
    grain(tree, 5).save(folder / 'tree.png')



if __name__ == '__main__':
    flora()
    presents()
    decorations()
    strings()
    for mob in MOBS:
        figurine(mob)
    gui()
    print(f'Frostpine assets generated in {ROOT}')
