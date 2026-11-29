"""Blocs de contenu communs aux deux propositions (page « Étendards de la Conquête » + Carnet)."""
import sys, math
sys.path.insert(0, '/home/claude/etendard')
from common import *
import banner as BN

CZ = SRC + 'ws/font/cinzel.ttf'
def cz(px): return ImageFont.truetype(CZ, px)

# Chapitres proposés (regroupement des 42 pages)
CHAPTERS = [
    ('Les bases', 'book', ['start', 'blessings', 'difficulty', 'daily', 'interface', 'stats']),
    ('Les modes', 'iron_sword', ['classic', 'frost', 'desert', 'breaches', 'boss', 'bossrush', 'endless', 'invasion']),
    ('La Faille', 'rift_shard', ['rift', 'rift_creatures', 'rift_islets']),
    ('La Conquête', 'conquest_seal', ['conquest', 'conquest_banners', 'conquest_doctrine', 'conquest_secrets', 'conquest_items']),
    ('Le Royaume', 'golden_helmet', ['kingdom', 'objectives', 'treasury', 'monolith', 'defenses', 'workshop', 'tools', 'roles', 'vocations', 'alchemy', 'omens']),
    ('Objets & héritage', 'grace_fragment', ['relics', 'pouch', 'vestige', 'shrine', 'crafting', 'renaissance']),
    ('Le monde', 'filled_map', ['arenas', 'ruins', 'editor']),
]
PAGE_ICON = {'start': 'book', 'blessings': 'grace_shard', 'difficulty': 'skeleton_skull', 'daily': 'clock_00', 'interface': 'spyglass', 'stats': 'writable_book',
             'conquest': 'conquest_seal', 'conquest_banners': 'conquest_rally_banner', 'conquest_doctrine': 'nether_star', 'conquest_secrets': 'conquest_guardian_key',
             'conquest_items': 'acid_grenade'}

BANNER_IDS = ['warrior', 'archer', 'mage', 'raider', 'herald', 'veteran', 'crusader', 'alchemist']
BANNER_FR = {'warrior': 'Guerrier', 'archer': 'Archer', 'mage': 'Mage', 'raider': 'Pillard', 'herald': 'Héraut', 'veteran': 'Vétéran',
             'crusader': 'Croisé', 'alchemist': 'Alchimiste'}
UNLOCK = {'warrior': 'dès le départ', 'archer': 'dès le départ', 'mage': 'dès le départ', 'raider': 'forteresse 5', 'herald': 'forteresse 10',
          'veteran': 'forteresse 15', 'crusader': 'un Seigneur de guerre', 'alchemist': 'une forteresse Maudite'}
LEVELS = [(1, 'kit', None), (2, 'kit', 'chest'), (3, 'trait', 'star'), (4, 'passif', 'up'), (5, 'kit', 'chest'), (6, 'trait', 'star'),
          (7, 'argent', 'silver'), (8, 'passif', 'up'), (9, 'trait', 'star'), (10, 'maîtrise', 'crown')]

def emblem(b):
    e = BN.emblem(BN.BANNERS[b][2]); return BN._emb_src.get(BN.BANNERS[b][2], e)

def mini_banner(b, design=None, level=10):
    """Étendard 54x80 (toile GUI) — on recadre sur l'étoffe + hampe."""
    im = BN.render(b, design, level)
    return im.crop((BN.PAD_S - 6, BN.PAD_T - 6, BN.PAD_S + BN.W + 6, BN.PAD_T + BN.H))

DESIGNS = {
    'warrior': {'halo': ('signature', 'gold'), 'chef': ('crenels', 'yellow')}, 'archer': {'flanks': ('feathers', 'white'), 'tail': ('triple', None)},
    'mage': {'flanks': ('stars', 'yellow'), 'halo': ('ring', 'light_blue')}, 'raider': {'corners': ('fangs', 'white'), 'chef': ('zigzag', 'orange')},
    'herald': {'halo': ('signature', 'gold'), 'pole': ('tassels', 'gold')}, 'veteran': {'halo': ('laurels', 'gold'), 'tail': ('fringe', None)},
    'crusader': {'halo': ('sun', 'gold'), 'border': ('line', 'gold')}, 'alchemist': {'halo': ('signature', 'lime'), 'tail': ('round', None)}}

INTRO = "§7Ton étendard est ta §fclasse§7 pour la partie : un kit de départ, un passif, des traits au choix et une maîtrise."
