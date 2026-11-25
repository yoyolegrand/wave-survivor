"""Génère le nouveau StoneBruteModel.java depuis model.py (géométrie générée, animations portées à la main)."""
import model, texture

texture.TEX_W = 256


def f(v):
    s = ("%.4f" % v).rstrip("0").rstrip(".")
    if s in ("-0", ""):
        s = "0"
    return s + "F"


def layer(root, uv):
    lines = []

    def rec(p, parent_var):
        cl = "CubeListBuilder.create()"
        for c in p.cubes:
            mat, x, y, z, w, h, d = c
            u, v = uv[texture.key(c)]
            cl += ".texOffs(%d, %d).addBox(%s, %s, %s, %s, %s, %s)" % (u, v, f(x), f(y), f(z), f(w), f(h), f(d))
        px, py, pz = p.rest_pivot
        rx, ry, rz = p.rest_rot
        pose = "PartPose.offsetAndRotation(%s, %s, %s, %s, %s, %s)" % (f(px), f(py), f(pz), f(rx), f(ry), f(rz))
        if p.children:
            lines.append("        PartDefinition p_%s = %s.addOrReplaceChild(\"%s\", %s, %s);" % (p.name, parent_var, p.name, cl, pose))
            for ch in p.children:
                rec(ch, "p_" + p.name)
        else:
            lines.append("        %s.addOrReplaceChild(\"%s\", %s, %s);" % (parent_var, p.name, cl, pose))
    for ch in root.children:
        rec(ch, "root")
    return "\n".join(lines)


def keys(name):
    return "{" + ", ".join("%s, %s" % (f(a), f(b)) for a, b in model.K[name]) + "}"


