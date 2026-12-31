package pl.serca;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.projectile.ProjectileUtil;

public class SercaHud implements ClientModInitializer {
    // Zasieg w blokach, z ktorego widac serca
    private static final double ZASIEG = 32.0;

    private static final Identifier PUSTE = heart("container");
    private static final Identifier PELNE = heart("full");
    private static final Identifier POLOWA = heart("half");
    private static final Identifier ZOLTE = heart("absorbing_full");
    private static final Identifier ZOLTE_POLOWA = heart("absorbing_half");

    private static Identifier heart(String name) {
        return Identifier.withDefaultNamespace("hud/heart/" + name);
    }

    @Override
    public void onInitializeClient() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("serca_hud", "serca"), SercaHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;

        Player cel = znajdzCel(mc, delta.getGameTimeDeltaPartialTick(false));
        if (cel == null) return;

        int zdrowie = (int) Math.ceil(cel.getHealth());
        int maks = (int) Math.ceil(cel.getMaxHealth());
        int zolte = (int) Math.ceil(cel.getAbsorptionAmount());

        int czerwoneSloty = (maks + 1) / 2;
        int sloty = czerwoneSloty + (zolte + 1) / 2;

        int srodek = g.guiWidth() / 2;
        int y = g.guiHeight() / 2 + 16;

        g.drawCenteredString(mc.font, cel.getDisplayName(), srodek, y, 0xFFFFFFFF);
        y += 12;

        int lewo = srodek - (Math.min(sloty, 10) * 8 + 1) / 2;
        for (int i = 0; i < sloty; i++) {
            int x = lewo + (i % 10) * 8;
            // pierwszy rzad na dole, zolte nad czerwonymi
            int wiersz = y + ((sloty - 1) / 10 - i / 10) * 10;
            serce(g, PUSTE, x, wiersz);

            boolean czerwone = i < czerwoneSloty;
            int punkty = czerwone ? zdrowie - i * 2 : zolte - (i - czerwoneSloty) * 2;
            if (punkty >= 2) serce(g, czerwone ? PELNE : ZOLTE, x, wiersz);
            else if (punkty == 1) serce(g, czerwone ? POLOWA : ZOLTE_POLOWA, x, wiersz);
        }
    }

    private static void serce(GuiGraphics g, Identifier sprite, int x, int y) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 9, 9);
    }

    // Gracz na celowniku; sciany zaslaniaja, niewidzialni sa pomijani
    private static Player znajdzCel(Minecraft mc, float partial) {
        Vec3 start = mc.player.getEyePosition(partial);
        Vec3 kierunek = mc.player.getViewVector(partial);
        Vec3 koniec = start.add(kierunek.scale(ZASIEG));

        HitResult blok = mc.level.clip(new ClipContext(start, koniec,
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (blok.getType() != HitResult.Type.MISS) koniec = blok.getLocation();

        AABB obszar = mc.player.getBoundingBox()
                .expandTowards(kierunek.scale(ZASIEG)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.player, start, koniec, obszar,
                e -> e instanceof Player && !e.isSpectator() && !e.isInvisibleTo(mc.player),
                start.distanceToSqr(koniec));

        return hit == null ? null : (Player) hit.getEntity();
    }
}
