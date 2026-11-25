import json, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import mcfont as M
SRC = '/home/claude/codex/src/'
TXT = json.load(open('/home/claude/codex/codex_txt.json'))
GW, GH, SC = 640, 360, 3          # écran 1920x1080, échelle GUI 3

PAGES = ["start", "classic", "frost", "desert", "breaches", "blessings", "difficulty", "daily", "boss", "bossrush", "endless", "invasion",
         "rift", "rift_creatures", "rift_islets", "conquest", "conquest_banners", "conquest_doctrine", "conquest_secrets", "conquest_items",
         "kingdom", "objectives", "treasury", "monolith", "defenses", "workshop", "tools", "roles", "vocations", "alchemy", "omens", "relics",
         "pouch", "vestige", "shrine", "crafting", "arenas", "ruins", "renaissance", "stats", "interface", "editor"]
ICONS = ["📖", "⚔", "❄", "🏜", "☄", "✚", "🎲", "◷", "☠", "♔", "♾", "🔔", "🌀", "◈", "❖", "⚑", "🏳", "★", "🔐", "🧪", "♛", "⚑", "◆", "🏛", "🛡", "⚒", "➤",
         "♟", "★", "⚗", "👁", "✦", "👝", "🧭", "✧", "⚒", "⛰", "⛪", "☼", "📊", "⌨", "✎"]

def item(name):
    """Texture d'objet 16x16 (vanilla) ou mod (32x32 ramenée en 16 pour l'échelle GUI, rendue x2 en HD)."""
    for p in (SRC + 'ws/textures/item/' + name + '.png', SRC + 'assets/minecraft/textures/item/' + name + '.png'):
        if os.path.exists(p):
            im = Image.open(p).convert('RGBA')
            if im.height > im.width: im = im.crop((0, 0, im.width, im.width))   # animées : 1re image
            return im
    raise FileNotFoundError(name)

def background():
    """Fond « monde assombri » de renderBackground : on simule un décor flou + voile sombre."""
    bg = Image.open('/home/claude/conq/scene.png').convert('RGBA').resize((GW * SC, GH * SC)).filter(ImageFilter.GaussianBlur(6))
    veil = Image.new('RGBA', bg.size, (16, 16, 16, 200))
    bg.alpha_composite(veil)
    return bg

def up(im): return im.resize((im.width * SC, im.height * SC), Image.NEAREST)