def gen():
    root = model.build()
    uv, th = texture.pack(root)
    body = layer(root, uv)
    return f'''package com.wavesurvivor.client;

import com.wavesurvivor.entity.StoneBrute;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * MODÈLE DU STONE BRUTE — REFONTE 2.0 (Claude chat ; généré par script, voir docs/corrompus/stone_brute_refonte/ : ne pas
 * retoucher à la main). Dessiné à l'échelle 2 puis réduit de moitié (haute résolution). Colosse de pierres maçonnées inspiré
 * du golem de fer : tête basse et en avant avec arcade unique et LONG NEZ, grand poitrail sur une taille étroite, longs bras
 * aux poings énormes, épaules-rochers moussues, lianes pendantes. Corruption rose : cœur lumineux au centre du poitrail d'où
 * partent les fissures, grappe de cristaux de souillure sur l'épaule gauche, fleur fanée sur l'épaule droite.
 * Texture 256x{th} + calque lumineux (mêmes chemins qu'avant).
 * Animations : marche lourde (torse qui tangue), respiration, tête qui suit sa cible, fleur qui oscille,
 * FRAPPE ÉCRASANTE (poing droit levé puis abattu, inchangée) et LANCER DE ROCHER (se baisse et arrache un rocher,
 * le soulève au-dessus de sa tête, le lance) lu sur l'entité via {{@code getThrowProgress(ageInTicks)}}.
 */
@OnlyIn(Dist.CLIENT)
public class StoneBruteModel<T extends StoneBrute> extends HierarchicalModel<T> {{

    public static final ModelLayerLocation MODEL_LAYER = new ModelLayerLocation(new ResourceLocation("wavesurvivor", "stone_brute"), "main");

    private static final float HUNCH = {f(model.HUNCH)};
    private static final float[] THROW_ARM = {keys("throw_arm")};
    private static final float[] THROW_TORSO = {keys("throw_torso")};
    private static final float[] THROW_KNEE = {keys("throw_knee")};

    private final ModelPart root, pelvis, torso, head, armL, armR, foreL, foreR, legL, legR, shinL, shinR, flower;

    public StoneBruteModel(ModelPart root) {{
        this.root = root;
        this.pelvis = root.getChild("pelvis");
        this.torso = root.getChild("torso");
        this.head = torso.getChild("head");
        this.armL = torso.getChild("arm_l");
        this.armR = torso.getChild("arm_r");
        this.foreL = armL.getChild("arm_l_fore");
        this.foreR = armR.getChild("arm_r_fore");
        this.flower = armR.getChild("flower");
        this.legL = root.getChild("leg_l");
        this.legR = root.getChild("leg_r");
        this.shinL = legL.getChild("leg_l_shin");
        this.shinR = legR.getChild("leg_r_shin");
    }}

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
{body}
        return LayerDefinition.create(mesh, 256, {th});
    }}

    @Override
    public ModelPart root() {{
        return root;
    }}

    /** Images clés {{p0, v0, p1, v1, ...}} avec transition douce (smoothstep) ; constante aux extrémités. */
    private static float kf(float p, float[] k) {{
        if (p <= k[0]) return k[1];
        for (int i = 0; i + 3 < k.length; i += 2) {{
            float a = k[i], va = k[i + 1], b = k[i + 2], vb = k[i + 3];
            if (p <= b) {{
                float u = b > a ? (p - a) / (b - a) : 1f;
                u = u * u * (3f - 2f * u);
                return va + (vb - va) * u;
            }}
        }}
        return k[k.length - 1];
    }}

    @Override
    public void setupAnim(T brute, float limbSwing, float limbSwingAmount, float t, float netHeadYaw, float headPitch) {{
        root.getAllParts().forEach(ModelPart::resetPose);
        root.xScale = root.yScale = root.zScale = 0.5f;  // modèle dessiné à l'échelle 2 (haute résolution)
        float w = limbSwing * 0.42f, a = Math.min(1f, limbSwingAmount * 1.4f);

        // ── MARCHE LOURDE : grandes enjambées, genoux qui plient, le corps s'enfonce à chaque pas ──
        legL.xRot = Mth.cos(w) * 0.85f * a;
        legR.xRot = Mth.cos(w + Mth.PI) * 0.85f * a;
        shinL.xRot = Math.max(0f, -Mth.sin(w)) * 0.7f * a;
        shinR.xRot = Math.max(0f, Mth.sin(w)) * 0.7f * a;
        float impact = 1f - Math.abs(Mth.sin(w));
        torso.y = -4f + impact * impact * 3.0f * a;
        // dos voûté, balancement, respiration lente
        torso.xRot = HUNCH + 0.08f * a + 0.02f * Mth.sin(t * 0.05f);
        torso.yRot = Mth.cos(w) * 0.12f * a;
        torso.zRot = Mth.sin(w) * 0.13f * a;
        // tête : compense le voûtement et le balancement, suit sa cible
        head.xRot = -HUNCH + 0.03f * Mth.sin(t * 0.04f) + headPitch * Mth.DEG_TO_RAD * 0.4f;
        head.yRot = -Mth.cos(w) * 0.08f * a + netHeadYaw * Mth.DEG_TO_RAD * 0.6f;
        head.zRot = -Mth.sin(w) * 0.1f * a;
        flower.xRot = 0.25f + 0.06f * Mth.sin(t * 0.09f);
        flower.zRot = -0.35f + 0.05f * Mth.sin(t * 0.07f);

        // ── Bras : balancent en opposition des jambes, avant-bras en retard (effet de masse) ──
        armR.xRot = -HUNCH + 0.05f + Mth.cos(w) * 0.7f * a;
        armL.xRot = -HUNCH + 0.05f + Mth.cos(w + Mth.PI) * 0.7f * a;
        armR.zRot = 0.1f + 0.06f * a + 0.02f * Mth.sin(t * 0.04f);
        armL.zRot = -(0.1f + 0.06f * a + 0.02f * Mth.sin(t * 0.04f));
        foreR.xRot = -0.12f - Math.max(0f, Mth.sin(w - 0.6f)) * 0.35f * a;
        foreL.xRot = -0.12f - Math.max(0f, Mth.sin(w + Mth.PI - 0.6f)) * 0.35f * a;

        // ── FRAPPE ÉCRASANTE (inchangée) : le poing droit se lève très haut puis s'abat, le torse accompagne ──
        int atk = brute.getAttackAnimationTick();
        if (atk > 0) {{
            float tw = Mth.triangleWave(atk, 10.0f);
            armR.xRot += -2.7f + 2.6f * tw;
            foreR.xRot += 0.3f;
            torso.xRot += 0.25f * (1f - tw);
            armL.xRot += 0.2f;
        }}

        // ── LANCER DE ROCHER : se baisse et arrache (0-0,35), soulève au-dessus de la tête (0,35-0,62), lance (0,62-0,8) ──
        float p = brute.getThrowProgress(t);
        if (p >= 0f) {{
            float ar = kf(p, THROW_ARM);
            armR.xRot += ar;
            armL.xRot += ar;
            torso.xRot += kf(p, THROW_TORSO);
            float k = kf(p, THROW_KNEE);
            legL.xRot -= k;
            legR.xRot -= k;
            shinL.xRot += 2f * k;
            shinR.xRot += 2f * k;
            float dy = 9f * k;   // tout le corps descend quand il plie les genoux
            torso.y += dy;
            pelvis.y += dy;
            legL.y += dy;
            legR.y += dy;
        }}
    }}
}}
'''


if __name__ == "__main__":
    import os
    os.makedirs("out", exist_ok=True)
    open("out/StoneBruteModel.java", "w").write(gen())
    print("ok")
